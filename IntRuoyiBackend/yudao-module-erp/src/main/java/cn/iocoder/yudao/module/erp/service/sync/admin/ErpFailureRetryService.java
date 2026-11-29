package cn.iocoder.yudao.module.erp.service.sync.admin;

import cn.iocoder.yudao.framework.common.enums.ErpDataPermission;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED;

@Service
@RequiredArgsConstructor
public class ErpFailureRetryService {
    private final JdbcTemplate db;
    private final SecurityFrameworkService security;
    private final ErpKingdeeProductSyncService products;

    private final cn.iocoder.yudao.module.erp.service.sale.sync.ErpKingdeeSaleOrderSyncService sales;
    private final cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeePurchaseOrderSyncService purchases;

    private final cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService picks;

    private final cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService replenishments;

    private final cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock sourceLock;
    private final cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceFingerprint identity;
    private final cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCancellation executionLock;

    public record Source(String type, String id, String code, String stage) {}
    public record Outcome(long id, String status, String reason) {}

    static String rejection(Source source) {
        if ("PRODUCTION_PICK_LIST".equals(source.type()) || "PRODUCTION_REPLENISHMENT_LIST".equals(source.type())) {
            if (source.id()==null || source.id().isBlank() || source.code()==null || source.code().isBlank())
                return "原失败记录缺少单号或FID";
            return List.of("READ","SAVE").contains(source.stage()) ? null : "不是已知的领料或补料失败阶段";
        }
        if ("SALE_ORDER".equals(source.type()) || "PURCHASE_ORDER".equals(source.type())) {
            if (source.id()==null || !source.id().matches("[1-9][0-9]{0,18}")) return "原失败记录缺少有效的订单FID";
            return List.of("读取源单","读取本地同步关联","更新已有订单及明细","构建并新增订单","写入源状态及同步记录")
                    .contains(source.stage()) ? null : "原失败阶段不是可定位的订单处理阶段";
        }
        if (!"PRODUCT".equals(source.type())) return "该类型尚无按原失败键验证唯一结果的重试处理器";
        if (!List.of("PRODUCT","MATERIAL_READ").contains(source.stage())) return "原失败阶段不属于物料读取或写入";
        if (source.code()==null || source.code().isBlank() || !source.code().equals(source.code().strip())
                || !source.code().equals(source.id())) return "原失败记录缺少一致且可定位的物料编码";
        return null;
    }

