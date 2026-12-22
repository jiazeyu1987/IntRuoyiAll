package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessAuditDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateGrantDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessAuditMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateDownloadConsumptionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateGrantMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryServiceImpl;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDownloadResult;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_REVOKED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DOWNLOAD_PROJECT_CODE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_DELIVERY_AUDIT_CONFLICT;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVER_ROLE_CODE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

@Import({
        DccRegistrationCertificateFileDeliveryServiceImpl.class,
        DccRegistrationCertificateAccessPolicyService.class,
        DccRegistrationCertificateBusinessClock.class,
        DccRegistrationCertificateFileDeliveryServiceTest.DbTestConfiguration.class
})
class DccRegistrationCertificateFileDeliveryServiceTest extends BaseDbUnitTest {

    @Resource
    private DccRegistrationCertificateFileDeliveryService deliveryService;
    @Resource
    private DccRegistrationCertificateMapper certificateMapper;
    @Resource
    private DccRegistrationCertificateVersionMapper versionMapper;
    @Resource
    private DccRegistrationCertificateSnapshotMapper snapshotMapper;
    @Resource
    private DccRegistrationCertificateFileMapper registrationFileMapper;
    @Resource
    private DccRegistrationCertificateAccessRequestMapper requestMapper;
    @Resource
    private DccRegistrationCertificateAccessRequestFileMapper requestFileMapper;
    @Resource
    private DccRegistrationCertificateGrantMapper grantMapper;
    @Resource
    private DccRegistrationCertificateDownloadConsumptionMapper consumptionMapper;
    @Resource
    private DccRegistrationCertificateAccessAuditMapper accessAuditMapper;
    @Resource
    private DccRegistrationCertificateBusinessClock businessClock;
    @Resource
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private DccProjectCodeService projectCodeService;
    @MockitoBean
    private FileService fileService;
    @MockitoBean
    private PermissionApi permissionApi;

    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;

    @Resource
    private DccRegistrationCertificateAccessPolicyService accessPolicyService;

