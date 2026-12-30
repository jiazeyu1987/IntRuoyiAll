package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileTemporaryFileMapper;
import cn.iocoder.yudao.module.dcc.service.audit.DccControlledFileAccessAuditService;
import cn.iocoder.yudao.module.dcc.service.category.*;
import cn.iocoder.yudao.module.dcc.service.file.access.DccBusinessFileAccessProvider;
import cn.iocoder.yudao.module.dcc.service.upload.*;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentLifecycleCoreService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@org.springframework.context.annotation.Import(DccControlledFileNameClaimService.class)
class DccControlledFileHistoricalImportTransactionTest extends BaseDbUnitTest {
    @Resource DccControlledFileNameClaimService names;
    @Resource DataSource dataSource;
    @Resource PlatformTransactionManager transactions;
    @Resource DccControlledFileMapper files;
    @Resource DccControlledFileMasterMapper masters;
    @Resource FileMapper fileMapper;
    @Resource DccControlledFileNameClaimMapper claims;
    @Resource DccControlledFileObsoleteAuditMapper obsoleteAudit;
    @Resource cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFilePlacementMapper placements;
    @Resource DccControlledFileAttachmentMapper attachments;
    private final DccOfflineRevisionService revisions = new DccOfflineRevisionService();
    private final cn.iocoder.yudao.module.system.api.user.AdminUserApi users = mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
    @Resource DccControlledFileTemporaryFileMapper temporaryFiles;
    private DccControlledFileHistoricalImportService service;
    private DccOnlyOfficeConversionClient conversionClient;
    private ControlledContentLifecycleCoreService platform;
    private FileService storage;
    private DccControlledFileUploadServiceImpl preview;
    private DccControlledFileHistoricalImportReqVO request;
    private org.springframework.jdbc.core.JdbcTemplate jdbc;
    private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService relationAudit;
    private final byte[] original="controlled Word source".getBytes(StandardCharsets.UTF_8);

