package cn.iocoder.yudao.module.mes.service.md.item.sync;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.*;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductUnitService;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.*;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductWindowCheckpoint {
    private final ProductSnapshotStore snapshots;
    private final ErpKingdeeSyncCheckpointService checkpoints;
    private final ErpKingdeeConfigService config;
    private final ErpKingdeeMaterialClient client;
    private final ErpKingdeeProductSyncService erp;
    private final MesKingdeeItemSyncService mes;
    private final ErpProductMapper products;
    private final ErpProductUnitService units;
    public record Mirror(ErpProductDO product, ErpProductUnitDO unit) {}

    public ErpKingdeeSyncRunResult execute(Long run, LocalDateTime start, LocalDateTime end) {
        if(start==null || end==null || !Objects.equals(run,ErpKingdeeOrderSyncContext.getRunId()))
            throw new IllegalStateException("物料窗口或运行上下文无效");
        var p = config.getEffectiveProperties();
        var fingerprint=DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(p.getBaseUrl(),p.getAcctId(),p.getUsername(),p.getLcid(),start.toString(),end.toString())));
        var existing=checkpoints.get(run);
        if(existing!=null && Boolean.TRUE.equals(existing.getExhausted())) {
            checkpoints.open(run,fingerprint,"WINDOW_SKIP");
            snapshots.discardCompleted(run);
            return ErpKingdeeSyncRunResult.success(null,0,0,0,0);
        }
        if (!snapshots.exists(run,"ERP")) {
            if(existing!=null) throw new IllegalStateException("原始物料快照不存在");
            var rows=client.fetchMaterialsModifiedBetween(p,start,end);
            var invalid=snapshots.failedErpKeys(run);
            TreeMap<String,List<ErpKingdeeMaterial>> ordered=new TreeMap<>();
            for(var row:rows) {
                if(invalid.contains(row.getMaterialNumber())) continue;
                if(row.getMaterialNumber()==null || row.getMaterialNumber().isBlank())
                    throw new IllegalStateException("窗口物料编码为空，未发布快照");
                ordered.computeIfAbsent(row.getMaterialNumber(),ignored -> new ArrayList<>()).add(row);
            }
            snapshots.save(run,"ERP",ordered.values().stream().map(JsonUtils::toJsonString).toList());
        }
        var cp=checkpoints.open(run,fingerprint,"WINDOW_SKIP");
        if(Boolean.TRUE.equals(cp.getExhausted())) return ErpKingdeeSyncRunResult.success(null,0,0,0,0);
        String cursor=cp.getCursorJson();
        boolean inMes=cursor!=null && cursor.startsWith("MES:");
        var source=snapshots.read(run,"ERP");
        int created=0,updated=0,skipped=0;
        if(!inMes) {
            int index=position(cursor,"ERP",source.size());
            for(int i=index;i<source.size();i++) {
                final String next="ERP:"+(i+1);
                var group=JsonUtils.parseArray(source.get(i),ErpKingdeeMaterial.class);
                var row=group.get(0);
                if(group.size()>1) {
                    sourceError(run,row.getMaterialNumber(),next);
                    continue;
                }
                var r=erp.createMissingMaterialCheckpoint(row,next);

                created+=r.getCreatedCount(); skipped+=r.getSkippedCount();
            }
        }
        if(!snapshots.exists(run,"MES")) {
            if(inMes) throw new IllegalStateException("原始MES镜像快照不存在");
            var rejected=snapshots.failedErpKeys(run);
            var keys=source.stream().map(s->JsonUtils.parseArray(s,ErpKingdeeMaterial.class).get(0).getMaterialNumber()).filter(k -> !rejected.contains(k)).toList();
            List<ErpProductDO> local=keys.isEmpty()?List.of():products.selectListByBarCodes(keys);
            var unitIds=local.stream().map(ErpProductDO::getUnitId).filter(Objects::nonNull).distinct().toList();
            Map<Long,ErpProductUnitDO> unitMap=unitIds.isEmpty()?Map.of():units.getProductUnitMap(unitIds);
            TreeMap<String,Mirror> ordered=new TreeMap<>();
            for(var product:local) {
                var unit=unitMap.get(product.getUnitId());
                if(ordered.putIfAbsent(product.getBarCode(),new Mirror(product,unit))!=null) throw new IllegalStateException("ERP条码重复");
            }
            // 续传时不能只依赖本次运行的返回值。已删除物料不会出现在本地有效行中，也不应进入 MES。
            var expected = new HashSet<>(keys);
            expected.removeIf(code -> !ordered.containsKey(code) && products.hasDeletedBarCode(code));
            if (!ordered.keySet().equals(expected)) throw new IllegalStateException("ERP镜像编码集与窗口不一致");
            snapshots.save(run,"MES",ordered.values().stream().map(JsonUtils::toJsonString).toList());
        }
        var mirrors=snapshots.read(run,"MES");
        for(int i=inMes?position(cursor,"MES",mirrors.size()):0;i<mirrors.size();i++) {
            final String next="MES:"+(i+1);
            var m=JsonUtils.parseObject(mirrors.get(i),Mirror.class);
            var r=mes.mirrorCheckpoint(m.product(),m.unit(),next);

            created+=r.getCreatedCount(); updated+=r.getUpdatedCount(); skipped+=r.getSkippedCount();
        }
        checkpoints.finish(run);
        snapshots.discardCompleted(run);
        return ErpKingdeeSyncRunResult.success(null,created,updated,skipped,0);
    }
    @jakarta.annotation.Resource private ErpKingdeeSyncRuntimeTransactionService transactions;
    private void sourceError(Long run,String code,String cursor) {
        var failure=new IllegalArgumentException("重复金蝶物料编码："+code);
        transactions.recordFailureAtCursor(run,code,code,"PRODUCT",failure,cursor);
        ErpKingdeeOrderSyncContext.addFailure(failure.getMessage());
    }
    static int position(String cursor,String stage,int length) {
        if(cursor==null) return 0;
        if(!cursor.matches(stage+":[1-9][0-9]*")) throw new IllegalStateException("物料断点格式错误");
        int n=Integer.parseInt(cursor.substring(stage.length()+1));
        if(n>length) throw new IllegalStateException("物料断点超出快照");
        return n;
    }
}
