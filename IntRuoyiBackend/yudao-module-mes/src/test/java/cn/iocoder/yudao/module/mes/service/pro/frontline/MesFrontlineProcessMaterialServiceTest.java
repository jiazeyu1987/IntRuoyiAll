package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialBatchQueryService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialBatchEvidence;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotResolver;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesFrontlineProcessMaterialServiceTest {

    private static final Long ACTIVE_ORDER_ID = 8101L;
    private static final Long WORK_ORDER_ID = 4101L;
    private static final Long ROUTE_ID = 101L;
    private static final Long ROUTE_VERSION_ID = 627L;
    private static final Long ROUTE_PROCESS_ID = 1001L;
    private static final Long PROCESS_ID = 201L;
    @Mock
    private ActiveOrderSnapshotResolver activeOrderSnapshotResolver;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesProRouteVersionMapper routeVersionMapper;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesProFeedbackMaterialBatchQueryService batchQueryService;

    private MesFrontlineProcessMaterialService service;

    @BeforeEach
    void setUp() {
        service = new MesFrontlineProcessMaterialServiceImpl(activeOrderSnapshotResolver, processSnapshotMapper,
                routeVersionMapper, workOrderMapper, itemMapper,
                new MesProRouteVersionSnapshotResolver(routeVersionMapper, new MesProRouteSnapshotCanonicalizer()));
        lenient().when(activeOrderSnapshotResolver.requireEffective(ACTIVE_ORDER_ID))
                .thenReturn(new ActiveOrderSnapshotResolver.ActiveOrderSnapshot(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                        ROUTE_ID, ROUTE_VERSION_ID, 71L, 81L, 91L));
        when(processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID))
                .thenReturn(new MesProcessPoolActiveOrderProcessSnapshotDO()
                        .setId(5101L)
                        .setActiveOrderId(ACTIVE_ORDER_ID)
                        .setWorkOrderId(WORK_ORDER_ID)
                        .setRouteId(ROUTE_ID)
                        .setRouteVersionId(ROUTE_VERSION_ID)
                        .setRouteProcessId(ROUTE_PROCESS_ID)
                        .setProcessId(PROCESS_ID)
                        .setErpFixedQuantitySnapshot(new BigDecimal("1000"))
                        .setProductionConfigSnapshotJson("{\"inputMaterialIds\":[],\"outputMaterialIds\":[],"
                                + "\"outputMaterialQuantityFactors\":{}}"));
        when(workOrderMapper.selectById(WORK_ORDER_ID))
                .thenReturn(MesProWorkOrderDO.builder().id(WORK_ORDER_ID).productId(61L).build());
    }

    @Test
    void executionUsesFrozenInputAndOutputInsteadOfAllRouteCandidates() {
        String groups = """
                "inputMaterialGroups":[{"mode":"ANY","materialIds":[503,504]}],
                "outputMaterialGroups":[{"mode":"MODEL","materialIds":[501,502],"modelByMaterialId":{"501":"A","502":"B"}}]
                """;
        String config = """
                {"routeProcessId":1001,"processId":201,"inputMaterialIds":[503],"outputMaterialIds":[502],
                 "inputGroupMaterialCodes":{"503":"M503","504":"M504"},"outputGroupMaterialCodes":{"501":"M501","502":"M502"},
                 "materialGroupVersionId":627,"materialGroupWorkOrderId":4101,
                 "materialGroupSelections":{"627:1001:inputMaterialGroups:0":{"materialId":503},
                 "627:1001:outputMaterialGroups:0":{"materialId":502,"model":"B"}},
                 "outputMaterialQuantityFactors":{"502":2},%s}
                """.formatted(groups);
        configureFrozenProcess(config);
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[503,504],"outputMaterialIds":[501,502],%s}]}}
                """.formatted(groups)));
        when(itemMapper.selectListByIds(List.of(503L, 502L))).thenReturn(List.of(
                item(503L, "M503", "已选原料"), item(502L, "M502", "型号B产出")));
        var materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        assertEquals(List.of(503L, 502L), materials.stream().map(MesFrontlineProcessMaterial::materialId).toList());
        assertEquals(0, new BigDecimal("2000").compareTo(materials.get(1).plannedQuantity()));
        verifyNoInteractions(batchQueryService);
    }

    @Test
    void recalculatedOrderListReadsSelectedOutputsForProductionAndArchivedDetailWithoutChangingHistory() {
        configureRecalculatedOrderList();
        var frozen = processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        String originalJson = frozen.getProductionConfigSnapshotJson();
        String originalHash = frozen.getProductionConfigSnapshotSha256();
        when(activeOrderSnapshotResolver.requireFormalSource(ACTIVE_ORDER_ID))
                .thenReturn(new ActiveOrderSnapshotResolver.ActiveOrderSnapshot(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                        ROUTE_ID, ROUTE_VERSION_ID, 71L, 81L, 91L));
        for (var materials : List.of(
                service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID),
                service.listArchivedFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID))) {
            assertEquals(List.of(503L, 502L), materials.stream().map(MesFrontlineProcessMaterial::materialId).toList());
            assertEquals(new BigDecimal("2"), materials.get(1).quantityFactor());
            assertEquals(new BigDecimal("2000"), materials.get(1).plannedQuantity());
            var outputs = materials.stream().filter(material -> "OUTPUT".equals(material.materialRole())).toList();
            var lossReasons = org.mockito.Mockito.mock(
                    cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesFrontlineLossReasonValidator.class);
            when(lossReasons.requireSnapshotLossReasons(List.of(), List.of(), BigDecimal.ZERO)).thenReturn(List.of());
            var validator = new cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackMaterialSubmissionValidator(lossReasons);
            var request = new cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackMaterialReqVO()
                    .setMaterialId(502L).setOutputQuantity(new BigDecimal("198")).setLossQuantity(BigDecimal.ZERO);
            assertEquals(new BigDecimal("99"), validator.validate(outputs, List.of(), List.of(request)).productionQuantity());
            var oldZeroRow = new cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackMaterialReqVO()
                    .setMaterialId(501L).setOutputQuantity(BigDecimal.ZERO).setLossQuantity(BigDecimal.ZERO);
            assertThrows(ServiceException.class, () -> validator.validate(outputs, List.of(), List.of(request, oldZeroRow)));
        }
        assertEquals(ROUTE_VERSION_ID, frozen.getRouteVersionId());
        assertEquals(originalJson, frozen.getProductionConfigSnapshotJson());
        assertEquals(originalHash, frozen.getProductionConfigSnapshotSha256());
        verifyNoInteractions(batchQueryService);
        verify(processSnapshotMapper, never()).updateById(
                org.mockito.ArgumentMatchers.any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
    }

    @Test
    void recalculatedOrderListRejectsInvalidFrozenIdentitySelectionAndListEvidence() {
        configureRecalculatedOrderList();
        var frozen = processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        String valid = frozen.getProductionConfigSnapshotJson();
        List<java.util.function.Consumer<JSONObject>> invalidChanges = List.of(
                config -> config.remove("outputRuleSourceVersionId"),
                config -> config.put("materialGroupVersionId", 628),
                config -> config.put("materialGroupWorkOrderId", 4102),
                config -> config.put("outputMaterialIds", JSON.parseArray("[501]")),
                config -> config.getJSONObject("outputMaterialQuantityFactors").put("502", 3),
                config -> config.getJSONObject("materialGroupSelections").getJSONObject("627:1001:outputMaterialGroups:0")
                        .put("materialId", 501),
                config -> config.getJSONObject("materialGroupSelections").getJSONObject("627:1001:outputMaterialGroups:0")
                        .put("code", "M501"),
                config -> config.getJSONObject("materialGroupSelections").getJSONObject("627:1001:outputMaterialGroups:0")
                        .put("bills", JSON.parseArray("[\" \" ]")),
                config -> config.getJSONObject("materialGroupSelections").getJSONObject("627:1001:outputMaterialGroups:0")
                        .put("bills", JSON.parseArray("[\"BOM-40\",\"BOM-40\"]")),
                config -> config.getJSONObject("outputGroupMaterialCodes").put("501", "CHANGED-UNSELECTED"),
                config -> config.getJSONArray("inputMaterialIds").add(504));
        for (var change : invalidChanges) {
            JSONObject config = JSON.parseObject(valid);
            change.accept(config);
            String json = config.toJSONString();
            frozen.setProductionConfigSnapshotJson(json)
                    .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(json));
            assertThrows(ServiceException.class,
                    () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));
        }
        frozen.setProductionConfigSnapshotJson(valid).setProductionConfigSnapshotSha256("changed");
        assertThrows(ServiceException.class,
                () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));
    }

    @Test
    void recalculatedOrderListRejectsUnpublishedWrongOrTamperedSourceVersion() {
        var source = configureRecalculatedOrderList();
        String json = source.getRouteSnapshotJson();
        String hash = source.getRouteSnapshotSha256();
        source.setLifecycleStatus("DRAFT");
        assertRecalculatedReadRejected();
        source.setLifecycleStatus("SUPERSEDED").setId(999L);
        assertRecalculatedReadRejected();
        source.setId(628L).setRouteId(999L);
        assertRecalculatedReadRejected();
        source.setRouteId(ROUTE_ID).setRouteSnapshotSha256("changed");
        assertRecalculatedReadRejected();
        source.setRouteSnapshotSha256(hash).setRouteSnapshotJson(json);
        source.setRouteSnapshotFormatVersion("UNKNOWN");
        assertRecalculatedReadRejected();
        source.setRouteSnapshotFormatVersion(MesProRouteSnapshotCanonicalizer.FORMAT_VERSION);
        source.setRouteSnapshotJson(json.replace("\"502\":2", "\"502\":3"));
        assertRecalculatedReadRejected();
    }

    @Test
    void recalculatedOrderListRejectsCandidateFactorGroupAndProcessChangesInSource() {
        var source = configureRecalculatedOrderList();
        String valid = source.getRouteSnapshotJson();
        List<java.util.function.Consumer<JSONObject>> invalidChanges = List.of(
                root -> sourceBatch(root).getJSONObject("outputMaterialQuantityFactors").put("501", 9),
                root -> sourceBatch(root).getJSONArray("outputMaterialIds").remove(0),
                root -> sourceBatch(root).getJSONArray("outputMaterialGroups").getJSONObject(0).put("mode", "ANY"),
                root -> root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes")
                        .getJSONObject(0).put("processId", 202),
                root -> root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes")
                        .add(JSON.parseObject("{\"routeProcessId\":2002,\"processId\":201,\"sopFileUrl\":null}")),
                root -> root.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").add(sourceBatch(root)));
        for (var change : invalidChanges) {
            JSONObject root = JSON.parseObject(valid);
            change.accept(root);
            source.setRouteSnapshotJson(JSON.toJSONString(root,
                    com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue));
            source.setRouteSnapshotSha256(new MesProRouteSnapshotCanonicalizer().sha256(source.getRouteSnapshotJson()));
            assertRecalculatedReadRejected();
        }
    }

    @Test
    void recalculatedOrderListRejectsChangesToLockedVersionAndItsNodeIdentity() {
        configureRecalculatedOrderList();
        var locked = routeVersionMapper.selectById(ROUTE_VERSION_ID);
        String valid = locked.getRouteSnapshotJson();
        List<java.util.function.Consumer<JSONObject>> invalidChanges = List.of(
                root -> sourceBatch(root).getJSONObject("outputMaterialQuantityFactors").put("501", 9),
                root -> sourceBatch(root).getJSONArray("outputMaterialIds").remove(0),
                root -> sourceBatch(root).put("outputMaterialGroups", JSON.parseArray(
                        "[{\"mode\":\"ORDER_LIST\",\"materialIds\":[501,502]}]")),
                root -> root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes")
                        .getJSONObject(0).put("processId", 202),
                root -> root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes")
                        .add(JSON.parseObject("{\"routeProcessId\":1002,\"processId\":201,\"sopFileUrl\":null}")));
        for (var change : invalidChanges) {
            JSONObject root = JSON.parseObject(valid);
            change.accept(root);
            locked.setRouteSnapshotJson(JSON.toJSONString(root,
                    com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue));
            locked.setRouteSnapshotSha256(new MesProRouteSnapshotCanonicalizer().sha256(locked.getRouteSnapshotJson()));
            assertRecalculatedReadRejected();
        }
        locked.setRouteSnapshotJson(valid).setRouteSnapshotSha256("changed");
        assertRecalculatedReadRejected();
    }

    @Test
    void recalculatedSingleCandidateWithoutInputsRemainsReadable() {
        var source = configureRecalculatedOrderList();
        var locked = routeVersionMapper.selectById(ROUTE_VERSION_ID);
        for (var version : List.of(locked, source)) {
            JSONObject root = JSON.parseObject(version.getRouteSnapshotJson());
            JSONObject batch = sourceBatch(root);
            batch.put("inputMaterialIds", JSON.parseArray("[]"));
            batch.remove("inputMaterialGroups");
            batch.put("outputMaterialIds", JSON.parseArray("[502]"));
            batch.getJSONObject("outputMaterialQuantityFactors").remove("501");
            if (version == source) batch.getJSONArray("outputMaterialGroups").getJSONObject(0)
                    .put("materialIds", JSON.parseArray("[502]"));
            version.setRouteSnapshotJson(JSON.toJSONString(root,
                    com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue));
            version.setRouteSnapshotSha256(new MesProRouteSnapshotCanonicalizer().sha256(version.getRouteSnapshotJson()));
        }
        var frozen = processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        JSONObject config = JSON.parseObject(frozen.getProductionConfigSnapshotJson());
        config.put("inputMaterialIds", JSON.parseArray("[]"));
        config.remove("inputMaterialGroups");
        config.remove("inputGroupMaterialCodes");
        config.getJSONObject("materialGroupSelections").remove("627:1001:inputMaterialGroups:0");
        config.getJSONObject("outputGroupMaterialCodes").remove("501");
        config.getJSONArray("outputMaterialGroups").getJSONObject(0).put("materialIds", JSON.parseArray("[502]"));
        frozen.setProductionConfigSnapshotJson(config.toJSONString())
                .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(config.toJSONString()));
        when(itemMapper.selectListByIds(List.of(502L))).thenReturn(List.of(item(502L, "M502", "40atm")));
        var materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        assertEquals(List.of(502L), materials.stream().map(MesFrontlineProcessMaterial::materialId).toList());
        assertEquals(new BigDecimal("2000"), materials.get(0).plannedQuantity());
    }

    private void assertRecalculatedReadRejected() {
        RuntimeException error = assertThrows(RuntimeException.class,
                () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));
        assertTrue(error instanceof ServiceException || error instanceof IllegalStateException, error::getMessage);
    }

    private static JSONObject sourceBatch(JSONObject root) {
        return root.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
    }

    private MesProRouteVersionDO configureRecalculatedOrderList() {
        String inputs = "\"inputMaterialGroups\":[{\"mode\":\"ANY\",\"materialIds\":[503,504]}]";
        String outputs = "\"outputMaterialGroups\":[{\"mode\":\"ORDER_LIST\",\"materialIds\":[501,502]}]";
        configureFrozenProcess("""
                {"routeProcessId":1001,"processId":201,"inputMaterialIds":[503],"outputMaterialIds":[502],
                "materialGroupVersionId":627,"materialGroupWorkOrderId":4101,
                "inputGroupMaterialCodes":{"503":"M503","504":"M504"},
                "outputGroupMaterialCodes":{"501":"M501","502":"M502"},
                "materialGroupSelections":{"627:1001:inputMaterialGroups:0":{"materialId":503},
                "627:1001:outputMaterialGroups:0":{"materialId":502,"code":"M502","bills":["BOM-40"]}},
                "outputRuleRecalculated":true,"outputRuleSourceVersionId":628,
                "outputMaterialQuantityFactors":{"502":2},%s,%s}
                """.formatted(inputs, outputs));
        String locked = """
                {"routeId":101,"configSnapshots":{"flowGraph":{"nodes":[
                {"routeProcessId":1001,"processId":201,"sopFileUrl":null}]},"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[503,504],"outputMaterialIds":[501,502],
                "outputMaterialQuantityFactors":{"501":1,"502":2},%s}]}}
                """.formatted(inputs);
        String published = """
                {"routeId":101,"configSnapshots":{"flowGraph":{"nodes":[
                {"routeProcessId":2001,"processId":201,"sopFileUrl":null}]},"batchUseConfigs":[
                {"routeProcessId":2001,"inputMaterialIds":[503,504],"outputMaterialIds":[501,502],
                "outputMaterialQuantityFactors":{"501":1,"502":2},%s,%s}]}}
                """.formatted(inputs, outputs);
        var original = publishedMaterialVersion(ROUTE_VERSION_ID, locked);
        var source = publishedMaterialVersion(628L, published);
        lenient().when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(original);
        lenient().when(routeVersionMapper.selectById(628L)).thenReturn(source);
        lenient().when(itemMapper.selectListByIds(List.of(503L, 502L, 501L)))
                .thenReturn(List.of(item(503L, "M503", "已选输入"), item(502L, "M502", "40atm"), item(501L, "M501", "30atm")));
        return source;
    }

    private static MesProRouteVersionDO publishedMaterialVersion(Long id, String json) {
        return MesProRouteVersionDO.builder().id(id).routeId(ROUTE_ID).active(false).lifecycleStatus("SUPERSEDED")
                .routeSnapshotJson(json).routeSnapshotFormatVersion(MesProRouteSnapshotCanonicalizer.FORMAT_VERSION)
                .routeSnapshotSha256(new MesProRouteSnapshotCanonicalizer().sha256(json)).build();
    }

    @Test
    void selectedSpecificationAloneAppearsInFrontlineAndRetainsItsOwnFactor() {
        configureFrozenProcess("""
                {"inputMaterialIds":[],"outputMaterialIds":[502],"outputCandidateMaterialIds":[501,502],
                "outputCompletionMode":"ANY","outputMaterialQuantityFactors":{"502":2}}
                """);
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[],"outputMaterialIds":[501,502],"outputCompletionMode":"ANY"}]}}
                """));
        when(itemMapper.selectListByIds(List.of(502L))).thenReturn(List.of(item(502L, "A002", "40atm压力表")));
        var materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        assertEquals(1, materials.size());
        assertEquals(502L, materials.get(0).materialId());
        assertEquals(0, new BigDecimal("2000").compareTo(materials.get(0).plannedQuantity()));
        verifyNoInteractions(batchQueryService);
    }

    @Test
    void openingVerifiedV1UsesOriginalUnitFactorAndRejectsInvalidMarker() {
        configureFrozenProcess("{\"inputMaterialIds\":[],\"outputMaterialIds\":[501]}");
        var snapshot = processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        snapshot.setProductionConfigMigrationSource("ROUTE_VERSION").setOutputV1LastEventId(300L);
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[],"outputMaterialIds":[501]}]}}
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(item(501L, "A001", "产出物料")));
        var material = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID).get(0);
        assertEquals(BigDecimal.ONE, material.quantityFactor());
        assertEquals(new BigDecimal("1000"), material.plannedQuantity());
        snapshot.setProductionConfigMigrationSource("OTHER");
        assertThrows(ServiceException.class, () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));
        snapshot.setOutputV1LastEventId(null);
        assertThrows(ServiceException.class, () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));
        verifyNoInteractions(batchQueryService);
    }

    @Test
    void mappedInputStaysOnTheOriginalMaterialAndDoesNotAskTheOperatorForBatches() {
        configureFrozenProcess("""
                {"inputMaterialIds":[503],"outputMaterialIds":[501],"outputMaterialQuantityFactors":{"501":2},
                 "inputReplacements":[{"productCode":"P","inputIds":["503"],"materialCode":"B"}]}
                """);
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                 {"routeProcessId":1001,"inputMaterialIds":[503],"outputMaterialIds":[501]}]}}
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(
                item(503L, "A003", "输入原料"), item(501L, "A001", "产出物料")));
        var materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        var input = materials.get(0);
        assertEquals("A003", input.materialCode());
        assertEquals(List.of("B"), input.replacements().resolve(503L, java.util.Set.of("B")).codes());
        assertTrue(input.batchCodes().isEmpty());
        assertNull(input.sourceSnapshotHash());
        assertNull(materials.get(1).replacements());
        assertEquals(new BigDecimal("2000"), materials.get(1).plannedQuantity());
        verifyNoInteractions(batchQueryService);
    }

    @Test
    void openingProductionDoesNotRequireOrQueryPickListBatches() {
        configureFrozenProcess("{\"inputMaterialIds\":[503],\"outputMaterialIds\":[501],"
                + "\"outputMaterialQuantityFactors\":{\"501\":1}}");
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[503],"outputMaterialIds":[501]}]}}
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(
                item(503L, "A003", "输入原料"), item(501L, "A001", "产出物料")));
        var materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID);
        assertEquals(2, materials.size());
        assertTrue(materials.get(0).batchCodes().isEmpty());
        assertNull(materials.get(0).sourceSnapshotHash());
        verifyNoInteractions(batchQueryService);
    }

    @Test
    void listFrozenMaterials_separatesPendingInputsFromOutputCompletionMaterials() {
        configureFrozenProcess("{\"inputMaterialIds\":[503],\"outputMaterialIds\":[502,501],"
                + "\"outputMaterialQuantityFactors\":{\"502\":2,\"501\":1}}");
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {
                  "routeId": 101,
                  "configSnapshots": {
                    "batchUseConfigs": [
                      {"routeProcessId": 1001, "inputMaterialIds": [503], "outputMaterialIds": [502, 501]},
                      {"routeProcessId": 1002, "inputMaterialIds": [], "outputMaterialIds": [504]}
                    ],
                    "productBoms": {
                      "201:61:503": {"processId": 201, "productId": 61, "itemId": 503, "quantity": 9}
                    }
                  }
                }
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(
                item(503L, "A003", "输入原料"),
                item(502L, "A002", "杠杆"),
                item(501L, "A001", "弹簧")));

        List<MesFrontlineProcessMaterial> materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID,
                ROUTE_PROCESS_ID, PROCESS_ID);

        assertEquals(3, materials.size());
        assertEquals(503L, materials.get(0).materialId());
        assertEquals("INPUT", materials.get(0).materialRole());
        assertTrue(materials.get(0).batchCodes().isEmpty());
        assertNull(materials.get(0).actualQuantity());
        assertNull(materials.get(0).sourceSnapshotHash());
        assertEquals(501L, materials.get(1).materialId());
        assertEquals("OUTPUT", materials.get(1).materialRole());
        assertEquals("弹簧", materials.get(1).materialName());
        assertEquals(new BigDecimal("1"), materials.get(1).quantityFactor());
        assertEquals(new BigDecimal("1000"), materials.get(1).plannedQuantity());
        assertTrue(materials.get(1).batchCodes().isEmpty());
        assertNull(materials.get(0).bomQuantity());
        assertEquals(502L, materials.get(2).materialId());
        assertEquals("OUTPUT", materials.get(2).materialRole());
        assertEquals(new BigDecimal("2"), materials.get(2).quantityFactor());
        assertEquals(new BigDecimal("2000"), materials.get(2).plannedQuantity());
        verifyNoInteractions(batchQueryService);
        verify(batchQueryService, never()).resolveEvidence(WORK_ORDER_ID, "A001");
        verify(batchQueryService, never()).resolveEvidence(WORK_ORDER_ID, "A002");
    }

    @Test
    void listFrozenMaterials_allowsMissingCurrentProcessBatchRecordMaterials() {
        configureFrozenProcess("{\"inputMaterialIds\":[503],\"outputMaterialIds\":[],"
                + "\"outputMaterialQuantityFactors\":{}}");
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {
                  "routeId": 101,
                  "configSnapshots": {
                    "batchUseConfigs": [
                      {"routeProcessId": 1001, "inputMaterialIds": [503], "outputMaterialIds": []}
                    ],
                    "productBoms": {
                      "201:61:503": {"processId": 201, "productId": 61, "itemId": 503, "quantity": 1}
                    }
                  }
                }
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(item(503L, "A003", "输入原料")));

        List<MesFrontlineProcessMaterial> materials = service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID,
                ROUTE_PROCESS_ID, PROCESS_ID);

        assertEquals(1, materials.size());
        assertEquals("INPUT", materials.get(0).materialRole());
    }

    @Test
    void listArchivedFrozenMaterialsDoesNotInferProcessMaterialsFromProductBom() {
        configureFrozenProcess("{\"inputMaterialIds\":[],\"outputMaterialIds\":[],"
                + "\"outputMaterialQuantityFactors\":{}}");
        when(activeOrderSnapshotResolver.requireFormalSource(ACTIVE_ORDER_ID))
                .thenReturn(new ActiveOrderSnapshotResolver.ActiveOrderSnapshot(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                        ROUTE_ID, ROUTE_VERSION_ID, 71L, 81L, 91L));
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {
                  "routeId": 101,
                  "configSnapshots": {
                    "batchUseConfigs": [],
                    "productBoms": {
                      "201:61:503": {"routeId": 101, "processId": 201, "productId": 61, "itemId": 503},
                      "202:61:504": {"routeId": 101, "processId": 202, "productId": 61, "itemId": 504},
                      "201:62:505": {"routeId": 101, "processId": 201, "productId": 62, "itemId": 505}
                    }
                  }
                }
                """));
        List<MesFrontlineProcessMaterial> materials = service.listArchivedFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID,
                ROUTE_PROCESS_ID, PROCESS_ID);

        assertTrue(materials.isEmpty());
        verifyNoInteractions(itemMapper);
    }

    @Test
    void listArchivedFrozenMaterials_rejectsMissingOutputFactor() {
        configureFrozenProcess("{\"inputMaterialIds\":[],\"outputMaterialIds\":[501,502],"
                + "\"outputMaterialQuantityFactors\":{\"501\":2}}");
        when(activeOrderSnapshotResolver.requireFormalSource(ACTIVE_ORDER_ID))
                .thenReturn(new ActiveOrderSnapshotResolver.ActiveOrderSnapshot(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                        ROUTE_ID, ROUTE_VERSION_ID, 71L, 81L, 91L));
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {"routeId":101,"configSnapshots":{"batchUseConfigs":[
                {"routeProcessId":1001,"inputMaterialIds":[],"outputMaterialIds":[501,502]}]}}
                """));
        when(itemMapper.selectListByIds(anyCollection())).thenReturn(List.of(
                item(501L, "A001", "已配置系数物料"), item(502L, "A002", "缺失系数物料")));

        assertThrows(ServiceException.class, () -> service.listArchivedFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID,
                ROUTE_PROCESS_ID, PROCESS_ID));
    }

    @Test
    void listFrozenMaterials_rejectsDuplicateBatchRecordMaterialIds() {
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {
                  "routeId": 101,
                  "configSnapshots": {
                    "batchUseConfigs": [
                      {"routeProcessId": 1001, "inputMaterialIds": [], "outputMaterialIds": [501, 501]}
                    ]
                  }
                }
                """));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));

        assertTrue(error.getMessage().contains("输出物料重复"));
    }

    @Test
    void listFrozenMaterials_rejectsInputOutputRoleOverlap() {
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion("""
                {
                  "routeId": 101,
                  "configSnapshots": {
                    "batchUseConfigs": [
                      {"routeProcessId": 1001, "inputMaterialIds": [501], "outputMaterialIds": [501]}
                    ]
                  }
                }
                """));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.listFrozenMaterials(ACTIVE_ORDER_ID, ROUTE_ID, ROUTE_PROCESS_ID, PROCESS_ID));

        assertTrue(error.getMessage().contains("输入输出物料重复"));
        verifyNoInteractions(itemMapper, batchQueryService);
    }

    private static MesProRouteVersionDO routeVersion(String snapshotJson) {
        return MesProRouteVersionDO.builder()
                .id(ROUTE_VERSION_ID)
                .routeId(ROUTE_ID)
                .routeSnapshotJson(snapshotJson)
                .build();
    }

    private void configureFrozenProcess(String productionConfigJson) {
        when(processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, ROUTE_PROCESS_ID, PROCESS_ID))
                .thenReturn(new MesProcessPoolActiveOrderProcessSnapshotDO()
                        .setId(5101L)
                        .setActiveOrderId(ACTIVE_ORDER_ID)
                        .setWorkOrderId(WORK_ORDER_ID)
                        .setRouteId(ROUTE_ID)
                        .setRouteVersionId(ROUTE_VERSION_ID)
                        .setRouteProcessId(ROUTE_PROCESS_ID)
                        .setProcessId(PROCESS_ID)
                        .setErpFixedQuantitySnapshot(new BigDecimal("1000"))
                        .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(productionConfigJson))
                        .setProductionConfigSnapshotJson(productionConfigJson));
    }

    private static MesMdItemDO item(Long id, String code, String name) {
        return MesMdItemDO.builder().id(id).code(code).name(name).specification("规格-" + code).build();
    }

    private static MesProFeedbackMaterialBatchEvidence evidence(String code, List<String> lots) {
        return new MesProFeedbackMaterialBatchEvidence(code, lots, BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.TEN, List.of(101L, 102L), List.of("SIM-SOUT-001", "SIM-SOUT-002"),
                List.of(1001L, 1002L), "source-hash");
    }
}
