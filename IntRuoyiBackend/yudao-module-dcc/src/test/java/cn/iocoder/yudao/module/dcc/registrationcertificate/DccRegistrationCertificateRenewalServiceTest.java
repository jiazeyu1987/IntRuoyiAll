package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotEntrustedDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotEntrustedMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation.DccRegistrationCertificateActivationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation.DccRegistrationCertificateActivationCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalSubmitCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalSubmitResult;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.enums.MdmEnterpriseTypeEnum;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentProjectionSnapshot;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentRegistrationProjectionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_CATEGORY_CHANGE_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_BASE_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_FIELD_FORBIDDEN;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@Import({
        DccRegistrationCertificateRenewalService.class,
        DccRegistrationCertificateChangeService.class,
        DccRegistrationCertificateActivationService.class,
        DccRegistrationCertificateRenewalServiceTest.DbTestConfiguration.class
})
class DccRegistrationCertificateRenewalServiceTest extends BaseDbUnitTest {
    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateRevocationGuard revocationGuard;
    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService entrustedNameService;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;

    @Resource
    private DccRegistrationCertificateRenewalService service;
    @Resource
    private DccRegistrationCertificateChangeService changes;
    @Resource
    private DccRegistrationCertificateActivationService activations;
    @Resource
    private DccRegistrationCertificateBusinessClock businessClock;
    @MockitoBean
    private DccRegistrationCertificateAccessPolicyService historicalAccessPolicy;
    @Resource
    private DccRegistrationCertificateMapper certificateMapper;
    @Resource
    private DccRegistrationCertificateVersionMapper versionMapper;
    @Resource
    private DccRegistrationCertificateSnapshotMapper snapshotMapper;
    @Resource
    private DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper;
    @Autowired
    private DccRegistrationCertificateFileMapper fileMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ControlledContentRegistrationProjectionService projectionService;
    @MockitoBean
    private FileService fileService;
    @MockitoBean
    private DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;
    @MockitoBean
    private MdmEnterpriseApi enterpriseApi;
    @MockitoBean
    private DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService;
    @MockitoBean
    private DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService;

    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator projectPrerequisites;

