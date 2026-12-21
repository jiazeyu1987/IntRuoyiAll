package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMigrationMapper.OrderRoute;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesMigrationSnapshotCheckTest {
    private final MesProcessPoolActiveOrderMapper active = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processes = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
    private final MesProRouteVersionMapper versions = mock(MesProRouteVersionMapper.class);
    private final MesQaInspectionRegulationVersionMapper qa = mock(MesQaInspectionRegulationVersionMapper.class);
    private final MesMigrationSnapshotCheck check = new MesMigrationSnapshotCheck(active, processes, versions, qa,
            new MesProRouteSnapshotCanonicalizer());
    private final OrderRoute order = new OrderRoute(11L, 12L, 13L, 14L, 1, 0);
    private final MesProRouteVersionDO version = MesProRouteVersionDO.builder().id(13L).routeId(12L)
            .lifecycleStatus("SUPERSEDED").active(false).build();
    private final MesProcessPoolActiveOrderProcessSnapshotDO first = process(100L);
    private final MesProcessPoolActiveOrderProcessSnapshotDO second = process(101L);

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(9L);
        var a = MesProcessPoolActiveOrderDO.builder().id(14L).workOrderId(11L).routeId(12L).routeVersionId(13L)
                .erpFixedQuantitySnapshot(BigDecimal.TEN).qaRegulationId(20L).qaRegulationVersionId(21L).build();
        a.setTenantId(9L);
        when(active.selectByIdForUpdate(14L)).thenReturn(a);
        var q = MesQaInspectionRegulationVersionDO.builder().id(21L).regulationId(20L).lifecycleStatus("RETIRED").build();
        q.setTenantId(9L);
        when(qa.selectByIdForUpdate(21L)).thenReturn(q);
        MesProRouteVersionSnapshotIdentityWriter.apply(version, """
                {"routeId":12,"routeCode":"R12","routeName":"旧工艺","configSnapshots":{
                  "products":[{"itemId":30}],"flowGraph":{"nodes":[
                  {"routeProcessId":100,"processId":7,"sort":1,"sopFileUrl":null},
                  {"routeProcessId":101,"processId":7,"sort":2,"sopFileUrl":null}],"edges":[]},
                  "scheduleConfigs":[],"batchUseConfigs":[],"scheduleUseConfigs":[],
                  "productionProcessConfigSchemaVersion":1,"productionProcessConfigs":[
                  {"routeProcessId":100,"processId":7,"overagePercent":0,"lossReasons":[],"deviceSelectionGroups":[],"parameterRules":[]},
                  {"routeProcessId":101,"processId":7,"overagePercent":0,"lossReasons":[],"deviceSelectionGroups":[],"parameterRules":[]}]}}
                """);
        when(versions.selectByIdForUpdate(13L)).thenReturn(version);
        when(processes.selectListByActiveOrderIdForUpdate(14L)).thenReturn(List.of(first, second));
    }

    @AfterEach
    void clear() { TenantContextHolder.clear(); }

    private MesProcessPoolActiveOrderProcessSnapshotDO process(Long node) {
        var config = """
                {"routeProcessId":%d,"processId":7,"inputMaterialIds":[],"outputMaterialIds":[30],"outputMaterialQuantityFactors":{"30":2},
                 "overagePercent":0,"parameterRules":[],"deviceSelectionGroups":[],"lossReasons":[]}
                """.formatted(node);
        var hash = DigestUtil.sha256Hex("[]");
        var row = MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(node + 500).activeOrderId(14L).workOrderId(11L)
                .routeId(12L).routeVersionId(13L).routeProcessId(node).processId(7L)
                .processCodeSnapshot("P").processNameSnapshot("组装").erpFixedQuantitySnapshot(BigDecimal.TEN)
                .productionQuantityFactorSnapshot(BigDecimal.valueOf(2)).plannedQuantitySnapshot(BigDecimal.valueOf(20))
                .parameterSnapshotJson("[]").parameterSnapshotSha256(hash).parameterSnapshotState("FROZEN")
                .deviceSelectionSnapshotJson("[]").deviceSelectionSnapshotSha256(hash)
                .lossReasonSnapshotJson("[]").lossReasonSnapshotSha256(hash).overagePercentSnapshot(BigDecimal.ZERO)
                .productionConfigMigrationSource("ROUTE_VERSION").productionConfigMigratedAt(java.time.LocalDateTime.now())
                .productionConfigSnapshotJson(config).productionConfigSnapshotSha256(DigestUtil.sha256Hex(config)).build();
        row.setTenantId(9L);
        return row;
    }

    @Test
    void historicalVersionsAndPublishedNodeIdsAreReadWithoutRewritingExecutionIdentity() {
        first.setPublishedRouteProcessId(100L).setRouteProcessId(50L);
        check.requirePreservable(30L, order);
        assertEquals(50L, first.getRouteProcessId());
        verify(processes).selectListByActiveOrderIdForUpdate(14L);
        verifyNoMoreInteractions(processes);
    }

    @Test
    void partialDuplicateAndForeignRowsCannotSubstituteForActualNodes() {
        when(processes.selectListByActiveOrderIdForUpdate(14L)).thenReturn(List.of(first));
        blocked();
        when(processes.selectListByActiveOrderIdForUpdate(14L)).thenReturn(List.of(first, first));
        blocked();
        when(processes.selectListByActiveOrderIdForUpdate(14L)).thenReturn(List.of(first, second));
        second.setRouteVersionId(88L);
        blocked();
        second.setRouteVersionId(13L).setWorkOrderId(55L);
        blocked();
        second.setWorkOrderId(11L).setTenantId(8L);
        blocked();
    }

    @Test
    void badHashWrongCoefficientOrMissingQaCannotBePreserved() {
        second.setProductionQuantityFactorSnapshot(BigDecimal.ONE);
        blocked();
        second.setProductionQuantityFactorSnapshot(BigDecimal.valueOf(2)).setParameterSnapshotJson("[1]");
        blocked();
        second.setParameterSnapshotJson("[]").setProductionConfigSnapshotSha256("bad");
        blocked();
        second.setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(second.getProductionConfigSnapshotJson()));
        check.requirePreservable(30L, order);
        when(qa.selectByIdForUpdate(21L)).thenReturn(null);
        blocked();
    }

    @Test
    void validDigestCannotHideMissingOutputFactorOrIncompleteRoute() {
        var json = com.alibaba.fastjson.JSON.parseObject(first.getProductionConfigSnapshotJson());
        json.remove("outputMaterialQuantityFactors");
        var text = json.toJSONString();
        first.setProductionConfigSnapshotJson(text).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(text));
        blocked();
        when(processes.selectListByActiveOrderIdForUpdate(14L)).thenReturn(List.of(process(100L), second));
        MesProRouteVersionSnapshotIdentityWriter.apply(version, version.getRouteSnapshotJson().replace("sopFileUrl", "unknown"));
        blocked();
    }

    @Test
    void wrongProductAndAlteredOriginalVersionAreBlocked() {
        assertThrows(ServiceException.class, () -> check.requirePreservable(31L, order));
        version.setRouteSnapshotSha256("bad");
        blocked();
    }

    @Test
    void originalParameterEnvelopeOmitsNullFieldsButNeverChangesActualRules() {
        String parameters = """
                [{"deviceId":12,"parameterCode":"temp","lowerLimit":null,"upperLimit":42}]
                """;
        var config = com.alibaba.fastjson.JSON.parseObject(first.getProductionConfigSnapshotJson());
        config.put("parameterRules", com.alibaba.fastjson.JSON.parseArray(parameters));
        String envelope = config.toJSONString();
        assertFalse(envelope.contains("lowerLimit"));
        first.setProductionConfigSnapshotJson(envelope).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(envelope))
                .setParameterSnapshotJson(parameters).setParameterSnapshotSha256(DigestUtil.sha256Hex(parameters));
        check.requirePreservable(30L, order);
        assertEquals(parameters, first.getParameterSnapshotJson());
        String altered = parameters.replace("42", "43");
        first.setParameterSnapshotJson(altered).setParameterSnapshotSha256(DigestUtil.sha256Hex(altered));
        assertTrue(assertThrows(ServiceException.class, () -> check.requirePreservable(30L, order))
                .getMessage().contains("工序 100：生产配置与冻结参数不一致"));
    }

    @Test
    void onlyVerifiedHistoricalOutputContractCanOmitFactors() {
        first.setProductionConfigMigrationSource("ROUTE_VERSION").setOutputV1LastEventId(600L);
        blocked(); // 既有新版系数又有旧版标记，不能猜测用哪一种
        var config = com.alibaba.fastjson.JSON.parseObject(first.getProductionConfigSnapshotJson());
        config.remove("outputMaterialQuantityFactors");
        var text = config.toJSONString();
        first.setProductionConfigSnapshotJson(text).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(text));
        check.requirePreservable(30L, order);
        assertEquals(text, first.getProductionConfigSnapshotJson());
        first.setOutputV1LastEventId(0L);
        blocked();
        first.setOutputV1LastEventId(600L).setProductionConfigMigrationSource(null);
        blocked();
        first.setOutputV1LastEventId(null).setProductionConfigMigrationSource("ROUTE_VERSION");
        assertTrue(assertThrows(ServiceException.class, () -> check.requirePreservable(30L, order))
                .getMessage().contains("冻结输出系数不完整"));
    }

    @Test
    void identicalUnmeteredOriginalCanOnlyBeKeptWithoutRewritingOrGrantingUnitMeasurement() {
        var config = com.alibaba.fastjson.JSON.parseObject(first.getProductionConfigSnapshotJson());
        config.remove("outputMaterialQuantityFactors");
        var text = config.toJSONString();
        first.setProductionConfigSnapshotJson(text).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(text));
        var original = com.alibaba.fastjson.JSON.parseObject(version.getRouteSnapshotJson());
        var batches = original.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs");
        var batch = com.alibaba.fastjson.JSON.parseObject(text);
        batches.add(batch);
        MesProRouteVersionSnapshotIdentityWriter.apply(version, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(original));
        assertEquals(1, check.requirePreservable(30L, order).size());
        assertEquals(text, first.getProductionConfigSnapshotJson());
        assertNull(first.getOutputV1LastEventId());
        first.setProductionConfigMigrationSource("OTHER");
        blocked();
        first.setProductionConfigMigrationSource("ROUTE_VERSION");
        batch.put("outputMaterialQuantityFactors", java.util.Map.of("30", 2));
        MesProRouteVersionSnapshotIdentityWriter.apply(version, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(original));
        blocked();
        batch.remove("outputMaterialQuantityFactors");
        batch.put("outputMaterialIds", List.of(31));
        MesProRouteVersionSnapshotIdentityWriter.apply(version, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(original));
        blocked();
    }

    @Test
    void migrationRejectsMissingProductionProvenanceRequiredByFrontline() {
        first.setProductionConfigMigratedAt(null);
        assertTrue(assertThrows(ServiceException.class, () -> check.requirePreservable(30L, order))
                .getMessage().contains("生产配置冻结来源或时间缺失"));
    }

    private void blocked() { assertThrows(ServiceException.class, () -> check.requirePreservable(30L, order)); }
}
