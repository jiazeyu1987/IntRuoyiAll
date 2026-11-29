package cn.iocoder.yudao.module.erp.controller.admin.sync;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterialClient;
import cn.iocoder.yudao.module.erp.service.sync.admin.KingdeeReconcile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/erp/kingdee-sync/reconcile/material")
@RequiredArgsConstructor
public class KingdeeReconcileController {
    private final ErpKingdeeConfigService config;
    private final ErpKingdeeMaterialClient client;
    private final ErpProductMapper products;
    private final ErpKingdeeProductSyncService sync;
    private final cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock sourceLock;
    public record Query(@NotNull @Size(max=100) List<@NotBlank @Size(max=128) String> keys, String scope) {}
    public record Report(String scope, List<KingdeeReconcile.Difference> rows) {}

    @PostMapping("/check")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query') and @ss.hasPermission('erp:data-config:operate')")
    public CommonResult<Report> check(@Valid @RequestBody Query q) { return success(run(q,false)); }

    @PostMapping("/fill")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query') and @ss.hasPermission('erp:data-config:operate')")
    public CommonResult<Report> fill(@Valid @RequestBody Query q) { return success(run(q,true)); }

    private Report run(Query q, boolean fill) {
        var lock = sourceLock.acquire();
        try {
            return compareUnderLock(q, fill);
        } finally {
            sourceLock.releaseAfterTransaction(lock);
        }
    }

    private Report compareUnderLock(Query q, boolean fill) {
        if (cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeOrderSyncContext.getRunId() != null) throw new IllegalStateException("对账不能在同步任务上下文中运行");
        var props = config.getEffectiveProperties();
        var scope = cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                        TenantContextHolder.getRequiredTenantId(), props.getBaseUrl(), props.getAcctId(),
                        props.getUsername(), props.getLcid())));
        if (fill && (!scope.equals(q.scope()) || q.keys().isEmpty()))
            throw new IllegalArgumentException("连接已变化或未选择编码，请重新对账");
        if (q.keys().stream().anyMatch(k -> !k.equals(k.strip()))) throw new IllegalArgumentException("不支持首尾含空格的编码");
        // The by-number client caps rows at the number of keys and can hide duplicates.
        var requested = new HashSet<>(q.keys());
        var materials = client.fetchMaterials(props).stream().filter(m -> requested.isEmpty() || requested.contains(m.getMaterialNumber())).toList();
        var source = materials.stream().map(m -> new KingdeeReconcile.Row(m.getMaterialNumber(), m.getMaterialName(), StrUtil.emptyToNull(m.getSpecification()))).toList();
        var target = local(q.keys());
        var keys = new LinkedHashSet<>(q.keys());
        if (keys.isEmpty()) {
            source.forEach(r -> keys.add(r.key()));
            target.forEach(r -> keys.add(r.key()));
        }
        var rows = keys.isEmpty() ? List.<KingdeeReconcile.Difference>of() : KingdeeReconcile.compare(keys,source,target);
        if (fill) {
            if (rows.stream().anyMatch(r -> !"LOCAL_MISSING".equals(r.status())))
                throw new IllegalStateException("所选编码中有记录已不符合补缺条件，请重新对账");
            for (var material : materials) sync.createMissingMaterial(material);
            rows = KingdeeReconcile.compare(keys,source,local(q.keys()));
            if (rows.stream().anyMatch(r -> !"MATCH".equals(r.status())))
                throw new IllegalStateException("补缺后核验未通过，请重新对账");
        }
        return new Report(scope,rows);
    }
    private List<KingdeeReconcile.Row> local(List<String> keys) {
        var records = keys.isEmpty() ? products.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO>().select(cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO::getBarCode, cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO::getName, cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO::getStandard)) : products.selectListByBarCodes(keys);
        return records.stream().map(p -> new KingdeeReconcile.Row(p.getBarCode(),p.getName(),p.getStandard())).toList();
    }
}