    @BeforeEach
    void stubOwnerCompany() {
        lenient().when(enterpriseApi.getEnabledEnterprises(
                        List.of(10L), Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())))
                .thenReturn(List.of(MdmEnterpriseRespDTO.builder()
                        .id(10L)
                        .tenantId(1L)
                        .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                        .name("Company A")
                        .build()));
    }

    @Test
    void renewalCanSelectAppliedChangeLinkedToSubmittedLifecycleEvent() {
        CurrentFixture current = seedCurrentCertificate();
        jdbcTemplate.update("INSERT INTO dcc_registration_certificate_lifecycle_event (tenant_id,owner_company_id,certificate_id,source_version_id,source_snapshot_id,event_key,event_type,event_sequence,actor_id,detail_json,occurred_at) VALUES (1,10,?,?,?,'change-event-remains-submitted','CHANGE_SUBMITTED',1,99,'{}',CURRENT_TIMESTAMP)", current.certificateId(), current.currentVersionId(), current.currentSnapshotId());
        Long eventId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM dcc_registration_certificate_lifecycle_event", Long.class);
        jdbcTemplate.update("INSERT INTO dcc_registration_certificate_change (tenant_id,owner_company_id,certificate_id,source_version_id,source_snapshot_id,event_id,selected_change_types_json,selected_item_count,status,actor_id) VALUES (1,10,?,?,?,?,'[]',1,'APPLIED',99)", current.certificateId(), current.currentVersionId(), current.currentSnapshotId(), eventId);
        Long changeId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM dcc_registration_certificate_change", Long.class);
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf"))).thenReturn(9001L);
        var submitted = service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(1L,99L,"renew-after-applied-change","trace-renew-after-applied-change",current.certificateId(),1,current.currentVersionId(),LocalDate.of(2026,8,1),LocalDate.of(2026,8,2),LocalDate.of(2031,9,1),false,null,null,renewalApprovalFile(),List.of(),List.of(),List.of(),List.of(),List.of(),true,List.of(changeId)));
        assertNotNull(submitted.requestId());
        assertEquals("SUBMITTED",jdbcTemplate.queryForObject("SELECT status FROM dcc_registration_certificate_access_request WHERE id=?",String.class,submitted.requestId()));
        assertEquals(current.currentVersionId(),certificateMapper.selectById(current.certificateId()).getCurrentVersionId());
    }

    @Test
    void renewalApprovalBindsAdditionalFilesWithActorAndTimestamp() {
        CurrentFixture current = seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf"))).thenReturn(9001L);
        when(fileService.createFileAndReturnId(any(byte[].class), eq("attachment.pdf"), anyString(), eq("application/pdf"))).thenReturn(9002L);
        var attachment = new MockMultipartFile("attachments","attachment.pdf","application/pdf",RegistrationCertificateMaterialFixtures.pdf("renewal attachment"));
        var submitted = service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(1L,99L,"renew-with-attachment","trace-renew-with-attachment",current.certificateId(),1,current.currentVersionId(),LocalDate.of(2026,8,1),LocalDate.of(2026,8,2),LocalDate.of(2031,9,1),false,null,null,renewalApprovalFile(),List.of(attachment),List.of(),List.of(),List.of(),List.of(),false,List.of()));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",submitted.requestId());
        var result=service.approveRenewalRequest(1L,100L,submitted.requestId(),"renew-with-attachment-approved");
        Long attachmentId=jdbcTemplate.queryForObject("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='CERTIFICATE_ATTACHMENT'",Long.class,submitted.requestId());
        var bound=fileMapper.selectById(attachmentId);
        assertEquals("BOUND",bound.getStatus());assertEquals(result.renewalVersionId(),bound.getOwnerId());assertNotNull(bound.getBoundAt());assertEquals(100L,bound.getBoundBy());
        assertEquals("APPROVED",jdbcTemplate.queryForObject("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND business_file_id=?",String.class,submitted.requestId(),attachmentId));
    }

    @Test
    void rejectedRenewalLeavesUnboundFileForCleanupAndCurrentVersionUnchanged() {
        CurrentFixture current = seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf")))
                .thenReturn(9001L);
        var submitted = service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "reject-renewal", "trace-reject-renewal", current.certificateId(), 1,
                current.currentVersionId(), LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile()));
        Long fileId = jdbcTemplate.queryForObject("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id = ?", Long.class, submitted.requestId());
        service.rejectRenewalRequest(1L, 100L, submitted.requestId(), "资料不合格");
        var file = fileMapper.selectById(fileId);
        assertEquals("CLEANUP_REQUIRED", file.getStatus());
        assertNull(file.getBoundAt());
        assertNull(file.getBoundBy());
        assertEquals("REJECTED", jdbcTemplate.queryForObject("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id = ?", String.class, submitted.requestId()));
        assertEquals(current.currentVersionId(), certificateMapper.selectById(current.certificateId()).getCurrentVersionId());
        assertNull(certificateMapper.selectById(current.certificateId()).getPendingVersionId());
        assertThrows(ServiceException.class, () -> service.rejectRenewalRequest(1L, 100L, submitted.requestId(), "再次驳回"));
        verify(registrationHandlingTasks).recordDecision(1L, 100L, submitted.requestId(), false, "资料不合格");
    }
    @Test
    void filingCannotBeTheSourceOrTargetOfRenewal() {
        CurrentFixture current = seedCurrentCertificate();
        var target = new DccRegistrationCertificateRenewalCommand(
                1L, 99L, "target-filing", "target-trace", current.certificateId(), 1,
                current.currentVersionId(), current.stagedFileId(),
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2031, 9, 1),
                true, "备案-01", "第一类");
        var targetError = assertThrows(ServiceException.class, () -> service.uploadRenewalCandidate(target));
        assertEquals("第一类备案凭证不能作为延续的原证或目标证", targetError.getMessage());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",
                "{\"certificateType\":\"DOMESTIC\",\"classification\":\"Ⅰ类\",\"expiryDate\":\"2020-01-01\"}",
                current.currentSnapshotId());
        var sourceError = assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(
                new DccRegistrationCertificateRenewalSubmitCommand(1L, 99L, "filing-no-renewal", "filing-trace",
                        current.certificateId(), 1, current.currentVersionId(), LocalDate.of(2026, 8, 1),
                        null, null, false, null, null, renewalApprovalFile())));
        assertEquals("第一类备案凭证不办理延续", sourceError.getMessage());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=?", current.certificateId()));
        assertNull(certificateMapper.selectById(current.certificateId()).getPendingVersionId());
    }

    @Test
    void fdaRejectsExpiryRenewalBeforeCreatingApproval() {
        CurrentFixture current = seedCurrentCertificate();
        var facts = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("FDA");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json = ? WHERE version_id = ?", facts.toJson(), current.currentVersionId());
        var error = assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(
                new DccRegistrationCertificateRenewalSubmitCommand(1L, 99L, "fda-no-renewal", "fda-no-renewal-trace",
                        current.certificateId(), 1, current.currentVersionId(), LocalDate.of(2026, 8, 1),
                        null, null, false, null, null, renewalApprovalFile())));
        assertEquals("FDA不适用到期延续，请通过变更办理批准信函或产品资料更新", error.getMessage());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE request_key = ?", "fda-no-renewal"));
    }

    @Test
    void ceRenewalWithoutEffectiveDateChangesNumberAndActivatesWithIndependentInitialDate() throws Exception {
        CurrentFixture current = seedCurrentCertificate();
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET effective_date = NULL WHERE id = ?", current.currentVersionId());
        var snapshot = snapshotMapper.selectById(current.currentSnapshotId());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setCertificateType("CE");
        facts.setClassification("IIa");
        facts.setEffectiveDate(null);
        var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setRevision("Rev.1");
        revision.setCertificateNo("CERT-001");
        revision.setIssueDate(LocalDate.of(2022, 1, 1));
        facts.setCeCertificates(List.of(revision));
        snapshot.setFactsJson(facts.toJson());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json = ? WHERE id = ?", snapshot.getFactsJson(), snapshot.getId());
        byte[] annexBytes = "SIMULATION ANNEX".getBytes(StandardCharsets.UTF_8);
        var annex = DccRegistrationCertificateFileDO.builder().ownerType("VERSION").ownerId(current.currentVersionId())
                .fileKind("CERTIFICATE_ATTACHMENT").infraFileId(93001L).originalName("SIMULATION-ANNEX.pdf")
                .mimeType("application/pdf").fileSize((long)annexBytes.length).sha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(annexBytes))
                .status("BOUND").boundAt(java.time.LocalDateTime.of(2026,1,1,0,0)).boundBy(99L).build();
        annex.setTenantId(1L);fileMapper.insert(annex);
        var stored = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();stored.setConfigId(1L);stored.setPath("annex.pdf");
        when(fileService.getFile(93001L)).thenReturn(stored);
        when(fileService.getFileContent(1L,"annex.pdf")).thenReturn(annexBytes);
        when(fileService.createFileAndReturnId(any(byte[].class),eq("SIMULATION-ANNEX.pdf"),anyString(),eq("application/pdf"))).thenReturn(93002L);
        var command = new DccRegistrationCertificateRenewalCommand(
                1L, 99L, "ce-renewal", "trace-ce-renewal", current.certificateId(), 1,
                current.currentVersionId(), current.stagedFileId(), LocalDate.of(2026, 8, 1), null,
                LocalDate.of(2031, 9, 1), null, "CE-002", null);
        var result = uploadOrFail(command);
        var inherited = fileMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccRegistrationCertificateFileDO>()
                .eq(DccRegistrationCertificateFileDO::getOwnerId,result.renewalVersionId())
                .eq(DccRegistrationCertificateFileDO::getFileKind,"CERTIFICATE_ATTACHMENT"));
        assertEquals(1,inherited.size());assertEquals(93002L,inherited.get(0).getInfraFileId());
        assertEquals(annex.getSha256(),inherited.get(0).getSha256());
        assertEquals(current.currentVersionId(),fileMapper.selectById(annex.getId()).getOwnerId());
        assertEquals("CURRENT", result.renewalVersionStatus());
        var renewal = versionMapper.selectById(result.renewalVersionId());
        assertEquals(command.approvalDate(), renewal.getEffectiveDate());
        assertEquals("CE-002", renewal.getCertificateNo());
        assertEquals("Class IIa", renewal.getClassification());
        assertEquals("OLD", versionMapper.selectById(current.currentVersionId()).getStatus());
        var saved = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                snapshotMapper.selectById(result.renewalSnapshotId()).getFactsJson());
        assertEquals("CE-002", saved.getCeCertificates().get(0).getCertificateNo());
        assertEquals(LocalDate.of(2022, 1, 1), saved.getCeCertificates().get(0).getIssueDate());
        assertEquals(facts.getFirstObtainedDate(), saved.getFirstObtainedDate());
        assertEquals(command.approvalDate(), saved.getEffectiveDate());
        assertEquals(result.renewalVersionId(), uploadOrFail(command).renewalVersionId());
        verify(fileService, org.mockito.Mockito.times(1)).createFileAndReturnId(
                org.mockito.AdditionalMatchers.aryEq(annexBytes), eq("SIMULATION-ANNEX.pdf"), anyString(), eq("application/pdf"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MISSING", "READ_FAILURE", "SIZE_MISMATCH", "HASH_MISMATCH"})
    void ceRenewalAnnexFailureRollsBackVersionAndKeepsOriginalBinding(String failure) throws Exception {
        var current = seedCurrentCertificate();
        var snapshot = snapshotMapper.selectById(current.currentSnapshotId());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setCertificateType("CE");facts.setClassification("Class IIa");facts.setEffectiveDate(null);
        var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setRevision("R04");revision.setCertificateNo("SIMULATION-CE-R04");facts.setCeCertificates(List.of(revision));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", facts.toJson(),snapshot.getId());
        byte[] content = "SIMULATION ANNEX".getBytes(StandardCharsets.UTF_8);
        var annex = DccRegistrationCertificateFileDO.builder().ownerType("VERSION").ownerId(current.currentVersionId())
                .fileKind("CERTIFICATE_ATTACHMENT").infraFileId(93001L).originalName("SIMULATION-ANNEX.pdf")
                .mimeType("application/pdf").fileSize((long)content.length).sha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(content))
                .status("BOUND").build();
        annex.setTenantId(1L);fileMapper.insert(annex);
        if (!"MISSING".equals(failure)) {
            var stored = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();stored.setConfigId(1L);stored.setPath("annex.pdf");
            when(fileService.getFile(93001L)).thenReturn(stored);
            if ("READ_FAILURE".equals(failure)) when(fileService.getFileContent(1L,"annex.pdf")).thenThrow(new java.io.IOException("SIMULATION read failure"));
            else when(fileService.getFileContent(1L,"annex.pdf")).thenReturn(
                    "SIZE_MISMATCH".equals(failure) ? new byte[content.length - 1] : new byte[content.length]);
        }
        var error = assertThrows(IllegalStateException.class, () -> service.uploadRenewalCandidate(
                new DccRegistrationCertificateRenewalCommand(1L,99L,"ce-annex-failure","trace-ce-annex-failure",
                        current.certificateId(),1,current.currentVersionId(),current.stagedFileId(),
                        LocalDate.of(2026,8,1),null,LocalDate.of(2031,9,1),null,"SIMULATION-CE-R04-RENEWED",null)));
        assertEquals("MISSING".equals(failure) ? "CE延续附页原文件不存在"
                : "READ_FAILURE".equals(failure) ? "CE延续附页原文件读取失败" : "CE延续附页原文件完整性校验失败", error.getMessage());
        if ("READ_FAILURE".equals(failure)) assertTrue(error.getCause() instanceof java.io.IOException);
        var certificate = certificateMapper.selectById(current.certificateId());
        assertEquals(current.currentVersionId(),certificate.getCurrentVersionId());assertNull(certificate.getPendingVersionId());
        assertEquals(1,certificate.getRowVersion());
        assertEquals(1,count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=?",current.certificateId()));
        assertEquals("CURRENT",versionMapper.selectById(current.currentVersionId()).getStatus());
        assertEquals("STAGED",fileMapper.selectById(current.stagedFileId()).getStatus());
        assertEquals(current.currentVersionId(),fileMapper.selectById(annex.getId()).getOwnerId());
        verify(fileService,org.mockito.Mockito.never()).createFileAndReturnId(any(byte[].class),anyString(),anyString(),anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"Class I","Class Is","Class Im","Class Ir","Class IIa","Class IIb","Class III"})
    void ceRenewalPersistsEveryRevisionAndIssueDateThroughApproval(String category) {
        verifyCeRenewal(category, true, false);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void ceRenewalWithoutProjectStaysUnassignedThroughApproval(boolean explicitNone) {
        verifyCeRenewal("Class IIa", false, explicitNone);
    }

    private void verifyCeRenewal(String category, boolean withProject, boolean explicitNone) {
        CurrentFixture current = seedCurrentCertificate();
        var original = snapshotMapper.selectById(current.currentSnapshotId());
        var facts = DccRegistrationCertificateFacts.parse(original.getFactsJson());
        facts.setCertificateType("CE"); facts.setClassification("Class IIa");
        facts.setProductNameEn("Device"); facts.setNotifiedBodyCode("0123");
        if (!withProject) {
            jdbcTemplate.update("UPDATE dcc_registration_certificate SET project_code_id=NULL,product_master_id=NULL WHERE id=?",current.certificateId());
            facts.setProjectCodeIds(List.of());
            if (explicitNone) facts.setNoProjectCode(true);
            facts.setProjectProduct(null);
            facts.setProjectProducts(List.of());
            facts.setCatalogDetailIds(List.of());
        }
        var old = new DccRegistrationCertificateFacts.CeCertificate();
        old.setRevision("Rev.00");old.setCertificateNo("OLD-CE");old.setIssueDate(LocalDate.of(2022,1,1));
        facts.setCeCertificates(List.of(old));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),original.getId());
        String rows = category.equals("Class III")
                ? "[{\"certificateType\":\"EU_QMS\",\"revision\":\"Rev.02\",\"certificateNo\":\"QMS-NEW\",\"issueDate\":\"2026-07-01\"},{\"certificateType\":\"EU_TD\",\"revision\":\"Rev.02\",\"certificateNo\":\"CE-NEW\",\"issueDate\":\"2026-07-02\"}]"
                : "[{\"revision\":\"Rev.02\",\"certificateNo\":\"CE-NEW\",\"issueDate\":\"2026-07-02\"},{\"revision\":\"Rev.03\",\"certificateNo\":\"CE-LAST\",\"issueDate\":null}]";
        String number = category.equals("Class III") ? "CE-NEW" : "CE-LAST";
        when(fileService.createFileAndReturnId(any(byte[].class),anyString(),anyString(),anyString())).thenReturn(9012L);
        java.util.function.Function<String,DccRegistrationCertificateRenewalSubmitCommand> withRows = value -> new DccRegistrationCertificateRenewalSubmitCommand(1L,99L,"ce-rows","ce-rows",current.certificateId(),1,
                current.currentVersionId(),LocalDate.of(2026,8,1),null,LocalDate.of(2031,9,1),null,number,category,
                renewalApprovalFile(),List.of(),List.of(),List.of(),List.of(),List.of(),false,List.of(),List.of(),List.of(),List.of(),List.of(),null,value);
        String invalidRows = "[{\"certificateType\":\"EU_QMS\",\"revision\":\"Rev.02\",\"certificateNo\":\"" + number + "\"}]";
        assertThrows(ServiceException.class,()->service.submitRenewalForApproval(withRows.apply(invalidRows)));
        assertEquals(1,count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=?",current.certificateId()));
        var command=withRows.apply(rows);
        var request = service.submitRenewalForApproval(command);
        assertEquals(request.requestId(),service.submitRenewalForApproval(command).requestId());
        assertThrows(ServiceException.class,()->service.submitRenewalForApproval(withRows.apply(rows.replace("Rev.02","Rev.04"))));
        var frozen = JsonUtils.parseObject(jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?",String.class,request.requestId()),Map.class);
        assertEquals(rows,frozen.get("ceCertificatesJson"));
        var frozenFacts = DccRegistrationCertificateFacts.parse((String)frozen.get("factsJson"));
        assertEquals(JsonUtils.parseArray(rows,DccRegistrationCertificateFacts.CeCertificate.class),frozenFacts.getCeCertificates());
        approveRequest(request.requestId());
        var result=service.approveRenewalRequest(1L,100L,request.requestId(),"ce-rows-approved");
        if (!withProject) {
            assertTrue(frozenFacts.boundProjectCodeIds().isEmpty());
            assertNull(certificateMapper.selectById(current.certificateId()).getProjectCodeId());
            assertTrue(DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(result.renewalSnapshotId())
                    .getFactsJson()).boundProjectCodeIds().isEmpty());
        }
        var saved=DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(result.renewalSnapshotId()).getFactsJson());
        assertEquals(explicitNone ? Boolean.TRUE : null, frozenFacts.getNoProjectCode());
        assertEquals(frozenFacts.getNoProjectCode(), saved.getNoProjectCode());
        assertEquals(frozenFacts.getCeCertificates(),saved.getCeCertificates());
        assertEquals(category,saved.getClassification());assertEquals(number,saved.getCertificateNo());
        assertEquals(facts.toJson(),snapshotMapper.selectById(original.getId()).getFactsJson());
    }

    @Test
    void ceRenewalApprovalFreezesAndReplaysSelectedClassificationWithoutChangingOtherFacts() {
        CurrentFixture current = seedCurrentCertificate();
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET effective_date = NULL WHERE id = ?", current.currentVersionId());
        var snapshot = snapshotMapper.selectById(current.currentSnapshotId());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setCertificateType("CE");
        facts.setEffectiveDate(LocalDate.of(2023,3,2));
        facts.setClassification("IIb");
        facts.setCertificateStatus("SUSPENDED");
        var revision = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
        revision.setRevision("Rev.1");
        revision.setCertificateNo("CERT-001");
        revision.setIssueDate(LocalDate.of(2022, 1, 1));
        facts.setCeCertificates(List.of(revision));
        snapshot.setFactsJson(facts.toJson());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json = ? WHERE id = ?", snapshot.getFactsJson(), snapshot.getId());
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf")))
                .thenReturn(9012L);
        var submitted = service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "ce-three-fields-submit", "trace-ce-three-fields", current.certificateId(), 1,
                current.currentVersionId(), LocalDate.of(2026, 8, 1), null,
                LocalDate.of(2031, 9, 1), null, "CE-002", "Class Ir", renewalApprovalFile()));
        assertEquals(current.currentVersionId(), certificateMapper.selectById(current.certificateId()).getCurrentVersionId());
        assertEquals("CURRENT", versionMapper.selectById(current.currentVersionId()).getStatus());
        String frozen = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id = ?",
                String.class, submitted.requestId());
        var detail = JsonUtils.parseObject(frozen, Map.class);
        assertEquals("CE", detail.get("certificateType"));
        assertNull(detail.get("effectiveDate"));
        assertEquals("CE-002", detail.get("certificateNo"));
        assertEquals("Class Ir", detail.get("classification"));
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status = 'APPROVED' WHERE id = ?", submitted.requestId()));
        var result = service.approveRenewalRequest(1L, 100L, submitted.requestId(), "ce-three-fields-approved");
        assertEquals("CURRENT", result.renewalVersionStatus());
        var renewal = versionMapper.selectById(result.renewalVersionId());
        assertEquals(LocalDate.of(2026,8,1),renewal.getEffectiveDate());
        assertEquals("CE-002", renewal.getCertificateNo());
        assertEquals("Class Ir", renewal.getClassification());
        assertEquals("OLD", versionMapper.selectById(current.currentVersionId()).getStatus());
        var saved = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                snapshotMapper.selectById(result.renewalSnapshotId()).getFactsJson());
        assertEquals("CE-002", saved.getCeCertificates().get(0).getCertificateNo());
        assertEquals(LocalDate.of(2022, 1, 1), saved.getCeCertificates().get(0).getIssueDate());
        assertEquals(facts.getFirstObtainedDate(), saved.getFirstObtainedDate());
        assertEquals(LocalDate.of(2026,8,1),saved.getEffectiveDate());
        assertEquals("SUSPENDED", saved.getCertificateStatus());
        assertEquals("Class Ir", saved.getClassification());
    }

    @Test
    void ceRenewalKeepsChangedSnapshotClassificationAndInitialDateButUsesRenewalApprovalAsEffectiveDate() {
        CurrentFixture current=seedCurrentCertificate();
        var snapshot=snapshotMapper.selectById(current.currentSnapshotId());
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setCertificateType("CE");facts.setClassification("IIb");facts.setEffectiveDate(LocalDate.of(2023,3,2));
        facts.setCertificateNo("CE-AFTER-CHANGE");
        facts.setExpiryDate(LocalDate.of(2025,12,31));
        facts.setCertificateStatus("EXPIRED");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),snapshot.getId());
        var result=uploadOrFail(new DccRegistrationCertificateRenewalCommand(
                1L,99L,"ce-changed-facts","trace-ce-changed-facts",current.certificateId(),1,
                current.currentVersionId(),current.stagedFileId(),LocalDate.of(2026,8,1),null,
                LocalDate.of(2031,9,1),null,"CE-RENEWED",null));
        var renewal=versionMapper.selectById(result.renewalVersionId());
        assertEquals("Class IIb",renewal.getClassification());
        assertEquals(LocalDate.of(2026,8,1),renewal.getEffectiveDate());
        assertEquals("II",versionMapper.selectById(current.currentVersionId()).getClassification());
        var saved=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(result.renewalSnapshotId()).getFactsJson());
        assertEquals("Class IIb",saved.getClassification());assertEquals(LocalDate.of(2026,8,1),saved.getEffectiveDate());
        assertEquals("VALID", saved.getCertificateStatus());
        assertEquals(facts.getFirstObtainedDate(),saved.getFirstObtainedDate());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void domesticRenewalWithoutCategoryChangeRetainsChangedSnapshotNumberAndClassification(boolean explicitNone) {
        CurrentFixture current=seedCurrentCertificate();
        var snapshot=snapshotMapper.selectById(current.currentSnapshotId());
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        if (explicitNone) {
            jdbcTemplate.update("UPDATE dcc_registration_certificate SET project_code_id=NULL,product_master_id=NULL WHERE id=?", current.certificateId());
            facts.setProjectCodeIds(List.of());
            facts.setProjectProduct(null);
            facts.setProjectProducts(List.of());
            facts.setNoProjectCode(true);
        }
        facts.setCertificateNo("DOM-CHANGED");facts.setClassification("III");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),snapshot.getId());
        var result=uploadOrFail(new DccRegistrationCertificateRenewalCommand(
                1L,99L,"dom-changed-facts","trace-dom-changed-facts",current.certificateId(),1,
                current.currentVersionId(),current.stagedFileId(),LocalDate.of(2026,8,1),LocalDate.of(2026,8,17),
                LocalDate.of(2031,9,1),false,null,null));
        var renewal=versionMapper.selectById(result.renewalVersionId());
        var saved = DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(result.renewalSnapshotId()).getFactsJson());
        assertEquals(facts.getNoProjectCode(), saved.getNoProjectCode());
        assertEquals(facts.boundProjectCodeIds(), saved.boundProjectCodeIds());
        assertEquals("DOM-CHANGED",renewal.getCertificateNo());assertEquals("第三类",renewal.getClassification());
        assertEquals("CERT-001",versionMapper.selectById(current.currentVersionId()).getCertificateNo());
        assertEquals("II",versionMapper.selectById(current.currentVersionId()).getClassification());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"true,true,false", "false,false,true", "false,false,false", "true,true,true"})
    void approvedChangesBeforeAndDuringRenewalUseActualApprovalDatesIgnoringOldSelection(
            boolean voidOriginal, boolean voidA, boolean voidB) {
        CurrentFixture current = seedCurrentCertificate();
        if (count("SELECT COUNT(*) FROM mdm_enterprise WHERE tenant_id=1 AND id=10") == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mdm_enterprise (id, enterprise_code, name, type, status, tenant_id, deleted)
                    VALUES (10, 'OWNER-10', 'Company A', 'OWNED_COMPANY', 'ENABLE', 1, 0)
                    """);
        }
        AtomicLong fileIds = new AtomicLong(9100);
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenAnswer(call -> fileIds.incrementAndGet());
        Long a = approveProductChange(current, "A");
        Long b = approveProductChange(current, "B");
        List<Long> selected = new ArrayList<>();
        if (voidA) selected.add(a);
        if (voidB) selected.add(b);
        var command = new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "renewal-abc", "trace-renewal-abc", current.certificateId(),
                certificateMapper.selectById(current.certificateId()).getRowVersion(), current.currentVersionId(),
                LocalDate.of(2026, 8, 17), LocalDate.of(2026, 8, 20), LocalDate.of(2031, 9, 1),
                false, null, null, renewalApprovalFile(), List.of(), List.of(), List.of(), List.of(),
                List.of(), voidOriginal, selected);
        var submission = service.submitRenewalForApproval(command);
        assertEquals(submission.requestId(), service.submitRenewalForApproval(command).requestId());
        approveRequest(submission.requestId());
        var pending = service.approveRenewalRequest(1L, 100L, submission.requestId(), "renewal-approved");
        assertEquals("PENDING_EFFECTIVE", pending.renewalVersionStatus());
        Long c = businessClock.runAt(LocalDate.of(2026, 8, 18).atStartOfDay(), () -> approveProductChange(current, "C"));
        var before = certificateMapper.selectById(current.certificateId());
        assertEquals(current.currentVersionId(), before.getCurrentVersionId());
        assertEquals("CURRENT", versionMapper.selectById(current.currentVersionId()).getStatus());
        assertEquals(3, count("""
                SELECT COUNT(*) FROM dcc_registration_certificate_change ch
                  JOIN dcc_registration_certificate_file f ON f.owner_id=ch.id AND f.owner_type='CHANGE'
                   AND f.tenant_id=ch.tenant_id AND f.status='BOUND' AND f.file_kind='CHANGE_APPROVAL'
                 WHERE ch.certificate_id=? AND ch.source_version_id=? AND ch.status='APPLIED'
                """, current.certificateId(), current.currentVersionId()));
        var activation = new DccRegistrationCertificateActivationCommand(1L, 100L, "activate-abc", "trace-activate-abc",
                current.certificateId(), before.getRowVersion(), current.currentVersionId(), pending.renewalVersionId());
        var due = LocalDate.of(2026, 8, 20).atStartOfDay();
        var result = businessClock.runAt(due, () -> activations.activateDueCandidate(activation));
        var saved = snapshotMapper.selectById(result.currentSnapshotId());
        assertEquals("Product C approved", saved.getProductName());
        assertEquals(c, saved.getSourceChangeId());
        assertEquals(pending.renewalVersionId(), saved.getVersionId());
        assertEquals("OLD", versionMapper.selectById(current.currentVersionId()).getStatus());
        var retained = List.of(a, b, c).stream().sorted().toList();
        assertEquals(retained, DccRegistrationCertificateFacts.parse(saved.getFactsJson()).getDomesticChangeIds());
        for (Long id : List.of(a, b, c)) {
            assertEquals("APPLIED", jdbcTemplate.queryForObject(
                    "SELECT status FROM dcc_registration_certificate_change WHERE id=?", String.class, id));
        }
        assertEquals(result.currentSnapshotId(),
                businessClock.runAt(due, () -> activations.activateDueCandidate(activation)).currentSnapshotId());
        assertEquals(List.of(a, b, c), jdbcTemplate.queryForList("""
                SELECT ch.id FROM dcc_registration_certificate_activation_replay r
                  JOIN dcc_registration_certificate_change ch ON ch.event_id=r.source_event_id AND ch.tenant_id=r.tenant_id
                 WHERE r.certificate_id=? ORDER BY r.applied_sequence
                """, Long.class, current.certificateId()));
    }

    private Long approveProductChange(CurrentFixture current, String key) {
        Long requestId = changes.submitChangeForApproval(new DccRegistrationCertificateChangeCommand(
                1L, 99L, "change-" + key, "trace-" + key, current.certificateId(),
                certificateMapper.selectById(current.certificateId()).getRowVersion(), businessClock.businessDate(),
                Map.of("PRODUCT_NAME", "Product " + key + " approved"), null, null, null, null, null,
                new MockMultipartFile("file", key + ".pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf(key))));
        approveRequest(requestId);
        return changes.approveChangeRequest(1L, 100L, requestId, "approve-" + key).changeId();
    }

    private void approveRequest(Long requestId) {
        assertEquals(1, jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_access_request SET status='APPROVED'
                 WHERE tenant_id=1 AND id=? AND status='SUBMITTED'
                """, requestId));
    }

    @Test
    void sameCategoryRenewalCreatesPendingCandidateAndKeepsCurrentActive() {
        CurrentFixture current = seedCurrentCertificate();
        DccRegistrationCertificateRenewalCommand command = sameCategoryCommand(
                current.certificateId(), current.currentVersionId(), current.stagedFileId(), "renewal-1");

        DccRegistrationCertificateRenewalResult result = uploadOrFail(command);

        assertEquals(current.certificateId(), result.certificateId());
        assertEquals("ACTIVE", result.masterStatus());
        assertEquals("PENDING_EFFECTIVE", result.renewalVersionStatus());
        assertFalse(result.renewalUploadMissing());

        DccRegistrationCertificateDO certificate = certificateMapper.selectById(current.certificateId());
        assertEquals("ACTIVE", certificate.getStatus());
        assertEquals(current.currentVersionId(), certificate.getCurrentVersionId());
        assertEquals(result.renewalVersionId(), certificate.getPendingVersionId());
        assertEquals(current.currentSnapshotId(), certificate.getCurrentSnapshotId());
        assertEquals(2, certificate.getRowVersion());

        DccRegistrationCertificateVersionDO renewal = versionMapper.selectById(result.renewalVersionId());
        assertEquals("RENEWAL_CERTIFICATE", renewal.getVersionType());
        assertEquals("PENDING_EFFECTIVE", renewal.getStatus());
        assertEquals(2, renewal.getVersionNo());
        assertEquals(current.currentSnapshotId(), renewal.getBaseSnapshotId());
        assertEquals("CERT-001", renewal.getCertificateNo());
        assertEquals("第二类", renewal.getClassification());
        assertEquals(false, renewal.getCategoryChanged());
        assertEquals(LocalDate.of(2026, 8, 1), renewal.getApprovalDate());
        assertEquals(LocalDate.of(2026, 9, 1), renewal.getEffectiveDate());
        assertEquals(LocalDate.of(2031, 9, 1), renewal.getExpiryDate());

        DccRegistrationCertificateSnapshotDO snapshot = snapshotMapper.selectById(result.renewalSnapshotId());
        assertEquals(renewal.getId(), snapshot.getVersionId());
        assertEquals("Product A", snapshot.getProductName());
        assertEquals("Registrant", snapshot.getRegistrantName());
        assertEquals("Model", snapshot.getModelSpecification());
        assertEquals("Structure", snapshot.getStructureComposition());
        assertEquals("Use", snapshot.getIntendedUse());
        assertEquals("Requirements", snapshot.getTechnicalRequirements());
        assertEquals("Residence", snapshot.getResidenceAddress());
        assertEquals("Production", snapshot.getProductionAddress());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot_entrusted "
                + "WHERE tenant_id = 1 AND snapshot_id = ?", snapshot.getId()));

        DccRegistrationCertificateFileDO file = fileMapper.selectById(current.stagedFileId());
        assertEquals(result.renewalVersionId(), file.getOwnerId());
        assertEquals("BOUND", file.getStatus());
        assertNotNull(file.getBoundAt());
        assertEquals(99L, file.getBoundBy());

        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event "
                + "WHERE tenant_id = 1 AND certificate_id = ? AND event_type = 'RENEWAL_UPLOADED'",
                current.certificateId()));
        assertFalse(service.isRenewalUploadMissing(1L, current.certificateId()));

        verify(projectionService).registerReadyCandidate(any(), any(), any(),
                eq(current.certificateId()), eq(result.renewalVersionId()), eq("2"),
                eq("PENDING_EFFECTIVE"), eq(99L), anyString());
        verify(businessEventNotifier).notifyRenewalCandidateUploaded(
                eq(1L), eq(10L), eq(current.certificateId()), eq(result.renewalVersionId()),
                eq(99L), eq("renewal-1"), eq("Product A"), eq("CERT-001"),
                eq(LocalDate.of(2026, 9, 1)), eq(LocalDate.of(2031, 9, 1)), eq("DOMESTIC"));
    }

    @Test
    void renewalCandidateBindsBusinessFileToProjectCodeRegistrationCategory() {
        CurrentFixture current = seedCurrentCertificate();

        DccRegistrationCertificateRenewalResult result = uploadOrFail(sameCategoryCommand(
                current.certificateId(), current.currentVersionId(), current.stagedFileId(),
                "renewal-project-category"));

        verify(projectCodeFileAssociationService).bindVersionRegistrationFile(
                1L, result.renewalVersionId(), result.businessFileId(), 99L);
    }

    @Test
    void categoryChangedRenewalCreatesPendingCandidateWithNewCertificateNoAndCategory() {
        CurrentFixture current = seedCurrentCertificate();

        DccRegistrationCertificateRenewalResult result = uploadOrFail(categoryChangedCommand(
                current.certificateId(), current.currentVersionId(), current.stagedFileId(), "renewal-category-1"));

        DccRegistrationCertificateVersionDO renewal = versionMapper.selectById(result.renewalVersionId());
        assertEquals("CERT-002", renewal.getCertificateNo());
        assertEquals("第三类", renewal.getClassification());
        assertEquals(true, renewal.getCategoryChanged());
        assertEquals(current.currentVersionId(),
                certificateMapper.selectById(current.certificateId()).getCurrentVersionId());
        assertEquals(result.renewalVersionId(),
                certificateMapper.selectById(current.certificateId()).getPendingVersionId());
        verify(businessEventNotifier).notifyRenewalCandidateUploaded(
                eq(1L), eq(10L), eq(current.certificateId()), eq(result.renewalVersionId()),
                eq(99L), eq("renewal-category-1"), eq("Product A"), eq("CERT-002"),
                eq(LocalDate.of(2026, 9, 1)), eq(LocalDate.of(2031, 9, 1)), eq("DOMESTIC"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"2026-07-31,false", "2026-08-01,false", "2026-08-02,false", "2026-08-02,true"})
    void lateStructuredChangeUsesItsApprovalDateAndPreservesOriginalSnapshot(String approvalDate, boolean administratorEdited) {
        CurrentFixture current = prepareRenewalWithFiles(false);
        jdbcTemplate.update("""
                INSERT INTO mdm_enterprise (id, enterprise_code, name, type, status, tenant_id, deleted)
                SELECT 10, 'OWNER-10', 'Company A', 'OWNED_COMPANY', 'ENABLE', 1, 0
                 WHERE NOT EXISTS (SELECT 1 FROM mdm_enterprise WHERE id=10 AND tenant_id=1)
                """);
        String oldName = snapshotMapper.selectById(current.currentSnapshotId()).getProductName();
        Long requestId = changes.submitChangeForApproval(new DccRegistrationCertificateChangeCommand(
                1L, 99L, "late-change", "late-change", current.certificateId(), 1, LocalDate.parse(approvalDate),
                Map.of("PRODUCT_NAME", "Late approved name"), null, null, null, null, null,
                new MockMultipartFile("file", "late.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("late"))));
        var renewal = uploadOrFail(new DccRegistrationCertificateRenewalCommand(
                1L, 99L, "late-change-renewal", "late-change-renewal", current.certificateId(), 1,
                current.currentVersionId(), current.stagedFileId(), LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 17), LocalDate.of(2031, 9, 1), false, null, null));
        Long administratorSnapshotId = null;
        if (administratorEdited) {
            var master = certificateMapper.selectById(current.certificateId());
            var corrected = snapshotMapper.selectById(master.getCurrentSnapshotId());
            corrected.setId(null);
            corrected.setRevisionNo(corrected.getRevisionNo() + 1);
            corrected.setProductName("Administrator corrected name");
            assertEquals(1, snapshotMapper.insert(corrected));
            administratorSnapshotId = corrected.getId();
            assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate SET current_snapshot_id=?, row_version=row_version+1 WHERE id=?",
                    corrected.getId(), current.certificateId()));
        }
        approveRequest(requestId);
        if (administratorEdited) {
            assertThrows(ServiceException.class, () -> businessClock.runAt(LocalDate.of(2026, 8, 18).atStartOfDay(),
                    () -> changes.approveChangeRequest(1L, 100L, requestId, "late-change-approved")));
            var persisted = certificateMapper.selectById(current.certificateId());
            assertEquals(administratorSnapshotId, persisted.getCurrentSnapshotId());
            assertEquals("Administrator corrected name", snapshotMapper.selectById(administratorSnapshotId).getProductName());
            assertEquals(oldName, snapshotMapper.selectById(current.currentSnapshotId()).getProductName());
            assertEquals("PENDING_APPROVAL", jdbcTemplate.queryForObject("SELECT status FROM dcc_registration_certificate_change WHERE approval_request_id=?", String.class, requestId));
            return;
        }
        var result = businessClock.runAt(LocalDate.of(2026, 8, 18).atStartOfDay(),
                () -> changes.approveChangeRequest(1L, 100L, requestId, "late-change-approved"));
        boolean retained = !LocalDate.parse(approvalDate).isBefore(LocalDate.of(2026, 8, 1));
        assertEquals(retained ? "APPLIED" : "VOIDED", result.status());
        var master = certificateMapper.selectById(current.certificateId());
        assertEquals(renewal.renewalVersionId(), master.getCurrentVersionId());
        assertEquals(oldName, snapshotMapper.selectById(current.currentSnapshotId()).getProductName());
        assertEquals(retained ? "Late approved name" : oldName,
                snapshotMapper.selectById(master.getCurrentSnapshotId()).getProductName());
        if (retained) {
            var facts = DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(master.getCurrentSnapshotId()).getFactsJson());
            assertTrue(facts.getDomesticChangeIds().contains(result.changeId()));
            assertEquals(renewal.renewalVersionId(), snapshotMapper.selectById(master.getCurrentSnapshotId()).getVersionId());
        }
    }

    @Test
    void dueRenewalActivatesImmediatelyAndAllowsAnotherRenewal() {
        CurrentFixture current = seedCurrentCertificate();

        DccRegistrationCertificateRenewalResult firstRenewal = uploadOrFail(
                new DccRegistrationCertificateRenewalCommand(
                        1L, 99L, "renewal-due-now-1", "trace-renewal-due-now-1",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 17),
                        LocalDate.of(2031, 9, 1), false, null, null));

        assertEquals("CURRENT", firstRenewal.renewalVersionStatus());
        DccRegistrationCertificateDO activated = certificateMapper.selectById(current.certificateId());
        assertEquals(firstRenewal.renewalVersionId(), activated.getCurrentVersionId());
        assertNull(activated.getPendingVersionId());
        assertEquals(3, activated.getRowVersion());
        assertEquals("OLD", versionMapper.selectById(current.currentVersionId()).getStatus());
        assertEquals("CURRENT", versionMapper.selectById(firstRenewal.renewalVersionId()).getStatus());

        Long nextFileId = seedStagedFile(firstRenewal.renewalVersionId(), 7002L);
        DccRegistrationCertificateRenewalResult nextRenewal = uploadOrFail(
                new DccRegistrationCertificateRenewalCommand(
                        1L, 99L, "renewal-after-due-2", "trace-renewal-after-due-2",
                        current.certificateId(), 3, firstRenewal.renewalVersionId(), nextFileId,
                        LocalDate.of(2026, 8, 17), LocalDate.of(2031, 9, 2),
                        LocalDate.of(2036, 9, 1), false, null, null));

        assertEquals("PENDING_EFFECTIVE", nextRenewal.renewalVersionStatus());
        assertEquals(firstRenewal.renewalVersionId(),
                certificateMapper.selectById(current.certificateId()).getCurrentVersionId());
        assertEquals(nextRenewal.renewalVersionId(),
                certificateMapper.selectById(current.certificateId()).getPendingVersionId());
        var secondActivation = new DccRegistrationCertificateActivationCommand(1L, 99L, "second-renewal-switch", "second-renewal-switch",
                current.certificateId(), 4, firstRenewal.renewalVersionId(), nextRenewal.renewalVersionId());
        var secondResult = businessClock.runAt(LocalDate.of(2031, 9, 2).atStartOfDay(),
                () -> activations.activateDueCandidate(secondActivation));
        assertEquals(nextRenewal.renewalVersionId(), secondResult.currentVersionId());
        assertEquals(LocalDate.of(2036, 9, 1), versionMapper.selectById(secondResult.currentVersionId()).getExpiryDate());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=? AND status='CURRENT'", current.certificateId()));
        assertEquals(2, count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=? AND status='OLD'", current.certificateId()));
        assertEquals(2, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event WHERE certificate_id=? AND event_type='ACTIVATION_APPLIED'", current.certificateId()));
        assertEquals(secondResult.currentSnapshotId(), businessClock.runAt(LocalDate.of(2031, 9, 3).atStartOfDay(),
                () -> activations.activateDueCandidate(secondActivation)).currentSnapshotId());
    }

    @Test
    void revocationVoidsPendingRenewalAndRejectsLateApprovalAndFutureActivation() {
        CurrentFixture current = prepareRenewalWithFiles(false);
        Long currentFile = seedStagedFile(current.currentVersionId(), 7002L);
        assertEquals(1, jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_file SET status='BOUND', bound_at=CURRENT_TIMESTAMP, bound_by=99
                 WHERE id=? AND owner_id=? AND status='STAGED'
                """, currentFile, current.currentVersionId()));
        Long requestId = changes.submitChangeForApproval(new DccRegistrationCertificateChangeCommand(
                1L, 99L, "before-revocation", "before-revocation", current.certificateId(), 1, LocalDate.of(2026, 8, 1),
                Map.of("PRODUCT_NAME", "Must not become current"), null, null, null, null, null,
                new MockMultipartFile("file", "revocation-late.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("late"))));
        var pending = uploadOrFail(sameCategoryCommand(current.certificateId(), current.currentVersionId(), current.stagedFileId(), "pending-before-revocation"));
        var before = certificateMapper.selectById(current.certificateId());
        var revoked = changes.voidCertificate(new DccRegistrationCertificateChangeCommand(
                1L, 99L, "revoke-chain", "revoke-chain", current.certificateId(), before.getRowVersion(), LocalDate.of(2026, 8, 17),
                Map.of(), null, null, null, null, "Isolated test revocation", null), "123456");
        assertEquals("VOIDED", revoked.status());
        assertEquals("VOIDED", fileMapper.selectById(currentFile).getStatus());
        assertEquals("VOIDED", versionMapper.selectById(pending.renewalVersionId()).getStatus());
        assertNull(certificateMapper.selectById(current.certificateId()).getPendingVersionId());
        approveRequest(requestId);
        assertThrows(ServiceException.class, () -> changes.approveChangeRequest(1L, 100L, requestId, "late-after-revocation"));
        var due = new DccRegistrationCertificateActivationCommand(1L, 99L, "revoked-due", "revoked-due", current.certificateId(),
                before.getRowVersion(), current.currentVersionId(), pending.renewalVersionId());
        assertThrows(ServiceException.class, () -> businessClock.runAt(LocalDate.of(2026, 9, 2).atStartOfDay(),
                () -> activations.activateDueCandidate(due)));
        assertEquals("VOIDED", certificateMapper.selectById(current.certificateId()).getStatus());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=? AND status='CURRENT'", current.certificateId()));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event WHERE certificate_id=? AND event_type='ACTIVATION_APPLIED'", current.certificateId()));
        assertNotNull(snapshotMapper.selectById(current.currentSnapshotId()));
    }

    @Test
    void renewalDateValidationReportsSpecificBusiness400Reasons() {
        LocalDate approval = LocalDate.of(2026, 8, 1), effective = LocalDate.of(2026, 9, 1), expiry = LocalDate.of(2031, 9, 1);
        assertDateFailure(false, null, effective, expiry, "请填写批准日期");
        assertDateFailure(false, approval, null, expiry, "请填写生效日期");
        assertDateFailure(false, approval, effective, null, "请填写有效期至");
        assertDateFailure(false, effective, approval, expiry, "批准日期不能晚于生效日期");
        assertDateFailure(false, approval, expiry, effective, "生效日期必须早于有效期至");
        assertDateFailure(true, approval, effective, expiry, "CE续证不允许修改生效日期");
        assertDateFailure(true, expiry, null, approval, "批准日期必须早于有效期至");
    }

    private void assertDateFailure(boolean ce, LocalDate approval, LocalDate effective, LocalDate expiry, String message) {
        var error = assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "validateRenewalDates", ce, LocalDate.of(2021, 1, 1), approval, effective, expiry));
        assertEquals(400, error.getCode());
        assertEquals(message, error.getMessage());
    }

    @Test
    void domesticRenewalStillRequiresEffectiveDateAndCategoryDecision() {
        CurrentFixture current = seedCurrentCertificate();
        var missingDate = assertThrows(ServiceException.class, () -> service.uploadRenewalCandidate(
                new DccRegistrationCertificateRenewalCommand(1L, 99L, "domestic-missing-date", "trace-domestic-missing-date",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), null, LocalDate.of(2031, 9, 1), false, null, null)));
        assertEquals(400, missingDate.getCode());
        assertEquals("请填写生效日期", missingDate.getMessage());
        var missingCategory = assertThrows(ServiceException.class, () -> service.uploadRenewalCandidate(
                new DccRegistrationCertificateRenewalCommand(1L, 99L, "domestic-missing-category", "trace-domestic-missing-category",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2031, 9, 1), null, null, null)));
        assertEquals(REGISTRATION_CERTIFICATE_RENEWAL_CATEGORY_CHANGE_REQUIRED.getCode(), missingCategory.getCode());
        assertNull(certificateMapper.selectById(current.certificateId()).getPendingVersionId());
    }

    @Test
    void domesticRenewalRejectsInternationalClassification() {
        CurrentFixture current = seedCurrentCertificate();
        var error = assertThrows(ServiceException.class, () -> service.uploadRenewalCandidate(
                new DccRegistrationCertificateRenewalCommand(1L, 99L, "invalid-class", "trace-invalid-class",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), true, "NEW-CN", "Class IIa")));
        assertEquals("请选择当前注册证类型对应的产品分类", error.getMessage());
    }

    @Test
    void categoryChangedRenewalRequiresBothCertificateNoAndClassification() {
        CurrentFixture current = seedCurrentCertificate();

        ServiceException missingCertificateNo = assertThrows(ServiceException.class,
                () -> service.uploadRenewalCandidate(new DccRegistrationCertificateRenewalCommand(
                        1L, 99L, "renewal-category-missing-no", "trace-renewal-category-missing-no",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), true, " ", "III")));
        assertEquals(REGISTRATION_CERTIFICATE_RENEWAL_CATEGORY_CHANGE_REQUIRED.getCode(),
                missingCertificateNo.getCode());

        ServiceException missingClassification = assertThrows(ServiceException.class,
                () -> service.uploadRenewalCandidate(new DccRegistrationCertificateRenewalCommand(
                        1L, 99L, "renewal-category-missing-class", "trace-renewal-category-missing-class",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), true, "CERT-002", " ")));
        assertEquals(REGISTRATION_CERTIFICATE_RENEWAL_CATEGORY_CHANGE_REQUIRED.getCode(),
                missingClassification.getCode());
    }

    @Test
    void categoryUnchangedRenewalRejectsCategoryFields() {
        CurrentFixture current = seedCurrentCertificate();

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.uploadRenewalCandidate(new DccRegistrationCertificateRenewalCommand(
                        1L, 99L, "renewal-category-forbidden", "trace-renewal-category-forbidden",
                        current.certificateId(), 1, current.currentVersionId(), current.stagedFileId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, "CERT-002", null)));

        assertEquals(REGISTRATION_CERTIFICATE_RENEWAL_FIELD_FORBIDDEN.getCode(), error.getCode());
    }

    @Test
    void sameCategoryRenewalAutomaticallyUsesTheOnlyStagedRegistrationFileWhenIdIsOmitted() {
        CurrentFixture current = seedCurrentCertificate();

        DccRegistrationCertificateRenewalResult result = uploadOrFail(sameCategoryCommand(
                current.certificateId(), current.currentVersionId(), null, "renewal-auto-file-1"));

        assertEquals(current.stagedFileId(), result.businessFileId());
        assertEquals(result.renewalVersionId(), fileMapper.selectById(current.stagedFileId()).getOwnerId());
        assertEquals("BOUND", fileMapper.selectById(current.stagedFileId()).getStatus());
    }

    @Test
    void renewalSubmissionReplayKeepsOriginalRequestAcrossDecisionsAndRejectsAnotherActor() {
        CurrentFixture current = seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf"))).thenReturn(9001L);
        var command = new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "retry-actor", "trace-retry-actor", current.certificateId(), 1, current.currentVersionId(),
                LocalDate.of(2026,8,1), LocalDate.of(2026,9,1), LocalDate.of(2031,9,1), false, null, null, renewalApprovalFile());
        var original = service.submitRenewalForApproval(command);
        for (String status : List.of("SUBMITTED", "APPROVED", "REJECTED")) {
            jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status=?, reject_reason=? WHERE id=?", status, "REJECTED".equals(status) ? "retry test rejection" : null, original.requestId());
            var replay = service.submitRenewalForApproval(command);
            assertEquals(original.requestId(), replay.requestId());
            assertEquals(status, replay.requestStatus());
        }
        var otherActor = new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 100L, "retry-actor", "trace-other-actor", current.certificateId(), 1, current.currentVersionId(),
                LocalDate.of(2026,8,1), LocalDate.of(2026,9,1), LocalDate.of(2031,9,1), false, null, null, renewalApprovalFile());
        var denied = assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(otherActor));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT.getCode(), denied.getCode());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE request_key='retry-actor'"));
    }

    @Test
    void submittedRenewalApprovalMakesRenewalUploadNotMissingBeforeManagerApproval() {
        CurrentFixture current = seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf")))
                .thenReturn(9001L);

        DccRegistrationCertificateRenewalSubmitResult result = service.submitRenewalForApproval(
                new DccRegistrationCertificateRenewalSubmitCommand(
                        1L, 99L, "renewal-approval-pending-1", "trace-renewal-approval-pending-1",
                        current.certificateId(), 1, current.currentVersionId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile()));

        assertEquals("SUBMITTED", result.requestStatus());
        assertFalse(service.isRenewalUploadMissing(1L, current.certificateId()));
        assertNull(certificateMapper.selectById(current.certificateId()).getPendingVersionId());
        String detailJson = jdbcTemplate.queryForObject("""
                SELECT detail_json
                  FROM dcc_registration_certificate_access_request
                 WHERE tenant_id = 1
                   AND request_key = 'renewal-approval-pending-1'
                """, String.class);
        Map<?, ?> detail = JsonUtils.parseObject(detailJson, Map.class);
        assertEquals("CERT-001", detail.get("certificateNo"));
        assertEquals("第二类", detail.get("classification"));
        assertEquals("Product A", detail.get("productName"));
        assertEquals("Company A", detail.get("ownerCompanyName"));
        assertEquals(1, count("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_access_request r
                  JOIN dcc_registration_certificate_access_request_file rf
                    ON rf.tenant_id = r.tenant_id
                   AND rf.request_id = r.id
                   AND rf.file_kind = 'REGISTRATION_CERTIFICATE'
                   AND rf.status = 'REQUESTED'
                  JOIN dcc_registration_certificate_file f
                    ON f.tenant_id = r.tenant_id
                   AND f.id = rf.business_file_id
                   AND f.owner_type = 'VERSION'
                   AND f.owner_id = ?
                   AND f.file_kind = 'REGISTRATION_CERTIFICATE'
                   AND f.status = 'STAGED'
                 WHERE r.tenant_id = 1
                   AND r.certificate_id = ?
                   AND r.request_type = 'UPLOAD_CERTIFICATE'
                   AND r.status IN ('SUBMITTED', 'BPM_BOUND')
                   AND r.deleted = 0
                """, current.currentVersionId(), current.certificateId()));
    }

    @Test
    void submittedSameCategoryRenewalApprovalIgnoresSummaryCategoryFields() {
        CurrentFixture current = seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(), eq("application/pdf")))
                .thenReturn(9002L);

        DccRegistrationCertificateRenewalSubmitResult submitResult = service.submitRenewalForApproval(
                new DccRegistrationCertificateRenewalSubmitCommand(
                        1L, 99L, "renewal-approval-same-category", "trace-renewal-approval-same-category",
                        current.certificateId(), 1, current.currentVersionId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile()));
        assertEquals(1, jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_access_request
                   SET status = 'APPROVED'
                 WHERE tenant_id = 1
                   AND id = ?
                """, submitResult.requestId()));

        DccRegistrationCertificateRenewalResult approveResult = service.approveRenewalRequest(
                1L, 100L, submitResult.requestId(), "renewal-approval-same-category-approved");

        DccRegistrationCertificateVersionDO renewal = versionMapper.selectById(approveResult.renewalVersionId());
        assertEquals("CERT-001", renewal.getCertificateNo());
        assertEquals("第二类", renewal.getClassification());
        assertEquals(false, renewal.getCategoryChanged());
    }

    @Test
    void concurrentRenewalSubmissionsCreateOnlyOneOpenApproval() throws Exception {
        CurrentFixture current = seedCurrentCertificate();
        CountDownLatch uploadsEntered = new CountDownLatch(2);
        AtomicLong infraFileId = new AtomicLong(9100L);
        when(fileService.createFileAndReturnId(any(byte[].class), eq("renewal.pdf"), anyString(),
                eq("application/pdf"))).thenAnswer(invocation -> {
            uploadsEntered.countDown();
            uploadsEntered.await(500, TimeUnit.MILLISECONDS);
            return infraFileId.incrementAndGet();
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> submitOutcome(current, "renewal-submit-race-1"),
                    () -> submitOutcome(current, "renewal-submit-race-2"));
            List<Future<Object>> futures = pool.invokeAll(calls);
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get());
            }

            assertEquals(1, outcomes.stream()
                    .filter(DccRegistrationCertificateRenewalSubmitResult.class::isInstance).count());
            assertEquals(1, outcomes.stream()
                    .filter(ServiceException.class::isInstance)
                    .map(ServiceException.class::cast)
                    .filter(error -> error.getCode().equals(REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT.getCode()))
                    .count());
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request "
                + "WHERE tenant_id = 1 AND certificate_id = ? AND status = 'SUBMITTED'",
                current.certificateId()));
    }

    @Test
    void submittedRenewalApprovalRejectsFutureApprovalDateAsApprovalDateInvalid() {
        CurrentFixture current = seedCurrentCertificate();

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                        1L, 99L, "renewal-future-approval", "trace-renewal-future-approval",
                        current.certificateId(), 1, current.currentVersionId(),
                        LocalDate.of(2026, 8, 18), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile())));

        assertEquals(400, error.getCode());
        assertEquals("批准日期不能晚于当前日期", error.getMessage());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request "
                + "WHERE tenant_id = 1 AND request_key = ?", "renewal-future-approval"));
    }

    @Test
    void submittedRenewalApprovalRejectsInvalidDateOrderAsDateOrderInvalid() {
        CurrentFixture current = seedCurrentCertificate();

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                        1L, 99L, "renewal-date-order", "trace-renewal-date-order",
                        current.certificateId(), 1, current.currentVersionId(),
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 1), false, null, null, renewalApprovalFile())));

        assertEquals(400, error.getCode());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request "
                + "WHERE tenant_id = 1 AND request_key = ?", "renewal-date-order"));
    }

    @Test
    void submittedRenewalApprovalStillRejectsRealCurrentVersionMismatchAsBaseConflict() {
        CurrentFixture current = seedCurrentCertificate();

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                        1L, 99L, "renewal-wrong-base", "trace-renewal-wrong-base",
                        current.certificateId(), 1, current.currentVersionId() + 1,
                        LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile())));

        assertEquals(REGISTRATION_CERTIFICATE_RENEWAL_BASE_CONFLICT.getCode(), error.getCode());
    }

    @Test
    void renewalApprovalRejectsAdministratorCorrectedSourceWithoutCreatingACandidate() {
        CurrentFixture current = prepareRenewalWithFiles(false);
        var submitted = service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "renewal-before-source-correction", "renewal-before-source-correction", current.certificateId(), 1,
                current.currentVersionId(), LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile()));
        var corrected = snapshotMapper.selectById(current.currentSnapshotId());
        corrected.setId(null);
        corrected.setRevisionNo(corrected.getRevisionNo() + 1);
        corrected.setProductName("Administrator source correction");
        assertEquals(1, snapshotMapper.insert(corrected));
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate SET current_snapshot_id=?, row_version=row_version+1 WHERE id=?",
                corrected.getId(), current.certificateId()));
        approveRequest(submitted.requestId());
        assertThrows(ServiceException.class, () -> service.approveRenewalRequest(1L, 100L, submitted.requestId(), "stale-renewal-approval"));
        var persisted = certificateMapper.selectById(current.certificateId());
        assertNull(persisted.getPendingVersionId());
        assertEquals(corrected.getId(), persisted.getCurrentSnapshotId());
        assertEquals("Administrator source correction", snapshotMapper.selectById(corrected.getId()).getProductName());
        assertNotNull(snapshotMapper.selectById(current.currentSnapshotId()));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE certificate_id=? AND version_type='RENEWAL_CERTIFICATE'", current.certificateId()));
    }

    @Test
    void renewalCommandCarriesDatesFileAndCategoryChangeIdentity() {
        List<String> componentNames = java.util.Arrays.stream(
                        DccRegistrationCertificateRenewalCommand.class.getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName)
                .toList();

        assertEquals(List.of("tenantId", "actorId", "idempotencyKey", "requestTraceId",
                "certificateId", "expectedRowVersion", "currentVersionId", "businessFileId",
                "approvalDate", "effectiveDate", "expiryDate",
                "categoryChanged", "certificateNo", "classification", "voidOriginalCertificate", "voidChangeIds", "ceCertificatesJson"), componentNames);
    }

    @Test
    void concurrentRenewalUploadsCannotCreateASecondPendingCandidate() throws Exception {
        CurrentFixture current = seedCurrentCertificate();
        Long secondFile = seedStagedFile(current.currentVersionId(), 7002L);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> outcome(() -> service.uploadRenewalCandidate(sameCategoryCommand(
                            current.certificateId(), current.currentVersionId(), current.stagedFileId(), "renewal-race-1"))),
                    () -> outcome(() -> service.uploadRenewalCandidate(sameCategoryCommand(
                            current.certificateId(), current.currentVersionId(), secondFile, "renewal-race-2"))));
            List<Future<Object>> futures = pool.invokeAll(calls);
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get());
            }
            long successes = outcomes.stream()
                    .filter(DccRegistrationCertificateRenewalResult.class::isInstance)
                    .count();
            long pendingConflicts = outcomes.stream()
                    .filter(ServiceException.class::isInstance)
                    .map(ServiceException.class::cast)
                    .filter(error -> error.getCode().equals(REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT.getCode()))
                    .count();
            assertEquals(1, successes, "exactly one concurrent renewal upload should win");
            assertEquals(1, pendingConflicts, "the loser must fail as pending conflict");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_version "
                + "WHERE tenant_id = 1 AND certificate_id = ? AND status = 'PENDING_EFFECTIVE'",
                current.certificateId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event "
                + "WHERE tenant_id = 1 AND certificate_id = ? AND event_type = 'RENEWAL_UPLOADED'",
                current.certificateId()));
    }

    @Test
    void voidingPendingCandidateRecomputesRenewalUploadMissingFromRemainingFacts() {
        CurrentFixture current = seedCurrentCertificate();
        DccRegistrationCertificateRenewalResult uploaded = uploadOrFail(sameCategoryCommand(
                current.certificateId(), current.currentVersionId(), current.stagedFileId(), "renewal-void-1"));
        assertFalse(service.isRenewalUploadMissing(1L, current.certificateId()));

        DccRegistrationCertificateRenewalResult voided = voidOrFail(
                1L, 99L, "renewal-void-2", "trace-void-2",
                current.certificateId(), 2, uploaded.renewalVersionId(), "obsolete renewal file");

        assertEquals(current.certificateId(), voided.certificateId());
        assertEquals("ACTIVE", voided.masterStatus());
        assertTrue(voided.renewalUploadMissing());
        DccRegistrationCertificateDO certificate = certificateMapper.selectById(current.certificateId());
        assertEquals(current.currentVersionId(), certificate.getCurrentVersionId());
        assertNull(certificate.getPendingVersionId());
        assertEquals(3, certificate.getRowVersion());
        assertEquals("VOIDED", versionMapper.selectById(uploaded.renewalVersionId()).getStatus());
        assertEquals("VOIDED", fileMapper.selectById(uploaded.businessFileId()).getStatus());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event "
                + "WHERE tenant_id = 1 AND certificate_id = ? AND event_type = 'CANDIDATE_VOIDED'",
                current.certificateId()));
        assertTrue(service.isRenewalUploadMissing(1L, current.certificateId()));
    }

    private DccRegistrationCertificateRenewalResult uploadOrFail(DccRegistrationCertificateRenewalCommand command) {
        try {
            return service.uploadRenewalCandidate(command);
        } catch (RuntimeException exception) {
            fail("renewal upload should create a formal pending candidate, but failed with " + exception);
            throw exception;
        }
    }

    private DccRegistrationCertificateRenewalResult voidOrFail(
            Long tenantId, Long actorId, String idempotencyKey, String requestTraceId,
            Long certificateId, Integer expectedRowVersion, Long pendingVersionId, String reason) {
        try {
            return service.voidPendingCandidate(tenantId, actorId, idempotencyKey, requestTraceId,
                    certificateId, expectedRowVersion, pendingVersionId, reason);
        } catch (RuntimeException exception) {
            fail("renewal candidate void should recompute pending state, but failed with " + exception);
            throw exception;
        }
    }

    private static Object outcome(Callable<DccRegistrationCertificateRenewalResult> call) throws Exception {
        try {
            return call.call();
        } catch (ServiceException exception) {
            return exception;
        } catch (RuntimeException exception) {
            return exception;
        }
    }

    private Object submitOutcome(CurrentFixture current, String key) {
        try {
            return service.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                    1L, 99L, key, "trace-" + key,
                    current.certificateId(), 1, current.currentVersionId(),
                    LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1),
                    LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile()));
        } catch (ServiceException exception) {
            return exception;
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void renewalBindsEveryAttachmentToTheApprovedVersionWithItsOriginalKind(boolean ce) {
        var current = prepareRenewalWithFiles(ce);
        var command = renewalWithFiles(current, ce, false);
        Long request = service.submitRenewalForApproval(command).requestId();
        assertEquals(request, service.submitRenewalForApproval(command).requestId());
        var expected = ce ? List.of("REGISTRATION_CERTIFICATE", "CE_DOC", "CE_IFU", "CE_OTHER_FILE")
                : List.of("REGISTRATION_CERTIFICATE", "DOMESTIC_MODEL_SPECIFICATION", "DOMESTIC_TECHNICAL_REQUIREMENTS", "DOMESTIC_OTHER_FILE");
        assertEquals(expected, jdbcTemplate.queryForList("""
                SELECT f.file_kind FROM dcc_registration_certificate_access_request_file r
                JOIN dcc_registration_certificate_file f ON f.id=r.business_file_id AND f.tenant_id=r.tenant_id
                  AND f.file_kind=r.file_kind AND f.owner_type='VERSION' AND f.owner_id=? AND f.status='STAGED'
                WHERE r.request_id=? AND r.tenant_id=1 AND r.status='REQUESTED' ORDER BY r.id
                """, String.class, current.currentVersionId(), request));
        approveRequest(request);
        var result = service.approveRenewalRequest(1L, 100L, request, "approve-materials");
        assertEquals(expected, jdbcTemplate.queryForList("""
                SELECT f.file_kind FROM dcc_registration_certificate_access_request_file r
                JOIN dcc_registration_certificate_file f ON f.id=r.business_file_id AND f.tenant_id=r.tenant_id
                  AND f.file_kind=r.file_kind AND f.owner_type='VERSION' AND f.owner_id=? AND f.status='BOUND'
                  AND f.bound_at IS NOT NULL AND f.bound_by=100
                WHERE r.request_id=? AND r.tenant_id=1 AND r.status='APPROVED' ORDER BY r.id
                """, String.class, result.renewalVersionId(), request));
        assertEquals(request, service.submitRenewalForApproval(command).requestId());
        assertEquals(4, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void sameRenewalKeyCannotSwapAttachmentCategories(boolean ce) {
        var current = prepareRenewalWithFiles(ce);
        Long request = service.submitRenewalForApproval(renewalWithFiles(current, ce, false)).requestId();
        assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(renewalWithFiles(current, ce, true)));
        assertEquals(4, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
    }

    @Test
    void rejectedRenewalCanOnlyBeLinkedToTheSameApplicantsCertificateVersion() {
        var current = prepareRenewalWithFiles(false);
        var original = renewalWithFiles(current, false, false);
        Long source = service.submitRenewalForApproval(original).requestId();
        java.util.function.Function<Long, DccRegistrationCertificateRenewalSubmitCommand> retry = actor ->
                new DccRegistrationCertificateRenewalSubmitCommand(1L, actor, "repeat-renewal", "resubmit",
                        current.certificateId(), 1, current.currentVersionId(), LocalDate.of(2026, 8, 2),
                        LocalDate.of(2026, 9, 1), LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile(),
                        List.of(), List.of(), List.of(), List.of(), List.of(), false, List.of(), List.of(), List.of(),
                        List.of(), List.of(), source);
        assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(retry.apply(99L)));
        service.rejectRenewalRequest(1L, 100L, source, "请补充材料");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充' WHERE id=?", source);
        assertThrows(ServiceException.class, () -> service.submitRenewalForApproval(retry.apply(98L)));
        Long id = service.submitRenewalForApproval(retry.apply(99L)).requestId();
        var frozen = JsonUtils.parseObject(jdbcTemplate.queryForObject(
                "SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", String.class, id), Map.class);
        assertEquals(source.toString(), frozen.get("sourceRequestId").toString());
        assertEquals("2026-08-02", frozen.get("approvalDate"));
        assertEquals("REJECTED", jdbcTemplate.queryForObject(
                "SELECT status FROM dcc_registration_certificate_access_request WHERE id=?", String.class, source));
    }

    @Test
    void renewalIgnoresHistoricalManualSelectionsWithoutChangingTheirSourceRecords() {
        var current = prepareRenewalWithFiles(false);
        if (count("SELECT COUNT(*) FROM mdm_enterprise WHERE tenant_id=1 AND id=10") == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mdm_enterprise (id, enterprise_code, name, type, status, tenant_id, deleted)
                    VALUES (10, 'OWNER-10', 'Company A', 'OWNED_COMPANY', 'ENABLE', 1, 0)
                    """);
        }
        Long change = approveProductChange(current, "A");
        Long request = jdbcTemplate.queryForObject("SELECT approval_request_id FROM dcc_registration_certificate_change WHERE id=?", Long.class, change);
        String original = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", String.class, request);
        var detail = JsonUtils.parseObject(original, Map.class);
        detail.put("historicalApprovalDateSupplement", true);
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET detail_json=? WHERE id=?", JsonUtils.toJsonString(detail), request));
        assertLegacySelectionIgnored(current, change);
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET detail_json=?,status='REJECTED',reject_reason='退回' WHERE id=?", original, request));
        assertLegacySelectionIgnored(current, change);
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED',reject_reason=NULL WHERE id=?", request));
        assertLegacySelectionIgnored(seedCurrentCertificate(), change);
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_change SET status='VOIDED',voided_at=CURRENT_TIMESTAMP,voided_by=99,void_reason='测试作废' WHERE id=?", change));
        assertLegacySelectionIgnored(current, change);
        assertEquals("VOIDED", jdbcTemplate.queryForObject("SELECT status FROM dcc_registration_certificate_change WHERE id=?", String.class, change));
    }

    private void assertLegacySelectionIgnored(CurrentFixture current, Long changeId) {
        var key = "ignored-selection-" + current.certificateId() + "-" + System.nanoTime();
        var submitted = service.submitRenewalForApproval(
                new DccRegistrationCertificateRenewalSubmitCommand(1L, 99L, key, key,
                        current.certificateId(), certificateMapper.selectById(current.certificateId()).getRowVersion(),
                        current.currentVersionId(), LocalDate.of(2026, 8, 17), LocalDate.of(2026, 9, 1),
                        LocalDate.of(2031, 9, 1), false, null, null, renewalApprovalFile(), List.of(), List.of(),
                        List.of(), List.of(), List.of(), false, List.of(changeId)));
        assertNotNull(submitted.requestId());
        // End this isolated application before the next old input case uses the same certificate.
        service.rejectRenewalRequest(1L, 100L, submitted.requestId(), "本次验证结束");
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='验证结束' WHERE id=?", submitted.requestId()));
    }

    @Test
    void sameCandidateKeyCannotChangeTheFrozenVoidSelection() {
        var current = seedCurrentCertificate();
        var command = sameCategoryCommand(current.certificateId(), current.currentVersionId(), current.stagedFileId(), "frozen-void");
        var saved = service.uploadRenewalCandidate(command);
        var changed = new DccRegistrationCertificateRenewalCommand(command.tenantId(), command.actorId(),
                command.idempotencyKey(), command.requestTraceId(), command.certificateId(), command.expectedRowVersion(),
                command.currentVersionId(), command.businessFileId(), command.approvalDate(), command.effectiveDate(),
                command.expiryDate(), command.categoryChanged(), command.certificateNo(), command.classification(), true, List.of());
        assertThrows(ServiceException.class, () -> service.uploadRenewalCandidate(changed));
        assertEquals(saved.renewalVersionId(), service.uploadRenewalCandidate(command).renewalVersionId());
    }

    private CurrentFixture prepareRenewalWithFiles(boolean ce) {
        var current = seedCurrentCertificate();
        if (ce) {
            var facts = DccRegistrationCertificateFacts.parse(snapshotMapper.selectById(current.currentSnapshotId()).getFactsJson());
            facts.setCertificateType("CE");
            facts.setClassification("IIb");
            jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", facts.toJson(), current.currentSnapshotId());
        }
        AtomicLong fileIds = new AtomicLong(9200);
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenAnswer(call -> fileIds.incrementAndGet());
        return current;
    }

    private DccRegistrationCertificateRenewalSubmitCommand renewalWithFiles(CurrentFixture current, boolean ce, boolean swap) {
        var a = renewalAttachment("first");
        var b = renewalAttachment("second");
        var other = renewalAttachment("other");
        return new DccRegistrationCertificateRenewalSubmitCommand(
                1L, 99L, "material-groups", "trace-material-groups", current.certificateId(), 1,
                current.currentVersionId(), LocalDate.of(2026, 8, 1), ce ? null : LocalDate.of(2026, 9, 1),
                LocalDate.of(2031, 9, 1), ce ? null : false, ce ? "CE-NEW" : null, null, renewalApprovalFile(),
                List.of(), List.of(), ce ? List.of(swap ? b : a) : List.of(), ce ? List.of(swap ? a : b) : List.of(),
                ce ? List.of(other) : List.of(), false, List.of(), ce ? List.of() : List.of(swap ? b : a),
                ce ? List.of() : List.of(swap ? a : b), ce ? List.of() : List.of(other));
    }

    private MockMultipartFile renewalAttachment(String name) {
        return new MockMultipartFile("attachment", name + ".pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf(name));
    }

    private MockMultipartFile renewalApprovalFile() {
        return new MockMultipartFile(
                "file", "renewal.pdf", "application/pdf",
                RegistrationCertificateMaterialFixtures.pdf("renewal"));
    }

    private CurrentFixture seedCurrentCertificate() {
        DccRegistrationCertificateDO certificate = DccRegistrationCertificateDO.builder()
                .ownerCompanyId(10L)
                .productMasterId(20L)
                .projectCodeId(40L)
                .firstObtainedDate(LocalDate.of(2021, 1, 1))
                .status("ACTIVE")
                .rowVersion(1)
                .build();
        certificate.setTenantId(1L);
        assertEquals(1, certificateMapper.insert(certificate));

        DccRegistrationCertificateVersionDO currentVersion = DccRegistrationCertificateVersionDO.builder()
                .certificateId(certificate.getId())
                .versionNo(1)
                .versionType("INITIAL_CERTIFICATE")
                .certificateNo("CERT-001")
                .approvalDate(LocalDate.of(2021, 2, 1))
                .effectiveDate(LocalDate.of(2021, 3, 1))
                .expiryDate(LocalDate.of(2026, 9, 1))
                .classification("II")
                .categoryChanged(false)
                .status("CURRENT")
                .formalizedAt(java.time.LocalDateTime.of(2021, 3, 1, 9, 0))
                .formalizedBy(88L)
                .build();
        currentVersion.setTenantId(1L);
        assertEquals(1, versionMapper.insert(currentVersion));

        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateSnapshotDO.builder()
                .versionId(currentVersion.getId())
                .revisionNo(1)
                .productName("Product A")
                .registrantName("Registrant")
                .modelSpecification("Model")
                .structureComposition("Structure")
                .intendedUse("Use")
                .technicalRequirements("Requirements")
                .residenceAddress("Residence")
                .productionAddress("Production")
                .entrustedProduction(true)
                .selfProduction(false)
                .entrustedEnterprisesJson("[{\"enterpriseId\":30,\"enterpriseName\":\"Factory A\"}]")
                .effectiveAt(java.time.LocalDateTime.of(2021, 3, 1, 0, 0))
                .build();
        snapshot.setTenantId(1L);
        snapshot.setFactsJson(DccRegistrationCertificateTestFacts.domestic(jdbcTemplate, snapshot.getVersionId()));
        assertEquals(1, snapshotMapper.insert(snapshot));

        DccRegistrationCertificateSnapshotEntrustedDO entrusted =
                DccRegistrationCertificateSnapshotEntrustedDO.builder()
                        .snapshotId(snapshot.getId())
                        .enterpriseId(30L)
                        .enterpriseNameSnapshot("Factory A")
                        .sortOrder(1)
                        .build();
        entrusted.setTenantId(1L);
        assertEquals(1, entrustedMapper.insert(entrusted));

        certificate.setCurrentVersionId(currentVersion.getId());
        certificate.setCurrentSnapshotId(snapshot.getId());
        assertEquals(1, certificateMapper.updateById(certificate));

        Long fileId = seedStagedFile(currentVersion.getId(), 7001L);
        return new CurrentFixture(certificate.getId(), currentVersion.getId(), snapshot.getId(), fileId);
    }

    // H2 里的变更文件从当前最大编号向上自增，预置文件按测试实例独立向下分配。
    private long nextFixtureFileId = 100_000L;

    private Long seedStagedFile(Long currentVersionId, Long infraFileId) {
        DccRegistrationCertificateFileDO file = DccRegistrationCertificateFileDO.builder()
                .id(nextFixtureFileId--)
                .ownerType("VERSION")
                .ownerId(currentVersionId)
                .fileKind("REGISTRATION_CERTIFICATE")
                .infraFileId(infraFileId)
                .originalName("renewal-" + infraFileId + ".pdf")
                .mimeType("application/pdf")
                .fileSize(256L)
                .sha256("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
                .status("STAGED")
                .build();
        file.setTenantId(1L);
        assertEquals(1, fileMapper.insert(file));
        return file.getId();
    }

    private static DccRegistrationCertificateRenewalCommand sameCategoryCommand(
            Long certificateId, Long currentVersionId, Long businessFileId, String key) {
        return new DccRegistrationCertificateRenewalCommand(
                1L, 99L, key, "trace-" + key, certificateId, 1, currentVersionId, businessFileId,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2031, 9, 1),
                false, null, null);
    }

    private static DccRegistrationCertificateRenewalCommand categoryChangedCommand(
            Long certificateId, Long currentVersionId, Long businessFileId, String key) {
        return new DccRegistrationCertificateRenewalCommand(
                1L, 99L, key, "trace-" + key, certificateId, 1, currentVersionId, businessFileId,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2031, 9, 1),
                true, "CERT-002", "第三类");
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private record CurrentFixture(
            Long certificateId,
            Long currentVersionId,
            Long currentSnapshotId,
            Long stagedFileId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DbTestConfiguration {

        @Bean
        DccRegistrationCertificateBusinessClock registrationCertificateBusinessClock() {
            return new DccRegistrationCertificateBusinessClock(
                    Clock.fixed(Instant.parse("2026-08-17T01:00:00Z"), ZoneId.of("Asia/Shanghai")));
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}