    record Original(Source source, String fingerprint, boolean ended) {}
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.NEVER)
    public Outcome retry(long run, long failure) {
        var lock = sourceLock.acquire();
        try { return retryLocked(run,failure); }
        finally { sourceLock.releaseAfterTransaction(lock); }
    }

    private Outcome retryLocked(long run, long failure) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        var rows = db.query("""
                SELECT r.sync_type,f.source_id,f.source_code,f.stage,f.source_fingerprint,(r.status IN (20,30) AND r.ended_at IS NOT NULL) FROM erp_kingdee_sync_failure f
                JOIN erp_kingdee_sync_run r ON r.id=f.run_id AND r.tenant_id=f.tenant_id AND r.sync_type=f.sync_type
                WHERE r.deleted=0 AND f.deleted=0 AND f.tenant_id=? AND f.run_id=? AND f.id=?
                """, (rs,i)->new Original(new Source(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4)),rs.getString(5),rs.getBoolean(6)),tenant,run,failure);
        if (rows.size()!=1) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,"当前运行中没有该失败记录");
        Original original=rows.get(0);
        Source source=original.source();
        if (!security.hasPermission(ErpDataPermission.CONFIG) && !security.hasPermission(ErpDataPermission.forSyncType(source.type())))
            throw new AccessDeniedException("无该同步类型的操作权限");
        String invalid=rejection(source);
        if (invalid!=null) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,invalid);
        if (!original.ended()) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,"原运行尚未结束，不能重试");
        if (original.fingerprint()==null) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,"原记录未保存来源账套，无法安全重试");
        if (!original.fingerprint().equals(identity.current())) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,"当前来源账套与失败时不一致");
        executionLock.lock(source.type());
        try { return executeAttempt(tenant,run,failure,source); }
        finally { executionLock.unlock(source.type()); }
    }

    Outcome executeAttempt(long tenant,long run,long failure,Source source) {
        var existing=db.queryForList("SELECT status FROM erp_kingdee_failure_retry WHERE tenant_id=? AND run_id=? AND failure_id=? AND status IN ('RUNNING','SUCCESS') ORDER BY id DESC LIMIT 1",String.class,tenant,run,failure);
        if (!existing.isEmpty()) throw exception(KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,
                "SUCCESS".equals(existing.get(0)) ? "该记录已重试成功" : "上次重试结果尚未确认，禁止重复写入");
        var key=new GeneratedKeyHolder();
        db.update(conn->{
            var ps=conn.prepareStatement("INSERT INTO erp_kingdee_failure_retry(tenant_id,run_id,failure_id,status,reason) VALUES(?,?,?,'RUNNING','')",Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1,tenant);ps.setLong(2,run);ps.setLong(3,failure);return ps;
        },key);
        long id=java.util.Objects.requireNonNull(key.getKey()).longValue();
        String status="SUCCESS",reason="原失败记录对应的数据已同步";
        try {
            switch(source.type()) {
                case "PRODUCTION_PICK_LIST" -> picks.retryExact(source.id(),source.code());
                case "PRODUCTION_REPLENISHMENT_LIST" -> replenishments.retryExact(source.id(),source.code());
                case "PRODUCT" -> products.retrySingleMaterial(source.code());
                case "SALE_ORDER" -> sales.retryByFid(source.id());
                case "PURCHASE_ORDER" -> purchases.retryByFid(source.id());
                default -> throw new IllegalStateException("不支持此类型");
            }
        }
        catch (RuntimeException ex) {
            status="FAILED";
            reason=safeFailure(ex);
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("ERP retry failed: attempt={}, category={}",id,ex.getClass().getSimpleName());
        }
        if(db.update("UPDATE erp_kingdee_failure_retry SET status=?,reason=? WHERE tenant_id=? AND id=?",status,reason,tenant,id)!=1)
            throw new IllegalStateException("无法保存重试结果");
        return new Outcome(id,status,reason);
    }
    static String safeFailure(RuntimeException failure) {
        // Transport errors can include URLs/secrets and provider errors may include raw payloads.
        for (Throwable cause=failure;cause!=null;cause=cause.getCause()) {
            if (cause instanceof org.springframework.web.client.ResourceAccessException) return "连接金蝶失败，请核对服务可达性";
            if (cause instanceof org.springframework.web.client.HttpStatusCodeException http) return "金蝶返回 HTTP " + http.getStatusCode().value();
            if (cause instanceof org.springframework.dao.DataIntegrityViolationException) return "写入未通过数据库完整性约束";
            String msg=cause.getMessage();
            if (msg!=null && List.of("按原编码查询未返回唯一匹配物料","返回物料编码不匹配","未找到唯一匹配原FID的完整订单",
                    "源单FID不匹配","单号未返回唯一匹配原FID的单据","未确认单条订单的同步结果","未确认单条单据的同步结果",
                    "未确认单条物料的同步结果").contains(msg)) return msg;
            if (cause instanceof cn.iocoder.yudao.framework.common.exception.ServiceException e) return "源数据或业务校验失败（错误码 "+e.getCode()+"）";
            if (cause instanceof java.util.concurrent.CancellationException) return "操作已中断，请核对业务结果";
        }
        return "未能完成单条重试（"+failure.getClass().getSimpleName()+"）";
    }
    public List<Map<String,Object>> history(long run,long failure) {
        return db.queryForList("SELECT id,status,reason,create_time FROM erp_kingdee_failure_retry WHERE tenant_id=? AND run_id=? AND failure_id=? ORDER BY id DESC LIMIT 50",TenantContextHolder.getRequiredTenantId(),run,failure);
    }
}
