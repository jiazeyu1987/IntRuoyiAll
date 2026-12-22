package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.dcc.service.filepreview.DccOnlineFilePreviewService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow.MesProRouteProcessFlowGraphRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow.MesProRouteProcessFlowNodeRespVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MesRouteProcessSopPreviewServiceTest {
    private final MesRouteProcessSopPreviewService service = new MesRouteProcessSopPreviewService();
    private final MesProRouteProcessFlowService flow = mock(MesProRouteProcessFlowService.class);
    private final MesProRouteVersionMapper versions = mock(MesProRouteVersionMapper.class);
    private final FileMapper files = mock(FileMapper.class);
    private final FileService storage = mock(FileService.class);
    private final DccOnlineFilePreviewService preview = mock(DccOnlineFilePreviewService.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final String url = "/admin-api/infra/file/28/get/mes/route-sop/uuid/SOP.docx";
    private final FileDO file = FileDO.builder().id(4L).configId(28L)
            .path("mes/route-sop/uuid/SOP.docx").name("SOP.docx").build();
    private final MesProRouteProcessFlowNodeRespVO node = new MesProRouteProcessFlowNodeRespVO();

    @BeforeEach void setup() {
        request.addHeader("User-Agent", "SOP test");
        ReflectionTestUtils.setField(service, "flowService", flow);
        ReflectionTestUtils.setField(service, "fileMapper", files);
        ReflectionTestUtils.setField(service, "versions", versions);
        ReflectionTestUtils.setField(service, "fileService", storage);
        ReflectionTestUtils.setField(service, "previewService", preview);
        node.setRouteProcessId(3L);
        node.setSopFileUrl(url);
        var graph = new MesProRouteProcessFlowGraphRespVO();
        graph.setNodes(List.of(node));
        when(flow.getGraph(1L, 2L)).thenReturn(graph);
        when(files.selectOne(org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.toolkit.support.SFunction<FileDO, ?>>any(),
                eq(28L), org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.toolkit.support.SFunction<FileDO, ?>>any(),
                eq(file.getPath()))).thenReturn(file);
    }

    @Test void savedVersionWordIsResolvedAndAuthorized() {
        assertSame(file, service.requireFile(1L, 2L, 3L, url, request));
        verify(flow).getGraph(1L, 2L);
        verify(storage).validateDirectLinkAllowed(eq(28L), eq(file.getPath()), any());
    }

    @Test void ownNewUploadCanBeReadBeforeSaving() {
        var version = MesProRouteVersionDO.builder().id(2L).routeId(1L).active(false).lifecycleStatus("DRAFT").build();
        when(versions.selectById(2L)).thenReturn(version);
        node.setSopFileUrl(null);
        file.setCreator("9");
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9L);
            assertSame(file, service.requireFile(1L, 2L, 3L, url, request));
            assertSame(file, service.requireFile(1L, 2L, -1L, url, request));
            version.setLifecycleStatus("PENDING_APPROVAL");
            assertThrows(ServiceException.class, () -> service.requireFile(1L, 2L, -1L, url, request));
            assertThrows(ServiceException.class, () -> service.requireFile(1L, 2L, 3L, url, request));
        }
    }

    @Test void bindingRequiresAnOwnedSystemUploadOfSupportedSizeAndFormat() {
        file.setCreator("9");
        file.setSize(2048L);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9L);
            service.requireOwnUpload(url);
            assertThrows(ServiceException.class, () -> service.requireOwnUpload("https://other.example" + url));
            file.setCreator("8");
            assertThrows(ServiceException.class, () -> service.requireOwnUpload(url));
            file.setCreator("9");
            file.setSize(5L * 1024 * 1024);
            assertThrows(ServiceException.class, () -> service.requireOwnUpload(url));
        }
    }

    @Test void cannotReadWordSourceThroughInlinePreview() {
        assertThrows(ServiceException.class, () -> service.previewContent(file));
        verifyNoInteractions(storage);
    }

    @Test void unrelatedUploadIsDenied() {
        node.setSopFileUrl(null);
        file.setCreator("8");
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9L);
            assertThrows(ServiceException.class, () -> service.requireFile(1L, 2L, 3L, url, request));
        }
        verifyNoInteractions(storage, preview);
    }

    @Test void differentProcessAndExternalAddressAreDenied() {
        assertThrows(ServiceException.class, () -> service.requireFile(1L, 2L, 99L, url, request));
        assertThrows(ServiceException.class, () -> service.requireFile(1L, 2L, 3L, "https://example.test/SOP.doc", request));
        verifyNoInteractions(storage, preview);
    }

    @Test void missingContentFailsInsteadOfReturningEmptySuccess() throws Exception {
        when(storage.getFileContent(28L, file.getPath())).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.content(file));
    }

    @Test void metadataUsesTheResolvedFileAndExistingOfficePreviewService() {
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(9L);
            service.metadata(1L, 2L, 3L, url, request);
            verify(preview).getPreviewMetadata(eq(9L), eq(4L), any());
        }
    }
}
