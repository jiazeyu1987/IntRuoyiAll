package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationBatchOptionPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MesProEdhrBatchExecutionMapperTest extends BaseDbUnitTest {

    @Resource
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Resource
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Resource
    private DataSource dataSource;

    @Test
    void selectPage_excludeReleasedFiltersReleasedTransactionWithoutSqlError() {
        MesProEdhrBatchExecutionDO activeBatch = insertBatchExecution("EDHR-ACTIVE", 30);
        MesProEdhrBatchExecutionDO releasedBatch = insertBatchExecution("EDHR-RELEASED", 30);
        releaseTransactionMapper.insert(new MesProEdhrReleaseTransactionDO()
                .setReleaseCode("REL-001")
                .setBatchExecutionId(releasedBatch.getId())
                .setBatchExecutionCode(releasedBatch.getBatchExecutionCode())
                .setBatchCode(releasedBatch.getBatchCode())
                .setReleaseStatus("RELEASED"));

        EdhrBatchExecutionPageReqVO reqVO = new EdhrBatchExecutionPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setExcludeReleased(true);

        PageResult<MesProEdhrBatchExecutionDO> result = batchExecutionMapper.selectPage(reqVO);

        assertEquals(1, result.getTotal());
        assertEquals(activeBatch.getId(), result.getList().get(0).getId());
    }

    @Test
    void selectDeviationOptionsPage_scopesTenantAndKeepsBeforePqcBatchButExcludesVoidedAndReleased() {
        MesProEdhrBatchExecutionDO beforePqcBatch = insertBatchExecution("EDHR-DEVIATION-BEFORE-PQC", 30);
        MesProEdhrBatchExecutionDO voidedBatch = insertBatchExecution("EDHR-DEVIATION-VOIDED", 60);
        MesProEdhrBatchExecutionDO releasedBatch = insertBatchExecution("EDHR-DEVIATION-RELEASED", 30);
        MesProEdhrBatchExecutionDO otherTenantBatch = insertBatchExecution("EDHR-DEVIATION-OTHER-TENANT", 30);
        releaseTransactionMapper.insert(new MesProEdhrReleaseTransactionDO()
                .setReleaseCode("REL-DEVIATION-RELEASED")
                .setBatchExecutionId(releasedBatch.getId())
                .setBatchExecutionCode(releasedBatch.getBatchExecutionCode())
                .setBatchCode(releasedBatch.getBatchCode())
                .setReleaseStatus("RELEASED"));

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("UPDATE mes_pro_edhr_batch_execution SET tenant_id=1 WHERE id IN (?, ?, ?)",
                beforePqcBatch.getId(), voidedBatch.getId(), releasedBatch.getId());
        jdbcTemplate.update("UPDATE mes_pro_edhr_batch_execution SET tenant_id=2 WHERE id=?",
                otherTenantBatch.getId());
        jdbcTemplate.update("UPDATE mes_pro_edhr_release_transaction SET tenant_id=1 WHERE batch_execution_id=?",
                releasedBatch.getId());
        for (MesProEdhrBatchExecutionDO batch : java.util.List.of(beforePqcBatch, voidedBatch, releasedBatch, otherTenantBatch)) {
            long tenant = batch == otherTenantBatch ? 2L : 1L;
            jdbcTemplate.update("INSERT INTO mes_pro_edhr_batch_execution_origin "
                    + "(tenant_id,batch_execution_id,entry_type,origin_key,active_order_id,"
                    + "source_snapshot_hash,batch_provision_receipt_id,batch_provision_status,"
                    + "source_bundle_hash,idempotency_key,relation_status,captured_at) "
                    + "VALUES (?,?,'ACTIVE_ORDER_COMPLETION',?,?,'source',1,'SUCCESS','bundle',?,'CURRENT',CURRENT_TIMESTAMP)",
                    tenant, batch.getId(), "option-" + batch.getId(), batch.getId(), "option-" + batch.getId());
        }
        MesProEdhrBatchExecutionDO noOrigin = insertBatchExecution("EDHR-NO-ORIGIN", 30);
        jdbcTemplate.update("UPDATE mes_pro_edhr_batch_execution SET tenant_id=1 WHERE id=?", noOrigin.getId());
        TenantContextHolder.setTenantId(1L);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mes_pro_edhr_batch_execution WHERE tenant_id=1 AND id=? AND status=30",
                Integer.class, beforePqcBatch.getId()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mes_pro_edhr_release_transaction WHERE tenant_id=1 AND batch_execution_id=? AND release_status='RELEASED'",
                Integer.class, releasedBatch.getId()));
        MesProEdhrDeviationBatchOptionPageReqVO reqVO = new MesProEdhrDeviationBatchOptionPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);

        PageResult<MesProEdhrBatchExecutionDO> result =
                batchExecutionMapper.selectDeviationOptionsPage(reqVO, 1L, null);

        assertEquals(1L, result.getTotal());
        assertEquals(beforePqcBatch.getId(), result.getList().get(0).getId());
    }

    private MesProEdhrBatchExecutionDO insertBatchExecution(String code, int status) {
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setBatchExecutionCode(code)
                .setWorkOrderId(1001L)
                .setWorkOrderCode("WO-" + code)
                .setBatchCode("BATCH-" + code)
                .setAttemptNo(1)
                .setProductId(2001L)
                .setProductCode("PROD-" + code)
                .setProductName("产品-" + code)
                .setRouteId(3001L)
                .setRouteCode("ROUTE-" + code)
                .setRouteName("路线-" + code)
                .setStatus(status)
                .setTaskTotal(0)
                .setTaskApprovedCount(0)
                .setBlockedCount(0);
        batchExecutionMapper.insert(batch);
        return batch;
    }

    @Test
    void joinedDateRangeUsesOnlyFormalCycleAndIncludesFullLastDayBeforePaging() {
        var jdbc = new JdbcTemplate(dataSource);
        assertEquals("H2", jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>)
                connection -> connection.getMetaData().getDatabaseProductName()));
        jdbc.execute("CREATE TABLE mes_pro_process_pool_active_order "
                + "(id BIGINT PRIMARY KEY, tenant_id BIGINT, work_order_id BIGINT, joined_at TIMESTAMP(6))");
        try {
            var times = java.util.List.of("2026-12-19 23:59:59", "2026-12-20 00:00:00",
                    "2026-12-20 23:59:59.999999", "2026-12-21 00:00:00", "2026-12-20 12:00:00");
            var ids = new java.util.ArrayList<Long>();
            for (int i = 0; i < times.size(); i++) {
                var batch = insertBatchExecution("JOINED-" + i, 40);
                ids.add(batch.getId());
                jdbc.update("UPDATE mes_pro_edhr_batch_execution SET tenant_id=1 WHERE id=?", batch.getId());
                jdbc.update("INSERT INTO mes_pro_process_pool_active_order VALUES(?,?,1001,?)",
                        batch.getId(), i == 4 ? 2 : 1, times.get(i));
                jdbc.update("INSERT INTO mes_pro_edhr_batch_execution_origin "
                        + "(tenant_id,batch_execution_id,entry_type,origin_key,active_order_id,work_order_id,"
                        + "source_snapshot_hash,batch_provision_receipt_id,batch_provision_status,"
                        + "source_bundle_hash,idempotency_key,relation_status,captured_at) "
                        + "VALUES (1,?,'ACTIVE_ORDER_COMPLETION',?,?,1001,'source',1,'SUCCESS','bundle',?,'CURRENT',CURRENT_TIMESTAMP)",
                        batch.getId(), "cycle-" + i, batch.getId(), "cycle-" + i);
            }
            insertBatchExecution("NO-ORIGIN", 40);
            var request = new EdhrBatchExecutionPageReqVO();
            var day = java.time.LocalDate.of(2026, 12, 20);
            request.setCompletedTraceOnly(true);
            request.setJoinedDateRange(new java.time.LocalDate[]{day, day});
            request.setPageSize(1);
            var result = batchExecutionMapper.selectPage(request);
            assertEquals(2L, result.getTotal());
            assertEquals(ids.get(2), result.getList().get(0).getId());
            assertEquals(java.util.List.of(ids.get(1)), batchExecutionMapper.selectScanWindow(request, ids.get(2))
                    .stream().map(MesProEdhrBatchExecutionDO::getId).toList());
        } finally {
            jdbc.execute("DROP TABLE mes_pro_process_pool_active_order");
        }
    }

    @Test
    void releasedHistoryUsesReleaseTimeAndCurrentTenantTransactionForEveryCandidate() {
        var start = java.time.LocalDateTime.of(2026, 9, 1, 0, 0);
        var end = start.plusDays(1);
        var atStart = insertBatchExecution("HISTORY-START", 40);
        var atEnd = insertBatchExecution("HISTORY-END", 40);
        var before = insertBatchExecution("HISTORY-BEFORE", 40);
        var after = insertBatchExecution("HISTORY-AFTER", 40);
        var pending = insertBatchExecution("HISTORY-PENDING", 30);
        var voided = insertBatchExecution("HISTORY-VOID", 60);
        var foreignRelease = insertBatchExecution("HISTORY-FOREIGN-RELEASE", 40);
        var times = java.util.Map.of(atStart, start, atEnd, end, before, start.minusSeconds(1),
                after, end.plusSeconds(1), pending, start, voided, start, foreignRelease, start);
        var jdbc = new JdbcTemplate(dataSource);
        assertEquals("H2", jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>)
                connection -> connection.getMetaData().getDatabaseProductName()));
        for (var entry : times.entrySet()) {
            var batch = entry.getKey();
            jdbc.update("UPDATE mes_pro_edhr_batch_execution SET tenant_id=1 WHERE id=?", batch.getId());
            releaseTransactionMapper.insert(new MesProEdhrReleaseTransactionDO()
                    .setReleaseCode("REL-" + batch.getBatchExecutionCode()).setBatchExecutionId(batch.getId())
                    .setBatchExecutionCode(batch.getBatchExecutionCode()).setBatchCode(batch.getBatchCode())
                    .setReleaseStatus(batch == pending ? "PENDING" : "RELEASED")
                    .setApprovedAt(entry.getValue()));
            jdbc.update("UPDATE mes_pro_edhr_release_transaction SET tenant_id=? WHERE batch_execution_id=?",
                    batch == foreignRelease ? 2L : 1L, batch.getId());
        }
        var request = new EdhrBatchExecutionPageReqVO();
        request.setReleasedOnly(true);
        request.setReleaseApprovedTime(new java.time.LocalDateTime[]{start, end});
        request.setPageNo(1);
        request.setPageSize(10);
        var result = batchExecutionMapper.selectPage(request);
        assertEquals(2L, result.getTotal());
        assertEquals(java.util.List.of(atEnd.getId(), atStart.getId()),
                result.getList().stream().map(MesProEdhrBatchExecutionDO::getId).toList());
    }
}
