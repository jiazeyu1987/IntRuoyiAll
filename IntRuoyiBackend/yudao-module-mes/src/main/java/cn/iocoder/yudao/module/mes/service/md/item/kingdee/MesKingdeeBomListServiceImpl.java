package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeBomClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeBomLine;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListParentRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedHashSet;

@Service
@Validated
public class MesKingdeeBomListServiceImpl implements MesKingdeeBomListService {

    @Resource
    private ErpKingdeeBomClient bomClient;
    @Resource
    private ErpKingdeeConfigService kingdeeConfigService;
    @Resource
    private MesKingdeeBomListMapper bomListMapper;

    @Resource
    private ErpKingdeeSyncItemExecutor syncItemExecutor;

    @Override
    public PageResult<MesKingdeeBomListParentRespVO> getPage(MesKingdeeBomListPageReqVO pageReqVO) {
        return bomListMapper.selectPage(pageReqVO);
    }

    @Override
    public List<MesKingdeeBomListRespVO> getDetails(String parentCode, MesKingdeeBomListPageReqVO filters) {
        return BeanUtils.toBean(bomListMapper.selectDetails(parentCode, filters), MesKingdeeBomListRespVO.class);
    }

    @Override
    public int syncAll() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        List<ErpKingdeeBomLine> lines = bomClient.fetchBomLines(properties);
        return syncLines(lines);
    }

    @Override
    public MesKingdeeBomListSyncResult syncAllSkipExisting() {
        return syncAllSkipExisting(null, null);
    }

    @Override
    public MesKingdeeBomListSyncResult syncAllSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeBomLine> lines = (windowStart == null ? bomClient.fetchBomLines(properties)
                : bomClient.fetchBomLinesModifiedBetween(properties, windowStart, windowEnd));
        return persistGroups(lines, true);
    }

    @Override
    public int syncModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (bomListMapper.selectCount() == 0) {
            return syncAll();
        }
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        List<ErpKingdeeBomLine> lines = bomClient.fetchBomLinesModifiedBetween(properties, windowStart, windowEnd);
        return syncLines(lines);
    }

    private Set<String> validateSnapshot(List<ErpKingdeeBomLine> lines) {
        Set<String> keys = new HashSet<>();
        Set<String> fids = new LinkedHashSet<>();
        for (ErpKingdeeBomLine line : lines) {
            if (line.getFid() == null || line.getFid().isBlank() || line.getEntryId() == null
                    || line.getEntryId().isBlank() || !keys.add(line.getFid() + "|" + line.getEntryId())) {
                throw new IllegalStateException("BOM snapshot has missing or duplicate ERP entry identity");
            }
            fids.add(line.getFid());
        }
        return fids;
    }

    @Override
    public MesKingdeeBomListSyncResult syncAllWithUpdates() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        List<ErpKingdeeBomLine> lines = bomClient.fetchBomLines(properties);
        return persistGroups(lines, false);
    }

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;

    @Override
    public MesKingdeeBomListSyncResult syncCheckpointed(Long runId, LocalDateTime start, LocalDateTime end, boolean skip) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBomSyncConfig();
        String fingerprint = cn.hutool.crypto.digest.DigestUtil.sha256Hex(JsonUtils.toJsonString(
                java.util.Arrays.asList("ENG_BOM:v1", properties.getBaseUrl(), properties.getAcctId(),
                        properties.getUsername(), properties.getLcid(), start, end)));
        var checkpoint = checkpoints.open(runId, fingerprint, skip ? "WINDOW_SKIP" : "FULL_UPDATE");
        var result = new MesKingdeeBomListSyncResult();
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return result;
        bomClient.streamCompleteBoms(properties, start, end, checkpoint.getCursorJson(), (fid, lines) -> {
            var outcome = syncItemExecutor.executeAndAdvance(fid, lines.get(0).getBomVersion(), "persist", () -> {
                boolean exists = bomListMapper.countBySourceFid(fid) > 0;
                if (!(skip && exists)) {
                    bomListMapper.deleteBySourceFid(fid);
                    LocalDateTime now = LocalDateTime.now();
                    for (var line : lines) insertRow(line, now);
                }
                return exists ? (skip ? 2 : 1) : 0;
            }, kind -> ErpKingdeeSyncRunResult.success(null, kind == 0 ? lines.size() : 0,
                    kind == 1 ? lines.size() : 0, kind == 2 ? lines.size() : 0, 0));
            if (!outcome.succeeded()) return;
            for (var line : lines) {
                if (outcome.value() == 0) result.addCreated();
                else if (outcome.value() == 1) result.addUpdated();
                else result.addSkipped();
            }
        });
        checkpoints.finish(runId);
        return result;
    }

    private int syncLines(List<ErpKingdeeBomLine> lines) {
        MesKingdeeBomListSyncResult result = persistGroups(lines, false);
        return result.getCreatedCount() + result.getUpdatedCount();
    }

    private MesKingdeeBomListSyncResult persistGroups(List<ErpKingdeeBomLine> lines, boolean skipExisting) {
        validateSnapshot(lines); // Identity/cursor ambiguity remains fatal.
        Map<String, List<ErpKingdeeBomLine>> groups = new LinkedHashMap<>();
        for (ErpKingdeeBomLine line : lines) groups.computeIfAbsent(line.getFid(), key -> new ArrayList<>()).add(line);
        MesKingdeeBomListSyncResult result = new MesKingdeeBomListSyncResult();
        for (var group : groups.entrySet()) {
            var outcome = syncItemExecutor.execute(group.getKey(), group.getValue().get(0).getBomVersion(), "persist", () -> {
                boolean exists = bomListMapper.countBySourceFid(group.getKey()) > 0;
                if (exists && skipExisting) return 2;
                bomListMapper.deleteBySourceFid(group.getKey());
                LocalDateTime now = LocalDateTime.now();
                for (ErpKingdeeBomLine line : group.getValue()) insertRow(line, now);
                return exists ? 1 : 0;
            }, kind -> ErpKingdeeSyncRunResult.success(null,
                    kind == 0 ? group.getValue().size() : 0,
                    kind == 1 ? group.getValue().size() : 0,
                    kind == 2 ? group.getValue().size() : 0, 0));
            if (outcome.succeeded()) for (ErpKingdeeBomLine ignored : group.getValue()) {
                if (outcome.value() == 0) result.addCreated();
                else if (outcome.value() == 1) result.addUpdated();
                else result.addSkipped();
            }
        }
        return result;
    }

    private void insertRow(ErpKingdeeBomLine line, LocalDateTime now) {
        String lineKey = line.getEntryId();
        MesKingdeeBomListDO row = MesKingdeeBomListDO.builder()
                .sourceFormId(ErpKingdeeBomLine.FORM_ID)
                .sourceFid(line.getFid())
                .sourceLineKey(lineKey)
                .bomNumber(line.getBomVersion())
                .bomType(line.getBomType())
                .documentStatus("已审核")
                .parentMaterialCode(line.getParentMaterialNumber())
                .parentMaterialName(line.getParentMaterialName())
                .parentMaterialSpecification(line.getParentMaterialSpecification())
                .parentQuantity(line.getParentQuantity())
                .lineNo(line.getLineNo())
                .childMaterialCode(line.getChildMaterialNumber())
                .childMaterialName(line.getChildMaterialName())
                .childMaterialSpecification(line.getChildMaterialSpecification())
                .childUnitName(line.getChildUnitName())
                .numerator(line.getNumerator())
                .denominator(line.getDenominator())
                .sourceModifyTime(line.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(line))
                .build();
        bomListMapper.insert(row);
    }


    @Override
    public int syncByCode(String code) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        return syncLines(bomClient.fetchApprovedBomByParentMaterialNumber(properties, code));
    }

}
