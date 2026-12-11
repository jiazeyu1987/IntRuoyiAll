package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.scheduleconfig.MesProRouteResourceCapacityPreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.scheduleconfig.MesProRouteScheduleConfigRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdProductionLineDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdWorkstationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.service.dv.machinery.MesDvMachineryProcessService;
import cn.iocoder.yudao.module.mes.service.dv.machinery.MesDvMachineryService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdProductionLineService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationMachineService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationWorkerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProRouteScheduleConfigServiceImplTest {
    @Test
    void nightShift_routeProcessModelAcceptsEnabledWorkstationWithoutLegacyProductionLine() {
        var workstation = stubNightShiftWorkstation(null);
        workstation.setSingleStandardHourlyCapacity(BigDecimal.TEN);
        when(workstationMachineService.getWorkstationMachineListByWorkstationIds(any())).thenReturn(List.of());

        scheduleConfigService.validateNightShiftResources(701L, "RESOURCE_CALCULATED");

        org.mockito.Mockito.verifyNoInteractions(productionLineService);
    }

    @Test
    void nightShift_explicitInvalidProductionLineStillFails() {
        stubNightShiftWorkstation(901L);
        var error = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> scheduleConfigService.validateNightShiftResources(701L, "MANUAL_OVERRIDE"));
        assertTrue(error.getMessage().contains("工作站未绑定有效产线"));
        org.mockito.Mockito.verify(productionLineService).getProductionLine(901L);
    }

    @Test
    void nightShift_routeProcessStillRejectsMissingHourlyCapacity() {
        stubNightShiftWorkstation(null);
        when(workstationMachineService.getWorkstationMachineListByWorkstationIds(any())).thenReturn(List.of());
        var error = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> scheduleConfigService.validateNightShiftResources(701L, "RESOURCE_CALCULATED"));
        assertTrue(error.getMessage().contains("人工小时产能未配置"));
    }

    @Test
    void nightShift_routeProcessStillRejectsMissingBoundMachine() {
        stubNightShiftWorkstation(null);
        when(workstationMachineService.getWorkstationMachineListByWorkstationIds(any())).thenReturn(List.of(
                cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdWorkstationMachineDO.builder()
                        .machineryId(901L).quantity(1).build()));
        when(machineryService.getMachineryMap(any())).thenReturn(Map.of());
        when(machineryProcessService.getMachineryProcessListByMachineryIdsAndProcessIds(any(), any()))
                .thenReturn(List.of());
        assertTrue(org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> scheduleConfigService.validateNightShiftResources(701L, "RESOURCE_CALCULATED"))
                .getMessage().contains("不存在"));
    }

    @Test
    void nightShift_routeProcessStillRejectsMissingShiftHoursAndDisabledWorkstation() {
        var workstation = stubNightShiftWorkstation(null);
        workstation.setShiftHours(BigDecimal.ZERO);
        assertTrue(org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> scheduleConfigService.validateNightShiftResources(701L, "MANUAL_OVERRIDE"))
                .getMessage().contains("工作站班次小时未配置"));
        workstation.setShiftHours(BigDecimal.TEN);
        workstation.setStatus(1);
        assertTrue(org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> scheduleConfigService.validateNightShiftResources(701L, "INFINITE_FORMULA"))
                .getMessage().contains("绑定的工作站未启用"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MANUAL_OVERRIDE", "INFINITE_FORMULA"})
    void nightShift_routeProcessExplicitCapacityDoesNotRequireCalculatedResources(String mode) {
        stubNightShiftWorkstation(null);
        scheduleConfigService.validateNightShiftResources(701L, mode);
        org.mockito.Mockito.verifyNoInteractions(productionLineService, workstationMachineService,
                workstationWorkerService, machineryService, machineryProcessService);
    }

    private MesMdWorkstationDO stubNightShiftWorkstation(Long productionLineId) {
        when(routeProcessService.resolveCurrentRouteProcess(701L, null, null)).thenReturn(
                MesProRouteProcessDO.builder().id(701L).processId(99L).workstationId(801L).build());
        var workstation = MesMdWorkstationDO.builder().id(801L).status(0)
                .productionLineId(productionLineId).shiftHours(new BigDecimal("10.5")).build();
        when(workstationService.getWorkstation(801L)).thenReturn(workstation);
        return workstation;
    }

    @Mock
    private MesProRouteCandidateConfigService routeCandidateConfigService;

    @Test
    void saveConfig_usesSavedDraftNodeInsteadOfResolvingNegativeIdInPublishedProcesses() {
        MesProRouteVersionDO version = MesProRouteVersionDO.builder().id(633L).routeId(980091L)
                .active(false).lifecycleStatus("DRAFT").routeSnapshotJson("""
                {"configSnapshots":{"flowGraph":{"nodes":[{"routeProcessId":-8,"processId":99,"sort":8}]},"scheduleConfigs":{}}}
                """).build();
        when(routeVersionMapper.selectById(633L)).thenReturn(version);
        var request = new cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.scheduleconfig.MesProRouteScheduleConfigSaveReqVO();
        request.setRouteVersionId(633L); request.setRouteProcessId(-8L);
        request.setCapacityMode("MANUAL_OVERRIDE"); request.setHourlyCapacity(BigDecimal.TEN);
        request.setNightShiftEnabled(false);
        assertEquals(633L, scheduleConfigService.saveConfig(request));
        org.mockito.Mockito.verifyNoInteractions(routeProcessService);
        org.mockito.Mockito.verify(routeCandidateConfigService).saveConfigSnapshot(
                org.mockito.ArgumentMatchers.eq(633L), org.mockito.ArgumentMatchers.eq("scheduleConfigs"),
                org.mockito.ArgumentMatchers.argThat(value -> value instanceof com.alibaba.fastjson.JSONObject configs
                        && configs.getJSONObject("-8").getLongValue("routeProcessId") == -8L));
        request.setRouteProcessId(-9L);
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> scheduleConfigService.saveConfig(request));
    }

    @InjectMocks
    private MesProRouteScheduleConfigServiceImpl scheduleConfigService;

    @Mock
    private MesProRouteProcessService routeProcessService;
    @Mock
    private MesProRouteProcessMapper routeProcessMapper;
    @Mock
    private MesProRouteVersionMapper routeVersionMapper;
    @Mock
    private MesMdWorkstationService workstationService;
    @Mock
    private MesMdWorkstationMachineService workstationMachineService;
    @Mock
    private MesMdWorkstationWorkerService workstationWorkerService;
    @Mock
    private MesMdProductionLineService productionLineService;
    @Mock
    private MesDvMachineryService machineryService;
    @Mock
    private MesDvMachineryProcessService machineryProcessService;

    @Test
    void getConfigRespListByRouteVersionId_shouldPreserveDraftClientRouteProcessId() {
        MesProRouteVersionDO routeVersion = MesProRouteVersionDO.builder()
                .id(633L)
                .routeId(980091L)
                .versionNo("V3")
                .active(false)
                .lifecycleStatus(MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .routeSnapshotJson("""
                        {
                          "configSnapshots": {
                            "flowGraph": {
                              "nodes": [
                                {"routeProcessId": -8, "processId": 9908090105, "sort": 8}
                              ]
                            },
                            "scheduleConfigs": {
                              "-8": {
                                "routeVersionId": 633,
                                "routeId": 980091,
                                "routeProcessId": -8,
                                "sort": 8,
                                "capacityMode": "RESOURCE_CALCULATED",
                                "nightShiftEnabled": false
                              }
                            }
                          }
                        }
                        """)
                .build();
        when(routeVersionMapper.selectById(633L)).thenReturn(routeVersion);

        List<MesProRouteScheduleConfigRespVO> configs =
                scheduleConfigService.getConfigRespListByRouteVersionId(633L);

        assertEquals(1, configs.size());
        assertEquals(-8L, configs.get(0).getRouteProcessId());
        assertEquals("RESOURCE_CALCULATED", configs.get(0).getCapacityMode());
    }

    @Test
    void candidateCapacityReadUsesItsExplicitWorkstationAndKeepsLongIds() {
        MesProRouteVersionDO version = MesProRouteVersionDO.builder().id(633L).routeId(980091L)
                .active(false).lifecycleStatus("DRAFT").routeSnapshotJson("""
                {"configSnapshots":{"flowGraph":{"nodes":[
                  {"routeProcessId":2121453182219802725,"processId":99,"sort":1,
                   "routeProcessWorkstationId":2121333283992494168}]},
                  "scheduleConfigs":{"2121453182219802725":{
                    "routeVersionId":633,"routeProcessId":2121453182219802725,
                    "capacityMode":"MANUAL_OVERRIDE","hourlyCapacity":120,"nightShiftEnabled":false}}}}
                """).build();
        when(routeVersionMapper.selectById(633L)).thenReturn(version);
        when(workstationService.getWorkstationList(java.util.Set.of(2121333283992494168L)))
                .thenReturn(List.of(MesMdWorkstationDO.builder().id(2121333283992494168L)
                        .shiftHours(new BigDecimal("8")).build()));

        MesProRouteScheduleConfigRespVO result = scheduleConfigService.getConfigRespListByRouteVersionId(633L).get(0);

        assertEquals(2121453182219802725L, result.getRouteProcessId());
        assertEquals(0, new BigDecimal("8").compareTo(result.getShiftHours()));
        assertEquals(0, new BigDecimal("960").compareTo(result.getStandardShiftCapacity()));
        org.mockito.Mockito.verifyNoInteractions(routeProcessMapper, routeProcessService);
    }

    @Test
    void candidateWithoutExplicitWorkstationDoesNotInferOneFromLiveProcesses() {
        MesProRouteVersionDO version = MesProRouteVersionDO.builder().id(633L).routeId(980091L)
                .active(false).lifecycleStatus("DRAFT").routeSnapshotJson("""
                {"configSnapshots":{"flowGraph":{"nodes":[{"routeProcessId":-8,"processId":99,"sort":1}]},
                  "scheduleConfigs":{"-8":{"routeVersionId":633,"routeProcessId":-8,
                    "capacityMode":"MANUAL_OVERRIDE","hourlyCapacity":120,"nightShiftEnabled":false}}}}
                """).build();
        when(routeVersionMapper.selectById(633L)).thenReturn(version);

        MesProRouteScheduleConfigRespVO result = scheduleConfigService.getConfigRespListByRouteVersionId(633L).get(0);

        org.junit.jupiter.api.Assertions.assertNull(result.getShiftHours());
        org.junit.jupiter.api.Assertions.assertNull(result.getStandardShiftCapacity());
        org.mockito.Mockito.verifyNoInteractions(routeProcessMapper, routeProcessService, workstationService);
    }

    @Test
    void getResourcePreview_shouldAllowExplicitBoundWorkstationFromDifferentProcess() {
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .id(701L)
                .routeId(70L)
                .processId(901L)
                .workstationId(801L)
                .build();
        MesMdWorkstationDO workstation = MesMdWorkstationDO.builder()
                .id(801L)
                .processId(902L)
                .code("WS-SHARED")
                .name("共享工作站")
                .productionLineId(1001L)
                .singleStandardHourlyCapacity(new BigDecimal("6"))
                .shiftHours(new BigDecimal("8"))
                .build();
        when(routeProcessService.getRouteProcess(701L)).thenReturn(routeProcess);
        when(workstationService.getWorkstation(801L)).thenReturn(workstation);
        when(workstationMachineService.getWorkstationMachineListByWorkstationIds(any())).thenReturn(List.of());
        when(workstationWorkerService.getWorkstationWorkerListByWorkstationIds(any())).thenReturn(List.of());
        when(productionLineService.getProductionLineMap(any()))
                .thenReturn(Map.of(1001L, MesMdProductionLineDO.builder().id(1001L).name("一号产线").build()));
        when(machineryService.getMachineryMap(any())).thenReturn(Map.of());
        when(machineryProcessService.getMachineryProcessListByMachineryIdsAndProcessIds(any(), any()))
                .thenReturn(List.of());

        MesProRouteResourceCapacityPreviewRespVO preview = scheduleConfigService.getResourcePreview(701L);

        assertTrue(preview.getBlockingIssues().stream()
                .noneMatch(issue -> "BLOCKED_WORKSTATION_PROCESS_MISMATCH".equals(issue.getCode())));
        assertEquals("WORKER", preview.getCapacitySource());
        assertEquals(0, preview.getResourceCapacityHourly().compareTo(new BigDecimal("6")));
        assertEquals(801L, preview.getWorkstationRows().get(0).getWorkstationId());
        assertEquals(0, preview.getWorkstationRows().get(0).getShiftHours().compareTo(new BigDecimal("8")));
    }
}