    @BeforeEach void setup() throws Exception {
        try(var connection=dataSource.getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"));
        }
        TenantContextHolder.setTenantId(1L);
        jdbc=new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM infra_file");
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_current_file_relation_set(tenant_id BIGINT,source_master_id BIGINT,controlled_file_id BIGINT,row_version BIGINT DEFAULT 0,PRIMARY KEY(tenant_id,source_master_id))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_current_file_relation(tenant_id BIGINT,source_master_id BIGINT,related_master_id BIGINT)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS import_relation_test_audit(operation VARCHAR(64))");
        for(var table:List.of("dcc_current_file_relation_set","dcc_current_file_relation","import_relation_test_audit"))jdbc.update("DELETE FROM "+table);
        storage=mock(FileService.class);var sequence=new AtomicLong(500L);
        when(storage.createFileAndReturnId(any(),anyString(),anyString(),any())).thenAnswer(call->{
            long id=sequence.getAndIncrement();
            fileMapper.insert(FileDO.builder().id(id).configId(1L).path("import/"+id).name(call.getArgument(1))
                    .type(call.getArgument(3)).size((long)((byte[])call.getArgument(0)).length).build());return id;
        });
        when(storage.getFileContent(eq(1L),eq("import/500"))).thenReturn(original);
        doAnswer(call->{fileMapper.deleteById((Long)call.getArgument(0));return null;}).when(storage).deleteFile(anyLong());
        var tickets=new DccUploadTicketServiceImpl();
        wire(tickets,"temporaryFileMapper",temporaryFiles,"fileMapper",fileMapper,"fileService",storage);
        var query=mock(DccControlledFileQueryService.class);
        when(query.identifyControlledFileScope(anyLong())).thenAnswer(c->new DccControlledFileScope(c.getArgument(0),List.of()));
        var provider=new DccBusinessFileAccessProvider(query,files,temporaryFiles,mock(DccControlledFileAccessAuditService.class));
        var access=new BusinessFileAccessService(List.of(provider));
        var properties=new DccOnlyOfficePreviewProperties();properties.setBaseUrl("http://office.test");
        properties.setPublicFileBaseUrl("http://backend.test");properties.setJwtSecret("isolated-import-test-secret");
        var tokens=new DccOnlyOfficePreviewTokenService();wire(tokens,"properties",properties);
        var converter=new DccOnlyOfficeDocumentPdfConversionService();conversionClient=mock(DccOnlyOfficeConversionClient.class);
        wire(converter,"onlyOfficePreviewProperties",properties,"onlyOfficePreviewTokenService",tokens,
                "onlyOfficeConversionClient",conversionClient,"businessFileAccessService",access);
        preview=new DccControlledFileUploadServiceImpl();
        wire(preview,"onlyOfficePreviewProperties",properties,"onlyOfficePreviewTokenService",tokens,
                "businessFileAccessService",access,"fileMapper",fileMapper,"fileService",storage);
        var taxonomy=mock(DccFileTypeTaxonomyAdminService.class);
        when(taxonomy.validateCategoryMapping(30L,20L,true)).thenReturn(new DccFileTypeTaxonomyPath(30L,"DHF","设计","规程",null,null));
        var placement=mock(DccPublicUploadPlacementService.class);
        when(placement.createControlledImport(eq(88L),any(),any(Function.class))).thenAnswer(c->
                ((Function<DccDerivedUploadStorage,Long>)c.getArgument(2)).apply(new DccDerivedUploadStorage(1L,88L,10L,request.getProjectFolderId(),20L,1L,2L,3L,false)));
        var ownership=mock(DccControlledFileSourceOwnershipService.class);
        when(ownership.rollbackCleanup(any())).thenReturn(()->{});
        doAnswer(call->{
            var source=call.<DccControlledFilePreparedSource>getArgument(1);
            jdbc.update("INSERT INTO dcc_controlled_file_source_ownership(controlled_file_id,source_file_id,origin_source_file_id,source_sha256,ownership_type,claimed_by,claimed_time,tenant_id,deleted) VALUES(?,?,?,?,?,?,CURRENT_TIMESTAMP,1,0)",
                    call.<Long>getArgument(0),source.sourceFileId(),source.originSourceFileId(),source.sourceSha256(),call.<String>getArgument(3),call.<Long>getArgument(2));
            return null;
        }).when(ownership).claimSubmissionSource(anyLong(),any(),anyLong(),anyString());
        relationAudit=mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class);
        doAnswer(call->{jdbc.update("INSERT INTO import_relation_test_audit VALUES('controlled-import')");return null;}).when(relationAudit).append(any());
        var relationStore=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStore(jdbc,relationAudit);
        platform=mock(ControlledContentLifecycleCoreService.class);
        var clock=new DccWorkflowDatePolicy();clock.setZoneId("Asia/Shanghai");
        var target=new DccControlledFileHistoricalImportService();
        wire(target,"files",files,"masters",masters,"taxonomy",taxonomy,
                "importPermission",mock(DccControlledFileImportPermissionSupport.class),"placement",placement,
                "names",names,"ownership",ownership,"platform",platform,"relationStore",relationStore,
                "clock",clock,"versions",DccControlledFileVersionPolicy.defaultPolicy(),
                "sizePolicy",mock(DccUploadSizePolicyService.class),
                "fileService",storage,"fileMapper",fileMapper,"converter",converter,"uploadTickets",tickets,"transactionManager",transactions);
        wire(target,"revisions",revisions,"users",users,"attachments",attachments);
        var proxy=new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));
        service=(DccControlledFileHistoricalImportService)proxy.getProxy();
        request=new DccControlledFileHistoricalImportReqVO();request.setDccProjectCodeId(10L);request.setProjectFolderId(11L);
        request.setCategoryId(20L);request.setFileTypeTaxonomyId(30L);request.setFileNumber("IMPORT-TRANSACTION");request.setVersionNo("B/2");
        request.setIdempotencyKey(UUID.randomUUID().toString());
        request.setFile(new MockMultipartFile("file","signed.docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document",original));
    }

    @AfterEach void clear() {TenantContextHolder.clear();}
    private static void wire(Object target,Object... args) {
        for(int i=0;i<args.length;i+=2) ReflectionTestUtils.setField(target,(String)args[i],args[i+1]);
    }
    private Long uploadPdf(String number, String version, String filename) throws Exception {
        request.setIdempotencyKey(UUID.randomUUID().toString());
        request.setFileNumber(number);
        request.setVersionNo(version);
        request.setFile(new MockMultipartFile("file", filename, "application/pdf", "%PDF-1.7\ncontrolled".getBytes(StandardCharsets.UTF_8)));
        return service.create(88L, request).id();
    }

    private final ElectronicSignatureService signatures = mock(ElectronicSignatureService.class);
    private final DccOfflineRevisionSignature signer = new DccOfflineRevisionSignature();

    private Long prepareRevision() throws Exception {
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_controlled_file_attachment(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,controlled_file_id BIGINT,storage_file_id BIGINT,original_file_name VARCHAR(512),content_type VARCHAR(255),file_size BIGINT,file_sha256 VARCHAR(64),sort_no INT,attachment_purpose VARCHAR(32),application_process_instance_id VARCHAR(128),uploaded_by BIGINT,uploaded_username_snapshot VARCHAR(128),uploaded_nickname_snapshot VARCHAR(128),uploaded_at TIMESTAMP,creator VARCHAR(64),create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,updater VARCHAR(64),update_time TIMESTAMP,deleted BIT DEFAULT 0)");
        Long old = uploadPdf("QP-001", "A/0", "source.pdf");
        place(old);
        var project = mock(cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.class);
        when(project.getId()).thenReturn(10L);
        var permissions = mock(DccControlledFileImportPermissionSupport.class);
        when(permissions.requireEditableProject(88L,10L)).thenReturn(project);
        var categories = mock(DccControlledFileCategoryPermissionSupport.class);
        when(categories.hasFilePermission(any(),eq(88L),any())).thenReturn(true);
        var scope = mock(DccControlledFileAssignmentScopeService.class);
        when(scope.isWithinAssignedFileScope(eq(88L),anyLong())).thenReturn(true);
        var retention = new DccObsoleteRetentionService();
        wire(retention,"identities",names);
        var resolver = mock(DccProjectFolderStorageService.class);
        when(resolver.resolveControlledImport(eq(88L),eq(project),any(),eq(20L),eq(30L)))
                .thenReturn(new DccDerivedUploadStorage(1L,88L,10L,12L,20L,2L,2L,4L,false));
        when(signatures.sign(any())).thenAnswer(invocation -> {
            ElectronicSignatureCommand command = invocation.getArgument(0);
            assertEquals("test-signing-credential", command.credential());
            var subject = new SignatureSubjectCommand(88L,command.moduleCode(),command.actionCode(),
                    command.subjectType(),command.subjectId(),command.expectedSubjectVersion(),command.reason());
            var snapshot = signer.loadAndAuthorize(subject);
            assertTrue(snapshot.canonicalContentJson().contains("新版名称"));
            assertFalse(snapshot.canonicalContentJson().contains(command.credential()));
            return new ElectronicSignatureResult(123L,"VALID",java.time.LocalDateTime.now(),null,null,
                    command.expectedSubjectVersion(),"content-hash","evidence-hash","test","test");
        });
        wire(revisions,"signer",signer,"signatures",signatures,"audit",relationAudit,"files",files,"masters",masters,"permissions",permissions,"categories",categories,
                "scope",scope,"placements",placements,"storage",resolver,"claims",claims,"retention",retention,
                "folders",mock(cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderTemplateService.class),
                "adapter",mock(DccControlledContentAdapter.class),"obsoleteAudit",obsoleteAudit,
                "relations",new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStore(jdbc,relationAudit));
        request.setSignaturePassword("test-signing-credential");
        request.setPredecessorId(old);
        request.setOriginalFolderId(11L);
        request.setObsoleteFolderId(12L);
        request.setFileName("新版名称");
        request.setChangeFormIncluded(true);
        return old;
    }

    private void place(Long id) {
        jdbc.update("INSERT INTO dcc_project_file_placement(tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(1,10,11,?,3)",id);
    }

    @Test void revisionSearchChecksProjectAndFilePermissionsAndPlacement() throws Exception {
        Long old = prepareRevision();
        jdbc.update("INSERT INTO dcc_project_code(id,tenant_id,project_name,project_code,status) VALUES(10,1,'Quality','Q1','ENABLE')");
        jdbc.update("INSERT INTO dcc_project_folder(id,tenant_id,project_code_id,parent_id,name,sort_order,active) VALUES(11,1,10,0,'SOP',0,1)");
        var access = mock(cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService.class);
        wire(revisions,"projectAccess",access);
        assertTrue(revisions.search(88L,"QP-001").isEmpty());
        when(access.hasProjectEditorOrOwner(anyLong(),eq(10L))).thenReturn(true);
        assertTrue(revisions.search(89L,"QP-001").isEmpty());
        var hit = revisions.search(88L," qp-00 ").get(0);
        assertEquals(old, hit.source().id());
        assertEquals("PROJECT",hit.libraryScope());
        assertEquals(11L,hit.folderId());
        assertEquals("SOP",hit.folderName());
        assertEquals(old,revisions.search(88L,hit.source().fileName()).get(0).source().id());
        jdbc.update("UPDATE dcc_project_folder SET in_archive=1 WHERE id=11");
        assertTrue(revisions.search(88L,"QP-001").isEmpty());
    }

    @Test void libraryRevisionUsesFilePermissionsButProjectsStillRequireAssignment() throws Exception {
        Long old = prepareRevision();
        var categories = mock(DccControlledFileCategoryPermissionSupport.class);
        var scope = mock(DccControlledFileAssignmentScopeService.class);
        wire(revisions, "categories", categories, "scope", scope);
        when(categories.hasFilePermission(any(), eq(88L), any())).thenReturn(true);
        when(scope.isWithinAssignedFileScope(88L, old)).thenReturn(false);
        assertTrue(revisions.sources(88L, 10L, 11L).isEmpty());

        when(categories.isLibrary(10L)).thenReturn(true);
        assertEquals(old, revisions.sources(88L, 10L, 11L).get(0).id());
        for (var denied : java.util.List.of(
                cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.VIEW,
                cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.EDIT,
                cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.OBSOLETE)) {
            when(categories.hasFilePermission(any(), eq(88L), eq(denied))).thenReturn(false);
            assertTrue(revisions.sources(88L, 10L, 11L).isEmpty(), denied.name());
            when(categories.hasFilePermission(any(), eq(88L), eq(denied))).thenReturn(true);
        }
        Long next = uploadPdf("QP-001", "A/1", "source.pdf");
        assertEquals(next, service.create(88L, request).id());
    }

    @Test void offlineRevisionPreservesOldBodyAndCanRepeatWithChangedIdentity() throws Exception {
        Long old = prepareRevision();
        var before = files.selectById(old);
        assertEquals(old,revisions.sources(88L,10L,11L).get(0).id());
        Long next = uploadPdf("QP-001", "A/1", "source.pdf");
        assertEquals(next,service.create(88L,request).id());
        verify(signatures,times(1)).sign(any());
        verify(relationAudit).append(argThat(command -> "123".equals(command.getSignatureRecordId())
                && "content-hash".equals(command.getSignatureContentHash())));
        assertEquals("OBSOLETE",files.selectById(old).getStatus());
        assertEquals(before.getSourceFileId(),files.selectById(old).getSourceFileId());
        assertEquals(next,files.selectById(old).getSupersededByFileId());
        assertEquals(12L,placements.findFile(old).getProjectFolderId());
        assertTrue(revisions.sources(88L,10L,12L).isEmpty());
        assertEquals(4L,files.selectById(old).getDirectoryId());
        assertEquals("新版名称",files.selectById(next).getFileName());
        assertEquals(old,files.selectById(next).getPredecessorControlledFileId());
        assertTrue(DccApplicationExecutionContractService.isControlledImport(files.selectById(next)));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> uploadPdf("NEW-002","B/0","new.pdf"));
        place(next);
        request.setPredecessorId(next);
        request.setChangeFormIncluded(false);
        request.setChangeForm(new MockMultipartFile("changeForm","form.pdf","application/pdf",original));
        var account = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        account.setId(88L); account.setTenantId(1L); account.setStatus(0);
        account.setNickname("文控"); account.setUsername("dcc");
        when(users.getUser(88L)).thenReturn(account);
        Long last = uploadPdf("NEW-002","B/0","new.pdf");
        assertEquals("CHANGE_FORM",attachments.selectListByControlledFileId(last).get(0).getAttachmentPurpose());
        assertEquals(last,masters.selectById(before.getMasterId()).getCurrentActiveControlledFileId());
        assertEquals(last,jdbc.queryForObject("SELECT controlled_file_id FROM dcc_current_file_relation_set WHERE tenant_id=1",Long.class));
        assertEquals("OBSOLETE",files.selectById(next).getStatus());
    }

    @Test void deletionAfterRevisionRetainsHistoryAndOnlyExactReuploadContinuesTheChain() throws Exception {
        Long old = prepareRevision();
        Long next = uploadPdf("QP-001","A/1","revised.pdf");
        Long master = files.selectById(next).getMasterId();
        files.deleteById(old);
        files.deleteById(next);
        masters.deleteById(master);
        assertFalse(names.releaseDeletedIdentity(1L, master));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_name_claim WHERE master_id=? AND archived_version_id=? AND retain_until IS NOT NULL AND deleted=0",Integer.class,master,old));
        assertNull(claims.lockImportClaim(1L,master));
        request.setSignaturePassword(null);
        request.setPredecessorId(null);
        request.setOriginalFolderId(null);
        request.setObsoleteFolderId(null);
        request.setFileName(null);
        request.setChangeFormIncluded(null);
        request.setProjectFolderId(13L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> uploadPdf("QP-001","A/1","other.pdf"));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> uploadPdf("QP-001","A/0","source.pdf"));
        Long fresh = uploadPdf("QP-001","A/1","revised.pdf");
        assertNotEquals(next,fresh);
        assertEquals(master,files.selectById(fresh).getMasterId());
        assertNull(files.selectById(old));
        assertNull(files.selectById(next));
        assertEquals(fresh,masters.selectById(master).getCurrentActiveControlledFileId());
        assertEquals(fresh,jdbc.queryForObject("SELECT controlled_file_id FROM dcc_current_file_relation_set WHERE source_master_id=?",Long.class,master));
        place(fresh);
        request.setSignaturePassword("test-signing-credential");
        request.setPredecessorId(fresh);
        request.setOriginalFolderId(11L);
        request.setObsoleteFolderId(12L);
        request.setFileName("新版名称");
        request.setChangeFormIncluded(true);
        Long latest = uploadPdf("QP-001","A/2","latest.pdf");
        assertEquals(fresh,files.selectById(latest).getPredecessorControlledFileId());
    }

    @Test void failedOfflineProjectionRollsBackArchiveAndNewVersion() throws Exception {
        Long old = prepareRevision();
        doThrow(new IllegalStateException("projection")).when(platform).projectDccControlledImport(any(),any(),any(),any(),any());
        assertEquals("projection",assertThrows(IllegalStateException.class,
                () -> uploadPdf("QP-001","A/1","source.pdf")).getMessage());
        assertEquals("ACTIVE",files.selectById(old).getStatus());
        assertEquals(11L,placements.findFile(old).getProjectFolderId());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM dcc_controlled_file WHERE deleted=0",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM dcc_controlled_file_name_claim WHERE archived_version_id<>0",Integer.class));
    }

    @Test void missingOrRejectedSignatureCannotRetireTheOriginal() throws Exception {
        Long old = prepareRevision();
        request.setSignaturePassword(null);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> uploadPdf("QP-001", "A/1", "new.pdf"));
        verifyNoInteractions(signatures);
        request.setSignaturePassword("wrong-credential");
        doThrow(new IllegalArgumentException("signature denied")).when(signatures).sign(any());
        assertThrows(IllegalArgumentException.class, () -> uploadPdf("QP-001", "A/1", "new.pdf"));
        assertEquals("ACTIVE",files.selectById(old).getStatus());
        assertEquals(11L,placements.findFile(old).getProjectFolderId());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM dcc_controlled_file WHERE deleted=0",Integer.class));
    }

    @Test void evidenceIsMandatoryForOfflineRevision() {
        request.setSignaturePassword("test-signing-credential");
        request.setPredecessorId(1L);
        request.setFileName("新版");
        request.setOriginalFolderId(2L);
        request.setObsoleteFolderId(3L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> DccOfflineRevisionService.validate(request));
        request.setChangeFormIncluded(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> DccOfflineRevisionService.validate(request));
        request.setChangeForm(new MockMultipartFile("changeForm", new byte[]{1}));
        assertTrue(DccOfflineRevisionService.validate(request));
        request.setChangeFormIncluded(true);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> DccOfflineRevisionService.validate(request));
    }

    @Test void onlyAnExactTripleConflictsAndDeletionReleasesJustThatUpload() throws Exception {
        String name = "INT∕QP（E∕0）2025年质量方针与目标.pdf";
        Long id = uploadPdf(" int ∕ qp ", " e ／ 0 ", name);
        var first = files.selectById(id);
        assertEquals("INT/QP", first.getFileNumber());
        assertEquals("E/0", first.getVersionNo());
        assertEquals(name, first.getSourceOriginalFileName());
        request.setProjectFolderId(12L);
        for (String slash : List.of("/", "∕", "／", "⁄")) {
            var conflict = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> uploadPdf("Int" + slash + "Qp", "E" + slash + "0", name));
            assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_IMPORT_DUPLICATE.getCode(), conflict.getCode());
        }
        Long annual = uploadPdf("INT/QP", "E/0", name.replace("2025", "2026"));
        Long differentNumber = uploadPdf("INT/QP-01", "E/0", name);
        Long differentVersion = uploadPdf("INT/QP", "E/1", name);
        assertEquals(4, files.selectList().size());
        assertEquals(4, masters.selectList().size());
        names.claimExistingVersion(1L, name, 10L, 30L, "INT/QP", first.getMasterId(), id);
        files.deleteById(id);
        masters.deleteById(first.getMasterId());
        assertTrue(names.releaseDeletedIdentity(1L, first.getMasterId()));
        assertNotEquals(id, uploadPdf("INT/QP", "E/0", name));
        for (Long other : List.of(annual, differentNumber, differentVersion)) assertNotNull(files.selectById(other));
        assertEquals(4, jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_name_claim WHERE deleted=0", Integer.class));
    }

    @Test void ordinaryNewApplicationsStillRejectAnImportedBasename() throws Exception {
        String name = "shared.pdf";
        uploadPdf("INT/QM", "E/0", name);
        uploadPdf("INT/QP", "E/0", name);
        var ordinary = cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO.builder()
                .tenantId(1L).categoryId(20L).directoryId(3L).fileName(name).fileNumber("INT/NEW")
                .normalizedFileNumber("INT/NEW").dccProjectCodeId(10L).fileTypeTaxonomyLeafId(30L)
                .status("ACTIVE_CHAIN").build();
        masters.insert(ordinary);
        var error = cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NAME_EXISTS;
        var preflight = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> names.preflightNewSourceName(88L, 20L, 10L, 30L, name, "session", "hash"));
        assertEquals(error.getCode(), preflight.getCode());
        var submit = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> names.claimIdentity(1L, name, 10L, 30L, "INT/NEW", ordinary.getId()));
        assertEquals(error.getCode(), submit.getCode());
    }

    @Test void oldNonCanonicalNumberStillMatchesWithoutRewritingExistingRows() throws Exception {
        Long id = uploadPdf("INT/QP", "E/0", "old.pdf");
        jdbc.update("UPDATE dcc_controlled_file SET file_number=? WHERE id=?", "int ∕ qp", id);
        jdbc.update("UPDATE dcc_controlled_file_master SET import_variant='', normalized_file_number=? WHERE id=?",
                "int ∕ qp", files.selectById(id).getMasterId());
        var conflict = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> uploadPdf("INT/QP", "E/0", "old.pdf"));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_IMPORT_DUPLICATE.getCode(), conflict.getCode());
        assertEquals("int ∕ qp", files.selectById(id).getFileNumber());
        assertNotNull(uploadPdf("INT/QP", "E/0", "new.pdf"));
    }

    private void allowRealCallback() {
        when(conversionClient.convertToPdf(any())).thenAnswer(call->{
            DccOnlyOfficeConversionCommand command=call.getArgument(0);
            String token=command.documentUrl().substring(command.documentUrl().indexOf("?token=")+7);
            // A real Office fetch uses another connection and cannot see the import's uncommitted rows.
            byte[] fetched=CompletableFuture.supplyAsync(()->{
                try {return preview.readUploadPreviewOnlyOfficeFile(500L,token).bytes();}
                catch(Exception failure){throw new IllegalStateException(failure);}
            }).join();
            assertArrayEquals(original,fetched);
            return "%PDF-1.7\nconverted".getBytes(StandardCharsets.UTF_8);
        });
    }
    @Test void conversionCallbackReadsCommittedSourceAndSuccessfulImportBindsTicket() throws Exception {
        allowRealCallback();
        var imported=service.create(88L,request);
        assertEquals(500L,files.selectById(imported.id()).getOriginalFileId());
        assertEquals(501L,files.selectById(imported.id()).getPublishedFileId());
        var ticket=temporaryFiles.selectList().get(0);
        assertEquals("BOUND",ticket.getStatus());assertEquals("BOUND",ticket.getCleanupStatus());
        assertEquals(imported.id(),ticket.getBoundControlledFileId());
        verify(storage,never()).deleteFile(anyLong());
        assertEquals(imported.id(),service.create(88L,request).id());
        verify(conversionClient,times(1)).convertToPdf(any());
        assertEquals(imported.id(),jdbc.queryForObject("SELECT controlled_file_id FROM dcc_current_file_relation_set WHERE tenant_id=1",Long.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM import_relation_test_audit",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_current_file_relation",Integer.class));
    }
    @Test void conversionFailureRollsBackFormalRecordsAndCleansCommittedTemporarySource() {
        when(conversionClient.convertToPdf(any())).thenThrow(new IllegalStateException("Office conversion failed"));
        var failure=assertThrows(IllegalStateException.class,()->service.create(88L,request));
        assertEquals("Office conversion failed",failure.getMessage());
        assertEquals(0,files.selectList().size());assertEquals(0,masters.selectList().size());
        assertNull(fileMapper.selectById(500L));
        assertEquals("CLEANED",temporaryFiles.selectList().get(0).getCleanupStatus());
        verifyNoInteractions(platform);
    }
    @Test void laterImportFailureRollsBackBindingBeforeCleaningTemporarySource() {
        allowRealCallback();
        doThrow(new IllegalStateException("platform projection failed")).when(platform)
                .projectDccControlledImport(any(),anyLong(),anyLong(),anyLong(),any());
        assertThrows(IllegalStateException.class,()->service.create(88L,request));
        assertEquals(0,files.selectList().size());assertEquals(0,masters.selectList().size());
        assertNull(fileMapper.selectById(500L));assertNull(fileMapper.selectById(501L));
        var ticket=temporaryFiles.selectList().get(0);
        assertEquals("CLEANED",ticket.getCleanupStatus());assertNull(ticket.getBoundControlledFileId());
    }
    @Test void failedRelationAuditRollsBackTheOriginalImportAndItsExplicitSet() {
        allowRealCallback();doThrow(new IllegalStateException("relation audit failed")).when(relationAudit).append(any());
        assertThrows(IllegalStateException.class,()->service.create(88L,request));
        assertEquals(0,files.selectList().size());assertEquals(0,masters.selectList().size());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_current_file_relation_set",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_source_ownership",Integer.class));
        assertNull(fileMapper.selectById(500L));assertNull(fileMapper.selectById(501L));
        assertEquals("CLEANED",temporaryFiles.selectList().get(0).getCleanupStatus());
    }
}
