package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.FileUploadSecurityPolicy;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesVersionFileServiceTest {
    private final FileService files = mock(FileService.class);
    private final SecurityFrameworkService security = mock(SecurityFrameworkService.class);
    private final MesRouteSopLibraryService library = mock(MesRouteSopLibraryService.class);
    private final MesProRouteVersionMapper routes = mock(MesProRouteVersionMapper.class);
    private final MesProRouteVersionSnapshotResolver resolver = mock(MesProRouteVersionSnapshotResolver.class);
    private final MesQaInspectionRegulationMapper regulations = mock(MesQaInspectionRegulationMapper.class);
    private final MesQaInspectionRegulationVersionMapper versions = mock(MesQaInspectionRegulationVersionMapper.class);
    private final MesVersionFileService service = new MesVersionFileService(files, new FileUploadSecurityPolicy(),
            security, library, routes, resolver, regulations, versions);

    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void submittedInspectionOpensOnlyTheOriginalFormalTenantFile() {
        TenantContextHolder.setTenantId(4L);
        var retired = qa(1L, "RETIRED", "10");
        var published = qa(2L, "PUBLISHED", "20");
        var draft = qa(3L, "DRAFT", "30");
        var unbound = qa(4L, "PUBLISHED", "");
        var ids = List.of(1L, 2L, 3L, 4L);
        when(versions.selectBatchIds(ids)).thenReturn(List.of(retired, published, draft, unbound));
        assertEquals(java.util.Map.of(1L, "10", 2L, "20"), service.inspectionFileIds(ids));
        when(versions.selectById(1L)).thenReturn(retired);
        when(versions.selectById(2L)).thenReturn(published);
        when(versions.selectById(3L)).thenReturn(draft);
        when(versions.selectById(4L)).thenReturn(unbound);
        var regulation = MesQaInspectionRegulationDO.builder().id(6L).ownerModule("MES_QA").currentVersionId(2L).build();
        when(regulations.selectById(6L)).thenReturn(regulation);
        var original = FileDO.builder().id(10L).path("mes/edhr-document/4/inspection/old.pdf").build();
        when(files.getFile(10L)).thenReturn(original);
        assertSame(original, service.readSubmittedInspection(6L, 1L));
        assertThrows(AccessDeniedException.class, () -> service.readSubmittedInspection(7L, 1L));
        assertThrows(AccessDeniedException.class, () -> service.readSubmittedInspection(6L, 3L));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.readSubmittedInspection(6L, 4L));
        verify(files, never()).getFile(20L);
        regulation.setOwnerModule("MES_QA_COMMON");
        assertThrows(AccessDeniedException.class, () -> service.readSubmittedInspection(6L, 1L));
        var common = FileDO.builder().id(20L).path("mes/edhr-document/4/common/pack.docx").build();
        when(files.getFile(20L)).thenReturn(common);
        assertSame(common, service.readSubmittedInspection(6L, 2L));
        TenantContextHolder.setTenantId(5L);
        assertThrows(AccessDeniedException.class, () -> service.readSubmittedInspection(6L, 2L));
    }

    @Test void uploadAcceptsNonPreviewableFormatAndKeepsTenantAndKindSeparate() throws Exception {
        TenantContextHolder.setTenantId(4L);
        var upload = new org.springframework.mock.web.MockMultipartFile(
                "file", "检验规程.custom", "application/octet-stream", new byte[]{1, 2, 3});
        assertThrows(AccessDeniedException.class, () -> service.upload("inspection", upload));
        when(security.hasPermission("mes:qc-template:update")).thenReturn(true);
        when(files.createFileAndReturnId(eq(upload.getBytes()), eq("检验规程.custom"),
                startsWith("mes/edhr-document/4/inspection/"), eq(upload.getContentType()))).thenReturn(90L);
        when(files.getFile(90L)).thenReturn(FileDO.builder().id(90L).name("检验规程.custom").build());
        assertEquals(new MesVersionFile("90", "检验规程.custom"), service.upload("inspection", upload));
    }

    @Test void sameNameReplacementUsesNewIdentityAndOriginalServerName() {
        TenantContextHolder.setTenantId(4L);
        var old = new MesVersionFile("7", "表格.xlsx");
        var uploaded = FileDO.builder().id(9L).path("mes/edhr-document/4/record/key/a.xlsx").name("表格.xlsx").build();
        uploaded.setCreator("5");
        when(files.getFile(9L)).thenReturn(uploaded);
        when(security.hasPermission("mes:pro-route:update")).thenReturn(true);
        when(security.hasPermission("mes:qc-template:update")).thenReturn(true);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(5L);
            var replacement = service.bind("record", new MesVersionFile("9", "renamed"), old);
            assertEquals("表格.xlsx", replacement.getName());
            assertEquals("9", replacement.getFileId());
            assertEquals("7", old.getFileId());
            assertSame(old, service.bind("record", new MesVersionFile("7", "renamed"), old));
            assertEquals("", service.bind("record", new MesVersionFile("", null), old).getFileId());
            assertThrows(AccessDeniedException.class, () -> service.bind("common", replacement, old));
            TenantContextHolder.setTenantId(6L);
            assertThrows(AccessDeniedException.class, () -> service.bind("record", replacement, old));
        }
    }

    @Test void commonFileIsReadableOnlyFromItsBusinessVersionWithDownloadPermission() {
        TenantContextHolder.setTenantId(4L);
        var file = FileDO.builder().id(9L).path("mes/edhr-document/4/common/key/test.ods").build();
        when(files.getFile(9L)).thenReturn(file);
        when(versions.selectById(2L)).thenReturn(qa(2L, "PUBLISHED", "9"));
        when(regulations.selectById(6L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(6L).ownerModule("MES_QA_COMMON").build());
        when(security.hasPermission("mes:qc-template:query")).thenReturn(true);
        assertSame(file, service.read("common", 2L, "9", null, false));
        assertThrows(AccessDeniedException.class, () -> service.read("common", 2L, "9", null, true));
        when(security.hasPermission("dcc:controlled-file:download-read-only")).thenReturn(true);
        assertSame(file, service.read("common", 2L, "9", null, true));
        assertThrows(AccessDeniedException.class, () -> service.read("common", 2L, "9", 8L, true));
        assertThrows(AccessDeniedException.class, () -> service.read("common", 2L, "8", null, true));
        assertThrows(AccessDeniedException.class, () -> service.read("inspection", 2L, "9", null, false));
    }

    @Test void browseFiltersDraftsAndSeparatesHistory() {
        when(library.scope(8L, null)).thenReturn(List.of(4L));
        var active = MesProRouteVersionDO.builder().id(11L).versionNo("V2")
                .routeSnapshotJson("{\"configSnapshots\":{\"productionRecord\":{\"fileId\":\"33\",\"name\":\"A.csv\"}}}").build();
        when(routes.selectSopVersions(List.of(4L), false)).thenReturn(List.of(active));
        when(resolver.resolveSopCatalogSnapshot(active)).thenReturn(Optional.of(new com.alibaba.fastjson.JSONObject()));
        when(regulations.selectByDccProjectCodeId(8L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(6L).currentVersionId(2L).build());
        when(versions.selectListByRegulationId(6L)).thenReturn(List.of(
                qa(1L, "RETIRED", "10"), qa(2L, "PUBLISHED", "20"), qa(3L, "DRAFT", "30")));
        assertEquals(List.of("33","20"), service.list(8L, false).stream().map(r -> r.file().getFileId()).toList());
        assertEquals(List.of("10"), service.list(8L, true).stream().map(r -> r.file().getFileId()).toList());
        when(versions.selectById(3L)).thenReturn(qa(3L, "DRAFT", "30"));
        assertThrows(AccessDeniedException.class, () -> service.read("inspection", 3L, "30", 8L, false));
        assertThrows(AccessDeniedException.class, () -> service.read("common", 1L, "10", 8L, false));
        assertThrows(AccessDeniedException.class, () -> service.read("record", 11L, "33", 8L, true));
        verifyNoInteractions(files);
    }

    private static MesQaInspectionRegulationVersionDO qa(Long id, String status, String fileId) {
        return MesQaInspectionRegulationVersionDO.builder().id(id).regulationId(6L).versionNo("V" + id)
                .lifecycleStatus(status).snapshotJson("{\"regulationFile\":{\"fileId\":\"" + fileId + "\"}}").build();
    }
}
