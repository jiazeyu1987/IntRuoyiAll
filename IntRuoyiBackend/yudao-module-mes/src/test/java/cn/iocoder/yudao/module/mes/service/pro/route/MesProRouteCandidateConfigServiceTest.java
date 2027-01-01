package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.MesProRouteVersionController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteDeviceParameterRuleSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class MesProRouteCandidateConfigServiceTest {
    @Test
    void saveAndReopenDeviceIntervalsInTheVersionSnapshot() {
        var draft = nameDraft("DRAFT");
        var root = JSON.parseObject(draft.getRouteSnapshotJson());
        root.put("configSnapshots", JSON.parseObject("""
            {"productionProcessConfigSchemaVersion":1,"flowGraph":{"nodes":[{"routeProcessId":10,"processId":20,"sopFileUrl":null}]},
             "productionProcessConfigs":[{"routeProcessId":10,"processId":20,"processName":"热合","overagePercent":0,"lossReasons":[],
               "deviceSelectionGroups":[{"deviceGroupKey":"G","selectionMode":"SINGLE","deviceIds":[31]}],"parameterRules":[]}]}
            """));
        draft.setRouteSnapshotJson(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(root));
        var device = new MesProcessPoolTeamDeviceDO().setId(31L).setEnabled(true).setDeviceStatus("ENABLED").setDeviceCode("D31");
        when(teamDeviceMapper.selectById(31L)).thenReturn(device);
        when(teamDeviceMapper.selectBatchIds(Set.of(31L))).thenReturn(List.of(device));
        when(deviceIdentitySnapshots.require(2002L, Set.of(31L))).thenReturn(Map.of(31L,
                new MesProRouteDeviceIdentitySnapshotService.Identity(31L, "D31", "热合机")));
        when(routeVersionMapper.update(any(MesProRouteVersionDO.class), any())).thenAnswer(call -> {
            MesProRouteVersionDO saved = call.getArgument(0);
            draft.setRouteSnapshotJson(saved.getRouteSnapshotJson()).setRouteSnapshotSha256(saved.getRouteSnapshotSha256());
            return 1;
        });
        var flow = new MesProRouteFlowConfigServiceImpl();
        ReflectionTestUtils.setField(flow, "routeCandidateConfigService", service);
        ReflectionTestUtils.setField(flow, "routeVersionMapper", routeVersionMapper);
        ReflectionTestUtils.setField(flow, "teamDeviceMapper", teamDeviceMapper);
        ReflectionTestUtils.setField(flow, "deviceIdentitySnapshots", deviceIdentitySnapshots);
        var ranges = List.of(new MesDeviceParameterRange(BigDecimal.ZERO, BigDecimal.ONE, "M1"),
                new MesDeviceParameterRange(BigDecimal.TEN, BigDecimal.TEN, "M1"),
                new MesDeviceParameterRange(new BigDecimal("-2.5"), BigDecimal.ZERO, "M2"));
        var save = new MesProRouteDeviceParameterRuleSaveReqVO().setRouteVersionId(2002L).setRouteProcessId(10L)
                .setExpectedRouteSnapshotSha256("original-hash").setDeviceId(31L).setParameterCode("TEMP")
                .setParameterName("温度").setValueType("DECIMAL").setStandardText("按型号")
                .setValidationMode("REQUIRED").setRanges(ranges);
        assertThrows(ServiceException.class, () -> flow.saveRouteProcessDeviceParameterRule(save.setStandardText(" ")));
        save.setStandardText("按型号");
        assertThrows(ServiceException.class, () -> flow.saveRouteProcessDeviceParameterRule(save.setRanges(List.of())));
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
        var result = flow.saveRouteProcessDeviceParameterRule(save.setRanges(ranges));
        assertEquals(new MesProRouteSnapshotCanonicalizer().sha256(draft.getRouteSnapshotJson()), result.getRouteSnapshotSha256());
        draft.setLifecycleStatus("SUPERSEDED");
        var parameter = flow.getRouteProcessDeviceParameterConfig(2002L, 10L).getDevices().get(0).getParameters().get(0);
        assertEquals(ranges, parameter.getRanges());
        assertEquals("REQUIRED", parameter.getValidationMode());
        assertEquals("temp", parameter.getParameterCode());
        assertEquals(null, parameter.getLowerLimit());
        verify(routeVersionMapper).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void missingFingerprintReportsRequiredForAllPublicGuardedWrites() {
        for (Runnable write : List.<Runnable>of(
                () -> service.saveRouteName(2002L, " ", "名称"),
                () -> service.saveConfigSnapshots(2002L, "", Map.of()),
                () -> service.migrateProductionConfigSnapshots(2002L, null, Map.of()))) {
            ServiceException ex = assertThrows(ServiceException.class, write::run);
            assertEquals(ErrorCodeConstants.PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED.getCode(), ex.getCode());
            assertEquals("保存候选版本必须提供快照指纹，请刷新后重试，candidateRouteVersionId=2002", ex.getMessage());
        }
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void sopMissingOrInvalidDraftCannotReachPersistence() {
        for (String binding : new String[]{"", ",\"sopFileUrl\":42"}) {
            MesProRouteVersionDO candidate = nameDraft("DRAFT");
            JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
            snapshot.getJSONObject("configSnapshots").put("flowGraph", JSON.parseObject(
                    "{\"nodes\":[{\"routeProcessId\":10,\"processId\":20" + binding + "}]}"));
            assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(candidate.getId(), "original-hash",
                    Map.of("flowGraph", snapshot.getJSONObject("configSnapshots").getJSONObject("flowGraph"))));
        }
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void sopNullAndFrozenUrlSurviveDraftPersistence() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
        snapshot.getJSONObject("configSnapshots").put("flowGraph", JSON.parseObject(
                "{\"nodes\":[{\"sopFileUrl\":null},{\"sopFileUrl\":\"/frozen.pdf\"}]}"));
        service.saveConfigSnapshots(candidate.getId(), "original-hash",
                Map.of("flowGraph", snapshot.getJSONObject("configSnapshots").getJSONObject("flowGraph")));
        ArgumentCaptor<MesProRouteVersionDO> saved = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(saved.capture(), any());
        var nodes = JSON.parseObject(saved.getValue().getRouteSnapshotJson()).getJSONObject("configSnapshots")
                .getJSONObject("flowGraph").getJSONArray("nodes");
        assertTrue(nodes.getJSONObject(0).containsKey("sopFileUrl"));
        assertEquals(null, nodes.getJSONObject(0).get("sopFileUrl"));
        assertEquals("/frozen.pdf", nodes.getJSONObject(1).getString("sopFileUrl"));
    }
    @org.mockito.Mock
    private MesProRouteDeviceIdentitySnapshotService deviceIdentitySnapshots;


    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService craftService;

    @InjectMocks
    private MesProRouteCandidateConfigServiceImpl service;

    @Mock
    private MesProRouteVersionMapper routeVersionMapper;

    @Mock
    private MesProcessPoolTeamDeviceMapper teamDeviceMapper;

    @Mock
    private MesProRouteMapper routeMapper;
    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.lossreason.MesProLossReasonService lossReasonService;

    @Test
    void sharedEmptyCollectionsRemainIndependentJsonArrays() {
        nameDraft("DRAFT");
        List<Object> empty = List.of();
        service.saveConfigSnapshots(2002L, "original-hash", Map.of("extensions",
                Map.of("first", empty, "second", empty, "nested", Map.of("third", empty))));
        ArgumentCaptor<MesProRouteVersionDO> saved = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(saved.capture(), any());
        JSONObject extension = JSON.parseObject(saved.getValue().getRouteSnapshotJson())
                .getJSONObject("configSnapshots").getJSONObject("extensions");
        assertEquals(List.of(), extension.getJSONArray("first"));
        assertEquals(List.of(), extension.getJSONArray("second"));
        assertEquals(List.of(), extension.getJSONObject("nested").getJSONArray("third"));
        assertFalse(saved.getValue().getRouteSnapshotJson().contains("$ref"));
    }

    @Test
    void saveConfigSnapshots_preservesExplicitNullSopThroughIntermediateAndRootSerialization() {
        nameDraft("DRAFT");
        JSONObject node = JSON.parseObject("{\"routeProcessId\":21,\"processId\":201,\"sopFileUrl\":null,\"unrelatedNull\":null}");
        service.saveConfigSnapshots(2002L, "original-hash", Map.of("flowGraph", Map.of("nodes", List.of(node))));

        ArgumentCaptor<MesProRouteVersionDO> saved = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(saved.capture(), any());
        JSONObject frozenNode = JSON.parseObject(saved.getValue().getRouteSnapshotJson())
                .getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes").getJSONObject(0);
        assertTrue(frozenNode.containsKey("sopFileUrl"));
        org.junit.jupiter.api.Assertions.assertNull(frozenNode.get("sopFileUrl"));
        assertFalse(frozenNode.containsKey("unrelatedNull"));
        String canonical = new MesProRouteSnapshotCanonicalizer().canonicalize(saved.getValue().getRouteSnapshotJson());
        assertTrue(JSON.parseObject(canonical).getJSONObject("configSnapshots").getJSONObject("flowGraph")
                .getJSONArray("nodes").getJSONObject(0).containsKey("sopFileUrl"));
    }

    @Test
    void lossCoefficient_isSavedIndependentlyInDraftSnapshot() {
        nameDraft("DRAFT");
        service.saveConfigSnapshots(2002L, "original-hash", Map.of("lossCoefficient", new java.math.BigDecimal("1.25")));
        ArgumentCaptor<MesProRouteVersionDO> saved = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(saved.capture(), any());
        JSONObject configs = JSON.parseObject(saved.getValue().getRouteSnapshotJson()).getJSONObject("configSnapshots");
        assertEquals(new java.math.BigDecimal("1.25"), configs.getBigDecimal("lossCoefficient"));
        assertEquals(12, configs.getJSONArray("products").getJSONObject(0).getIntValue("id"));
    }

    @Test
    void lossCoefficient_rejectsValuesBelowOneBeforeWriting() {
        nameDraft("DRAFT");
        assertThrows(IllegalArgumentException.class, () -> service.saveConfigSnapshots(2002L, "original-hash",
                Map.of("lossCoefficient", new java.math.BigDecimal("0.9"))));
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void successfulDraftSaves_recordCurrentSaverAtomicallyForNameAndConfig() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        candidate.setLastSavedBy(10L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(31L);
            service.saveRouteName(2002L, "original-hash", "新名称");
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(32L);
            service.saveConfigSnapshot(2002L, "attachments", List.of());
        }
        ArgumentCaptor<MesProRouteVersionDO> updates = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper, times(2)).update(updates.capture(), any());
        assertEquals(31L, updates.getAllValues().get(0).getLastSavedBy());
        assertEquals(32L, updates.getAllValues().get(1).getLastSavedBy());
        assertEquals(10L, candidate.getLastSavedBy());
        assertTrue(updates.getAllValues().stream().allMatch(update -> update.getRouteSnapshotSha256() != null));
    }

    @Test
    void rejectedDraftSave_doesNotOverwriteLastSaver() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        candidate.setLastSavedBy(10L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(32L);
            assertThrows(ServiceException.class, () -> service.saveRouteName(2002L, "stale-hash", "新名称"));
        }
        assertEquals(10L, candidate.getLastSavedBy());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    private MesProRouteVersionDO nameDraft(String status) {
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L).routeId(9001L).active(false).lifecycleStatus(status)
                .routeSnapshotSha256("original-hash")
                .routeSnapshotJson("{\"routeId\":9001,\"routeCode\":\"R-001\",\"routeName\":\"原名称\",\"configSnapshots\":{\"products\":[{\"id\":12}]}}")
                .build();
        when(routeVersionMapper.selectById(2002L)).thenReturn(candidate);
        return candidate;
    }

    @Test
    void saveRouteName_preservesConfigsAndOnlyUpdatesDraftSnapshot() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        var receipt = service.saveRouteName(2002L, "original-hash", "  新名称  ");
        ArgumentCaptor<MesProRouteVersionDO> captor = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(captor.capture(), any());
        MesProRouteVersionDO update = captor.getValue();
        assertEquals("original-hash", receipt.previousRouteSnapshotSha256());
        assertEquals(update.getRouteSnapshotSha256(), receipt.routeSnapshotSha256());
        verify(routeVersionMapper, times(1)).selectById(2002L);
        JSONObject snapshot = JSON.parseObject(update.getRouteSnapshotJson());
        assertEquals("新名称", snapshot.getString("routeName"));
        assertEquals("R-001", snapshot.getString("routeCode"));
        assertEquals(12, snapshot.getJSONObject("configSnapshots").getJSONArray("products").getJSONObject(0).getIntValue("id"));
        assertEquals("DRAFT", update.getLifecycleStatus());
        assertFalse(update.getActive());
        assertEquals("原名称", JSON.parseObject(candidate.getRouteSnapshotJson()).getString("routeName"));
        assertEquals(new MesProRouteSnapshotCanonicalizer().sha256(update.getRouteSnapshotJson()), update.getRouteSnapshotSha256());
        verify(routeMapper, never()).updateById(any(MesProRouteDO.class));
    }

    @Test
    void saveRouteName_rejectsNonDraftVersion() {
        nameDraft("PENDING_APPROVAL");
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.saveRouteName(2002L, "original-hash", "新名称"));
        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE.getCode(), error.getCode());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveRouteName_rejectsActiveVersionAndStaleHash() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        assertThrows(ServiceException.class, () -> service.saveRouteName(2002L, "stale", "新名称"));
        candidate.setActive(true);
        assertThrows(ServiceException.class, () -> service.saveRouteName(2002L, "original-hash", "新名称"));
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveRouteName_rejectsBlankDuplicateAndConcurrentWrite() {
        assertThrows(RuntimeException.class, () -> service.saveRouteName(2002L, "original-hash", "  "));
        nameDraft("DRAFT");
        when(routeMapper.selectByName("重复名称")).thenReturn(MesProRouteDO.builder().id(9002L).build());
        ServiceException duplicate = assertThrows(ServiceException.class,
                () -> service.saveRouteName(2002L, "original-hash", "重复名称"));
        assertEquals(ErrorCodeConstants.PRO_ROUTE_NAME_DUPLICATE.getCode(), duplicate.getCode());
        when(routeVersionMapper.update(any(MesProRouteVersionDO.class), any())).thenReturn(0);
        ServiceException conflict = assertThrows(ServiceException.class,
                () -> service.saveRouteName(2002L, "original-hash", "新名称"));
        assertEquals(ErrorCodeConstants.PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT.getCode(), conflict.getCode());
        assertEquals("候选版本内容或状态已变化，请刷新后重试，candidateRouteVersionId=2002", conflict.getMessage());
    }

    @BeforeEach
    void setUp() {
        lenient().when(routeVersionMapper.update(any(MesProRouteVersionDO.class), any())).thenReturn(1);
    }

    @Test
    void saveConfigSnapshot_shouldMergeIntoDraftCandidateWithoutActivatingIt() {
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L)
                .routeId(9001L)
                .versionNo("V2")
                .active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson("{\"routeId\":9001,\"routeCode\":\"R-001\"}")
                .build();
        Map<String, Object> flowGraphSnapshot = Map.of(
                "graphVersion", 3L,
                "edges", List.of(Map.of("sourceRouteProcessId", 11L, "targetRouteProcessId", 12L))
        );
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(9001L)).thenReturn(MesProRouteVersionDO.builder()
                .id(2001L)
                .routeId(9001L)
                .versionNo("V1")
                .active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE)
                .build());

        service.saveConfigSnapshot(candidate.getId(), "flowGraph", flowGraphSnapshot);

        ArgumentCaptor<MesProRouteVersionDO> updateCaptor = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(updateCaptor.capture(), any());
        MesProRouteVersionDO update = updateCaptor.getValue();
        assertEquals(candidate.getId(), update.getId());
        assertFalse(Boolean.TRUE.equals(update.getActive()));
        JSONObject snapshot = JSON.parseObject(update.getRouteSnapshotJson());
        assertEquals(9001L, snapshot.getLongValue("routeId"));
        assertEquals("R-001", snapshot.getString("routeCode"));
        JSONObject configSnapshots = snapshot.getJSONObject("configSnapshots");
        assertTrue(configSnapshots.containsKey("flowGraph"));
        assertEquals(3L, configSnapshots.getJSONObject("flowGraph").getLongValue("graphVersion"));
    }

    @Test
    void saveConfigSnapshot_shouldRejectActiveVersion() {
        MesProRouteVersionDO active = MesProRouteVersionDO.builder()
                .id(2001L)
                .routeId(9001L)
                .versionNo("V1")
                .active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE)
                .routeSnapshotJson("{\"routeId\":9001}")
                .build();
        when(routeVersionMapper.selectById(active.getId())).thenReturn(active);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.saveConfigSnapshot(active.getId(), "flowGraph", Map.of("graphVersion", 4L)));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE.getCode(), ex.getCode());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshots_shouldPersistProductionProcessSchemaAndConfigsInOneUpdate() {
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L)
                .routeId(9001L)
                .versionNo("V2")
                .active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson("{\"routeId\":9001,\"routeCode\":\"R-001\",\"configSnapshots\":{\"flowGraph\":{\"nodes\":[{\"routeProcessId\":10,\"processId\":20,\"sopFileUrl\":null}]}}}")
                .build();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(9001L)).thenReturn(MesProRouteVersionDO.builder()
                .id(2001L)
                .routeId(9001L)
                .versionNo("V1")
                .active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE)
                .build());

        service.saveConfigSnapshots(candidate.getId(), Map.of(
                "productionProcessConfigSchemaVersion", 1,
                "productionProcessConfigs", List.of(Map.of(
                        "routeProcessId", 10L,
                        "processId", 20L,
                        "overagePercent", 10,
                        "lossReasons", List.of(),
                        "deviceSelectionGroups", List.of(),
                        "parameterRules", List.of()))));

        ArgumentCaptor<MesProRouteVersionDO> updateCaptor = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(updateCaptor.capture(), any());
        JSONObject configSnapshots = JSON.parseObject(updateCaptor.getValue().getRouteSnapshotJson())
                .getJSONObject("configSnapshots");
        assertEquals(1, configSnapshots.getIntValue("productionProcessConfigSchemaVersion"));
        assertEquals(1, configSnapshots.getJSONArray("productionProcessConfigs").size());
    }

    @Test
    void internalProcessMappingRoundTripsWithItsOwnRouteNode() {
        var setting = org.mockito.Mockito.mock(MesInternalReportingSettingService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "internalReporting", setting);
        org.mockito.Mockito.lenient().when(setting.isEnabled()).thenReturn(true);
        MesProRouteVersionDO candidate = productionCandidate();
        candidate.setRouteSnapshotJson("""
                {"routeId":9001,"configSnapshots":{"flowGraph":{"nodes":[
                  {"routeProcessId":10,"processId":20,"sopFileUrl":null},
                  {"routeProcessId":11,"processId":21,"sopFileUrl":null},
                  {"routeProcessId":12,"processId":22,"sopFileUrl":null}
                ]}}}
                """);
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());
        List<String> names = List.of("压活塞", "套外套", "目测二代异物", "点胶二代压力泵");
        List<Map<String, Object>> configs = new java.util.ArrayList<>();
        for (long id = 10; id <= 12; id++) {
            configs.add(new java.util.HashMap<>(Map.of("routeProcessId", id, "processId", id + 10,
                    "overagePercent", 0, "lossReasons", List.of(), "deviceSelectionGroups", List.of(),
                    "parameterRules", List.of())));
        }
        configs.get(0).put("internalProcessMapping", Map.of("mode", "PIECE", "names", names));
        configs.get(1).put("internalProcessMapping", Map.of("mode", "TIME"));
        service.saveConfigSnapshots(candidate.getId(), candidate.getRouteSnapshotSha256(), Map.of(
                "productionProcessConfigSchemaVersion", 1, "productionProcessConfigs", configs));

        ArgumentCaptor<MesProRouteVersionDO> update = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(update.capture(), any());
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(update.getValue());
        MesProRouteVersionController controller = new MesProRouteVersionController();
        ReflectionTestUtils.setField(controller, "routeVersionMapper", routeVersionMapper);
        var reopened = new JSONObject(controller.getProductionProcessConfig(candidate.getId()).getData())
                .getJSONArray("productionProcessConfigs");
        assertEquals(configs.get(0).get("internalProcessMapping"), reopened.getJSONObject(0).get("internalProcessMapping"));
        assertEquals(Map.of("mode", "TIME"), reopened.getJSONObject(1).get("internalProcessMapping"));
        assertFalse(reopened.getJSONObject(2).containsKey("internalProcessMapping"));
    }

    @Test
    void disabledReportingPreservesMappingOnOrdinaryEditAndRejectsMappingChanges() {
        var setting = org.mockito.Mockito.mock(MesInternalReportingSettingService.class);
        ReflectionTestUtils.setField(service, "internalReporting", setting);
        when(setting.isEnabled()).thenReturn(false);
        MesProRouteVersionDO candidate = productionCandidate();
        var mapping = Map.of("mode", "PIECE", "names", List.of("压活塞", "套外套"));
        var row = new java.util.HashMap<String, Object>(Map.of("routeProcessId", 10L, "processId", 20L,
                "overagePercent", 0, "lossReasons", List.of(), "deviceSelectionGroups", List.of(),
                "parameterRules", List.of(), "internalProcessMapping", mapping));
        JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
        JSONObject configs = snapshot.getJSONObject("configSnapshots");
        configs.put("productionProcessConfigSchemaVersion", 1);
        configs.put("productionProcessConfigs", List.of(row));
        candidate.setRouteSnapshotJson(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());

        row.remove("internalProcessMapping");
        row.put("overagePercent", 1);
        service.saveConfigSnapshots(candidate.getId(), candidate.getRouteSnapshotSha256(), Map.of(
                "productionProcessConfigSchemaVersion", 1, "productionProcessConfigs", List.of(row)));
        ArgumentCaptor<MesProRouteVersionDO> update = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(update.capture(), any());
        var saved = JSON.parseObject(update.getValue().getRouteSnapshotJson()).getJSONObject("configSnapshots")
                .getJSONArray("productionProcessConfigs").getJSONObject(0);
        assertEquals(1, saved.getIntValue("overagePercent"));
        assertEquals(mapping, saved.get("internalProcessMapping"));

        row.put("internalProcessMapping", Map.of("mode", "TIME"));
        var error = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(candidate.getId(),
                candidate.getRouteSnapshotSha256(), Map.of("productionProcessConfigSchemaVersion", 1,
                        "productionProcessConfigs", List.of(row))));
        assertTrue(error.getMessage().contains("内部工序报工已关闭"));
        verify(routeVersionMapper, times(1)).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void explicitMigrationValidatesFormalReasonsAndPreservesOtherDraftFields() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
        snapshot.getJSONObject("configSnapshots").put("flowGraph", JSON.parseObject(
                "{nodes:[{routeProcessId:10,processId:20,sopFileUrl:null}]}"));
        candidate.setRouteSnapshotJson(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
        service.migrateProductionConfigSnapshots(candidate.getId(), "original-hash", Map.of(
                "productionProcessConfigSchemaVersion", 1, "productionProcessConfigs", List.of(Map.of(
                        "routeProcessId",10L,"processId",20L,"overagePercent",10,
                        "lossReasons",List.of(),"deviceSelectionGroups",List.of(),"parameterRules",List.of()))));
        verify(lossReasonService).validateLegacyBindings(org.mockito.ArgumentMatchers.eq(candidate.getRouteId()),any());
        verify(lossReasonService,never()).validateBindings(any(),any());
        ArgumentCaptor<MesProRouteVersionDO> saved = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(routeVersionMapper).update(saved.capture(),any());
        assertEquals(snapshot.getJSONObject("configSnapshots").get("products"),
                JSON.parseObject(saved.getValue().getRouteSnapshotJson()).getJSONObject("configSnapshots").get("products"));
    }

    @Test
    void explicitMigrationRejectsExistingSnapshotAndUnrelatedKeys() {
        MesProRouteVersionDO candidate = nameDraft("DRAFT");
        JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
        snapshot.getJSONObject("configSnapshots").put("productionProcessConfigs", List.of());
        candidate.setRouteSnapshotJson(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
        assertThrows(ServiceException.class, () -> service.migrateProductionConfigSnapshots(candidate.getId(),
                "original-hash",Map.of("productionProcessConfigSchemaVersion",1,"productionProcessConfigs",List.of())));
        assertThrows(ServiceException.class, () -> service.migrateProductionConfigSnapshots(candidate.getId(),
                "original-hash",Map.of("products",List.of())));
        verify(routeVersionMapper,never()).update(any(MesProRouteVersionDO.class),any());
    }

    @Test
    void saveConfigSnapshot_shouldRejectWhenSourceActiveVersionDrifted() {
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L)
                .routeId(9001L)
                .versionNo("V2")
                .active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson("{\"routeId\":9001,\"routeCode\":\"R-001\"}")
                .build();
        MesProRouteVersionDO currentActive = MesProRouteVersionDO.builder()
                .id(2003L)
                .routeId(9001L)
                .versionNo("V3")
                .active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE)
                .build();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(9001L)).thenReturn(currentActive);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.saveConfigSnapshot(candidate.getId(), "flowGraph", Map.of("graphVersion", 5L)));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_CONFLICT.getCode(), ex.getCode());
        assertEquals("工艺路线当前生效版本已变化，routeId=9001，expectedActiveVersionId=2001，actualActiveVersionId=2003", ex.getMessage());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshots_shouldRejectStaleCandidateSnapshotHash() {
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L)
                .routeId(9001L)
                .active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson("{\"routeId\":9001,\"configSnapshots\":{}}")
                .routeSnapshotSha256("current-hash")
                .build();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(9001L)).thenReturn(MesProRouteVersionDO.builder()
                .id(2001L).routeId(9001L).active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE).build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(
                candidate.getId(), "stale-hash", Map.of("productionProcessConfigs", List.of())));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT.getCode(), ex.getCode());
        assertEquals("候选版本内容或状态已变化，请刷新后重试，candidateRouteVersionId=2002", ex.getMessage());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshots_shouldRejectIncompleteProductionProcessConfig() {
        String snapshotJson = """
                {"routeId":9001,"configSnapshots":{"flowGraph":{"nodes":[
                  {"routeProcessId":10,"processId":20}
                ]}}}
                """;
        MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
                .id(2002L).routeId(9001L).active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson(snapshotJson)
                .routeSnapshotSha256("current-hash")
                .build();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(9001L)).thenReturn(MesProRouteVersionDO.builder()
                .id(2001L).routeId(9001L).active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE).build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(
                candidate.getId(), Map.of(
                        "productionProcessConfigSchemaVersion", 1,
                        "productionProcessConfigs", List.of(Map.of(
                                "routeProcessId", 10L,
                                "processId", 20L,
                                "lossReasons", List.of(),
                                "deviceSelectionGroups", List.of(),
                                "parameterRules", List.of())))));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE.getCode(), ex.getCode());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshots_shouldRejectParameterRuleOwnedByAnotherProcess() {
        MesProRouteVersionDO candidate = productionCandidate();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());

        Map<String, Object> rule = Map.of(
                "routeProcessId", 999L,
                "processId", 20L,
                "deviceId", 501L,
                "parameterCode", "temperature",
                "parameterName", "温度",
                "valueType", "DECIMAL",
                "standardText", "20-30℃");
        Map<String, Object> config = Map.of(
                "routeProcessId", 10L,
                "processId", 20L,
                "overagePercent", 0,
                "lossReasons", List.of(),
                "deviceSelectionGroups", List.of(Map.of(
                        "deviceGroupKey", "cleaning",
                        "selectionMode", "SINGLE",
                        "deviceIds", List.of(501L))),
                "parameterRules", List.of(rule));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(
                candidate.getId(), candidate.getRouteSnapshotSha256(), Map.of(
                        "productionProcessConfigSchemaVersion", 1,
                        "productionProcessConfigs", List.of(config))));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE.getCode(), ex.getCode());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshots_shouldRejectUnknownRouteDevice() {
        MesProRouteVersionDO candidate = productionCandidate();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());
        when(teamDeviceMapper.selectBatchIds(any())).thenReturn(List.of());
        Map<String, Object> config = Map.of(
                "routeProcessId", 10L,
                "processId", 20L,
                "overagePercent", 0,
                "lossReasons", List.of(),
                "deviceSelectionGroups", List.of(Map.of(
                        "deviceGroupKey", "cleaning",
                        "selectionMode", "SINGLE",
                        "deviceIds", List.of(501L))),
                "parameterRules", List.of());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(
                candidate.getId(), candidate.getRouteSnapshotSha256(), Map.of(
                        "productionProcessConfigSchemaVersion", 1,
                        "productionProcessConfigs", List.of(config))));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE.getCode(), ex.getCode());
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    @Test
    void saveConfigSnapshot_shouldRejectConcurrentSnapshotUpdate() {
        MesProRouteVersionDO candidate = productionCandidate();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());
        when(routeVersionMapper.update(any(MesProRouteVersionDO.class), any())).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshot(
                candidate.getId(), "unrelatedConfig", Map.of("enabled", true)));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT.getCode(), ex.getCode());
        assertEquals("候选版本内容或状态已变化，请刷新后重试，candidateRouteVersionId=2002", ex.getMessage());
    }

    @Test
    void unmappedParameterReportsProcessParameterAndDeviceWithoutWriting() {
        MesProRouteVersionDO candidate = productionCandidate();
        when(routeVersionMapper.selectById(candidate.getId())).thenReturn(candidate);
        when(routeVersionMapper.selectActiveByRouteId(candidate.getRouteId())).thenReturn(activeSource());
        Map<String, Object> config = Map.of(
                "routeProcessId", 10L, "processId", 20L, "processName", "模拟工序",
                "overagePercent", 0, "lossReasons", List.of(), "deviceSelectionGroups", List.of(),
                "parameterRules", List.of(Map.of("deviceId", 501L,
                        "parameterCode", "SIM_20261116_1616", "parameterName", "模拟整数参数")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfigSnapshots(
                candidate.getId(), candidate.getRouteSnapshotSha256(), Map.of(
                        "productionProcessConfigSchemaVersion", 1, "productionProcessConfigs", List.of(config))));
        assertTrue(ex.getMessage().contains("该参数引用的设备未加入本工序设备组"));
        assertTrue(ex.getMessage().contains("模拟工序"));
        assertTrue(ex.getMessage().contains("路线工序ID=10"));
        assertTrue(ex.getMessage().contains("模拟整数参数"));
        assertTrue(ex.getMessage().contains("SIM_20261116_1616"));
        assertTrue(ex.getMessage().contains("设备ID=501"));
        verify(routeVersionMapper, never()).update(any(MesProRouteVersionDO.class), any());
    }

    private static MesProRouteVersionDO productionCandidate() {
        return MesProRouteVersionDO.builder()
                .id(2002L)
                .routeId(9001L)
                .active(Boolean.FALSE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .sourceRouteVersionId(2001L)
                .routeSnapshotJson("{\"routeId\":9001,\"configSnapshots\":{\"flowGraph\":{\"nodes\":[{\"routeProcessId\":10,\"processId\":20,\"sopFileUrl\":null}]}}}")
                .routeSnapshotSha256("current-hash")
                .build();
    }

    private static MesProRouteVersionDO activeSource() {
        return MesProRouteVersionDO.builder()
                .id(2001L)
                .routeId(9001L)
                .active(Boolean.TRUE)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE)
                .build();
    }
}
