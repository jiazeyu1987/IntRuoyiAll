package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.*;
import cn.iocoder.yudao.module.dcc.enums.*;
import cn.iocoder.yudao.module.dcc.service.download.*;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.access.*;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.lang.reflect.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class DccAttachmentDownloadTest {
    DccControlledFileQueryServiceImpl service;DccControlledFileDO file;
    DccControlledFileAttachmentService attachments;FileService storage;FileMapper files;
    final DccRequestAuditContext audit=new DccRequestAuditContext("127.0.0.1", "unit-test", "request");
    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);TenantContextHolder.setIgnore(false);service=new DccControlledFileQueryServiceImpl();
        var login=new cn.iocoder.yudao.framework.security.core.LoginUser();login.setId(99L);login.setTenantId(1L);login.setUserType(2);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(login,null,List.of()));
        for(var f:service.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&f.getAnnotation(Resource.class)!=null)
            ReflectionTestUtils.setField(service,f.getName(),mock(f.getType()));
        ReflectionTestUtils.setField(service,"downloadPolicyService",new DccDownloadPolicyService());
        file=DccControlledFileDO.builder().id(20L).tenantId(1L).masterId(700L).categoryId(2L).directoryId(3L).dccProjectCodeId(4L).fileTypeTaxonomyId(66L).requesterId(77L)
                .publishedFileId(44L).versionNo("A/1").fileNumber("TASK-ATTACHMENT").status("ACTIVE")
                .controlledTime(java.time.LocalDateTime.of(2026,10,18,16,0)).activatedTime(java.time.LocalDateTime.of(2026,10,18,16,0)).build();
        DccControlledFileMapper controlled=port("controlledFileMapper");when(controlled.selectById(20L)).thenReturn(file);
        DccControlledFileAssignmentScopeService assignment=port("assignmentScopeService");
        when(assignment.isWithinAssignedFileScope(99L,20L)).thenReturn(true);
        DccProjectAccessService project=port("projectAccessService");when(project.listReadableProjectIds(99L)).thenReturn(List.of(4L));
        DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");when(permissions.hasCategoryPermission(2L,99L,DccFileCategoryPermissionActionEnum.DOWNLOAD)).thenReturn(true);
        when(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.DOWNLOAD)).thenReturn(true);
        when(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.VIEW)).thenReturn(true);
        var rolePermissions=(cn.iocoder.yudao.module.system.api.permission.PermissionApi)port("permissionApi");
        when(rolePermissions.hasAnyPermissions(99L,"dcc:controlled-file:download")).thenReturn(true);
        DccDirectoryAccessPermissionService directory=port("directoryAccessPermissionService");when(directory.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.DOWNLOAD)).thenReturn(Set.of(3L));
        when(directory.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of(3L));
        var users=(cn.iocoder.yudao.module.system.api.user.AdminUserApi)port("adminUserApi");
        when(users.getUser(99L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(99L).setTenantId(1L).setStatus(0));
        DccControlledFileViewMatrixAccessService matrix=port("viewMatrixAccessService");when(matrix.canAccessCurrentViewMatrix(99L,file)).thenReturn(true);
        DccControlledFileMasterMapper masters=port("controlledFileMasterMapper");
        when(masters.selectById(700L)).thenReturn(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO.builder().id(700L).tenantId(1L)
                .dccProjectCodeId(4L).categoryId(2L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("TASK-ATTACHMENT").currentActiveControlledFileId(20L).build());
        var guard=new DccControlledFileDetailAuthorizationGuard();
        for(var f:guard.getClass().getDeclaredFields())if(f.getAnnotation(Resource.class)!=null)ReflectionTestUtils.setField(guard,f.getName(),mock(f.getType()));
        ReflectionTestUtils.setField(guard,"assignmentScopeService",assignment);ReflectionTestUtils.setField(guard,"directoryAccessPermissionService",directory);
        ReflectionTestUtils.setField(guard,"projectAccessService",project);ReflectionTestUtils.setField(guard,"permissionSupport",permissions);
        ReflectionTestUtils.setField(guard,"viewMatrixAccessService",matrix);ReflectionTestUtils.setField(guard,"adminUserApi",users);ReflectionTestUtils.setField(guard,"masterMapper",masters);
        ReflectionTestUtils.setField(service,"detailAuthorizationGuard",guard);
        attachments=port("attachmentService");when(attachments.getAttachment(20L,700L)).thenReturn(new DccControlledFileAttachmentBinary(700L,111L,"notes.json","application/json",11L));
        files=port("fileMapper");when(files.selectById(111L)).thenReturn(FileDO.builder().id(111L).configId(1L).path("task/notes.json").name("notes.json").type("application/json").size(11L).build());
        storage=port("fileService");when(storage.getFileContent(1L,"task/notes.json")).thenReturn("{\"ok\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        BusinessFileAccessService business=port("businessFileAccessService");when(business.assertAllowed(any())).thenReturn(Optional.of(new BusinessFileAccessReference("dcc","DCC_CONTROLLED_FILE",20L,"A/1",1L,null)));
        DccControlledFileAccessEventMapper events=port("accessEventMapper");doAnswer(c->{c.getArgument(0,DccControlledFileAccessEventDO.class).setId(800L);return 1;}).when(events).insert(any(DccControlledFileAccessEventDO.class));
        DccControlledFileDownloadRecordMapper downloads=port("downloadRecordMapper");doAnswer(c->{c.getArgument(0,DccControlledFileDownloadRecordDO.class).setId(900L);return 1;}).when(downloads).insert(any(DccControlledFileDownloadRecordDO.class));when(downloads.update(isNull(),any())).thenReturn(1);when(downloads.updateById(any(DccControlledFileDownloadRecordDO.class))).thenReturn(1);
        DccControlledFileAccessLogMapper logs=port("accessLogMapper");when(logs.insert(any(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileAccessLogDO.class))).thenReturn(1);
        PlatformTransactionManager transactions=port("transactionManager");when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }
    @AfterEach void clear(){org.springframework.security.core.context.SecurityContextHolder.clearContext();TenantContextHolder.clear();}
    @SuppressWarnings("unchecked") <T>T port(String name){return (T)ReflectionTestUtils.getField(service,name);}
    DccDownloadFileBinary download(Boolean confirmed) throws Throwable {
        try{return (DccDownloadFileBinary)service.getClass().getMethod("readAttachmentDownloadFile",Long.class,Long.class,Long.class,Boolean.class,String.class,DccRequestAuditContext.class)
                .invoke(service,99L,20L,700L,confirmed,"attachment-request",audit);}catch(InvocationTargetException e){throw e.getCause();}
    }
    private DccControlledFileCategoryPermissionSupport useFormalLeaderPermissions() {
        var permissions = new DccControlledFileCategoryPermissionSupport();
        for (var field : permissions.getClass().getDeclaredFields())
            if (field.getAnnotation(Resource.class) != null)
                ReflectionTestUtils.setField(permissions, field.getName(), mock(field.getType()));
        var projects = (cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper)
                ReflectionTestUtils.getField(permissions, "projectMapper");
        var project = new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO();
        project.setId(4L); project.setTenantId(1L); project.setStatus("ENABLE"); project.setProjectLeaderUserId(99L);
        when(projects.selectById(4L)).thenReturn(project);
        DccProjectAccessService access = port("projectAccessService");
        when(access.hasProjectOwner(99L, 4L)).thenReturn(true);
        ReflectionTestUtils.setField(permissions, "projectAccessService", access);
        ReflectionTestUtils.setField(service, "permissionSupport", permissions);
        ReflectionTestUtils.setField((Object) port("detailAuthorizationGuard"), "permissionSupport", permissions);
        DccControlledFileViewMatrixAccessService matrix = port("viewMatrixAccessService");
        when(matrix.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);
        return permissions;
    }

    @Test void formalLeaderDownloadsAttachmentWithoutAnyCategoryEditOrViewGrant() throws Throwable {
        var permissions = useFormalLeaderPermissions();
        assertFalse(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.EDIT));
        assertEquals("notes.json", download(true).fileName());
        verify(storage).getFileContent(1L,"task/notes.json");
    }

    @Test void formalLeaderDownloadsBodyAndRevocationStopsFurtherDownloads() throws Exception {
        useFormalLeaderPermissions();
        file.setPublishedFileId(111L);
        assertEquals("notes.json", service.readDownloadFile(99L,20L,true,"leader-body",audit).fileName());
        DccProjectAccessService access = port("projectAccessService");
        when(access.hasProjectOwner(99L,4L)).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.readDownloadFile(99L,20L,true,"leader-revoked",audit));
        verify(storage, times(1)).getFileContent(1L,"task/notes.json");
    }
    @Test void downloadsActualAttachmentWithNameHashAndAuditRatherThanTheMainPublishedBody() throws Throwable {
        var result=download(true);assertEquals("notes.json",result.fileName());assertEquals("application/json",result.contentType());
        assertEquals("{\"ok\":true}",new String(result.bytes(),java.nio.charset.StandardCharsets.UTF_8));assertEquals("attachment-request",result.downloadRequestId());assertEquals(64,result.plainSha256().length());
        verify(files,never()).selectById(44L);verify(storage).getFileContent(1L,"task/notes.json");
    }
    @Test void revokedPermissionAndUnconfirmedWarningNeverReadAttachmentBytes() {
        DccProjectAccessService projects=port("projectAccessService");when(projects.listReadableProjectIds(99L)).thenReturn(List.of());
        DccDirectoryAccessPermissionService directory=port("directoryAccessPermissionService");
        when(directory.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        DccControlledFileViewMatrixAccessService matrix=port("viewMatrixAccessService");when(matrix.canAccessCurrentViewMatrix(99L,file)).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(false));verifyNoInteractions(storage);
    }

    @Test void attachmentDownloadRequiresItsRolePermissionEvenWhenFileIsReadable() {
        var rolePermissions=(cn.iocoder.yudao.module.system.api.permission.PermissionApi)port("permissionApi");
        when(rolePermissions.hasAnyPermissions(99L,"dcc:controlled-file:download")).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));
        verifyNoInteractions(storage);
    }
    @Test void foreignTenantOrForeignAttachmentIsRejectedBeforeStorageRead() {
        file.setTenantId(2L);assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));file.setTenantId(1L);
        when(attachments.getAttachment(20L,700L)).thenThrow(new IllegalArgumentException("foreign attachment"));assertThrows(IllegalArgumentException.class,()->download(true));verifyNoInteractions(storage);
    }
    @Test void downloadAuditIdentifiesAttachmentAndSnapshotVersion() throws Throwable {
        download(true);
        DccControlledFileAccessEventMapper events=port("accessEventMapper");
        var event=org.mockito.ArgumentCaptor.forClass(DccControlledFileAccessEventDO.class);verify(events).insert(event.capture());
        assertEquals("ATTACHMENT_DOWNLOAD:700",event.getValue().getPurpose());assertEquals(20L,event.getValue().getControlledFileId());assertEquals("A/1",event.getValue().getFileVersionNo());
        DccControlledFileDownloadRecordMapper downloads=port("downloadRecordMapper");
        var record=org.mockito.ArgumentCaptor.forClass(DccControlledFileDownloadRecordDO.class);verify(downloads).insert(record.capture());assertEquals(event.getValue().getId(),record.getValue().getAccessEventId());
    }
    @Test void archivedAttachmentRequiresArchiveAccessWithoutObsoletePermission() throws Throwable {
        file.setStatus("OBSOLETE");file.setSupersededByFileId(21L);DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");
        DccControlledFileMasterMapper masters=port("controlledFileMasterMapper");
        when(masters.selectById(700L)).thenReturn(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO.builder().id(700L).tenantId(1L)
                .dccProjectCodeId(4L).categoryId(2L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("TASK-ATTACHMENT").currentActiveControlledFileId(21L).latestControlledFileId(21L).build());
        var current=DccControlledFileDO.builder().id(21L).tenantId(1L).masterId(700L).categoryId(2L).directoryId(3L).dccProjectCodeId(4L).fileTypeTaxonomyId(66L)
                .requesterId(77L).publishedFileId(45L).versionNo("B/1").fileNumber("TASK-ATTACHMENT").status("ACTIVE")
                .controlledTime(java.time.LocalDateTime.of(2026,10,18,18,0)).activatedTime(java.time.LocalDateTime.of(2026,10,18,18,0)).build();
        current.setRevisionSourceControlledFileId(20L);
        DccControlledFileMapper controlled=port("controlledFileMapper");when(controlled.selectById(21L)).thenReturn(current);when(controlled.selectListByMasterId(700L)).thenReturn(List.of(file,current));
        assertFalse(permissions.hasCategoryPermission(2L,99L,DccFileCategoryPermissionActionEnum.OBSOLETE));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));
        verifyNoInteractions(storage);
        DccArchiveAccessService archive=port("archiveAccess");
        when(archive.canRead(99L,file)).thenReturn(true);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));
        verifyNoInteractions(storage);
        when(archive.canDownload(99L,file,700L)).thenReturn(true);
        var result=download(true);assertEquals("notes.json",result.fileName());assertArrayEquals("{\"ok\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8),result.bytes());
    }
    @Test void pendingStateNeverReturnsAttachment() {
        file.setStatus("CONTROLLED_PENDING_EFFECTIVE");assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->download(true));
        verifyNoInteractions(storage);
    }
    @Test void businessStorageDenialNeverReturnsAttachment() {
        file.setStatus("ACTIVE");BusinessFileAccessService business=port("businessFileAccessService");when(business.assertAllowed(any())).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class,()->download(true));verifyNoInteractions(storage);
    }

    @Test void qmsFolderRecipientCanReadDailyBodyAndOriginalOnlyUntilRevoked() throws Exception {
        file.setOriginalFileId(111L);
        DccProjectAccessService projects = port("projectAccessService");
        when(projects.listReadableProjectIds(99L)).thenReturn(List.of());
        DccControlledFileCategoryPermissionSupport permissions = port("permissionSupport");
        when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(true);
        when(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.DOWNLOAD)).thenReturn(false);
        var grants = (cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService) port("qmsFolderAccess");
        when(grants.canRead(99L,file)).thenReturn(true);
        DccControlledFileDetailAuthorizationGuard guard = port("detailAuthorizationGuard");
        ReflectionTestUtils.setField(guard,"qmsFolderAccess",grants);
        var daily = DccControlledFileBodyReadContext.daily(20L);
        assertTrue(guard.requirePreviewBodyRead(99L,file,daily));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> guard.requireBodyRead(99L,file,daily));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.readOriginalDownloadFile(99L,20L,false,"no-confirmation",audit));
        BusinessFileAccessService gate = port("businessFileAccessService");
        when(gate.assertAllowed(any())).thenAnswer(call -> {
            BusinessFileAccessRequest request = call.getArgument(0);
            assertEquals(111L,request.fileId());
            service.assertBusinessFileAccess(99L,20L,request.operation(),audit);
            return Optional.of(request.claim());
        });
        var bytes = service.readOriginalDownloadFile(99L,20L,true,"folder-original",audit);
        assertEquals("notes.json",bytes.fileName());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.assertBusinessFileAccess(99L,20L,BusinessFileAccessOperation.DOWNLOAD,audit));
        when(grants.canRead(99L,file)).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.readOriginalDownloadFile(99L,20L,true,"after-revoke",audit));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> guard.requirePreviewBodyRead(99L,file,daily));
        verify(storage,times(1)).getFileContent(1L,"task/notes.json");
    }
    @Test void libraryOriginalUsesSavedOriginalWithoutEditableOrPublishedSubstitutionAndKeepsAudit() {
        file.setOriginalFileId(111L); file.setEditableFileId(null); file.setPublishedFileId(null);
        BusinessFileAccessService gate=port("businessFileAccessService");
        when(gate.assertAllowed(any())).thenAnswer(call -> {
            BusinessFileAccessRequest request=call.getArgument(0);
            assertEquals(111L,request.fileId());
            assertEquals(new BusinessFileAccessReference("dcc","DCC_CONTROLLED_FILE",20L,"A/1",1L,null),request.claim());
            service.assertBusinessFileAccess(99L,20L,request.operation(),audit);
            return Optional.of(request.claim());
        });
        DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");
        when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(true);
        var binary=service.readOriginalDownloadFile(99L,20L,true,"original-request",audit);
        assertEquals("notes.json",binary.fileName());
        assertEquals("{\"ok\":true}",new String(binary.bytes(),java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("original-request",binary.downloadRequestId());assertEquals(64,binary.plainSha256().length());
        verify(files).selectById(111L);verify(files,never()).selectById(44L);
        DccControlledFileDownloadRecordMapper downloads=port("downloadRecordMapper");
        verify(downloads).insert(any(DccControlledFileDownloadRecordDO.class));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void originalGateRejectsChangedObjectOrVersionAndClearsScopeAfterDenial(boolean changeObject) {
        file.setOriginalFileId(111L);
        file.setPublishedFileId(null);
        DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");
        when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(true);
        BusinessFileAccessService gate=port("businessFileAccessService");
        when(gate.assertAllowed(any())).thenAnswer(call -> {
            BusinessFileAccessRequest request=call.getArgument(0);
            if (changeObject) file.setId(21L); else file.setVersionNo("A/2");
            service.assertBusinessFileAccess(request.userId(),request.claim().businessId(),request.operation(),audit);
            throw new AssertionError("changed formal object or version was accepted");
        });
        var denied=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.readOriginalDownloadFile(99L,20L,true,"changed-original",audit));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED.getCode(),denied.getCode());
        verify(gate).assertAllowed(any());
        file.setId(20L);
        file.setVersionNo("A/1");
        // A leaked original scope would authorize the restored original despite the absent published file.
        var ordinary=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.assertBusinessFileAccess(99L,20L,BusinessFileAccessOperation.DOWNLOAD,audit));
        assertEquals(denied.getCode(),ordinary.getCode());
        verifyNoInteractions(storage);
    }
    @Test void libraryOriginalRejectsMissingOriginalInsteadOfDownloadingPublishedOrEditableCopy() {
        file.setOriginalFileId(null);file.setEditableFileId(111L);
        DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");
        when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(true);
        var error=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.readOriginalDownloadFile(99L,20L,true,"original-request",audit));
        assertEquals("该受控版本未保存原件，无法下载原件",error.getMessage());verifyNoInteractions(storage);
    }
    @Test void libraryOriginalRejectsViewerForeignTenantNonActiveAndProjectFilesBeforeStorage() {
        file.setOriginalFileId(111L);
        DccControlledFileCategoryPermissionSupport permissions=port("permissionSupport");
        when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(true);
        when(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.DOWNLOAD)).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.readOriginalDownloadFile(99L,20L,true,"original-request",audit));
        when(permissions.hasFilePermission(file,99L,DccFileCategoryPermissionActionEnum.DOWNLOAD)).thenReturn(true);
        file.setTenantId(2L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.readOriginalDownloadFile(99L,20L,true,"original-request",audit));
        file.setTenantId(1L);file.setStatus("OBSOLETE");
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.readOriginalDownloadFile(99L,20L,true,"original-request",audit));
        file.setStatus("ACTIVE");when(permissions.isLibrary(file.getDccProjectCodeId())).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.readOriginalDownloadFile(99L,20L,true,"original-request",audit));
        verifyNoInteractions(storage);
    }
}
