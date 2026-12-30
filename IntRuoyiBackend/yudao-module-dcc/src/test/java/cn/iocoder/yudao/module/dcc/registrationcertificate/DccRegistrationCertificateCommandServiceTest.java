package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProjectProductService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAuditDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotEntrustedDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAuditMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotEntrustedMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAuditDetail;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandContext;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandMetadata;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandMutex;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandTransactionService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftData;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftRepository;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftState;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateFailureAuditService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateResolvedDraft;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.formalization.DccRegistrationCertificateFormalizationResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateTerminalAuditService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.formalization.DccRegistrationCertificateFormalizationService;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.api.product.MdmProductApi;
import cn.iocoder.yudao.module.mdm.api.product.dto.MdmProductRespDTO;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentRegistrationProjectionService;
import jakarta.annotation.Resource;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DRAFT_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FIRST_OBTAINED_DATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCT_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@Import({
        cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService.class,
        DccRegistrationCertificateCommandService.class,
        DccRegistrationCertificateCommandTransactionService.class,
        DccRegistrationCertificateDraftRepository.class,
        DccRegistrationCertificatePrerequisiteValidator.class,
        DccRegistrationCertificateTerminalAuditService.class,
        DccRegistrationCertificateFailureAuditService.class,
        DccRegistrationCertificateFormalizationService.class,
        DccRegistrationCertificateCommandMutex.class,
        DccRegistrationCertificateCommandServiceTest.DbTestConfiguration.class
})
class DccRegistrationCertificateCommandServiceTest extends BaseDbUnitTest {

    @Mock
    private DccRegistrationCertificateCommandTransactionService transactionService;
    @Mock
    private DccRegistrationCertificateFailureAuditService failureAuditService;
    @Mock
    private DccRegistrationCertificateTerminalAuditService terminalAuditService;
    @Mock
    private MdmCompanyScopeApi companyScopeApi;
    @Mock
    private MdmEnterpriseApi enterpriseApi;
    @Mock
    private MdmProductApi productApi;
    @Mock
    private DccProjectCodeService projectCodeService;

    @Resource
    private DccRegistrationCertificateCommandService dbCommandService;
    @Resource
    private DccRegistrationCertificateCommandTransactionService dbTransactionService;
    @Resource
    private DccRegistrationCertificateFailureAuditService dbFailureAuditService;
    @Resource
    private DccRegistrationCertificateTerminalAuditService dbTerminalAuditService;
    @Resource
    private DccRegistrationCertificateMapper dbCertificateMapper;
    @Resource
    private DccRegistrationCertificateVersionMapper dbVersionMapper;
    @Resource
    private DccRegistrationCertificateSnapshotMapper dbSnapshotMapper;
    @Resource
    private DccRegistrationCertificateSnapshotEntrustedMapper dbEntrustedMapper;
    @Resource
    private DccRegistrationCertificateFileMapper dbFileMapper;
    @Resource
    private DccRegistrationCertificateAuditMapper dbAuditMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private cn.iocoder.yudao.module.system.service.logger.OperateLogService operateLogService;

    @MockitoBean
    private MdmCompanyScopeApi dbCompanyScopeApi;
    @MockitoBean
    private MdmEnterpriseApi dbEnterpriseApi;
    @MockitoBean
    private MdmProductApi dbProductApi;
    @MockitoBean
    private DccProjectCodeService dbProjectCodeService;
    @MockitoBean
    private ControlledContentRegistrationProjectionService dbProjectionService;
    @MockitoBean
    private DccRegistrationCertificateProjectProductService dbProjectProductService;

    private DccRegistrationCertificateCommandService service;

    @Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;

    @BeforeEach
    void setUp() {
        reset(dbCompanyScopeApi, dbEnterpriseApi, dbProductApi, dbProjectCodeService, dbProjectionService,
                dbProjectProductService);
        service = new DccRegistrationCertificateCommandService(
                transactionService, failureAuditService, terminalAuditService,
                new DccRegistrationCertificateCommandMutex());
    }

    @Test
    void createDraft_sameKeyAndPayloadReplaysTheSameCertificateWithoutDependencies() {
        DccRegistrationCertificateDraftData draft = validDraft();
        when(terminalAuditService.find(1L, "create-1")).thenReturn(null);
        when(transactionService.createDraft(any(), any(), eq(draft))).thenReturn(1001L);

        assertEquals(1001L, service.createDraft(1L, 99L, "create-1", "trace-1", draft));
        ArgumentCaptor<DccRegistrationCertificateCommandMetadata> metadata =
                ArgumentCaptor.forClass(DccRegistrationCertificateCommandMetadata.class);
        verify(transactionService).createDraft(metadata.capture(), any(), eq(draft));

        reset(transactionService);
        when(terminalAuditService.find(1L, "create-1")).thenReturn(successAudit(metadata.getValue(), 1001L));
        assertEquals(1001L, service.createDraft(1L, 99L, "create-1", "trace-2", draft));
        verify(transactionService, never()).createDraft(any(), any(), any());
    }

    @Test
    void createDraft_sameKeyAndWhitespaceEquivalentPayloadReplaysTheSameCertificate() {
        DccRegistrationCertificateDraftData draft = validDraft();
        DccRegistrationCertificateCommandMetadata first = captureMetadata(draft);
        reset(transactionService);
        when(terminalAuditService.find(1L, "create-1")).thenReturn(successAudit(first, 1001L));

        DccRegistrationCertificateDraftData padded = withProducts(new DccRegistrationCertificateDraftData(
                draft.ownerCompanyId(), draft.productMasterId(), draft.projectCodeId(),
                draft.firstObtainedDate(), "  " + draft.certificateNo() + "  ",
                draft.approvalDate(), draft.effectiveDate(), draft.expiryDate(),
                "  " + draft.classification() + "  ",
                "  " + draft.registrantName() + "  ",
                "  " + draft.modelSpecification() + "  ",
                "  " + draft.structureComposition() + "  ",
                "  " + draft.intendedUse() + "  ",
                "  " + draft.technicalRequirements() + "  ",
                "  " + draft.residenceAddress() + "  ",
                "  " + draft.productionAddress() + "  ",
                draft.entrustedProduction(), draft.selfProduction(), draft.entrustedEnterpriseIds(),
                draft.remark()));

        Long replayed = assertDoesNotThrow(
                () -> service.createDraft(1L, 99L, "create-1", "trace-2", padded));
        assertEquals(1001L, replayed);
        verify(transactionService, never()).createDraft(any(), any(), any());
        verify(failureAuditService, never()).recordFailure(any(), any(), any(), any());
    }

    @Test
    void sameKeyWithDifferentActorFailsBeforeDependencies() {
        DccRegistrationCertificateDraftData draft = validDraft();
        DccRegistrationCertificateCommandMetadata first = captureMetadata(draft);
        reset(transactionService);
        when(terminalAuditService.find(1L, "create-1")).thenReturn(successAudit(first, 1001L));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.createDraft(1L, 100L, "create-1", "trace-2", draft));

