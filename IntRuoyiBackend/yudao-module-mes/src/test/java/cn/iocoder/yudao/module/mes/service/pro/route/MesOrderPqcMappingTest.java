package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesOrderPqcMappingTest {
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProWorkOrderMapper work = mock(MesProWorkOrderMapper.class);
    private final MesProRouteVersionMapper routes = mock(MesProRouteVersionMapper.class);
    private final MesProRouteVersionSnapshotResolver snapshots = mock(MesProRouteVersionSnapshotResolver.class);
    private final MesRouteDccProjectBindingMapper projects = mock(MesRouteDccProjectBindingMapper.class);
    private final DccProjectAccessService access = mock(DccProjectAccessService.class);
    private final MesQaInspectionRegulationService qa = mock(MesQaInspectionRegulationService.class);
    private final MesQaInspectionRegulationVersionMapper qaVersions = mock(MesQaInspectionRegulationVersionMapper.class);
    private final MesPqcProductionMappingMapper mappings = mock(MesPqcProductionMappingMapper.class);
    private final MesPqcProductionMappingService service = new MesPqcProductionMappingService(
            routes, snapshots, projects, access, qa, null, null, mappings, orders, work, qaVersions);
    private final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder()
            .id(8L).workOrderId(4L).activeStatus("ACTIVE").businessStatus("ACTIVE")
            .routeId(1L).routeVersionId(19L).dccProjectCodeId(7L).qaRegulationId(3L)
            .qaRegulationVersionId(21L).pqcQaSourceVersionIdsJson("[31,21]").build();
    private final Binding wash = new Binding("9", List.of("41", "42"), "42");
    private final Edit edit = new Edit("19", "21", 0, List.of(wash));

    private MesQaInspectionRegulationPublishedVersionRespVO spec(long id, String code, long step, String name) {
        return MesQaInspectionRegulationPublishedVersionRespVO.builder().publishedVersionId(id)
                .regulationCode(code).versionNo("A/1").processes(List.of(
                        MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess.builder()
                                .qaProcessId(step).processName(name).build())).build();
    }

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(6L);
        order.setTenantId(6L);
        var job = MesProWorkOrderDO.builder().id(4L).status(MesProWorkOrderStatusEnum.CONFIRMED.getStatus()).build();
        job.setTenantId(6L);
        when(orders.selectById(8L)).thenReturn(order);
        when(orders.selectByIdForUpdate(8L)).thenReturn(order);
        when(work.selectById(4L)).thenReturn(job);
        when(work.selectByIdForUpdate(4L)).thenReturn(job);
        var project = MesRouteDccProjectBindingDO.builder().routeId(1L).dccProjectCodeId(7L).build();
        when(projects.selectCurrentByRouteId(1L)).thenReturn(project);
        when(projects.selectCurrentByRouteIdForUpdate(1L)).thenReturn(project);
        var route = MesProRouteVersionDO.builder().id(19L).routeId(1L).versionNo("V19").lifecycleStatus("SUPERSEDED").build();
        when(routes.selectById(19L)).thenReturn(route);
        when(snapshots.resolvePublished(route, 19L)).thenReturn(
                new MesProRouteVersionSnapshotResolver.ResolvedRouteVersionSnapshot(1L, 19L, """
                    {"configSnapshots":{"flowGraph":{"nodes":[
                      {"routeProcessId":42,"sort":2,"processName":"精洗"},
                      {"routeProcessId":41,"sort":1,"processName":"粗洗"},
                      {"routeProcessId":2123251871435498523,"sort":13,"processName":"单包装"}
                    ]}}}
                    """, "hash"));
        when(qa.getLockedVersionForOrder(7L, 3L, 21L)).thenReturn(spec(21, "PQC-IDI-001", 9, "精洗"));
        when(qaVersions.selectById(31L)).thenReturn(MesQaInspectionRegulationVersionDO.builder().regulationId(5L).build());
        when(qa.getLockedCommonVersionForOrder(5L, 31L)).thenReturn(spec(31, "PQC-CR-003", 10, "初包装"));
        when(mappings.insert(any(MesPqcProductionMappingDO.class))).thenReturn(1);
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void fillsProductAndPackagingUsingOnlyTheOrdersVersions() {
        Config config = service.loadForOrder(8L);
        assertEquals("V19", config.routeVersion());
        assertEquals(List.of("21", "31"), config.groups().stream().map(Group::versionId).toList());
        assertEquals(List.of("41", "42", "2123251871435498523"), config.production().stream().map(Step::id).toList());
        service.supplementForOrder(8L, edit);
        var pack = new Binding("10", List.of("2123251871435498523"), "2123251871435498523");
        service.supplementForOrder(8L, new Edit("19", "31", 0, List.of(pack)));
        var capture = ArgumentCaptor.forClass(MesPqcProductionMappingDO.class);
        verify(mappings, times(2)).insert(capture.capture());
        var saved = capture.getAllValues();
        assertTrue(saved.stream().allMatch(r -> r.getRouteVersionId() == 19L && r.getRevision() == 1));
        assertEquals(List.of(21L, 31L), saved.stream().map(MesPqcProductionMappingDO::getRegulationVersionId).toList());
        assertEquals(List.of(wash), decode(saved.get(0)));
        assertEquals(List.of(pack), decode(saved.get(1)));
        when(mappings.latest(19L, 21L)).thenReturn(saved.get(0));
        when(mappings.latest(19L, 31L)).thenReturn(saved.get(1));
        assertEquals(List.of(List.of(wash), List.of(pack)),
                service.loadForOrder(8L).groups().stream().map(Group::bindings).toList());
        verify(routes, never()).selectActiveByRouteId(anyLong());
        verify(qa, never()).getPublishedVersion(any(), any());
        verify(access, times(4)).assertProjectEditorOrOwner(any(), eq(7L));
        verify(orders, times(2)).selectByIdForUpdate(8L);
        verify(projects, times(2)).selectCurrentByRouteIdForUpdate(1L);
    }

    @Test void rejectsDifferentVersionsWrongStepAndConcurrentOrExplicitOverwrite() {
        for (Edit invalid : List.of(new Edit("22", "21", 0, List.of(wash)),
                new Edit("19", "66", 0, List.of(wash)),
                new Edit("19", "21", 0, List.of(new Binding("9", List.of("90"), "90"))))) {
            assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, invalid));
        }
        var existing = new MesPqcProductionMappingDO();
        existing.setRevision(1);
        existing.setBindingsJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(List.of(wash)));
        when(mappings.latest(19L, 21L)).thenReturn(existing);
        assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, edit));
        assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, new Edit("19","21",1,List.of(wash))));
        verify(mappings, never()).insert(any(MesPqcProductionMappingDO.class));
    }

    @Test void refusesMissingFrozenSourcesOrChangedOrderScope() {
        order.setPqcQaSourceVersionIdsJson(null);
        assertThrows(ServiceException.class, () -> service.loadForOrder(8L));
        order.setPqcQaSourceVersionIdsJson("[21,31]").setDccProjectCodeId(99L);
        assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, edit));
        order.setDccProjectCodeId(7L).setBusinessStatus("COMPLETED");
        assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, edit));
        order.setBusinessStatus("ACTIVE").setTenantId(99L);
        assertThrows(ServiceException.class, () -> service.supplementForOrder(8L, edit));
        verifyNoInteractions(mappings);
    }
}