    @BeforeEach
    void setUp() {
        reset(projectCodeService, fileService, permissionApi);
        org.mockito.Mockito.lenient().when(permissionApi.hasAnyRoles(99L, APPROVER_ROLE_CODE)).thenReturn(true);
        org.mockito.Mockito.lenient().when(permissionApi.hasAnyPermissions(99L,
                "dcc:registration-certificate:access-request:approve")).thenReturn(true);
        org.mockito.Mockito.lenient().when(projectCodeService.getProjectCode(40L))
                .thenReturn(project(DccProjectCodeStatusConstants.ENABLE, 20L));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"DOMESTIC", "CE", "FDA"})
    void preservesUploadedNameCaseSpacesAndBytesAcrossCertificateTypes(String type) throws Exception {
        String original = "原件 + 规格.第二版 (1) %25.PdF";
        var f = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", original);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",
                "{\"certificateType\":\"" + type + "\",\"approvalDate\":\"2026-10-10\"}", f.snapshotId());
        byte[] bytes = {0, 13, 10, -1, 42};
        when(fileService.getFile(f.infraFileId())).thenReturn(infraFile(f, "storage-key.pdf"));
        when(fileService.getFileContent(f.infraConfigId(), f.infraPath())).thenReturn(bytes);
        var result = deliveryService.download(1L, 99L, f.businessFileId(), "unchanged", context("REQ-ORIGINAL"));
        assertEquals(original, result.fileName());
        assertArrayEquals(bytes, result.bytes());
    }

    @Test
    void managerDownloadsOriginalBytesWithoutAnApprovalGrantAndAuditsTheRole() throws Exception {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "manager.pdf", 20L, 40L);
        var bytes = "ORIGINAL-PDF".getBytes(StandardCharsets.UTF_8);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "manager.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(bytes);
        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "manager-direct", context("REQ-MANAGER"));
        assertArrayEquals(bytes, result.bytes());
        assertNull(result.grantId());
        assertNull(consumptionMapper.selectByAttemptKey(1L, "manager-direct"));
        var audit = accessAuditMapper.selectByEventKey(1L, "manager-direct:DOWNLOAD:SUCCESS");
        assertNotNull(audit);
        assertNull(audit.getGrantId());
        assertTrue(audit.getDetailJson().contains("REGISTRATION_MANAGER_ROLE"));
        assertEquals("ORIGINAL_UPLOAD_NAME", JsonUtils.parseObject(audit.getDetailJson(), Map.class).get("fileNameSource"));
        assertTrue(accessPolicyService.canDownloadFile(1L, 99L, fixture.businessFileId(), businessClock.now()));
    }

    @Test
    void managerCanDownloadAgainWithAnotherAuditedAttempt() throws Exception {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "manager.pdf", 20L, 40L);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "manager.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{1,2});
        deliveryService.download(1L, 99L, fixture.businessFileId(), "manager-one", context("REQ-ONE"));
        deliveryService.download(1L, 99L, fixture.businessFileId(), "manager-two", context("REQ-TWO"));
        assertNotNull(accessAuditMapper.selectByEventKey(1L, "manager-one:DOWNLOAD:SUCCESS"));
        assertNotNull(accessAuditMapper.selectByEventKey(1L, "manager-two:DOWNLOAD:SUCCESS"));
        verify(fileService, times(2)).getFileContent(fixture.infraConfigId(), fixture.infraPath());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"dcc_registration_certificate_upload", "dcc_registration_certificate_visitor", "tenant_admin", "super_admin"})
    void approvedApplicantCanDownloadRepeatedlyRegardlessOfRole(String role) throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", "legacy.pdf");
        when(permissionApi.hasAnyRoles(99L, APPROVER_ROLE_CODE)).thenReturn(false);
        org.mockito.Mockito.lenient().when(permissionApi.hasAnyRoles(99L, role)).thenReturn(true);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "legacy.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{1});
        deliveryService.download(1L, 99L, fixture.businessFileId(), "grant-once", context("REQ-GRANT"));
        assertEquals(0L, consumptionMapper.countSuccess(1L, fixture.grantId(), fixture.businessFileId()));
        assertTrue(accessPolicyService.canDownloadFile(1L, 99L, fixture.businessFileId(), businessClock.now()));
        deliveryService.download(1L, 99L, fixture.businessFileId(), "grant-twice", context("REQ-TWICE"));
        for (String key : java.util.List.of("grant-once", "grant-twice")) {
            assertEquals(fixture.grantId(), accessAuditMapper.selectByEventKey(1L, key + ":DOWNLOAD:SUCCESS").getGrantId());
        }
    }

    @Test
    void managerAlsoNeedsTheDownloadPermission() {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "manager.pdf", 20L, 40L);
        when(permissionApi.hasAnyPermissions(99L, "dcc:registration-certificate:access-request:approve")).thenReturn(false);
        var denied = assertThrows(ServiceException.class, () -> deliveryService.download(
                1L, 99L, fixture.businessFileId(), "permission-denied", context("REQ-DENIED")));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID.getCode(), denied.getCode());
        verify(fileService, never()).getFile(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"file-tenant", "version-tenant", "certificate-tenant", "unbound", "draft", "voided", "file-kind"})
    void managerRoleDoesNotBypassTenantAndFormalFileBoundaries(String boundary) {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "manager.pdf", 20L, 40L);
        switch(boundary) {
            case "file-tenant" -> jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET tenant_id=2 WHERE id=?",fixture.businessFileId());
            case "version-tenant" -> jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET tenant_id=2 WHERE id=?",fixture.versionId());
            case "certificate-tenant" -> jdbcTemplate.update("UPDATE dcc_registration_certificate SET tenant_id=2 WHERE id=?",fixture.certificateId());
            case "unbound" -> jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET status='STAGED' WHERE id=?",fixture.businessFileId());
            case "draft" -> jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='DRAFT' WHERE id=?",fixture.certificateId());
            case "voided" -> jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='VOIDED' WHERE id=?",fixture.certificateId());
            case "file-kind" -> jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET file_kind='RENEWAL_ACCEPTANCE_RECEIPT' WHERE id=?",fixture.businessFileId());
        }
        var denied = assertThrows(ServiceException.class, () -> deliveryService.download(
                1L,99L,fixture.businessFileId(),"scope-denied",context("REQ-SCOPE")));
        assertEquals(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID.getCode(),denied.getCode());
        verify(fileService,never()).getFile(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void storageFailureRemainsAnErrorAndHasAFailureAudit(boolean missingApprovalDate) throws Exception {
        var fixture=seedDownloadCandidate("ACTIVE","CURRENT","BOUND","manager.pdf",20L,40L);
        if (missingApprovalDate) clearApprovalDate(fixture, "DOMESTIC");
        var failure=new IllegalStateException("storage unavailable");
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture,"manager.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(),fixture.infraPath())).thenThrow(failure);
        assertSame(failure,assertThrows(IllegalStateException.class,()->deliveryService.download(
                1L,99L,fixture.businessFileId(),"storage-failed",context("REQ-STORAGE"))));
        assertNotNull(accessAuditMapper.selectByEventKey(1L,"storage-failed:DOWNLOAD:FAILURE"));
        assertNull(accessAuditMapper.selectByEventKey(1L,"storage-failed:DOWNLOAD:SUCCESS"));
    }

    @Test
    void disabledProjectIsRejectedBeforeStorageIo() {
        var fixture=seedDownloadCandidate("ACTIVE","CURRENT","BOUND","manager.pdf",20L,40L);
        when(projectCodeService.getProjectCode(40L)).thenReturn(project("DISABLE",20L));
        var denied=assertThrows(ServiceException.class,()->deliveryService.download(
                1L,99L,fixture.businessFileId(),"project-denied",context("REQ-PROJECT")));
        assertEquals(REGISTRATION_CERTIFICATE_DOWNLOAD_PROJECT_CODE_INVALID.getCode(),denied.getCode());
        verify(fileService,never()).getFile(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"DOMESTIC,CURRENT", "DOMESTIC,OLD", "CE,CURRENT", "CE,OLD"})
    void missingApprovalDateUsesOriginalUploadNameWithoutInventingDates(String type, String versionStatus) throws Exception {
        String originalName = type.equals("CE") ? "原始 CE certificate.PDF" : "原始 国内注册证 甲.PDF";
        var fixture = seedDownloadCandidate("ACTIVE", versionStatus, "BOUND", originalName, 20L, 40L);
        String factsJson = clearApprovalDate(fixture, type);
        byte[] originalBytes = "ORIGINAL-UPLOADED-PDF".getBytes(StandardCharsets.UTF_8);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, originalName));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(originalBytes);

        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "original-name", context("REQ-ORIGINAL-NAME"));

        assertEquals(originalName, result.fileName());
        assertArrayEquals(originalBytes, result.bytes());
        assertNull(result.grantId());
        assertNull(versionMapper.selectById(fixture.versionId()).getApprovalDate());
        assertEquals(factsJson, snapshotMapper.selectById(fixture.snapshotId()).getFactsJson());
        assertEquals(LocalDate.of(2020, 1, 1), certificateMapper.selectById(fixture.certificateId()).getFirstObtainedDate());
        var audit = accessAuditMapper.selectByEventKey(1L, "original-name:DOWNLOAD:SUCCESS");
        var details = JsonUtils.parseObject(audit.getDetailJson(), Map.class);
        assertEquals("REGISTRATION_MANAGER_ROLE", details.get("grantSource"));
        assertEquals("ORIGINAL_UPLOAD_NAME", details.get("fileNameSource"));
        assertEquals(originalName, details.get("fileName"));
        assertNull(consumptionMapper.selectByAttemptKey(1L, "original-name"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "DOMESTIC,dcc_registration_certificate_upload", "CE,dcc_registration_certificate_upload",
            "DOMESTIC,dcc_registration_certificate_visitor", "CE,dcc_registration_certificate_visitor",
            "DOMESTIC,tenant_admin", "CE,tenant_admin", "DOMESTIC,super_admin", "CE,super_admin"})
    void originalNameCannotAuthorizeRolesWithoutAFileGrant(String type, String role) {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "original.pdf", 20L, 40L);
        clearApprovalDate(fixture, type);
        when(permissionApi.hasAnyRoles(99L, APPROVER_ROLE_CODE)).thenReturn(false);
        org.mockito.Mockito.lenient().when(permissionApi.hasAnyRoles(99L, role)).thenReturn(true);
        var denied = assertThrows(ServiceException.class, () -> deliveryService.download(
                1L, 99L, fixture.businessFileId(), "fallback-denied", context("REQ-FALLBACK-DENIED")));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID.getCode(), denied.getCode());
        verify(fileService, never()).getFile(any());
        assertNull(accessAuditMapper.selectByEventKey(1L, "fallback-denied:DOWNLOAD:SUCCESS"));
        assertNull(consumptionMapper.selectByAttemptKey(1L, "fallback-denied"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"DOMESTIC", "CE"})
    void approvedFileGrantAllowsRepeatedDownloadsWithTheOriginalName(String type) throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", "original.pdf");
        clearApprovalDate(fixture, type);
        when(permissionApi.hasAnyRoles(99L, APPROVER_ROLE_CODE)).thenReturn(false);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "original.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{1, 2});

        var result = deliveryService.download(1L, 99L, fixture.businessFileId(),
                "original-grant-once", context("REQ-ORIGINAL-GRANT"));

        assertEquals("original.pdf", result.fileName());
        assertEquals(fixture.grantId(), result.grantId());
        assertArrayEquals(new byte[]{1, 2}, result.bytes());
        assertEquals(0L, consumptionMapper.countSuccess(1L, fixture.grantId(), fixture.businessFileId()));
        assertTrue(accessPolicyService.canDownloadFile(1L, 99L, fixture.businessFileId(), businessClock.now()));
        var audit = accessAuditMapper.selectByEventKey(1L, "original-grant-once:DOWNLOAD:SUCCESS");
        var details = JsonUtils.parseObject(audit.getDetailJson(), Map.class);
        assertEquals("DOWNLOAD_GRANT", details.get("grantSource"));
        assertEquals("ORIGINAL_UPLOAD_NAME", details.get("fileNameSource"));
        deliveryService.download(1L, 99L, fixture.businessFileId(), "original-grant-twice", context("REQ-ORIGINAL-GRANT-TWICE"));
        assertEquals(0L, consumptionMapper.countSuccess(1L, fixture.grantId(), fixture.businessFileId()));
        assertEquals(fixture.grantId(), accessAuditMapper.selectByEventKey(1L, "original-grant-twice:DOWNLOAD:SUCCESS").getGrantId());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"../secret.pdf", "..\\secret.pdf", "bad\r\nname.pdf"})
    void originalNameRejectsUnsafeHeaderOrPathNames(String originalName) {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", originalName, 20L, 40L);
        clearApprovalDate(fixture, "DOMESTIC");
        var denied = assertThrows(ServiceException.class, () -> deliveryService.download(
                1L, 99L, fixture.businessFileId(), "unsafe-name", context("REQ-UNSAFE-NAME")));
        assertTrue(denied.getMessage().contains("原始文件名包含非法字符"));
        verify(fileService, never()).getFile(any());
        assertNull(accessAuditMapper.selectByEventKey(1L, "unsafe-name:DOWNLOAD:SUCCESS"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION"})
    void ceContractAndQuotationMaterialsAreNotDownloadable(String kind) throws Exception {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "e2e-material.pdf", 20L, 40L);
        clearApprovalDate(fixture, "CE");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET file_kind=? WHERE id=?", kind, fixture.businessFileId());
        assertThrows(ServiceException.class, () -> deliveryService.download(
                1L, 99L, fixture.businessFileId(), "ce-material-" + kind, context("REQ-CE-MATERIAL")));
        verify(fileService, never()).getFile(any());
    }

    @Test
    void ceChangeRegistrationCertificateDownloadReturnsOriginalBytesAndKeepsGrantChecks() throws Exception {
        var fixture = seedDownloadCandidate("ACTIVE", "CURRENT", "BOUND", "ce-change.pdf", 20L, 40L);
        clearApprovalDate(fixture, "CE");
        long eventId = Math.abs(System.nanoTime());
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_change
                  (tenant_id, owner_company_id, certificate_id, source_version_id, source_snapshot_id,
                   resulting_snapshot_id, event_id, approval_date, selected_change_types_json,
                   selected_item_count, status, actor_id, applied_at)
                VALUES (1, 10, ?, ?, ?, ?, ?, NULL, '[\"CERTIFICATE\"]', 1, 'APPLIED', 99, CURRENT_TIMESTAMP)
                """, fixture.certificateId(), fixture.versionId(), fixture.snapshotId(), fixture.snapshotId(), eventId);
        Long changeId = jdbcTemplate.queryForObject("SELECT id FROM dcc_registration_certificate_change WHERE tenant_id=1 AND event_id=?", Long.class, eventId);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET owner_type='CHANGE',owner_id=?,file_kind='REGISTRATION_CERTIFICATE' WHERE id=?",
                changeId, fixture.businessFileId());
        byte[] content = "CE-CHANGE-CERTIFICATE".getBytes(StandardCharsets.UTF_8);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "ce-change.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(content);

        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "ce-change-certificate", context("REQ-CE-CHANGE"));

        assertArrayEquals(content, result.bytes());
        assertEquals("ce-change.pdf", result.fileName());
    }

    private String clearApprovalDate(FormalFixture fixture, String type) {
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET approval_date=NULL WHERE id=?", fixture.versionId());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                snapshotMapper.selectById(fixture.snapshotId()).getFactsJson());
        facts.setCertificateType(type);
        facts.setApprovalDate(null);
        if (type.equals("CE")) {
            var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
            revision.setCertificateNo("CE-ORIGINAL");
            revision.setIssueDate(LocalDate.of(2024, 6, 1));
            facts.setCeCertificates(List.of(revision));
        }
        String json = facts.toJson();
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", json, fixture.snapshotId());
        return json;
    }

    @Test
    void grantedDomesticDownloadWithoutProjectCodeOmitsProjectFromName() throws Exception {
        FormalFixture fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND",
                "registration.pdf", 20L, null);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "registration.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(),fixture.infraPath())).thenReturn(new byte[]{1,2});
        var result=deliveryService.download(
                1L, 99L, fixture.businessFileId(), "attempt-no-project-name", context("REQ-NO-PROJECT-NAME"));
        assertArrayEquals(new byte[]{1,2},result.bytes());
        assertEquals("registration.pdf", result.fileName());
        verify(projectCodeService, never()).getProjectCode(40L);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"RENEWAL_ACCEPTANCE_RECEIPT,延续受理单", "RENEWAL_SUPPLEMENT_NOTICE,立卷发补单"})
    void domesticSupportingDocumentsDownloadWithTheirOwnNames(String kind, String label) throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", "attachment.pdf");
        jdbcTemplate.update("INSERT INTO dcc_registration_certificate_supporting_document (id,tenant_id,owner_company_id,certificate_id,version_id,business_file_id,document_type,status,uploaded_at,uploaded_by) VALUES (88001,1,10,?,?,?,?,'EFFECTIVE',CURRENT_TIMESTAMP,99)", fixture.certificateId(), fixture.versionId(), fixture.businessFileId(), kind);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET owner_type='SUPPORTING_DOCUMENT',owner_id=88001,file_kind=? WHERE id=?", kind, fixture.businessFileId());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request_file SET file_kind=? WHERE business_file_id=?", kind, fixture.businessFileId());
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "attachment.pdf"));
        when(projectCodeService.getProjectCode(40L)).thenReturn(project(DccProjectCodeStatusConstants.ENABLE,20L));
        when(fileService.getFileContent(fixture.infraConfigId(),fixture.infraPath())).thenReturn(new byte[]{1,2});
        var result = deliveryService.download(1L,99L,fixture.businessFileId(),"domestic-support",context("REQ-DOMESTIC-SUPPORT"));
        assertEquals("attachment.pdf", result.fileName());
        assertArrayEquals(new byte[]{1,2}, result.bytes());
    }

    @Test
    void domesticNameSurvivesProductRename() throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", "certificate.pdf");
        var latest = snapshotMapper.selectById(fixture.snapshotId());
        latest.setId(null); latest.setRevisionNo(2); latest.setProductName("ProductRenamed");
        snapshotMapper.insert(latest);
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "certificate.pdf"));
        when(projectCodeService.getProjectCode(40L)).thenReturn(project(DccProjectCodeStatusConstants.ENABLE, 20L));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{7, 8});
        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "domestic-latest", context("REQ-DOMESTIC-LATEST"));
        assertEquals("certificate.pdf", result.fileName());
        assertArrayEquals(new byte[]{7, 8}, result.bytes());
    }

    @Test
    void ceDownloadKeepsOriginalNameDespiteApprovalAndRevisionDates() throws Exception {
        var fixture=seedGrantedDownload("ACTIVE","CURRENT","BOUND","certificate.pdf");
        var facts=new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("CE");facts.setCertificateStatus("VALID");facts.setOwnProduct(true);facts.setClassification("IIa");
        facts.setApprovalDate(LocalDate.of(2026,3,4));facts.setExpiryDate(LocalDate.of(2030,1,1));facts.setProductCode("CODE-CE");
        var revision=new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setRevision("Rev.2");revision.setCertificateNo("CE002");revision.setIssueDate(LocalDate.of(2026,4,5));facts.setCeCertificates(java.util.List.of(revision));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),fixture.snapshotId());
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture,"certificate.pdf"));
        when(projectCodeService.getProjectCode(40L)).thenReturn(project("DISABLE",20L));
        when(fileService.getFileContent(fixture.infraConfigId(),fixture.infraPath())).thenReturn("CERT-BYTES".getBytes(StandardCharsets.UTF_8));
        var updated=snapshotMapper.selectById(fixture.snapshotId());updated.setId(null);updated.setRevisionNo(2);
        revision.setCertificateNo("CE002-CHG01");updated.setFactsJson(facts.toJson());snapshotMapper.insert(updated);
        var result=deliveryService.download(1L,99L,fixture.businessFileId(),"ce-dates",context("REQ-CE-DATES"));
        assertEquals("certificate.pdf",result.fileName());
        verify(projectCodeService, never()).getProjectCode(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"certificateNo"})
    void ceDownloadNameDoesNotDependOnCertificateNumber(String missingField) throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "CURRENT", "BOUND", "certificate.pdf");
        var facts = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("CE");
        facts.setApprovalDate(LocalDate.of(2026, 12, 10));
        facts.setProductCode("legacy-code-is-ignored");
        var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setRevision("Rev.1");
        revision.setCertificateNo("certificateNo".equals(missingField) ? null : "CE-NUMBER");
        facts.setCeCertificates(List.of(revision));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",
                facts.toJson(), fixture.snapshotId());

        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "certificate.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{4, 5});
        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "missing-ce-field", context("REQ-MISSING-CE"));
        assertEquals("certificate.pdf", result.fileName());
        assertArrayEquals(new byte[]{4, 5}, result.bytes());
        assertNotNull(accessAuditMapper.selectByEventKey(1L, "missing-ce-field:DOWNLOAD:SUCCESS"));
    }

    @Test
    void oldCeDownloadKeepsOriginalName() throws Exception {
        var fixture = seedGrantedDownload("ACTIVE", "OLD", "BOUND", "certificate.pdf");
        var facts = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("CE"); facts.setCertificateStatus("VALID"); facts.setOwnProduct(true);
        facts.setApprovalDate(LocalDate.of(2026, 3, 4)); facts.setExpiryDate(LocalDate.of(2030, 1, 1));
        facts.setProductCode("OLD-CODE");
        var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setCertificateNo("CE-OLD"); facts.setCeCertificates(java.util.List.of(revision));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",
                facts.toJson(), fixture.snapshotId());
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture, "certificate.pdf"));
        when(projectCodeService.getProjectCode(40L)).thenReturn(project(DccProjectCodeStatusConstants.ENABLE, 20L));
        when(fileService.getFileContent(fixture.infraConfigId(), fixture.infraPath())).thenReturn(new byte[]{7, 8});
        var result = deliveryService.download(1L, 99L, fixture.businessFileId(), "ce-old", context("REQ-CE-OLD"));
        assertEquals("certificate.pdf", result.fileName());
        assertArrayEquals(new byte[]{7, 8}, result.bytes());
    }

    @Test
    void otherDomesticDownloadDoesNotPrefixProjectCode() throws Exception {
        var fixture=seedGrantedDownload("ACTIVE","CURRENT","BOUND","certificate.pdf",null,null);
        var snapshot=snapshotMapper.selectById(fixture.snapshotId());
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setOwnProduct(false);facts.setProjectCode("CUSTOMER-PRJ-01");snapshot.setFactsJson(facts.toJson());jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),fixture.snapshotId());
        when(fileService.getFile(fixture.infraFileId())).thenReturn(infraFile(fixture,"certificate.pdf"));
        when(fileService.getFileContent(fixture.infraConfigId(),fixture.infraPath())).thenReturn("CERT-BYTES".getBytes(StandardCharsets.UTF_8));
        var result=deliveryService.download(1L,99L,fixture.businessFileId(),"other-code",context("REQ-OTHER-CODE"));
        assertEquals("certificate.pdf",result.fileName());
        verify(projectCodeService,never()).getProjectCode(any());
    }

    private FormalFixture seedGrantedDownload(String masterStatus, String versionStatus, String fileStatus,
                                              String infraOriginalName) {
        return seedGrantedDownload(masterStatus, versionStatus, fileStatus, infraOriginalName, 20L);
    }

    private FormalFixture seedGrantedDownload(String masterStatus, String versionStatus, String fileStatus,
                                              String infraOriginalName, Long productMasterId) {
        return seedGrantedDownload(masterStatus, versionStatus, fileStatus, infraOriginalName, productMasterId, 40L);
    }

    private FormalFixture seedGrantedDownload(String masterStatus, String versionStatus, String fileStatus,
                                              String infraOriginalName, Long productMasterId, Long projectCodeId) {
        FormalFixture fixture = seedDownloadCandidate(masterStatus, versionStatus, fileStatus,
                infraOriginalName, productMasterId, projectCodeId);
        DccRegistrationCertificateFileDO file = registrationFileMapper.selectById(fixture.businessFileId());

        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .ownerCompanyId(10L)
                .certificateId(fixture.certificateId())
                .requesterUserId(99L)
                .requestType("DOWNLOAD_FILE")
                .requestKey("request-download-" + System.nanoTime())
                .purpose("approved file delivery")
                .projectCodeId(projectCodeId)
                .status("APPROVED")
                .requestedAt(businessClock.now().minusHours(2))
                .completedAt(businessClock.now().minusHours(1))
                .detailJson("{}")
                .build();
        request.setTenantId(1L);
        assertEquals(1, requestMapper.insert(request));

        DccRegistrationCertificateAccessRequestFileDO requestFile =
                DccRegistrationCertificateAccessRequestFileDO.builder()
                        .requestId(request.getId())
                        .businessFileId(file.getId())
                        .fileKind("REGISTRATION_CERTIFICATE")
                        .downloadRequested(true)
                        .status("GRANTED")
                        .detailJson("{}")
                        .build();
        requestFile.setTenantId(1L);
        assertEquals(1, requestFileMapper.insert(requestFile));

        DccRegistrationCertificateGrantDO grant = DccRegistrationCertificateGrantDO.builder()
                .requestId(request.getId())
                .requestFileId(requestFile.getId())
                .ownerCompanyId(10L)
                .certificateId(fixture.certificateId())
                .businessFileId(file.getId())
                .granteeUserId(99L)
                .grantType("DOWNLOAD")
                .grantKey("grant-download-" + System.nanoTime())
                .status("ACTIVE")
                .grantedAt(businessClock.now().minusMinutes(30))
                .detailJson("{}")
                .build();
        grant.setTenantId(1L);
        assertEquals(1, grantMapper.insert(grant));
        return new FormalFixture(fixture.certificateId(), fixture.versionId(), fixture.snapshotId(), file.getId(),
                fixture.infraFileId(), fixture.infraConfigId(), fixture.infraPath(), grant.getId());
    }

    private FormalFixture seedDownloadCandidate(String masterStatus, String versionStatus, String fileStatus,
                                                String infraOriginalName, Long productMasterId, Long projectCodeId) {
        Long infraFileId = 930_000L + Math.abs(System.nanoTime() % 10_000L);
        Long infraConfigId = 7001L;
        String infraPath = "registration/" + infraOriginalName;

        DccRegistrationCertificateDO certificate = DccRegistrationCertificateDO.builder()
                .ownerCompanyId(10L)
                .productMasterId(productMasterId)
                .projectCodeId(projectCodeId)
                .firstObtainedDate(LocalDate.of(2020, 1, 1))
                .status(masterStatus)
                .rowVersion(1)
                .build();
        certificate.setTenantId(1L);
        assertEquals(1, certificateMapper.insert(certificate));

        DccRegistrationCertificateVersionDO version = DccRegistrationCertificateVersionDO.builder()
                .certificateId(certificate.getId())
                .versionNo(1)
                .versionType("INITIAL_CERTIFICATE")
                .certificateNo("CERT-DL-001")
                .approvalDate(LocalDate.of(2020, 2, 1))
                .effectiveDate(LocalDate.of(2020, 3, 1))
                .expiryDate(LocalDate.of(2030, 3, 1))
                .classification("II")
                .categoryChanged(false)
                .status(versionStatus)
                .build();
        version.setTenantId(1L);
        assertEquals(1, versionMapper.insert(version));

        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateSnapshotDO.builder()
                .versionId(version.getId())
                .revisionNo(1)
                .productName("ProductA")
                .registrantName("Registrant")
                .entrustedProduction(false)
                .selfProduction(true)
                .entrustedEnterprisesJson("[]")
                .effectiveAt(LocalDateTime.of(2020, 3, 1, 0, 0))
                .build();
        snapshot.setTenantId(1L);
        snapshot.setFactsJson(DccRegistrationCertificateTestFacts.domestic(jdbcTemplate, snapshot.getVersionId()));
        assertEquals(1, snapshotMapper.insert(snapshot));

        DccRegistrationCertificateFileDO file = DccRegistrationCertificateFileDO.builder()
                .ownerType("VERSION")
                .ownerId(version.getId())
                .fileKind("REGISTRATION_CERTIFICATE")
                .infraFileId(infraFileId)
                .originalName(infraOriginalName)
                .mimeType("application/pdf")
                .fileSize(1024L)
                .sha256("eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee")
                .status(fileStatus)
                .boundAt(LocalDateTime.of(2020, 3, 1, 8, 0))
                .boundBy(77L)
                .build();
        file.setTenantId(1L);
        assertEquals(1, registrationFileMapper.insert(file));
        certificate.setCurrentVersionId("CURRENT".equals(versionStatus) ? version.getId() : null);
        certificate.setCurrentSnapshotId("CURRENT".equals(versionStatus) ? snapshot.getId() : null);
        certificate.setPendingVersionId("PENDING_EFFECTIVE".equals(versionStatus) ? version.getId() : null);
        assertEquals(1, certificateMapper.updateById(certificate));
        return new FormalFixture(certificate.getId(), version.getId(), snapshot.getId(), file.getId(),
                infraFileId, infraConfigId, infraPath, null);
    }

    private FileDO infraFile(FormalFixture fixture, String name) {
        return FileDO.builder()
                .id(fixture.infraFileId())
                .configId(fixture.infraConfigId())
                .name(name)
                .path(fixture.infraPath())
                .type("application/pdf")
                .size(1024L)
                .build();
    }

    private DccProjectCodeDO project(String status, Long productMasterId) {
        DccProjectCodeDO projectCode = DccProjectCodeDO.builder()
                .id(40L)
                .productMasterId(productMasterId)
                .projectCode("PRJ-001")
                .status(status)
                .build();
        projectCode.setTenantId(1L);
        return projectCode;
    }

    private static DccRequestAuditContext context(String requestId) {
        return context(requestId, "JUnit");
    }

    private static DccRequestAuditContext context(String requestId, String userAgent) {
        return new DccRequestAuditContext("10.0.0.1", userAgent, requestId);
    }

    private record FormalFixture(Long certificateId, Long versionId, Long snapshotId, Long businessFileId,
                                 Long infraFileId, Long infraConfigId, String infraPath, Long grantId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DbTestConfiguration {

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}