        assertEquals(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT.getCode(), error.getCode());
        verify(transactionService, never()).createDraft(any(), any(), any());
    }

    @Test
    void sameKeyWithDifferentPayloadOrCommandFailsBeforeDependencies() {
        DccRegistrationCertificateDraftData draft = validDraft();
        DccRegistrationCertificateCommandMetadata first = captureMetadata(draft);
        reset(transactionService);
        when(terminalAuditService.find(1L, "create-1")).thenReturn(successAudit(first, 1001L));

        ServiceException payloadConflict = assertThrows(ServiceException.class,
                () -> service.createDraft(1L, 99L, "create-1", "trace-2",
                        copyDraft(draft, draft.firstObtainedDate(), draft.approvalDate(),
                                draft.effectiveDate(), draft.expiryDate(), null, "CERT-002",
                                draft.entrustedProduction(), draft.selfProduction(),
                                draft.entrustedEnterpriseIds())));
        ServiceException commandConflict = assertThrows(ServiceException.class,
                () -> service.formalize(1L, 99L, "create-1", "trace-3", 1001L, 1, 1, 5001L));

        assertEquals(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT.getCode(), payloadConflict.getCode());
        assertEquals(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT.getCode(), commandConflict.getCode());
        verify(transactionService, never()).createDraft(any(), any(), any());
        verify(transactionService, never()).formalize(any(), any(), any(), any(), any(), any());
    }

    @Test
    void formalizeApprovedUploadAuditsApproverAndValidatesRequesterScope() {
        when(terminalAuditService.find(1L, "approval-upload-1")).thenReturn(null);
        when(transactionService.formalize(any(), any(), eq(1001L), eq(1), eq(1), eq(5001L), eq(22L)))
                .thenReturn(1001L);

        Long result = service.formalizeApprovedUpload(
                1L, 99L, 22L, "approval-upload-1", "trace-upload-1", 1001L, 1, 1, 5001L);

        assertEquals(1001L, result);
        ArgumentCaptor<DccRegistrationCertificateCommandMetadata> metadata =
                ArgumentCaptor.forClass(DccRegistrationCertificateCommandMetadata.class);
        verify(transactionService).formalize(
                metadata.capture(), any(), eq(1001L), eq(1), eq(1), eq(5001L), eq(22L));
        assertEquals(99L, metadata.getValue().actorId());
        assertEquals("FORMALIZE_APPROVED_UPLOAD", metadata.getValue().commandKind());
    }

    @Test
    void concurrentSameKeyArbitratesOnceAndReplaysWithoutCallingDependenciesAgain() throws Exception {
        DccRegistrationCertificateDraftData draft = validDraft();
        AtomicReference<DccRegistrationCertificateCommandMetadata> committed = new AtomicReference<>();
        CountDownLatch firstEntered = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        when(terminalAuditService.find(1L, "concurrent-1")).thenAnswer(invocation -> {
            DccRegistrationCertificateCommandMetadata metadata = committed.get();
            return metadata == null ? null : successAudit(metadata, 1001L);
        });
        when(transactionService.createDraft(any(), any(), eq(draft))).thenAnswer(invocation -> {
            committed.set(invocation.getArgument(0));
            firstEntered.countDown();
            if (!releaseFirst.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("concurrent command was not released");
            }
            return 1001L;
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> first = executor.submit(
                    () -> service.createDraft(1L, 99L, "concurrent-1", "trace-1", draft));
            assertTrue(firstEntered.await(5, TimeUnit.SECONDS));
            Future<Long> replay = executor.submit(
                    () -> service.createDraft(1L, 99L, "concurrent-1", "trace-2", draft));
            releaseFirst.countDown();

            assertEquals(1001L, first.get(5, TimeUnit.SECONDS));
            assertEquals(1001L, replay.get(5, TimeUnit.SECONDS));
            verify(transactionService, times(1)).createDraft(any(), any(), eq(draft));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void failedCommandPersistsOneTerminalFailureAndRethrowsTheStableError() {
        DccRegistrationCertificateDraftData draft = validDraft();
        when(terminalAuditService.find(1L, "create-failure")).thenReturn(null);
        ServiceException expected = new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_INVALID);
        when(transactionService.createDraft(any(), any(), eq(draft))).thenThrow(expected);

        ServiceException actual = assertThrows(ServiceException.class,
                () -> service.createDraft(1L, 99L, "create-failure", "trace-failure", draft));

        assertSame(expected, actual);
        verify(failureAuditService).recordFailure(any(), any(),
                eq(REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getCode()),
                eq(REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getMsg()));
    }

    @Test
    void failureAuditPersistenceFailureIsVisibleAndDoesNotBecomeSuccess() {
        DccRegistrationCertificateDraftData draft = validDraft();
        when(terminalAuditService.find(1L, "audit-failure")).thenReturn(null);
        when(transactionService.createDraft(any(), any(), eq(draft)))
                .thenThrow(new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_INVALID));
        IllegalStateException auditFailure = new IllegalStateException("audit unavailable");
        doThrow(auditFailure).when(failureAuditService)
                .recordFailure(any(), any(), any(), any());

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> service.createDraft(1L, 99L, "audit-failure", "trace-failure", draft));

        assertSame(auditFailure, actual);
        assertEquals(1, actual.getSuppressed().length);
        assertTrue(actual.getSuppressed()[0] instanceof ServiceException);
    }

    @Test
    void sameKeySamePayloadFailureReplayDoesNotInvokeDependenciesAgain() {
        DccRegistrationCertificateDraftData draft = validDraft();
        DccRegistrationCertificateCommandMetadata first = captureMetadata(draft);
        reset(transactionService);
        DccRegistrationCertificateAuditDO failure = DccRegistrationCertificateAuditDO.builder()
                .tenantId(1L)
                .eventKey(first.idempotencyKey())
                .eventType("DRAFT_CREATE_FAILED")
                .actorId(first.actorId())
                .result("FAILURE")
                .resultCode(String.valueOf(REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getCode()))
                .detailJson(JsonUtils.toJsonString(new DccRegistrationCertificateAuditDetail(
                        first.commandKind(), first.actorId(), first.payloadHash(), null,
                        null, null, null,
                        REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getCode(),
                        REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getMsg())))
                .build();
        when(terminalAuditService.find(1L, "create-1")).thenReturn(failure);

        ServiceException replay = assertThrows(ServiceException.class,
                () -> service.createDraft(1L, 99L, "create-1", "trace-replay", draft));

        assertEquals(REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getCode(), replay.getCode());
        verify(transactionService, never()).createDraft(any(), any(), any());
        verify(failureAuditService, never()).recordFailure(any(), any(), any(), any());
    }

    @Test
    void formalizeProjectionFailureRollsBackAllSuccessFactsAndPersistsRequiresNewFailureAudit() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 8, 1));
        IllegalStateException projectionFailure = new IllegalStateException("projection drift");
        when(dbProjectionService.registerActive(
                any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(projectionFailure);

        ServiceException error = assertThrows(ServiceException.class,
                () -> dbCommandService.formalizeApprovedUpload(1L, 99L, 99L, "formalize-rollback", "trace-formalize",
                        fixture.certificateId(), 1, 1, fixture.fileId()));

        assertSame(projectionFailure, error.getCause());
        assertDraftBusinessFacts(fixture);
        DccRegistrationCertificateAuditDO audit =
                dbAuditMapper.selectByTenantIdAndEventKey(1L, "formalize-rollback");
        assertNotNull(audit);
        assertEquals("FAILURE", audit.getResult());
        assertEquals(fixture.certificateId(), audit.getCertificateId());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "formalize-rollback"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CATALOG", "REVOKED", "CHANGED"})
    void projectProductIdentityCanCreateDraftAndIsRevalidatedAtApproval(String productSource) {
        TenantContextHolder.setTenantId(1L);
        try {
            when(dbEnterpriseApi.getEnabledEnterprises(eq(List.of(10L)), any())).thenReturn(List.of(
                    MdmEnterpriseRespDTO.builder().id(10L).tenantId(1L).name("Owner Company").build()));
            DccProjectCodeDO project = projectCode(1L, null, DccProjectCodeStatusConstants.ENABLE);
            project.setProjectCode("CATALOG-PROJECT");
            project.setProjectName("Catalog project");
            when(dbProjectCodeService.getProjectCode(99L, 40L)).thenReturn(project);
            when(dbProjectProductService.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(
                    40L, 663L, "0313170202", "Product A",
                    List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED", 56L))));

            var source = validDraft();
            var draft = new DccRegistrationCertificateDraftData(10L, null, "Product A", 40L,
                    source.firstObtainedDate(), source.certificateNo(), source.approvalDate(),
                    LocalDate.of(2026, 8, 1), LocalDate.of(2031, 7, 31), source.classification(),
                    source.registrantName(), source.modelSpecification(), source.structureComposition(),
                    source.intendedUse(), source.technicalRequirements(), source.residenceAddress(),
                    source.productionAddress(), false, true, List.of(), source.remark(),
                    catalogFacts(source));
            Long certificateId = dbCommandService.createDraft(1L, 99L, "catalog-create", "trace-create", draft);
            var version = dbVersionMapper.selectList().stream()
                    .filter(item -> certificateId.equals(item.getCertificateId())).findFirst().orElseThrow();
            var file = DccRegistrationCertificateFileDO.builder().ownerType("VERSION").ownerId(version.getId())
                    .fileKind("REGISTRATION_CERTIFICATE").infraFileId(7001L).originalName("certificate.pdf")
                    .mimeType("application/pdf").fileSize(128L).sha256("a".repeat(64)).status("STAGED").build();
            file.setTenantId(1L);
            assertEquals(1, dbFileMapper.insert(file));
            assertNull(dbCertificateMapper.selectById(certificateId).getProductMasterId());
            assertEquals(40L, dbCertificateMapper.selectById(certificateId).getProjectCodeId());

            if ("REVOKED".equals(productSource) || "CHANGED".equals(productSource)) {
                if ("REVOKED".equals(productSource)) {
                    when(dbProjectProductService.resolve(any())).thenThrow(new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH));
                } else {
                    when(dbProjectProductService.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(
                            40L, 664L, "0313170202", "Product A",
                            List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED", 57L))));
                }
                ServiceException error = assertThrows(ServiceException.class, () -> dbCommandService.formalizeApprovedUpload(
                        1L, 99L, 99L, "catalog-approval", "trace-approval", certificateId, 1, 1, file.getId()));
                assertEquals("REVOKED".equals(productSource) ? REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH.getCode() : 400, error.getCode());
                assertEquals("DRAFT", dbCertificateMapper.selectById(certificateId).getStatus());
                assertEquals("STAGED", dbFileMapper.selectById(file.getId()).getStatus());
            } else {
                assertEquals(certificateId, dbCommandService.formalizeApprovedUpload(
                        1L, 99L, 99L, "catalog-approval", "trace-approval", certificateId, 1, 1, file.getId()));
                var certificate = dbCertificateMapper.selectById(certificateId);
                assertEquals("ACTIVE", certificate.getStatus());
                assertNull(certificate.getProductMasterId());
                assertEquals(40L, certificate.getProjectCodeId());
                var snapshot = dbSnapshotMapper.selectById(certificate.getCurrentSnapshotId());
                assertEquals("Product A", snapshot.getProductName());
                assertEquals(Boolean.TRUE, cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                        .parse(snapshot.getFactsJson()).getOwnProduct());
                assertEquals("BOUND", dbFileMapper.selectById(file.getId()).getStatus());
            }
            verify(dbProductApi, never()).getEnabledDccProduct(any());
        } finally {
            TenantContextHolder.clear();
        }
    }

    private static String catalogFacts(DccRegistrationCertificateDraftData source) {
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(source.factsJson());
        facts.setEffectiveDate(LocalDate.of(2026, 8, 1));
        facts.setExpiryDate(LocalDate.of(2031, 7, 31));
        facts.setProjectProduct(new DccRegistrationCertificateProjectProduct(40L,663L,"0313170202","Product A",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",56L))));
        facts.setProjectProducts(List.of(facts.getProjectProduct()));
        return facts.toJson();
    }

    @Test
    void independentServicesUseDatabaseUniqueKeyToReplaySamePayloadWinner() throws Exception {
        configureDbValidDependenciesWithProductBarrier();
        DccRegistrationCertificateCommandService first = independentDbCommandService();
        DccRegistrationCertificateCommandService second = independentDbCommandService();
        DccRegistrationCertificateDraftData draft = validDraft();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> firstResult = executor.submit(
                    () -> first.createDraft(1L, 99L, "db-race-same", "trace-a", draft));
            Future<Long> secondResult = executor.submit(
                    () -> second.createDraft(1L, 99L, "db-race-same", "trace-b", draft));

            assertEquals(firstResult.get(10, TimeUnit.SECONDS), secondResult.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE tenant_id = 1"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "db-race-same"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'FAILURE'", "db-race-same"));
    }

    @Test
    void independentServicesUseDatabaseUniqueKeyToRejectDifferentPayloadWithoutFailureAudit() throws Exception {
        configureDbValidDependenciesWithProductBarrier();
        DccRegistrationCertificateCommandService first = independentDbCommandService();
        DccRegistrationCertificateCommandService second = independentDbCommandService();
        DccRegistrationCertificateDraftData firstDraft = validDraft();
        DccRegistrationCertificateDraftData secondDraft = copyDraft(
                firstDraft, firstDraft.firstObtainedDate(), firstDraft.approvalDate(),
                firstDraft.effectiveDate(), firstDraft.expiryDate(), null, "CERT-002",
                true, false, List.of(30L));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Object firstResult;
        Object secondResult;
        try {
            Future<Long> firstFuture = executor.submit(
                    () -> first.createDraft(1L, 99L, "db-race-different", "trace-a", firstDraft));
            Future<Long> secondFuture = executor.submit(
                    () -> second.createDraft(1L, 99L, "db-race-different", "trace-b", secondDraft));
            firstResult = futureOutcome(firstFuture);
            secondResult = futureOutcome(secondFuture);
        } finally {
            executor.shutdownNow();
        }

        assertTrue(firstResult instanceof Long || secondResult instanceof Long);
        Object loser = firstResult instanceof Long ? secondResult : firstResult;
        assertTrue(loser instanceof ServiceException);
        assertEquals(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT.getCode(),
                ((ServiceException) loser).getCode());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE tenant_id = 1"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "db-race-different"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'FAILURE'", "db-race-different"));
    }

    @Test
    void statedCertificateNameIsSavedWithoutChangingItsAssociatedProduct() {
        configureDbValidDependencies();
        var d = validDraft();
        var stated = new DccRegistrationCertificateDraftData(d.ownerCompanyId(),d.productMasterId(),"证载产品名称",d.projectCodeId(),d.firstObtainedDate(),d.certificateNo(),d.approvalDate(),d.effectiveDate(),d.expiryDate(),d.classification(),d.registrantName(),d.modelSpecification(),d.structureComposition(),d.intendedUse(),d.technicalRequirements(),d.residenceAddress(),d.productionAddress(),d.entrustedProduction(),d.selfProduction(),d.entrustedEnterpriseIds(),d.remark(),d.factsJson());
        Long certificateId = dbCommandService.createDraft(1L,99L,"stated-product-name","trace-stated",stated);
        assertEquals("证载产品名称",jdbcTemplate.queryForObject("SELECT s.product_name FROM dcc_registration_certificate_snapshot s JOIN dcc_registration_certificate_version v ON v.id=s.version_id WHERE v.certificate_id=?",String.class,certificateId));
        assertEquals(20L,dbCertificateMapper.selectById(certificateId).getProductMasterId());
        assertEquals("Product A",cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(stated.factsJson()).getProjectProduct().productName());
    }

    @Test
    void infrastructureFailuresFromAllFormalPrerequisitesRemainVisible() {
        for (String dependency : List.of("owner", "product", "project")) {
            reset(dbCompanyScopeApi, dbEnterpriseApi, dbProductApi, dbProjectCodeService, dbProjectProductService);
            configureDbValidDependencies();
            IllegalStateException outage = new IllegalStateException(dependency + " unavailable");
            DccRegistrationCertificateDraftData draft = validDraft();
            if ("company".equals(dependency)) {
                doThrow(outage).when(dbCompanyScopeApi).validateUserCompanyAccess(99L, 10L);
            } else if ("owner".equals(dependency)) {
                when(dbEnterpriseApi.getEnabledEnterprises(eq(List.of(10L)), any())).thenThrow(outage);
            } else if ("product".equals(dependency)) {
                when(dbProjectProductService.resolve(any())).thenThrow(outage);
            } else {
                draft = copyDraft(draft, draft.firstObtainedDate(), draft.approvalDate(), draft.effectiveDate(),
                        draft.expiryDate(), 40L, draft.certificateNo(), true, false, List.of(30L));
                when(dbProjectCodeService.getProjectCode(99L, 40L)).thenThrow(outage);
            }
            DccRegistrationCertificateDraftData request = draft;

            IllegalStateException visible = assertThrows(IllegalStateException.class,
                    () -> dbCommandService.createDraft(1L, 99L, "infra-" + dependency,
                            "trace-" + dependency, request));

            assertSame(outage, visible);
            assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE tenant_id = 1"));
            assertNull(dbAuditMapper.selectByTenantIdAndEventKey(1L, "infra-" + dependency));
        }
    }

    @Test
    void createUpdateAndDeleteFailuresLeaveRealDatabaseBusinessFactsUnchanged() {
        configureDbValidDependencies();
        when(dbProjectProductService.resolve(any())).thenThrow(new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_INVALID));
        ServiceException createFailure = assertThrows(ServiceException.class,
                () -> dbCommandService.createDraft(1L, 99L, "create-no-partial", "trace-create", validDraft()));
        assertEquals(REGISTRATION_CERTIFICATE_PRODUCT_INVALID.getCode(), createFailure.getCode());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE tenant_id = 1"));
        assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(
                1L, "create-no-partial").getResult());

        reset(dbProductApi, dbProjectProductService);
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));
        DccRegistrationCertificateDraftData update = copyDraft(
                validDraft(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), 40L,
                "CERT-CHANGED", true, false, List.of(30L));
        when(dbProjectCodeService.getProjectCode(99L, 40L))
                .thenReturn(projectCode(1L, 20L, DccProjectCodeStatusConstants.DISABLE));
        ServiceException updateFailure = assertThrows(ServiceException.class,
                () -> dbCommandService.updateDraft(1L, 99L, "update-no-partial", "trace-update",
                        fixture.certificateId(), 1, 1, update));
        assertEquals(REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED.getCode(), updateFailure.getCode());
        assertDraftBusinessFacts(fixture);
        assertEquals("CERT-001", dbVersionMapper.selectById(fixture.versionId()).getCertificateNo());
        assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(
                1L, "update-no-partial").getResult());

        ServiceException deleteFailure = assertThrows(ServiceException.class,
                () -> dbCommandService.deleteDraft(1L, 99L, "delete-no-partial", "trace-delete",
                        fixture.certificateId(), 2, 1));
        assertNotNull(deleteFailure);
        assertDraftBusinessFacts(fixture);
        assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(
                1L, "delete-no-partial").getResult());
    }

    @Test
    void updateWithinTenantAllowsEnabledOwnerCompanyReassignment() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));
        when(dbEnterpriseApi.getEnabledEnterprises(eq(List.of(11L)), any())).thenReturn(
                List.of(MdmEnterpriseRespDTO.builder().id(11L).tenantId(1L).name("Owner Company B").build()));
        DccRegistrationCertificateDraftData reassigned = copyDraft(validDraft(), LocalDate.of(2026,1,1), LocalDate.of(2026,2,1),
                LocalDate.of(2026,9,1), LocalDate.of(2031,8,31), null,"CERT-REASSIGNED",true,false,List.of(30L),11L);
        assertDoesNotThrow(() -> dbCommandService.updateDraft(1L,99L,"update-owner","trace-update-owner",fixture.certificateId(),1,1,reassigned));
        assertEquals(11L,dbCertificateMapper.selectById(fixture.certificateId()).getOwnerCompanyId());
        org.mockito.Mockito.verifyNoInteractions(dbCompanyScopeApi);
    }

    @Test
    void deleteWithinTenantDoesNotRequireDataOwnerCompanyMembership() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));
        assertDoesNotThrow(() -> dbCommandService.deleteDraft(1L,99L,"delete-owner","trace-delete-owner",fixture.certificateId(),1,1));
        assertEquals("SUCCESS",dbAuditMapper.selectByTenantIdAndEventKey(1L,"delete-owner").getResult());
        org.mockito.Mockito.verifyNoInteractions(dbCompanyScopeApi);
    }

    @Test
    void deleteTransitionsEveryStagedFileToCleanupRequiredAndReplaysOnce() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));

        Long result = dbCommandService.deleteDraft(1L, 99L, "delete-success", "trace-delete-success",
                fixture.certificateId(), 1, 1);
        Long replay = dbCommandService.deleteDraft(1L, 99L, "delete-success", "trace-delete-replay",
                fixture.certificateId(), 1, 1);

        assertEquals(fixture.certificateId(), result);
        assertEquals(result, replay);
        assertNull(dbCertificateMapper.selectById(fixture.certificateId()));
        assertNull(dbVersionMapper.selectById(fixture.versionId()));
        assertNull(dbSnapshotMapper.selectById(fixture.snapshotId()));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot_entrusted "
                + "WHERE tenant_id = 1 AND snapshot_id = ?", fixture.snapshotId()));
        DccRegistrationCertificateFileDO file = dbFileMapper.selectById(fixture.fileId());
        assertNotNull(file);
        assertEquals("CLEANUP_REQUIRED", file.getStatus());
        assertNull(file.getBoundAt());
        assertNull(file.getBoundBy());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "delete-success"));
    }

    @Test
    void deleteRejectsAnUnexpectedBoundFileAndRollsBackEveryDraftMutation() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_file "
                + "SET status = 'BOUND', bound_at = CURRENT_TIMESTAMP, bound_by = 99 WHERE id = ?",
                fixture.fileId()));

        ServiceException error = assertThrows(ServiceException.class,
                () -> dbCommandService.deleteDraft(1L, 99L, "delete-bound", "trace-delete-bound",
                        fixture.certificateId(), 1, 1));

        assertEquals(REGISTRATION_CERTIFICATE_FILE_CONFLICT.getCode(), error.getCode());
        assertNotNull(dbCertificateMapper.selectById(fixture.certificateId()));
        assertNotNull(dbVersionMapper.selectById(fixture.versionId()));
        assertNotNull(dbSnapshotMapper.selectById(fixture.snapshotId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot_entrusted "
                + "WHERE tenant_id = 1 AND snapshot_id = ?", fixture.snapshotId()));
        assertEquals("BOUND", dbFileMapper.selectById(fixture.fileId()).getStatus());
        assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(
                1L, "delete-bound").getResult());
    }

    @Test
    void boundedTextFailsWithAnAuditedBusinessErrorBeforeAnyBusinessWrite() {
        configureDbValidDependencies();
        DccRegistrationCertificateDraftData base = validDraft();
        List<DccRegistrationCertificateDraftData> invalid = List.of(
                draftWithText(base, "C".repeat(129), base.classification(), base.registrantName()),
                draftWithText(base, base.certificateNo(), "I".repeat(65), base.registrantName()),
                draftWithText(base, base.certificateNo(), base.classification(), "R".repeat(256)));

        for (int index = 0; index < invalid.size(); index++) {
            String key = "oversized-" + index;
            DccRegistrationCertificateDraftData request = invalid.get(index);
            ServiceException error = assertThrows(ServiceException.class,
                    () -> dbCommandService.createDraft(1L, 99L, key, "trace-" + key, request));
            assertEquals(400, error.getCode());
            assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE tenant_id = 1"));
            assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(1L, key).getResult());
        }
    }

    @Test
    void successfulUpdateUsesTheRealTransactionAndPersistsOneCompleteOutcome() {
        configureDbValidDependencies();
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 9, 1));
        DccRegistrationCertificateDraftData updated = draftWithText(
                validDraft(), "CERT-UPDATED", "III", "Registrant Updated");

        Long result = dbCommandService.updateDraft(1L, 99L, "update-success", "trace-update-success",
                fixture.certificateId(), 1, 1, updated);

        assertEquals(fixture.certificateId(), result);
        assertEquals(2, dbCertificateMapper.selectById(fixture.certificateId()).getRowVersion());
        assertEquals("CERT-UPDATED", dbVersionMapper.selectById(fixture.versionId()).getCertificateNo());
        DccRegistrationCertificateSnapshotDO snapshot = dbSnapshotMapper.selectById(fixture.snapshotId());
        assertEquals(2, snapshot.getRevisionNo());
        assertEquals("Registrant Updated", snapshot.getRegistrantName());
        assertEquals("STAGED", dbFileMapper.selectById(fixture.fileId()).getStatus());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "update-success"));
    }

    @Test
    void otherDomesticApprovalFormalizesStatedProjectCodeWithoutSystemAssociation() {
        configureDbValidDependencies();
        var fixture=seedDraft(LocalDate.of(2026,8,1));
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET product_master_id=NULL,project_code_id=NULL WHERE id=?",fixture.certificateId());
        var snapshot=dbSnapshotMapper.selectById(fixture.snapshotId());
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setOwnProduct(false);facts.setProjectProduct(null);facts.setProjectProducts(null);facts.setProjectCode("CUSTOMER-PRJ-01");snapshot.setFactsJson(facts.toJson());jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?",facts.toJson(),fixture.snapshotId());
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_product(tenant_id,product_catalog_id,certificate_id,
                    project_code_id,product_code,product_name,state,created_by)
                VALUES (1,719,?,21,'0313140101','长鞘','RESERVED',1)
                """, fixture.certificateId());
        var result=dbCommandService.formalizeApprovedUpload(1L,99L,99L,"other-approval","other-approval-trace",fixture.certificateId(),1,1,fixture.fileId());
        assertEquals(fixture.certificateId(),result);
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dcc_registration_certificate_product WHERE tenant_id=1 AND certificate_id=?",
                Integer.class, result));
        var master=dbCertificateMapper.selectById(result);assertEquals("ACTIVE",master.getStatus());assertNull(master.getProductMasterId());assertNull(master.getProjectCodeId());
        assertEquals("CUSTOMER-PRJ-01",cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(dbSnapshotMapper.selectById(master.getCurrentSnapshotId()).getFactsJson()).getProjectCode());
        assertEquals("BOUND",dbFileMapper.selectById(fixture.fileId()).getStatus());
    }

    @Test
    void immediateAndFutureFormalizationPersistCompleteRealTransactionOutcomes() {
        configureDbValidDependencies();
        DraftFixture immediate = seedDraft(LocalDate.of(2026, 8, 1), LocalDate.of(2031, 1, 31));

        Long immediateResult = dbCommandService.formalizeApprovedUpload(1L, 99L, 99L, "formalize-immediate",
                "trace-formalize-immediate", immediate.certificateId(), 1, 1, immediate.fileId());

        assertEquals(immediate.certificateId(), immediateResult);
        assertEquals(LocalDate.of(2031, 1, 31), dbVersionMapper.selectById(immediate.versionId()).getExpiryDate());
        DccRegistrationCertificateDO immediateMaster = dbCertificateMapper.selectById(immediate.certificateId());
        assertEquals("ACTIVE", immediateMaster.getStatus());
        assertEquals(immediate.versionId(), immediateMaster.getCurrentVersionId());
        assertNull(immediateMaster.getPendingVersionId());
        assertEquals(immediate.snapshotId(), immediateMaster.getCurrentSnapshotId());
        assertEquals(2, immediateMaster.getRowVersion());
        assertEquals("CURRENT", dbVersionMapper.selectById(immediate.versionId()).getStatus());
        DccRegistrationCertificateFileDO immediateFile = dbFileMapper.selectById(immediate.fileId());
        assertEquals("BOUND", immediateFile.getStatus());
        assertEquals(99L, immediateFile.getBoundBy());
        assertNotNull(immediateFile.getBoundAt());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "formalize-immediate"));
        verify(dbProjectionService).registerActive(
                any(), any(), any(), eq(immediate.certificateId()), eq(immediate.versionId()),
                eq("1"), eq("CURRENT"), eq(99L), any());

        DraftFixture future = seedDraft(LocalDate.of(2026, 9, 1));
        Long futureResult = dbCommandService.formalizeApprovedUpload(1L, 99L, 99L, "formalize-future",
                "trace-formalize-future", future.certificateId(), 1, 1, future.fileId());

        assertEquals(future.certificateId(), futureResult);
        assertEquals(LocalDate.of(2031, 8, 31), dbVersionMapper.selectById(future.versionId()).getExpiryDate());
        DccRegistrationCertificateDO futureMaster = dbCertificateMapper.selectById(future.certificateId());
        assertEquals("PENDING_FIRST_EFFECTIVE", futureMaster.getStatus());
        assertNull(futureMaster.getCurrentVersionId());
        assertEquals(future.versionId(), futureMaster.getPendingVersionId());
        assertNull(futureMaster.getCurrentSnapshotId());
        assertEquals(2, futureMaster.getRowVersion());
        assertEquals("PENDING_EFFECTIVE", dbVersionMapper.selectById(future.versionId()).getStatus());
        assertEquals("BOUND", dbFileMapper.selectById(future.fileId()).getStatus());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit "
                + "WHERE tenant_id = 1 AND event_key = ? AND result = 'SUCCESS'", "formalize-future"));
        verify(dbProjectionService).registerReadyCandidate(
                any(), any(), any(), eq(future.certificateId()), eq(future.versionId()),
                eq("1"), eq("PENDING_EFFECTIVE"), eq(99L), any());
    }

    @Test
    void transactionWorkerDeclaresRequiredRollbackBoundaryForEveryWriteCommand() {
        for (String method : List.of("createDraft", "updateDraft", "deleteDraft", "formalize")) {
            Transactional annotation = java.util.Arrays.stream(
                            DccRegistrationCertificateCommandTransactionService.class.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(method))
                    .findFirst().orElseThrow().getAnnotation(Transactional.class);
            assertNotNull(annotation, method + " must join a REQUIRED transaction");
            assertEquals(org.springframework.transaction.annotation.Propagation.REQUIRED, annotation.propagation());
            assertEquals(Exception.class, annotation.rollbackFor()[0]);
        }
    }

    @Test
    void updateDraft_refreshesTrustedAuditIdentityAfterChangingTheDraftOwnerCompany() {
        DccRegistrationCertificateMapper certificateMapper = mock(DccRegistrationCertificateMapper.class);
        DccRegistrationCertificateVersionMapper versionMapper = mock(DccRegistrationCertificateVersionMapper.class);
        DccRegistrationCertificateSnapshotMapper snapshotMapper = mock(DccRegistrationCertificateSnapshotMapper.class);
        DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper =
                mock(DccRegistrationCertificateSnapshotEntrustedMapper.class);
        DccRegistrationCertificateDraftRepository repository = mock(DccRegistrationCertificateDraftRepository.class);
        DccRegistrationCertificatePrerequisiteValidator validator =
                mock(DccRegistrationCertificatePrerequisiteValidator.class);
        DccRegistrationCertificateFormalizationService formalization =
                mock(DccRegistrationCertificateFormalizationService.class);
        DccRegistrationCertificateTerminalAuditService audit =
                mock(DccRegistrationCertificateTerminalAuditService.class);
        DccRegistrationCertificateCommandTransactionService worker =
                new DccRegistrationCertificateCommandTransactionService(
                        certificateMapper, versionMapper, snapshotMapper, entrustedMapper,
                        repository, validator, formalization, audit);
        org.springframework.test.util.ReflectionTestUtils.setField(worker,"productBindings",productBindings);
        DccRegistrationCertificateDraftData updated = copyDraft(
                validDraft(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), null, "CERT-001",
                true, false, List.of(30L), 11L);
        DccRegistrationCertificateDraftState state = draftState(10L, "DRAFT");
        DccRegistrationCertificateCommandContext context =
                new DccRegistrationCertificateCommandContext(11L, 1001L);
        DccRegistrationCertificateCommandMetadata metadata =
                new DccRegistrationCertificateCommandMetadata(1L, 99L, "update-1", "trace-1",
                        "DRAFT_UPDATE", "hash");
        when(repository.load(1L, 1001L, 1, 1, context)).thenAnswer(invocation -> {
            context.resolveTrustedIdentity(10L, 1001L);
            return state;
        });
        when(validator.validate(1L, 99L, updated)).thenReturn(mock(DccRegistrationCertificateResolvedDraft.class));

        assertEquals(1001L, worker.updateDraft(metadata, context, 1001L, 1, 1, updated));

        assertEquals(11L, context.ownerCompanyId());
        assertEquals(1001L, context.certificateId());
        verify(audit).recordSuccess(metadata, context, 2001L, 3001L, null);
    }

    @Test
    void formalizeApprovedUploadValidatesRequesterScopeAndRecordsApprover() {
        DccRegistrationCertificateMapper certificateMapper = mock(DccRegistrationCertificateMapper.class);
        DccRegistrationCertificateVersionMapper versionMapper = mock(DccRegistrationCertificateVersionMapper.class);
        DccRegistrationCertificateSnapshotMapper snapshotMapper = mock(DccRegistrationCertificateSnapshotMapper.class);
        DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper =
                mock(DccRegistrationCertificateSnapshotEntrustedMapper.class);
        DccRegistrationCertificateDraftRepository repository = mock(DccRegistrationCertificateDraftRepository.class);
        DccRegistrationCertificatePrerequisiteValidator validator =
                mock(DccRegistrationCertificatePrerequisiteValidator.class);
        DccRegistrationCertificateFormalizationService formalization =
                mock(DccRegistrationCertificateFormalizationService.class);
        DccRegistrationCertificateTerminalAuditService audit =
                mock(DccRegistrationCertificateTerminalAuditService.class);
        DccRegistrationCertificateCommandTransactionService worker =
                new DccRegistrationCertificateCommandTransactionService(
                        certificateMapper, versionMapper, snapshotMapper, entrustedMapper,
                        repository, validator, formalization, audit);
        org.springframework.test.util.ReflectionTestUtils.setField(worker,"productBindings",productBindings);
        DccRegistrationCertificateDraftState state = draftState(10L, "DRAFT");
        DccRegistrationCertificateResolvedDraft resolved = mock(DccRegistrationCertificateResolvedDraft.class);
        DccRegistrationCertificateCommandContext context =
                new DccRegistrationCertificateCommandContext(null, 1001L);
        DccRegistrationCertificateCommandMetadata metadata =
                new DccRegistrationCertificateCommandMetadata(1L, 99L, "approval-upload-1", "trace-upload-1",
                        "FORMALIZE_APPROVED_UPLOAD", "hash");
        when(repository.load(1L, 1001L, 1, 1, context)).thenAnswer(invocation -> {
            context.resolveTrustedIdentity(10L, 1001L);
            return state;
        });
        when(validator.validateSubmittedUpload(eq(1L), eq(22L), any(DccRegistrationCertificateDraftData.class)))
                .thenReturn(resolved);
        when(formalization.formalize(state, resolved, 1L, 99L, 1, 5001L))
                .thenReturn(new DccRegistrationCertificateFormalizationResult(1001L, 2001L, 3001L, 5001L));

        Long result = worker.formalize(metadata, context, 1001L, 1, 1, 5001L, 22L);

        assertEquals(1001L, result);
        verify(validator).validateSubmittedUpload(eq(1L), eq(22L), any(DccRegistrationCertificateDraftData.class));
        verify(formalization).formalize(state, resolved, 1L, 99L, 1, 5001L);
        verify(audit).recordSuccess(metadata, context, 2001L, 3001L, 5001L);
    }

    @Test
    void draftLoadRejectsFormalRowsBeforeReadingOrMutatingChildren() {
        DccRegistrationCertificateMapper certificateMapper = mock(DccRegistrationCertificateMapper.class);
        DccRegistrationCertificateVersionMapper versionMapper = mock(DccRegistrationCertificateVersionMapper.class);
        DccRegistrationCertificateSnapshotMapper snapshotMapper = mock(DccRegistrationCertificateSnapshotMapper.class);
        DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper =
                mock(DccRegistrationCertificateSnapshotEntrustedMapper.class);
        DccRegistrationCertificateDraftRepository repository = new DccRegistrationCertificateDraftRepository(
                certificateMapper, versionMapper, snapshotMapper, entrustedMapper,
                mock(DccRegistrationCertificateFileMapper.class));
        DccRegistrationCertificateDO formal = draftState(10L, "ACTIVE").certificate();
        when(certificateMapper.selectById(1001L)).thenReturn(formal);
        DccRegistrationCertificateCommandContext context =
                new DccRegistrationCertificateCommandContext(null, 1001L);

        ServiceException error = assertThrows(ServiceException.class,
                () -> repository.load(1L, 1001L, 1, 1, context));

        assertEquals(REGISTRATION_CERTIFICATE_DRAFT_NOT_EXISTS.getCode(), error.getCode());
        assertNull(context.ownerCompanyId());
        assertNull(context.certificateId());
        verify(versionMapper, never()).selectOne(any());
        verify(snapshotMapper, never()).selectListByVersionId(any());
    }

    @Test
    void validatorUsesFixedBusinessDateForAllD008Boundaries() {
        DccRegistrationCertificatePrerequisiteValidator validator = validatorAt("2026-08-17T01:00:00Z");
        DccRegistrationCertificateDraftData base = validDraft();

        ServiceException order = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L,
                copyDraft(base, LocalDate.of(2026, 2, 2), LocalDate.of(2026, 2, 1),
                        LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), null, "CERT-001",
                        true, false, List.of(30L))));
        ServiceException firstFuture = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L,
                copyDraft(base, LocalDate.of(2026, 8, 18), LocalDate.of(2026, 8, 18),
                        LocalDate.of(2026, 8, 19), LocalDate.of(2031, 8, 18), null, "CERT-001",
                        true, false, List.of(30L))));
        ServiceException approvalFuture = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L,
                copyDraft(base, LocalDate.of(2026, 8, 17), LocalDate.of(2026, 8, 18),
                        LocalDate.of(2026, 8, 19), LocalDate.of(2031, 8, 18), null, "CERT-001",
                        true, false, List.of(30L))));

        assertEquals(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(), order.getCode());
        assertEquals("批准日期不能早于首次获证日期", order.getMessage());
        assertEquals(REGISTRATION_CERTIFICATE_FIRST_OBTAINED_DATE_INVALID.getCode(), firstFuture.getCode());
        assertEquals(REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID.getCode(), approvalFuture.getCode());
    }

    @Test
    void newDraftRejectsExpiryBasedOnApprovalDate() {
        var validator = validatorAt("2026-08-17T01:00:00Z");
        var base = validDraft();
        var oldFormula = copyDraft(base, base.firstObtainedDate(), base.approvalDate(), base.effectiveDate(),
                LocalDate.of(2031, 1, 31), null, "CERT-001", true, false, List.of(30L));
        var error = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L, oldFormula));
        assertEquals(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(), error.getCode());
    }

    @Test
    void validatorIdentifiesApprovalAfterEffectiveDate() {
        var validator = validatorAt("2026-08-17T01:00:00Z");
        var error = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L,
                copyDraft(validDraft(), LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 3),
                        LocalDate.of(2026, 2, 2), LocalDate.of(2031, 2, 1), null, "CERT-001",
                        true, false, List.of(30L))));
        assertEquals(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(), error.getCode());
        assertEquals("批准日期不能晚于生效日期", error.getMessage());
    }

    @Test
    void businessClockRejectsAnyZoneOtherThanAsiaShanghai() {
        assertThrows(IllegalArgumentException.class,
                () -> new DccRegistrationCertificateBusinessClock(
                        Clock.fixed(Instant.parse("2026-08-17T01:00:00Z"), ZoneId.of("UTC"))));
    }

    @Test
    void validatorRejectsOwnProductWithoutFormalSystemProject() {
        var source=validDraft();
        var draft=new DccRegistrationCertificateDraftData(source.ownerCompanyId(),source.productMasterId(),null,source.firstObtainedDate(),source.certificateNo(),source.approvalDate(),source.effectiveDate(),source.expiryDate(),source.classification(),source.registrantName(),source.modelSpecification(),source.structureComposition(),source.intendedUse(),source.technicalRequirements(),source.residenceAddress(),source.productionAddress(),source.entrustedProduction(),source.selfProduction(),source.entrustedEnterpriseIds(),source.remark());
        assertThrows(ServiceException.class,()->validValidator().validate(1L,99L,draft));
        verify(projectCodeService,never()).getProjectCode(any(),any());
    }

    @Test
    void validatorAllowsSelectedProjectCodeWithoutProductBindingWhenProductIsProvided() {
        DccRegistrationCertificatePrerequisiteValidator validator = validValidator();
        DccRegistrationCertificateDraftData draft = copyDraft(
                validDraft(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), 40L, "CERT-001",
                true, false, List.of(30L));
        DccProjectCodeDO code = projectCode(1L, null, DccProjectCodeStatusConstants.ENABLE);
        when(projectCodeService.getProjectCode(99L, 40L)).thenReturn(code);

        DccRegistrationCertificateResolvedDraft resolved = validator.validate(1L, 99L, draft);

        assertEquals("Product A", resolved.productName());
        verify(projectCodeService,times(2)).getProjectCode(99L, 40L);
    }

    @Test
    void validatorAllowsNoProjectForOwnedProduct() {
        var draft=validDraft();
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.factsJson());
        facts.setProjectProducts(List.of());facts.setProjectProduct(null);facts.setProjectCodeIds(List.of());
        var unbound=new DccRegistrationCertificateDraftData(draft.ownerCompanyId(),null,draft.productName(),null,
                draft.firstObtainedDate(),draft.certificateNo(),draft.approvalDate(),draft.effectiveDate(),draft.expiryDate(),draft.classification(),
                draft.registrantName(),draft.modelSpecification(),draft.structureComposition(),draft.intendedUse(),draft.technicalRequirements(),
                draft.residenceAddress(),draft.productionAddress(),draft.entrustedProduction(),draft.selfProduction(),draft.entrustedEnterpriseIds(),draft.remark(),facts.toJson());
        assertEquals(draft.productName(), validValidator().validate(1L,99L,unbound).productName());
        verify(projectCodeService,never()).getProjectCode(any(),any());
    }

    @Test
    void createDraft_requiresExplicitProductionChoices() {
        configureDbValidDependencies();
        DccRegistrationCertificateDraftData draft = new DccRegistrationCertificateDraftData(
                10L, 20L, null,
                LocalDate.of(2026, 1, 1), "CERT-MIN-001",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1), LocalDate.of(2031, 1, 31),
                "II", null, null, null, null, null, null, null, null, null, null,
                "  Minimal remark  ");

        ServiceException error=assertThrows(ServiceException.class,() -> independentDbCommandService().createDraft(
                1L, 99L, "create-minimal", "trace-minimal", draft));
        assertEquals(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID.getCode(),error.getCode());
    }

    @Test
    void createDraft_allowsManualProductNameWithoutProductMaster() {
        configureDbValidDependencies();
        DccRegistrationCertificateDraftData draft = new DccRegistrationCertificateDraftData(
                10L, null, " 手填注册证产品 ", null,
                LocalDate.of(2026, 1, 1), "CERT-MANUAL-PRODUCT",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1), LocalDate.of(2031, 1, 31),
                "II", null, null, null, null, null, null, null, true, false,
                List.of(30L), "Manual product remark");

        Long certificateId = assertDoesNotThrow(() -> independentDbCommandService().createDraft(
                1L, 99L, "create-manual-product", "trace-manual-product", draft));

        DccRegistrationCertificateDO certificate = dbCertificateMapper.selectById(certificateId);
        assertNotNull(certificate);
        assertNull(certificate.getProductMasterId());
        String snapshotProductName = jdbcTemplate.queryForObject("""
                        SELECT s.product_name
                          FROM dcc_registration_certificate_snapshot s
                          JOIN dcc_registration_certificate_version v ON v.id = s.version_id
                         WHERE v.tenant_id = 1
                           AND v.certificate_id = ?
                           AND v.status = 'DRAFT'
                        """,
                String.class, certificateId);
        assertEquals("手填注册证产品", snapshotProductName);
        verify(dbProductApi, never()).getEnabledDccProduct(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"FDA", "CE"})
    void createDraft_preservesOptionalForeignCertificateNumberAndTypedFacts(String certificateType) {
        configureDbValidDependencies();
        var facts = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType(certificateType);
        facts.setOwnProduct(false);
        facts.setClassification("II");
        if (facts.isFda()) {
            facts.setTradeName("产品");
            facts.setSubmissionType("TRADITIONAL_510K");
            facts.setRegulationCode("21 CFR 880.XXXX");
            facts.setListingNumber("L-FOREIGN-DRAFT");
            facts.setListingDate(LocalDate.of(2026, 2, 1));
            facts.setCustomerHeld(false);
            facts.setApprovalLetterStatus("VALID");
            facts.setFactoryRegistrationStatus("ACTIVE");
            facts.setProductNameEn("Foreign test device");facts.setProductCode("ABC");facts.setKpNumber("K-FOREIGN-DRAFT");
            facts.setApprovalDate(LocalDate.of(2026, 2, 1));
        } else {
            facts.setModelSpecifications(List.of("CE Model A", "CE Model B"));
            facts.setCertificateStatus("VALID");
            facts.setExpiryDate(LocalDate.of(2031, 2, 1));
        }
        DccRegistrationCertificateDraftData draft = new DccRegistrationCertificateDraftData(
                10L, null, "Foreign manual product", null, facts.getFirstObtainedDate(), null,
                facts.getApprovalDate(), null, facts.getExpiryDate(), "II",
                null, null, null, null, null, null, null, false, !facts.isFda(),
                List.of(), null, facts.toJson());

        Long certificateId = independentDbCommandService().createDraft(
                1L, 99L, "create-foreign-" + certificateType, "trace-foreign", draft);

        var version = dbVersionMapper.selectList().stream()
                .filter(row -> certificateId.equals(row.getCertificateId())).findFirst().orElseThrow();
        assertEquals(facts.getFirstObtainedDate(), dbCertificateMapper.selectById(certificateId).getFirstObtainedDate());
        assertNull(version.getCertificateNo());
        assertNull(version.getEffectiveDate());
        assertEquals(facts.getExpiryDate(), version.getExpiryDate());
        var snapshots = dbSnapshotMapper.selectListByVersionId(version.getId());
        assertEquals(1, snapshots.size());
        var snapshot = snapshots.get(0);
        assertEquals(facts.toJson(), snapshot.getFactsJson());
        if ("CE".equals(certificateType)) {
            assertEquals("CE Model A\nCE Model B", snapshot.getModelSpecification());
            var savedFacts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
            assertEquals(List.of("CE Model A", "CE Model B"), savedFacts.getModelSpecifications());
            assertNull(savedFacts.getFirstObtainedDate());
        }
        assertEquals("SUCCESS", dbAuditMapper.selectByTenantIdAndEventKey(
                1L, "create-foreign-" + certificateType).getResult());
    }

    @Test
    void createDraft_stillRejectsMissingDomesticCertificateNumber() {
        var draft = draftWithText(validDraft(), null, "II", "Registrant");

        var error = assertThrows(ServiceException.class, () -> independentDbCommandService().createDraft(
                1L, 99L, "create-domestic-missing-number", "trace-domestic", draft));

        assertEquals("请填写国内注册证号、首次获证日期和生效日期", error.getMessage());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dcc_registration_certificate", Integer.class));
    }

    @Test
    void validatorRejectsDisabledCrossTenantProjectsButDoesNotRequireMatchingProduct() {
        DccRegistrationCertificatePrerequisiteValidator validator = validValidator();
        DccRegistrationCertificateDraftData draft = copyDraft(
                validDraft(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), 40L, "CERT-001",
                true, false, List.of(30L));
        DccProjectCodeDO code = projectCode(1L, 20L, DccProjectCodeStatusConstants.DISABLE);
        when(projectCodeService.getProjectCode(99L, 40L)).thenReturn(code);
        ServiceException disabled = assertThrows(ServiceException.class, () -> validator.validate(1L, 99L, draft));

        code.setStatus(DccProjectCodeStatusConstants.ENABLE);
        code.setTenantId(2L);
        ServiceException crossTenant = assertThrows(ServiceException.class,
                () -> validator.validate(1L, 99L, draft));

        code.setTenantId(1L);
        code.setProductMasterId(21L);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> validator.validate(1L, 99L, draft));

        assertEquals(REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED.getCode(), disabled.getCode());
        assertEquals(REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH.getCode(), crossTenant.getCode());
        verify(projectCodeService, times(4)).getProjectCode(99L, 40L);
    }

    @Test
    void validatorRequiresProductionRelationWithoutCompanyMembershipFilter() {
        DccRegistrationCertificatePrerequisiteValidator validator = validValidator();
        assertDoesNotThrow(() -> validator.validate(1L,99L,validDraft()));
        org.mockito.Mockito.verifyNoInteractions(companyScopeApi);
        DccRegistrationCertificateDraftData neitherProductionMode = copyDraft(
                validDraft(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31), null, "CERT-001",
                true, false, List.of());
        ServiceException invalidRelation = assertThrows(ServiceException.class,
                () -> validator.validate(1L, 99L, neitherProductionMode));
        assertEquals(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID.getCode(), invalidRelation.getCode());
    }

    private DccRegistrationCertificateCommandService independentDbCommandService() {
        return new DccRegistrationCertificateCommandService(
                dbTransactionService, dbFailureAuditService, dbTerminalAuditService,
                new DccRegistrationCertificateCommandMutex());
    }

    private void configureDbValidDependencies() {
        when(dbEnterpriseApi.getEnabledEnterprises(eq(List.of(10L)), any()))
                .thenReturn(List.of(MdmEnterpriseRespDTO.builder()
                        .id(10L).tenantId(1L).name("Owner Company").build()));
        when(dbEnterpriseApi.getEnabledEnterprises(eq(List.of(30L)), any()))
                .thenReturn(List.of(MdmEnterpriseRespDTO.builder()
                        .id(30L).tenantId(1L).name("Factory A").build()));
        lenient().when(dbProductApi.getEnabledDccProduct(20L)).thenReturn(
                MdmProductRespDTO.builder().id(20L).nameCn("Product A").build());
        lenient().when(dbProjectCodeService.getProjectCode(99L,40L)).thenReturn(projectCode(1L,20L,DccProjectCodeStatusConstants.ENABLE));
        lenient().when(dbProjectProductService.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(40L,663L,"0313170202","Product A",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",56L))));
    }

    private void configureDbValidDependenciesWithProductBarrier() {
        configureDbValidDependencies();
        CountDownLatch productCalls = new CountDownLatch(2);
        when(dbProjectProductService.resolve(any())).thenAnswer(invocation -> {
            productCalls.countDown();
            if (!productCalls.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("both command instances did not enter validation");
            }
            return new DccRegistrationCertificateProjectProduct(40L,663L,"0313170202","Product A",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",56L)));
        });
    }

    @Test
    void deleteFormalCertificatePreservesEvidenceAndReplaysAudit() {
        TenantContextHolder.setTenantId(1L);
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 8, 1));
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='ACTIVE', current_version_id=?, current_snapshot_id=? WHERE id=?",
                fixture.versionId(), fixture.snapshotId(), fixture.certificateId());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET status='CURRENT' WHERE id=?", fixture.versionId());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET status='BOUND' WHERE id=?", fixture.fileId());
        assertEquals(fixture.certificateId(), dbCommandService.deleteCertificate(
                1L, 99L, "formal-delete", "trace-delete", fixture.certificateId(), 1));
        assertEquals(fixture.certificateId(), dbCommandService.deleteCertificate(
                1L, 99L, "formal-delete", "trace-replay", fixture.certificateId(), 1));
        assertNull(dbCertificateMapper.selectById(fixture.certificateId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate WHERE id=? AND deleted=1 AND status='ACTIVE' AND row_version=2", fixture.certificateId()));
        assertEquals("CURRENT", dbVersionMapper.selectById(fixture.versionId()).getStatus());
        assertNotNull(dbSnapshotMapper.selectById(fixture.snapshotId()));
        assertEquals("BOUND", dbFileMapper.selectById(fixture.fileId()).getStatus());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot_entrusted WHERE snapshot_id=?", fixture.snapshotId()));
        assertEquals("CERTIFICATE_DELETE_SUCCEEDED", dbAuditMapper.selectByTenantIdAndEventKey(1L, "formal-delete").getEventType());
        assertEquals(1, JsonUtils.parseObject(dbAuditMapper.selectByTenantIdAndEventKey(1L, "formal-delete")
                .getDetailJson(), com.fasterxml.jackson.databind.JsonNode.class).get("expectedRowVersion").asInt());
        var log = ArgumentCaptor.forClass(cn.iocoder.yudao.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO.class);
        verify(operateLogService, times(1)).createOperateLog(log.capture());
        assertEquals(99L, log.getValue().getUserId());
        assertEquals(fixture.certificateId(), log.getValue().getBizId());
        assertEquals("删除注册证", log.getValue().getSubType());
        assertTrue(log.getValue().getAction().contains("CERT-001"));
        assertTrue(log.getValue().getAction().contains("Product A"));
    }

    @Test
    void deletionLogFailureRollsBackCertificateAndSuccessAudit() {
        TenantContextHolder.setTenantId(1L);
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 8, 1));
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='ACTIVE', current_version_id=?, current_snapshot_id=? WHERE id=?",
                fixture.versionId(), fixture.snapshotId(), fixture.certificateId());
        doThrow(new IllegalStateException("日志写入失败")).when(operateLogService).createOperateLog(any());
        assertThrows(IllegalStateException.class, () -> dbCommandService.deleteCertificate(
                1L, 99L, "delete-log-failure", "trace-delete", fixture.certificateId(), 1));
        assertNotNull(dbCertificateMapper.selectById(fixture.certificateId()));
        assertEquals(1, dbCertificateMapper.selectById(fixture.certificateId()).getRowVersion());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_audit WHERE event_type='CERTIFICATE_DELETE_SUCCEEDED' AND certificate_id=?", fixture.certificateId()));
    }

    @Test
    void deleteCertificateRejectsStaleRevisionAndWrongTenantWithoutChangingEvidence() {
        TenantContextHolder.setTenantId(1L);
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 8, 1));
        assertThrows(ServiceException.class, () -> dbCommandService.deleteCertificate(
                1L, 99L, "stale-delete", "trace-delete", fixture.certificateId(), 2));
        assertThrows(ServiceException.class, () -> dbCommandService.deleteCertificate(
                2L, 99L, "tenant-delete", "trace-delete", fixture.certificateId(), 1));
        assertDraftBusinessFacts(fixture);
    }

    @Test
    void deleteCertificateRejectsAnUnfinishedRenewalWithoutRemovingAnyEvidence() {
        TenantContextHolder.setTenantId(1L);
        DraftFixture fixture = seedDraft(LocalDate.of(2026, 8, 1));
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='ACTIVE', current_version_id=?, pending_version_id=999 WHERE id=?",
                fixture.versionId(), fixture.certificateId());
        ServiceException failure = assertThrows(ServiceException.class, () -> dbCommandService.deleteCertificate(
                1L, 99L, "pending-delete", "trace-delete", fixture.certificateId(), 1));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT.getCode(), failure.getCode());
        assertNotNull(dbCertificateMapper.selectById(fixture.certificateId()));
        assertNotNull(dbVersionMapper.selectById(fixture.versionId()));
        assertNotNull(dbSnapshotMapper.selectById(fixture.snapshotId()));
        assertNotNull(dbFileMapper.selectById(fixture.fileId()));
        assertEquals("FAILURE", dbAuditMapper.selectByTenantIdAndEventKey(1L, "pending-delete").getResult());
    }

    private DraftFixture seedDraft(LocalDate effectiveDate) {
        return seedDraft(effectiveDate, effectiveDate.plusYears(5).minusDays(1));
    }

    private DraftFixture seedDraft(LocalDate effectiveDate, LocalDate expiryDate) {
        DccRegistrationCertificateDO certificate = DccRegistrationCertificateDO.builder()
                .ownerCompanyId(10L)
                .productMasterId(20L).projectCodeId(40L)
                .firstObtainedDate(LocalDate.of(2026, 1, 1))
                .status("DRAFT")
                .rowVersion(1)
                .build();
        certificate.setTenantId(1L);
        assertEquals(1, dbCertificateMapper.insert(certificate));

        DccRegistrationCertificateVersionDO version = DccRegistrationCertificateVersionDO.builder()
                .certificateId(certificate.getId())
                .versionNo(1)
                .versionType("INITIAL_CERTIFICATE")
                .certificateNo("CERT-001")
                .approvalDate(LocalDate.of(2026, 2, 1))
                .effectiveDate(effectiveDate)
                .expiryDate(expiryDate)
                .classification("II")
                .categoryChanged(false)
                .status("DRAFT")
                .build();
        version.setTenantId(1L);
        assertEquals(1, dbVersionMapper.insert(version));

        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateSnapshotDO.builder()
                .versionId(version.getId())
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
                .effectiveAt(effectiveDate.atStartOfDay())
                .build();
        snapshot.setTenantId(1L);
        snapshot.setFactsJson(DccRegistrationCertificateTestFacts.domestic(jdbcTemplate, snapshot.getVersionId()));
        assertEquals(1, dbSnapshotMapper.insert(snapshot));

        DccRegistrationCertificateSnapshotEntrustedDO entrusted =
                DccRegistrationCertificateSnapshotEntrustedDO.builder()
                        .snapshotId(snapshot.getId())
                        .enterpriseId(30L)
                        .enterpriseNameSnapshot("Factory A")
                        .sortOrder(1)
                        .build();
        entrusted.setTenantId(1L);
        assertEquals(1, dbEntrustedMapper.insert(entrusted));

        DccRegistrationCertificateFileDO file = DccRegistrationCertificateFileDO.builder()
                .ownerType("VERSION")
                .ownerId(version.getId())
                .fileKind("REGISTRATION_CERTIFICATE")
                .infraFileId(7001L)
                .originalName("certificate.pdf")
                .mimeType("application/pdf")
                .fileSize(128L)
                .sha256("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
                .status("STAGED")
                .build();
        file.setTenantId(1L);
        assertEquals(1, dbFileMapper.insert(file));
        return new DraftFixture(certificate.getId(), version.getId(), snapshot.getId(), file.getId());
    }

    private void assertDraftBusinessFacts(DraftFixture fixture) {
        DccRegistrationCertificateDO certificate = dbCertificateMapper.selectById(fixture.certificateId());
        assertNotNull(certificate);
        assertEquals("DRAFT", certificate.getStatus());
        assertEquals(1, certificate.getRowVersion());
        assertNull(certificate.getCurrentVersionId());
        assertNull(certificate.getPendingVersionId());
        assertNull(certificate.getCurrentSnapshotId());

        DccRegistrationCertificateVersionDO version = dbVersionMapper.selectById(fixture.versionId());
        assertNotNull(version);
        assertEquals("DRAFT", version.getStatus());
        assertNull(version.getFormalizedAt());
        assertNull(version.getFormalizedBy());
        assertNotNull(dbSnapshotMapper.selectById(fixture.snapshotId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot_entrusted "
                + "WHERE tenant_id = 1 AND snapshot_id = ?", fixture.snapshotId()));

        DccRegistrationCertificateFileDO file = dbFileMapper.selectById(fixture.fileId());
        assertNotNull(file);
        assertEquals("STAGED", file.getStatus());
        assertNull(file.getBoundAt());
        assertNull(file.getBoundBy());
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static Object futureOutcome(Future<Long> future) throws Exception {
        try {
            return future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            return exception.getCause();
        }
    }

    private record DraftFixture(Long certificateId, Long versionId, Long snapshotId, Long fileId) {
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

    private DccRegistrationCertificateCommandMetadata captureMetadata(DccRegistrationCertificateDraftData draft) {
        when(terminalAuditService.find(1L, "create-1")).thenReturn(null);
        when(transactionService.createDraft(any(), any(), eq(draft))).thenReturn(1001L);
        service.createDraft(1L, 99L, "create-1", "trace-1", draft);
        ArgumentCaptor<DccRegistrationCertificateCommandMetadata> metadata =
                ArgumentCaptor.forClass(DccRegistrationCertificateCommandMetadata.class);
        verify(transactionService).createDraft(metadata.capture(), any(), eq(draft));
        return metadata.getValue();
    }

    private DccRegistrationCertificatePrerequisiteValidator validatorAt(String instant) {
        var validator = new DccRegistrationCertificatePrerequisiteValidator(
                companyScopeApi, enterpriseApi, productApi, projectCodeService,
                new DccRegistrationCertificateBusinessClock(
                        Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Shanghai"))));
        var products = mock(DccRegistrationCertificateProjectProductService.class);
        lenient().when(products.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(
                40L, 663L, "0313170202", "Product A",
                List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED", 56L))));
        org.springframework.test.util.ReflectionTestUtils.setField(validator, "projectProductService", products);
        return validator;
    }

    private DccRegistrationCertificatePrerequisiteValidator validValidator() {
        lenient().when(enterpriseApi.getEnabledEnterprises(eq(List.of(10L)), any()))
                .thenReturn(List.of(MdmEnterpriseRespDTO.builder()
                        .id(10L).tenantId(1L).name("Owner Company").build()));
        lenient().when(enterpriseApi.getEnabledEnterprises(eq(List.of(30L)), any()))
                .thenReturn(List.of(MdmEnterpriseRespDTO.builder()
                        .id(30L).tenantId(1L).name("Factory A").build()));
        lenient().when(productApi.getEnabledDccProduct(20L)).thenReturn(
                MdmProductRespDTO.builder().id(20L).nameCn("Product A").build());
        lenient().when(projectCodeService.getProjectCode(99L,40L)).thenReturn(projectCode(1L,20L,DccProjectCodeStatusConstants.ENABLE));
        return validatorAt("2026-08-17T01:00:00Z");
    }

    private static DccProjectCodeDO projectCode(Long tenantId, Long productMasterId, String status) {
        DccProjectCodeDO projectCode = DccProjectCodeDO.builder()
                .id(40L).productMasterId(productMasterId).status(status).build();
        projectCode.setTenantId(tenantId);
        return projectCode;
    }

    private static DccRegistrationCertificateDraftState draftState(Long ownerCompanyId, String status) {
        DccRegistrationCertificateDO certificate = DccRegistrationCertificateDO.builder()
                .id(1001L).ownerCompanyId(ownerCompanyId).productMasterId(20L)
                .status(status).rowVersion(1).build();
        certificate.setTenantId(1L);
        DccRegistrationCertificateVersionDO version = DccRegistrationCertificateVersionDO.builder()
                .id(2001L).certificateId(1001L).versionNo(1).status("DRAFT").build();
        version.setTenantId(1L);
        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateSnapshotDO.builder()
                .id(3001L).versionId(2001L).revisionNo(1).build();
        snapshot.setTenantId(1L);
        snapshot.setFactsJson(validDraft().factsJson());
        return new DccRegistrationCertificateDraftState(certificate, version, snapshot, List.of());
    }

    private static DccRegistrationCertificateAuditDO successAudit(
            DccRegistrationCertificateCommandMetadata metadata, Long certificateId) {
        return DccRegistrationCertificateAuditDO.builder()
                .tenantId(metadata.tenantId())
                .ownerCompanyId(10L)
                .certificateId(certificateId)
                .eventKey(metadata.idempotencyKey())
                .eventType(metadata.commandKind() + "_SUCCEEDED")
                .actorId(metadata.actorId())
                .result("SUCCESS")
                .resultCode("OK")
                .requestTraceId("trace-1")
                .detailJson(JsonUtils.toJsonString(new DccRegistrationCertificateAuditDetail(
                        metadata.commandKind(), metadata.actorId(), metadata.payloadHash(),
                        certificateId, null, null, null, null, null)))
                .build();
    }

    private static DccRegistrationCertificateDraftData withProducts(DccRegistrationCertificateDraftData d) {
        if (d.productMasterId()==null) return d;
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(d.factsJson());
        var product=new DccRegistrationCertificateProjectProduct(d.projectCodeId()==null?40L:d.projectCodeId(),663L,"0313170202","Product A",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",56L)));
        facts.setProjectProduct(product);facts.setProjectProducts(List.of(product));
        return new DccRegistrationCertificateDraftData(d.ownerCompanyId(),d.productMasterId(),"Product A",product.projectCodeId(),d.firstObtainedDate(),d.certificateNo(),d.approvalDate(),d.effectiveDate(),d.expiryDate(),d.classification(),d.registrantName(),d.modelSpecification(),d.structureComposition(),d.intendedUse(),d.technicalRequirements(),d.residenceAddress(),d.productionAddress(),d.entrustedProduction(),d.selfProduction(),d.entrustedEnterpriseIds(),d.remark(),facts.toJson());
    }

    static DccRegistrationCertificateDraftData validDraft() {
        return withProducts(new DccRegistrationCertificateDraftData(
                10L, 20L, null,
                LocalDate.of(2026, 1, 1), "CERT-001",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2031, 8, 31),
                "II", "Registrant", "Model", "Structure", "Use", "Requirements",
                "Residence", "Production", true, false, List.of(30L), "Draft remark"));
    }

    private static DccRegistrationCertificateDraftData copyDraft(
            DccRegistrationCertificateDraftData source,
            LocalDate firstObtainedDate, LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate,
            Long projectCodeId, String certificateNo, Boolean entrustedProduction, Boolean selfProduction,
            List<Long> entrustedEnterpriseIds) {
        return copyDraft(source, firstObtainedDate, approvalDate, effectiveDate, expiryDate,
                projectCodeId, certificateNo, entrustedProduction, selfProduction,
                entrustedEnterpriseIds, source.ownerCompanyId());
    }

    private static DccRegistrationCertificateDraftData copyDraft(
            DccRegistrationCertificateDraftData source,
            LocalDate firstObtainedDate, LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate,
            Long projectCodeId, String certificateNo, Boolean entrustedProduction, Boolean selfProduction,
            List<Long> entrustedEnterpriseIds, Long ownerCompanyId) {
        return withProducts(new DccRegistrationCertificateDraftData(
                ownerCompanyId, source.productMasterId(), projectCodeId, firstObtainedDate,
                certificateNo, approvalDate, effectiveDate, expiryDate, source.classification(),
                source.registrantName(), source.modelSpecification(), source.structureComposition(),
                source.intendedUse(), source.technicalRequirements(), source.residenceAddress(),
                source.productionAddress(), entrustedProduction, selfProduction, entrustedEnterpriseIds,
                source.remark()));
    }

    private static DccRegistrationCertificateDraftData draftWithText(
            DccRegistrationCertificateDraftData source,
            String certificateNo, String classification, String registrantName) {
        return withProducts(new DccRegistrationCertificateDraftData(
                source.ownerCompanyId(), source.productMasterId(), source.projectCodeId(),
                source.firstObtainedDate(), certificateNo, source.approvalDate(), source.effectiveDate(),
                source.expiryDate(), classification, registrantName, source.modelSpecification(),
                source.structureComposition(), source.intendedUse(), source.technicalRequirements(),
                source.residenceAddress(), source.productionAddress(), source.entrustedProduction(),
                source.selfProduction(), source.entrustedEnterpriseIds(), source.remark()));
    }
}
