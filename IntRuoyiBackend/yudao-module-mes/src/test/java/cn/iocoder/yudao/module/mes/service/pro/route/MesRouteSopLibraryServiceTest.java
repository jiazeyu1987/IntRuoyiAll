package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesRouteSopLibraryServiceTest {
    private final DccProjectCodeService projects = mock(DccProjectCodeService.class);
    private final MesRouteDccProjectBindingMapper bindings = mock(MesRouteDccProjectBindingMapper.class);
    private final MesProRouteVersionMapper versions = mock(MesProRouteVersionMapper.class);
    private final MesRouteProcessSopPreviewService preview = mock(MesRouteProcessSopPreviewService.class);
    private final SecurityFrameworkService security = mock(SecurityFrameworkService.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MesRouteSopLibraryService service = new MesRouteSopLibraryService(projects, bindings, versions,
            new MesProRouteVersionSnapshotResolver(versions, new MesProRouteSnapshotCanonicalizer()), preview, security);

    @BeforeEach void allowProjectRead() {
        when(security.hasPermission("dcc:project-code:query")).thenReturn(true);
        when(security.hasPermission("dcc:controlled-file:query")).thenReturn(true);
        var binding = new MesRouteDccProjectBindingDO();
        binding.setRouteId(9L);
        when(bindings.selectCurrentListByDccProjectCodeId(5L)).thenReturn(List.of(binding));
    }

    private MesProRouteVersionDO version(long id, String status, String sop) {
        var version = MesProRouteVersionDO.builder().id(id).routeId(9L).versionNo("V" + id)
                .active("ACTIVE".equals(status)).lifecycleStatus(status).build();
        MesProRouteVersionSnapshotIdentityWriter.apply(version, """
                {"routeId":9,"routeName":"压力泵","configSnapshots":{"flowGraph":{"nodes":[
                {"routeProcessId":%d,"processId":77,"processName":"装配","sort":1,"sopFileUrl":%s}]}}}
                """.formatted(id * 10, com.alibaba.fastjson.JSON.toJSONString(sop)));
        return version;
    }

    @Test void deletedInV3StillListsBothPriorVersionsAndReadsExactFrozenNode() {
        var a = version(1, "SUPERSEDED", "/A.pdf");
        var b = version(2, "SUPERSEDED", "/B.pdf");
        when(versions.selectSopVersions(List.of(9L), false)).thenReturn(List.of(version(3, "ACTIVE", null)));
        when(versions.selectSopVersions(List.of(9L), true)).thenReturn(List.of(b, a));
        assertTrue(service.list(5L, null, false).isEmpty());
        var rows = service.list(5L, null, true);
        assertEquals(List.of("B.pdf", "A.pdf"), rows.stream().map(MesRouteSopLibraryService.Row::fileName).toList());
        assertEquals("装配", rows.get(1).processName());
        verify(projects, times(2)).getReadableProjectCode(null, 5L);
        when(versions.selectById(1L)).thenReturn(a);
        var file = new FileDO();
        when(preview.resolveSystemFile("/A.pdf")).thenReturn(file);
        when(preview.authorize(file, request)).thenReturn(file);
        assertSame(file, service.file(5L, null, 1L, 10L, false, request));
        assertThrows(IllegalStateException.class, () -> service.file(5L, null, 1L, 20L, false, request));
        assertThrows(AccessDeniedException.class, () -> service.file(5L, null, 1L, 10L, true, request));
        when(security.hasPermission("dcc:controlled-file:download-read-only")).thenReturn(true);
        assertSame(file, service.file(5L, null, 1L, 10L, true, request));
    }

    @Test void initialEmptyV1HasNoFilesAndDoesNotHideLaterVersions() {
        var initial = version(1, "SUPERSEDED", null);
        var second = version(2, "SUPERSEDED", "/B.pdf");
        when(versions.selectSopVersions(List.of(9L), true)).thenReturn(List.of(second, initial));
        when(versions.selectById(1L)).thenReturn(initial);
        for (String json : List.of(
                """
                {"routeId":9,"routeCode":"R9","routeName":"装配"}
                """, """
                {"routeId":9,"configSnapshots":{"flowGraph":{"validationStatus":"EMPTY_PROCESS","nodes":[]}}}
                """)) {
            MesProRouteVersionSnapshotIdentityWriter.apply(initial, json);
            assertEquals(List.of("B.pdf"), service.list(5L, null, true).stream()
                    .map(MesRouteSopLibraryService.Row::fileName).toList());
            assertThrows(IllegalStateException.class, () -> service.file(5L, null, 1L, 10L, false, request));
        }
        initial.setVersionNo("V2");
        assertThrows(IllegalStateException.class, () -> service.list(5L, null, true));
        initial.setVersionNo("V1");
        initial.setRouteSnapshotSha256("invalid");
        assertThrows(IllegalStateException.class, () -> service.list(5L, null, true));
    }

    @Test void rejectsDraftWrongProjectAndUnreadableRoute() {
        when(versions.selectById(4L)).thenReturn(version(4, "DRAFT", "/draft.pdf"));
        assertThrows(IllegalStateException.class, () -> service.file(5L, null, 4L, 40L, false, request));
        assertThrows(AccessDeniedException.class, () -> service.file(6L, null, 4L, 40L, false, request));
        assertThrows(AccessDeniedException.class, () -> service.list(null, 9L, true));
        verifyNoInteractions(preview);
    }

    @Test void currentAndHistoryAreIndependentAndStaleSnapshotFailsClosed() {
        when(security.hasPermission("mes:pro-route:query")).thenReturn(true);
        when(security.hasPermission("mes:pro-route:version-query")).thenReturn(true);
        var current = version(3, "ACTIVE", "/C.pdf");
        when(versions.selectSopVersions(List.of(9L), false)).thenReturn(List.of(current));
        assertEquals("C.pdf", service.list(null, 9L, false).get(0).fileName());
        current.setRouteSnapshotJson(current.getRouteSnapshotJson().replace("C.pdf", "X.pdf"));
        assertThrows(IllegalStateException.class, () -> service.list(null, 9L, false));
    }
}
