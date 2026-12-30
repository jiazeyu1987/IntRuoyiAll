package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchExecutionRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewDisposeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewCounterDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewCounterMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProEdhrNonconformanceReviewApplicationScopeTest {
    private static final cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner SIGNER =
            new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(122L, "SYSTEM_USER", 21L, 21L,
                    "00000000-0000-0000-0000-000000000001", 1L, "ncr-test");
    @Mock private cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService workflowSignatureLocks;

    @BeforeAll
    static void initializeMyBatisMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), FileDO.class.getName()), FileDO.class);
    }

    private static final String REVIEW_MATERIAL_URL =
            "http://localhost:48081/admin-api/infra/file/10/get/review.pdf";
    private static final Long REVIEW_MATERIAL_FILE_ID = 9102L;

    @Mock private MesProEdhrNonconformanceReviewMapper reviewMapper;
    @Mock private MesProEdhrNonconformanceReviewCounterMapper reviewCounterMapper;
    @Mock private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock private MesProProcessPoolEventMapper processPoolEventMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Mock private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock private MesProEdhrOperationAuditService operationAuditService;
    @Mock private FileMapper fileMapper;
    @Mock private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService unifiedAudit;
    private final java.util.Map<String, Long> materialIds = new java.util.HashMap<>();

    @Mock private cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper signatureRecordMapper;
    @Mock private cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper auditReceiptMapper;
    private java.util.function.UnaryOperator<cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO>
            signatureMutation = java.util.function.UnaryOperator.identity();
    private cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO lastSignature;
    private MesProEdhrNonconformanceReviewServiceImpl service;

    @org.junit.jupiter.api.AfterEach
    void clearIdentity() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        TenantContextHolder.clear();
    }

    @BeforeEach
    void setUp() {
        service = new MesProEdhrNonconformanceReviewServiceImpl();
        ReflectionTestUtils.setField(service, "workflowSignatureLocks", workflowSignatureLocks);
        lenient().when(signatureService.authenticateNonconformance(any(), any(), any())).thenReturn(SIGNER);
        org.mockito.Mockito.lenient().doAnswer(call -> { unifiedAudit.acquireLedgerLock(); return null; })
                .when(workflowSignatureLocks).acquire(any());
        ReflectionTestUtils.setField(service, "marketReleaseAccess", org.mockito.Mockito.mock(MesMarketReleaseAccess.class));
        ReflectionTestUtils.setField(service, "workTaskService", org.mockito.Mockito.mock(MesProEdhrWorkTaskService.class));
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        // Type-based optional injection keeps the pre-implementation RED at the missing behavior,
        // not at ReflectionTestUtils failing because the production dependency does not exist yet.
        org.springframework.util.ReflectionUtils.doWithFields(service.getClass(), field -> {
            if (field.getType() == cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class) {
                org.springframework.util.ReflectionUtils.makeAccessible(field);
                field.set(service, unifiedAudit);
            }
            if (field.getType() == cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper.class) {
                org.springframework.util.ReflectionUtils.makeAccessible(field);
                field.set(service, auditReceiptMapper);
            }
        });
        lenient().when(auditReceiptMapper.selectByIdempotencyKeyForUpdate(eq(122L), any()))
                .thenAnswer(call -> receiptFromLastAppend());
        ReflectionTestUtils.setField(service, "reviewMapper", reviewMapper);
        ReflectionTestUtils.setField(service, "reviewCounterMapper", reviewCounterMapper);
        ReflectionTestUtils.setField(service, "batchExecutionMapper", batchExecutionMapper);
        ReflectionTestUtils.setField(service, "releaseApplicationMapper", releaseApplicationMapper);
        ReflectionTestUtils.setField(service, "activeOrderMapper", activeOrderMapper);
        ReflectionTestUtils.setField(service, "processSnapshotMapper", processSnapshotMapper);
        ReflectionTestUtils.setField(service, "reworkCycleService",
                new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderReworkCycleService(
                        activeOrderMapper, processSnapshotMapper, pqcInspectionTaskMapper));
        lenient().when(activeOrderMapper.selectByIdForUpdate(any())).thenAnswer(invocation ->
                new MesProcessPoolActiveOrderDO().setId(invocation.getArgument(0)).setWorkOrderId(3001L)
                        .setLeaderUserId(3002L).setRouteId(4001L).setRouteVersionId(4002L)
                        .setQaRegulationVersionId(5001L).setErpFixedQuantitySnapshot(java.math.BigDecimal.TEN)
                        .setJoinedAt(java.time.LocalDateTime.of(2026, 10, 1, 8, 0))
                        .setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED").setVersion(1));
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(any())).thenReturn(List.of(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO()
                        .setActiveOrderId(8101L).setWorkOrderId(3001L)));
        lenient().when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIdForUpdate(any())).thenReturn(List.of(
                new MesPqcInspectionTaskDO().setActiveOrderId(8101L).setWorkOrderId(3001L)
                        .setBusinessDate(java.time.LocalDate.of(2026, 10, 1)).setInspectionGroupNo(1).setRoundNo(1)
                        .setQaItemCode("ITEM-1").setInspectionType("FIRST").setPlannedInspectionQuantity(1)
                        .setInspectionItemPlanJson("{\"ITEM-1\":1}"),
                new MesPqcInspectionTaskDO().setActiveOrderId(8101L).setWorkOrderId(3001L)
                        .setBusinessDate(java.time.LocalDate.of(2026, 10, 1)).setInspectionGroupNo(1).setRoundNo(1)
                        .setQaItemCode("ITEM-2").setInspectionType("FIRST").setPlannedInspectionQuantity(1)
                        .setInspectionItemPlanJson("{\"ITEM-2\":1}")));
        lenient().when(activeOrderMapper.retireForRework(any(), any(), any())).thenReturn(1);
        var persistedCycle = new java.util.concurrent.atomic.AtomicReference<MesProcessPoolActiveOrderDO>();
        lenient().when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(invocation -> {
            persistedCycle.set(invocation.<MesProcessPoolActiveOrderDO>getArgument(0).setId(8201L));
            return 1;
        });
        lenient().when(activeOrderMapper.selectByIdForUpdate(8201L)).thenAnswer(call -> persistedCycle.get());
        var persistedSnapshots = new java.util.ArrayList<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO>();
        var persistedTasks = new java.util.ArrayList<MesPqcInspectionTaskDO>();
        lenient().when(processSnapshotMapper.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenAnswer(call -> {
            persistedSnapshots.add(call.<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO>getArgument(0).setId(4201L + persistedSnapshots.size()));
            return 1;
        });
        lenient().when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            persistedTasks.add(call.<MesPqcInspectionTaskDO>getArgument(0).setId(6201L + persistedTasks.size()));
            return 1;
        });
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(persistedSnapshots);
        lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(persistedTasks);
        // Creation fixtures persist the inserted row; post-write current reads must not manufacture it.
        lenient().when(reviewMapper.selectByIdForUpdate(any())).thenAnswer(call ->
                org.mockito.Mockito.mockingDetails(reviewMapper).getInvocations().stream()
                        .filter(i -> i.getMethod().getName().equals("insert")
                                && i.getArgument(0) instanceof MesProEdhrNonconformanceReviewDO)
                        .map(i -> i.<MesProEdhrNonconformanceReviewDO>getArgument(0))
                        .filter(row -> java.util.Objects.equals(row.getId(), call.getArgument(0)))
                        .reduce((first, last) -> last).orElse(null));
        ReflectionTestUtils.setField(service, "processPoolEventMapper", processPoolEventMapper);
        ReflectionTestUtils.setField(service, "workOrderMapper", workOrderMapper);
        ReflectionTestUtils.setField(service, "workTaskMapper", workTaskMapper);
        ReflectionTestUtils.setField(service, "signatureService", signatureService);
        ReflectionTestUtils.setField(service, "batchExecutionOriginMapper", batchExecutionOriginMapper);
        ReflectionTestUtils.setField(service, "pqcInspectionTaskMapper", pqcInspectionTaskMapper);
        ReflectionTestUtils.setField(service, "operationAuditService", operationAuditService);
        ReflectionTestUtils.setField(service, "fileMapper", fileMapper);
        lenient().when(signatureService.recordAuthenticatedQaDispositionSignature(any(), any(), any(), any(), any()))
                .thenReturn(9101L);
        lenient().when(reviewMapper.updateById(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(call -> {
            var update = call.<MesProEdhrNonconformanceReviewDO>getArgument(0);
            var persisted = reviewMapper.selectByIdForUpdate(update.getId());
            copyPersistedUpdate(update, persisted);
            return 1;
        });
        lenient().when(batchExecutionMapper.updateById(any(MesProEdhrBatchExecutionDO.class))).thenReturn(1);
        TenantContextHolder.setTenantId(122L);
        var actor = new cn.iocoder.yudao.framework.security.core.LoginUser();
        actor.setId(21L);
        actor.setTenantId(122L);
        actor.setUserType(2);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        actor, null, List.of()));
        ReflectionTestUtils.setField(service, "signatureRecordMapper", signatureRecordMapper);
        var signatureQuery = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService.class);
        ReflectionTestUtils.setField(service, "signatureQueryService", signatureQuery);
        cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(service, signatureQuery, cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        var persistedQuery = new cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl();
        var projectedRows = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper.class);
        lenient().when(projectedRows.selectById(any())).thenAnswer(call -> lastSignature);
        ReflectionTestUtils.setField(persistedQuery, "signatureRecordMapper", projectedRows);
        lenient().when(signatureQuery.getById(any())).thenAnswer(call -> persistedQuery.getById(call.getArgument(0)));
        var strictPort = (cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService)
                ReflectionTestUtils.getField(service, "verifiedSignatureFacts");
        var domainPort = org.mockito.Mockito.mock(cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.class);
        lenient().when(domainPort.requireVerifiedFact(any())).thenAnswer(call -> {
            var verification = signatureQuery.verifyEvidence(call.getArgument(0));
            if (verification != null && "MISMATCH".equals(verification.verificationStatus()))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_COMMAND_INVALID,
                        "测试签名摘要不一致");
            return strictPort.requireVerifiedFact(call.getArgument(0));
        });
        ReflectionTestUtils.setField(service, "verifiedSignatureFacts", domainPort);
        // Independent verified Query-port input for the NCR consumer contract only.
        // Time/audit prerequisites are supplied by this mock, not verified from the
        // incomplete signature fixture; verifiedAt does not supply its signedAt.
        lenient().when(signatureQuery.verifyEvidence(any())).thenAnswer(call -> {
            String calculatedHash = cn.hutool.crypto.digest.DigestUtil.sha256Hex(lastSignature.getCanonicalContentJson());
            boolean digestMatches = java.util.Objects.equals(lastSignature.getContentHash(), calculatedHash);
            return new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO(
                    call.getArgument(0), digestMatches ? "VALID" : "MISMATCH", lastSignature.getContentHash(),
                    calculatedHash, "fixture-evidence", "fixture-evidence", "SHA-256", null,
                    "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", digestMatches ? "CONSISTENT" : "MISMATCH",
                    "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT",
                    digestMatches ? List.of() : List.of("DIGEST_MISMATCH"),
                    LocalDateTime.of(2026, 10, 7, 9, 0), "V1");
        });
        lenient().when(signatureRecordMapper.selectById(any())).thenAnswer(call -> {
            var invocation = org.mockito.Mockito.mockingDetails(signatureService).getInvocations().stream()
                    .filter(i -> java.util.Set.of("recordAuthenticatedQaDispositionSignature", "recordAuthenticatedNonconformanceReviewCreateSignature",
                            "recordBatchActionSignature").contains(i.getMethod().getName()))
                    .reduce((first, second) -> second).orElse(null);
            if (invocation == null) return lastSignature;
            boolean batch = invocation.getMethod().getName().equals("recordBatchActionSignature");
            boolean create = invocation.getMethod().getName().equals("recordAuthenticatedNonconformanceReviewCreateSignature");
            String action = batch ? invocation.getArgument(4) : create ? "NONCONFORMANCE_REVIEW_CREATE" : "QA_DISPOSITION";
            String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(batch ? invocation.getArgument(1) : 0L, action,
                    null, null, null, null, null, null, null, batch ? "EDHR_BATCH" : "EDHR_NONCONFORMANCE_REVIEW",
                    invocation.getArgument(1), batch ? invocation.getArgument(5) : create ? "eDHR不合格评审创建" : "eDHR不合格评审处置", action,
                    null, null, invocation.getArgument(batch ? 6 : 4), null);
            var snapshot = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                    new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(
                            21L, "MES", action, "MES_BATCH_RECORD", subject,
                            MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject), invocation.getArgument(3)));
            var fields = new java.util.TreeMap<String, Object>(
                    com.alibaba.fastjson.JSON.parseObject(snapshot.canonicalContentJson()));
            String canonical = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(fields);
            lastSignature = cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO.builder()
                    .id(call.getArgument(0)).moduleCode("MES").actionCode(action)
                    .subjectType("MES_BATCH_RECORD").subjectId(subject)
                    .subjectVersion(MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                    .actorId(21L).reason(invocation.getArgument(3)).canonicalContentJson(canonical)
                    .authenticationMethod("SESSION_PLUS_PASSWORD").signedAt(LocalDateTime.of(2026, 10, 7, 8, 59))
                    .contentHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex(canonical))
                    .evidenceHash("fixture-evidence")
                    .verificationStatus("VALID").build();
            lastSignature.setTenantId(122L);
            return signatureMutation.apply(lastSignature);
        });
        lenient().when(reviewCounterMapper.insertOrIncrement(any())).thenReturn(1);
        lenient().when(reviewCounterMapper.selectByTenantIdForUpdate(any())).thenReturn(
                MesProEdhrNonconformanceReviewCounterDO.builder().tenantId(122L).currentSerial(0L).build());
        materialIds.clear();
        stubFormalFile(REVIEW_MATERIAL_URL, FileDO.builder().id(REVIEW_MATERIAL_FILE_ID)
                .configId(10L).name("review.pdf").path("review.pdf").url(REVIEW_MATERIAL_URL).build());
        lenient().when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                any(), any(), any(), any(), any())).thenReturn(9200L);
    }

    @Test
    void creatingApplicationReviewRecordsActiveOrderOperationFact() {
        when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenReturn(
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7001L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setWorkOrderCode("WO-001")
                        .setBatchCode("BATCH-001"));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), true)).thenReturn(1);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1001L);
            return 1;
        });

        service.create(new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                .setSourceType("PQC_RELEASE")
                .setSourceId(7001L)
                .setNonconformanceReason("检验结论需要评审")
                .setSignaturePassword("  create-password  "));

        ArgumentCaptor<MesProEdhrOperationAuditCommand> auditCaptor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(auditCaptor.capture());
        assertEquals("NONCONFORMANCE_REVIEW_CREATE", auditCaptor.getValue().getOperationType());
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"activeOrderId\":8101"));
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(8101L, reviewCaptor.getValue().getActiveOrderId());
        assertCreationAudit("1001", "PQC_RELEASE", "7001", "9200", "检验结论需要评审");
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(21L), eq(1001L), eq(SIGNER), any(), any());
        verify(signatureService).authenticateNonconformance(eq(21L), eq("  create-password  "), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void activeOrderCanStartReviewBeforeCompletionWithoutDownstreamBatch(boolean previouslyWithdrawn) {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE").setWorkOrderId(3001L));
        if (previouslyWithdrawn) {
            when(releaseApplicationMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(List.of(
                    new MesProcessPoolActiveOrderReleaseApplicationDO().setActiveOrderId(8101L)
                            .setBatchExecutionId(71L).setApplicationStatus("PQC_RELEASE_WITHDRAWN")));
        }
        when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(previouslyWithdrawn ? List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(71L).setEntryType("ACTIVE_ORDER_COMPLETION")) : List.of());
        lenient().when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setCode("WO-001")
                        .setBatchCode("BATCH-001").setTemporaryFrozen(false));
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), true)).thenReturn(1);
        lenient().when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1202L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("  create-password  ").setQaReviewerUserId(21L).setActiveOrderId(8101L)
                        .setNonconformanceReason("完工前发现检验异常"));

        assertEquals(1202L, result.getId());
        assertEquals("ACTIVE_ORDER", result.getSourceType());
        assertEquals(8101L, result.getSourceId());
        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(3001L, result.getWorkOrderId());
        assertEquals("WO-001", result.getWorkOrderCode());
        assertEquals("BATCH-001", result.getBatchCode());
        assertNull(result.getBatchExecutionId());
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(21L), eq(1202L), eq(SIGNER), any(), any());
        verify(signatureService).authenticateNonconformance(eq(21L), eq("  create-password  "), any());
        verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), true);
        verifyNoInteractions(batchExecutionMapper);
        verify(operationAuditService).recordInCallerTransaction(argThat(command ->
                command.getMetadataJson().contains("\"activeOrderId\":8101")));
    }

    @Test
    void activeOrderPqcEntryRejectsEventFromAnotherOrder() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setWorkOrderId(3001L));
        when(processPoolEventMapper.selectByIdForUpdate(160L)).thenReturn(new MesProProcessPoolEventDO()
                .setId(160L).setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION).setWorkOrderId(3001L));
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(160L)).thenReturn(new MesPqcInspectionTaskDO()
                .setId(2600L).setSubmittedEventId(160L).setActiveOrderId(8102L).setWorkOrderId(3001L));
        assertThrows(ServiceException.class, () -> service.create(new MesProEdhrNonconformanceReviewCreateReqVO()
                .setActiveOrderId(8101L).setSourceType("PQC_SUBMISSION").setSourceId(160L)
                .setSignaturePassword("create-password").setNonconformanceReason("异常")));
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(signatureService).authenticateNonconformance(eq(21L), eq("create-password"), any());
        org.mockito.Mockito.verifyNoMoreInteractions(signatureService);
    }

    @Test
    void activeOrderPqcEntryRejectsEventFromAnotherWorkOrder() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setWorkOrderId(3001L));
        when(processPoolEventMapper.selectByIdForUpdate(160L)).thenReturn(new MesProProcessPoolEventDO()
                .setId(160L).setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION).setWorkOrderId(3002L));
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(160L)).thenReturn(new MesPqcInspectionTaskDO()
                .setId(2600L).setSubmittedEventId(160L).setActiveOrderId(8101L).setWorkOrderId(3002L));
        assertThrows(ServiceException.class, () -> service.create(new MesProEdhrNonconformanceReviewCreateReqVO()
                .setActiveOrderId(8101L).setSourceType("PQC_SUBMISSION").setSourceId(160L)
                .setSignaturePassword("create-password").setNonconformanceReason("异常")));
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(signatureService).authenticateNonconformance(eq(21L), eq("create-password"), any());
        org.mockito.Mockito.verifyNoMoreInteractions(signatureService);
    }

    @Test
    void activeOrderPqcEntryPreservesFormalEventSource() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE").setWorkOrderId(3001L));
        when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(List.of());
        lenient().when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setCode("WO-001")
                        .setBatchCode("BATCH-001").setTemporaryFrozen(false));
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), true)).thenReturn(1);
        lenient().when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1202L);
            return 1;
        });

        when(processPoolEventMapper.selectByIdForUpdate(160L)).thenReturn(new MesProProcessPoolEventDO()
                .setId(160L).setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION).setWorkOrderId(3001L));
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(160L)).thenReturn(new MesPqcInspectionTaskDO()
                .setId(2600L).setSubmittedEventId(160L).setActiveOrderId(8101L).setWorkOrderId(3001L));
        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("  create-password  ").setQaReviewerUserId(21L).setActiveOrderId(8101L).setSourceType("PQC_SUBMISSION").setSourceId(160L)
                        .setNonconformanceReason("完工前发现检验异常"));

        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(21L), eq(1202L), eq(SIGNER), eq("完工前发现检验异常"), any());
        assertEquals(1202L, result.getId());
        assertEquals("PQC_SUBMISSION", result.getSourceType());
        assertEquals(160L, result.getSourceId());
        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(3001L, result.getWorkOrderId());
        assertEquals("WO-001", result.getWorkOrderCode());
        assertEquals("BATCH-001", result.getBatchCode());
        assertNull(result.getBatchExecutionId());
        verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), true);
        verifyNoInteractions(batchExecutionMapper);
        verify(operationAuditService).recordInCallerTransaction(argThat(command ->
                command.getMetadataJson().contains("\"activeOrderId\":8101")));
    }

    @Test
    void completedOrderWithMissingBatchStillRejectsInvalidSource() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED").setWorkOrderId(3001L));
        when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(List.of());

        ServiceException error = assertThrows(ServiceException.class, () -> service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L).setActiveOrderId(8101L)
                        .setNonconformanceReason("已完工来源损坏")));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID.getCode(), error.getCode());
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verifyNoInteractions(workOrderMapper, batchExecutionMapper, operationAuditService);
    }

    @Test
    void activeOrderOnlyCreationRecordsSignedAuditFact() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L)
                .setActiveStatus("ACTIVE")
                .setWorkOrderId(3001L));
        when(reviewMapper.selectFirstBlockingByWorkOrderId(3001L)).thenReturn(null);
        when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(9001L)
                        .setActiveOrderId(8101L)
                        .setWorkOrderId(3001L)
                        .setEntryType(MesProEdhrBatchTraceFormalSourceResolver.ACTIVE_ORDER_COMPLETION)));
        when(batchExecutionMapper.selectByIdForUpdate(9001L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9001L)
                .setWorkOrderId(3001L)
                .setBatchExecutionCode("EXEC-001")
                .setWorkOrderCode("WO-001")
                .setBatchCode("BATCH-001")
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setCode("WO-001")
                        .setBatchCode("BATCH-001").setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), true)).thenReturn(1);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1201L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setActiveOrderId(8101L)
                        .setNonconformanceReason("活跃订单直接创建评审"));

        assertEquals(1201L, result.getId());
        assertEquals("ACTIVE_ORDER", result.getSourceType());
        assertEquals(8101L, result.getSourceId());
        assertEquals(8101L, result.getActiveOrderId());
        assertTrue(result.getReviewCode().matches("BHGSP-\\d{6}-00000000"));
        verify(activeOrderMapper, org.mockito.Mockito.atLeastOnce()).selectByIdForUpdate(8101L);
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(
                any(), any(), any(), any(), any());
        ArgumentCaptor<MesProEdhrOperationAuditCommand> auditCaptor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"signatureId\":9200"));
    }

    @Test
    void activeOrderCreationWithoutSignatureRejectsBeforeAnyWrites() {
        var request = new MesProEdhrNonconformanceReviewCreateReqVO().setQaReviewerUserId(21L)
                .setActiveOrderId(8101L).setNonconformanceReason("Missing signature");
        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED.getCode(),
                assertThrows(ServiceException.class, () -> service.create(request)).getCode());
        verifyNoInteractions(activeOrderMapper, reviewMapper, unifiedAudit, signatureService, workOrderMapper);
    }

    @Test
    void legacyCreationStillRequiresSignature() {
        ServiceException error = assertThrows(ServiceException.class, () -> service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setQaReviewerUserId(21L)
                        .setSourceType("PQC_RELEASE")
                        .setBatchExecutionId(9001L)
                        .setNonconformanceReason("legacy入口缺少签名")));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED.getCode(), error.getCode());
        verifyNoInteractions(batchExecutionMapper, reviewMapper, workOrderMapper, signatureService,
                operationAuditService);
    }

    @Test
    void activeOrderCreationUsesTenantCounterContinuouslyAcrossReviews() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8101L).setActiveStatus("ACTIVE").setWorkOrderId(3001L));
        when(activeOrderMapper.selectByIdForUpdate(8102L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8102L).setActiveStatus("ACTIVE").setWorkOrderId(3002L));
        when(reviewMapper.selectFirstBlockingByWorkOrderId(any())).thenReturn(null);
        when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(9001L)
                        .setActiveOrderId(8101L)
                        .setWorkOrderId(3001L)
                        .setEntryType(MesProEdhrBatchTraceFormalSourceResolver.ACTIVE_ORDER_COMPLETION)));
        when(batchExecutionOriginMapper.selectListByTraceFilter(8102L, 3002L, null, null))
                .thenReturn(List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(9002L)
                        .setActiveOrderId(8102L)
                        .setWorkOrderId(3002L)
                        .setEntryType(MesProEdhrBatchTraceFormalSourceResolver.ACTIVE_ORDER_COMPLETION)));
        when(batchExecutionMapper.selectByIdForUpdate(9001L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9001L).setWorkOrderId(3001L).setBatchExecutionCode("EXEC-001")
                .setWorkOrderCode("WO-001").setBatchCode("BATCH-001")
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS));
        when(batchExecutionMapper.selectByIdForUpdate(9002L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9002L).setWorkOrderId(3002L).setBatchExecutionCode("EXEC-002")
                .setWorkOrderCode("WO-002").setBatchCode("BATCH-002")
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setCode("WO-001").setBatchCode("BATCH-001")
                        .setTemporaryFrozen(false));
        when(workOrderMapper.selectByIdForUpdate(3002L)).thenReturn(
                new MesProWorkOrderDO().setId(3002L).setCode("WO-002").setBatchCode("BATCH-002")
                        .setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(any(), eq(true))).thenReturn(1);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0)
                    .setId(1200L + invocation.getArgument(0, MesProEdhrNonconformanceReviewDO.class).getWorkOrderId());
            return 1;
        });
        when(reviewCounterMapper.selectByTenantIdForUpdate(122L)).thenReturn(
                MesProEdhrNonconformanceReviewCounterDO.builder().tenantId(122L).currentSerial(0L).build(),
                MesProEdhrNonconformanceReviewCounterDO.builder().tenantId(122L).currentSerial(1L).build());

        MesProEdhrNonconformanceReviewRespVO first = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L).setActiveOrderId(8101L)
                        .setNonconformanceReason("第一次直接创建")
                        .setSignaturePassword("create-password"));
        MesProEdhrNonconformanceReviewRespVO second = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L).setActiveOrderId(8102L)
                        .setNonconformanceReason("第二次直接创建")
                        .setSignaturePassword("create-password"));

        assertTrue(first.getReviewCode().matches("BHGSP-\\d{6}-00000000"));
        assertTrue(second.getReviewCode().matches("BHGSP-\\d{6}-00000001"));
        verify(reviewCounterMapper, org.mockito.Mockito.times(2)).insertOrIncrement(122L);
    }

    @Test
    void allPageDelegatesStatusFilterToReviewMapper() {
        MesProEdhrNonconformanceReviewPageReqVO req = new MesProEdhrNonconformanceReviewPageReqVO();
        req.setReviewStatus("closed");
        MesProEdhrNonconformanceReviewDO row = MesProEdhrNonconformanceReviewDO.builder()
                .id(301L).reviewCode("BHGSP-202609-00000000").reviewStatus("closed").build();
        when(reviewMapper.selectPage(req)).thenReturn(new PageResult<>(List.of(row), 1L));

        PageResult<MesProEdhrNonconformanceReviewRespVO> page = service.getPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals("closed", page.getList().get(0).getReviewStatus());
        verify(reviewMapper).selectPage(req);
    }

    @Test
    void activeOrderCandidatesExposeCurrentActiveOrders() {
        when(activeOrderMapper.selectActiveList()).thenReturn(java.util.List.of(
                new MesProcessPoolActiveOrderDO()
                        .setId(8101L)
                        .setWorkOrderId(3001L)
                        .setActiveStatus("ACTIVE")
                        .setBusinessStatus("ACTIVE")));
        when(workOrderMapper.selectBatchIds(java.util.List.of(3001L))).thenReturn(java.util.List.of(
                new MesProWorkOrderDO().setId(3001L).setCode("WO-001").setBatchCode("BATCH-001")));

        var candidates = service.listActiveOrderCandidates();

        assertEquals(1, candidates.size());
        assertEquals(8101L, candidates.get(0).getId());
        assertEquals("WO-001", candidates.get(0).getWorkOrderCode());
        assertEquals("BATCH-001", candidates.get(0).getBatchCode());
    }

    @Test
    void activeOrderCandidatesBatchChecksAllOrdersAndExcludesBlockedWorkOrders() {
        when(activeOrderMapper.selectActiveList()).thenReturn(List.of(
                new MesProcessPoolActiveOrderDO().setId(8101L).setWorkOrderId(3001L),
                new MesProcessPoolActiveOrderDO().setId(8102L).setWorkOrderId(3002L),
                new MesProcessPoolActiveOrderDO().setId(8103L).setWorkOrderId(3001L)));
        when(workOrderMapper.selectBatchIds(List.of(3001L, 3002L))).thenReturn(List.of());
        when(reviewMapper.selectBlockingByWorkOrderIds(List.of(3001L, 3002L))).thenReturn(List.of(
                MesProEdhrNonconformanceReviewDO.builder().workOrderId(3001L).build()));

        var candidates = service.listActiveOrderCandidates();

        assertEquals(List.of(8102L), candidates.stream().map(row -> row.getId()).toList());
        verify(reviewMapper).selectBlockingByWorkOrderIds(List.of(3001L, 3002L));
        verify(reviewMapper, never()).selectFirstBlockingByWorkOrderId(any());
    }

    @Test
    void creatingReviewWithInvalidElectronicSignatureDoesNotFreezeOrRecordFact() {
        when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenReturn(
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7001L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setWorkOrderCode("WO-001")
                        .setBatchCode("BATCH-001"));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1001L);
            return 1;
        });
        when(signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                eq(21L), eq(1001L), eq(SIGNER), eq("检验结论需要评审"), any()))
                .thenThrow(exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID));

        assertThrows(ServiceException.class, () -> service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setSourceType("PQC_RELEASE")
                        .setSourceId(7001L)
                        .setNonconformanceReason("检验结论需要评审")
                        .setSignaturePassword("wrong-password")));

        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verifyNoInteractions(operationAuditService);
    }

    @Test
    void disposingApplicationReviewRecordsActiveOrderOperationFact() {
        stubPendingReview("rework");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK")))
                .thenReturn(1);

        service.dispose(disposeRequest("rework"));

        ArgumentCaptor<MesProEdhrOperationAuditCommand> auditCaptor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(auditCaptor.capture());
        assertEquals("NONCONFORMANCE_REVIEW_DISPOSE", auditCaptor.getValue().getOperationType());
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"activeOrderId\":8101"));
    }

    @Test
    void concessionReleaseDispositionRecordsActiveOrderOperationFactWithBusinessActionName() {
        stubPendingReview("concession_release");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(disposeRequest("concession_release"));

        ArgumentCaptor<MesProEdhrOperationAuditCommand> auditCaptor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(auditCaptor.capture());
        assertEquals("NONCONFORMANCE_REVIEW_DISPOSE", auditCaptor.getValue().getOperationType());
        assertEquals("让步放行", auditCaptor.getValue().getActionName());
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"activeOrderId\":8101"));
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"disposition\":\"concession_release\""));
        assertTrue(auditCaptor.getValue().getMetadataJson()
                .contains("\"reviewMaterialUrl\":\"" + REVIEW_MATERIAL_URL + "\""));
        assertTrue(auditCaptor.getValue().getMetadataJson()
                .contains("\"reviewMaterialFileId\":" + REVIEW_MATERIAL_FILE_ID));
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"reviewMaterialsJson\""));
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"reviewOpinion\":\"让步放行\""));
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"qaSignature\":\"电子签名#9101\""));
        assertTrue(auditCaptor.getValue().getMetadataJson().contains("\"signatureId\":9101"));
    }

    @Test
    void disposeAllowsAnEmptyMaterialList() {
        assertDisposeWithoutMaterials(false);
    }

    @Test
    void disposeAllowsOmittedMaterials() {
        assertDisposeWithoutMaterials(true);
    }

    private void assertDisposeWithoutMaterials(boolean omitted) {
        stubPendingReview("concession_release");
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), false)).thenReturn(1);
        var request = disposeRequest("concession_release")
                .setReviewMaterialUrl(null)
                .setReviewMaterials(omitted ? null : List.of())
                .setReviewMaterialEvents(List.of());

        service.dispose(request);

        var updateCaptor = ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        var update = updateCaptor.getValue();
        assertEquals("closed", update.getReviewStatus());
        assertEquals("concession_release", update.getDisposition());
        assertEquals("", update.getReviewMaterialUrl());
        assertNull(update.getReviewMaterialFileId());
        var payload = com.alibaba.fastjson.JSON.parseObject(update.getReviewMaterialsJson());
        assertTrue(payload.getJSONArray("activeMaterials").isEmpty());
        assertTrue(payload.getJSONArray("reviewMaterialEvents").isEmpty());
        assertTrue(update.getTraceSnapshotJson().contains("\"reviewMaterialsJson\""));
        verifyNoInteractions(fileMapper);
    }

    @Test
    void disposeKeepsExplicitMaterialAndDeletedEventIdentities() {
        stubPendingReview("concession_release");
        String firstUrl = "https://files.example/first/review.pdf";
        String secondUrl = "https://files.example/second/review.pdf";
        stubFormalFile(firstUrl, FileDO.builder().id(9301L).configId(10L).name("review.pdf")
                .path("first/review.pdf").url(firstUrl).build());
        stubFormalFile(secondUrl, FileDO.builder().id(9302L).configId(10L).name("review.pdf")
                .path("second/review.pdf").url(secondUrl).build());
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), false)).thenReturn(1);
        var request = disposeRequestWithEvent(firstUrl);
        request.setReviewMaterialEvents(List.of(
                new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                        .setFileId(9301L).setAction("UPLOAD").setUrl(firstUrl).setSequence(1),
                new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                        .setFileId(9302L).setAction("UPLOAD").setUrl(secondUrl).setSequence(2),
                new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                        .setFileId(9302L).setAction("DELETE").setUrl(secondUrl).setSequence(3)));
        service.dispose(request);
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals(9301L, updateCaptor.getValue().getReviewMaterialFileId());
        var payload = com.alibaba.fastjson.JSON.parseObject(updateCaptor.getValue().getReviewMaterialsJson());
        assertEquals(9301L, payload.getJSONArray("activeMaterials").getJSONObject(0).getLong("fileId"));
        assertEquals(1, payload.getJSONArray("activeMaterials").size());
        assertEquals(9302L, payload.getJSONArray("reviewMaterialEvents").getJSONObject(2).getLong("fileId"));
        assertEquals("DELETE", payload.getJSONArray("reviewMaterialEvents").getJSONObject(2).getString("action"));
        assertTrue(updateCaptor.getValue().getTraceSnapshotJson().contains("\"reviewMaterialsJson\""));
    }
    @Test
    void disposeUsesExactPersistedUrlForLiteralPercentAndAuthoritativeFileName() {
        stubPendingReview("concession_release");
        String url = "http://localhost:48081/admin-api/infra/file/10/get/100%.pdf";
        stubFormalFile(url, FileDO.builder().id(9401L).configId(10L)
                .name("100%.pdf").path("100%.pdf").url(url).build());
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(new MesProEdhrNonconformanceReviewDisposeReqVO()
                .setId(1001L)
                .setDisposition("concession_release")
                .setReviewMaterialUrl(url)
                .setReviewMaterials(java.util.List.of(reviewMaterials(url).get(0)
                        .setFileName("客户端猜测.pdf")))
                .setReviewMaterialEvents(java.util.List.of(
                        new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                                .setAction("UPLOAD").setFileId(materialIds.get(url)).setUrl(url).setFileName("客户端猜测.pdf").setSequence(1)))
                .setReviewOpinion("让步放行")
                .setSignaturePassword("qa-signature-password"));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals(9401L, updateCaptor.getValue().getReviewMaterialFileId());
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"fileName\":\"100%.pdf\""));
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"configId\":10"));
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"path\":\"tenants/122/mes/edhr-ncr/reviews/1001/upload-9401/100%.pdf\""));
        assertFalse(updateCaptor.getValue().getReviewMaterialsJson().contains("客户端猜测.pdf"));
    }

    @Test
    void disposePreservesLiteralPercentEncodedSequenceWithoutDecodingIt() {
        stubPendingReview("concession_release");
        String url = "http://localhost:48081/admin-api/infra/file/10/get/100%25.pdf";
        stubFormalFile(url, FileDO.builder().id(9402L).configId(10L)
                .name("100%25.pdf").path("100%25.pdf").url(url).build());
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(new MesProEdhrNonconformanceReviewDisposeReqVO()
                .setId(1001L)
                .setDisposition("concession_release")
                .setReviewMaterialUrl(url)
                .setReviewMaterials(java.util.List.of(new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO()
                        .setFileId(materialIds.get(url)).setUrl(url).setFileName("客户端猜测.pdf").setSortNo(1)))
                .setReviewMaterialEvents(java.util.List.of(
                        new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                                .setAction("UPLOAD").setFileId(materialIds.get(url)).setUrl(url).setFileName("客户端猜测.pdf").setSequence(1)))
                .setReviewOpinion("让步放行")
                .setSignaturePassword("qa-signature-password"));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals(9402L, updateCaptor.getValue().getReviewMaterialFileId());
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"fileName\":\"100%25.pdf\""));
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"path\":\"tenants/122/mes/edhr-ncr/reviews/1001/upload-9402/100%25.pdf\""));
        assertFalse(updateCaptor.getValue().getReviewMaterialsJson().contains("客户端猜测.pdf"));
    }

    @Test
    void disposeSupportsExactS3PresignedUrlWithoutAdminPathParsing() {
        stubPendingReview("concession_release");
        String url = "https://s3.example.test/ncr/100%25.pdf?X-Amz-Signature=fixture";
        stubFormalFile(url, FileDO.builder().id(9403L).configId(21L)
                .name("100%25.pdf").path("ncr/100%25.pdf").url(url).build());
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(new MesProEdhrNonconformanceReviewDisposeReqVO()
                .setId(1001L)
                .setDisposition("concession_release")
                .setReviewMaterialUrl(url)
                .setReviewMaterials(java.util.List.of(new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO()
                        .setFileId(materialIds.get(url)).setUrl(url).setFileName("客户端猜测.pdf").setSortNo(1)))
                .setReviewMaterialEvents(java.util.List.of(
                        new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                                .setAction("UPLOAD").setFileId(materialIds.get(url)).setUrl(url).setFileName("客户端猜测.pdf").setSequence(1)))
                .setReviewOpinion("让步放行")
                .setSignaturePassword("qa-signature-password"));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals(9403L, updateCaptor.getValue().getReviewMaterialFileId());
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"configId\":21"));
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"path\":\"tenants/122/mes/edhr-ncr/reviews/1001/upload-9403/ncr/100%25.pdf\""));
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"url\":\"" + url + "\""));
    }

    @Test
    void disposeUsesExplicitIdentityRatherThanCaseInsensitiveUrlCandidates() {
        stubPendingReview("concession_release");
        String exactUrl = REVIEW_MATERIAL_URL;
        stubFormalFile(exactUrl, FileDO.builder().id(9406L).configId(10L).name("review.pdf")
                .path("review.pdf").url(exactUrl).build());
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(disposeRequestWithEvent(exactUrl).setReviewMaterialEvents(null));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals(9406L, updateCaptor.getValue().getReviewMaterialFileId());
        assertTrue(updateCaptor.getValue().getReviewMaterialsJson().contains("\"fileName\":\"review.pdf\""));
    }

    @Test
    void disposeRejectsMissingPersistedFileUrlInsteadOfUsingConfigAndPath() {
        when(reviewMapper.selectById(1001L)).thenReturn(new MesProEdhrNonconformanceReviewDO().setId(1001L).setReviewStatus("pending_review"));
        String url = REVIEW_MATERIAL_URL;
        stubFormalFile(url, FileDO.builder().id(9404L).configId(10L)
                .name("review.pdf").path("review.pdf").url(null).build());

        assertThrows(ServiceException.class, () -> service.dispose(disposeRequestWithEvent(url)));
        verify(fileMapper).selectById(materialIds.get(url));
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
    }

    @Test
    void disposeRejectsForgedUrlThatOnlyReachesTheSameDecodedPath() {
        when(reviewMapper.selectById(1001L)).thenReturn(new MesProEdhrNonconformanceReviewDO().setId(1001L).setReviewStatus("pending_review"));
        String persistedUrl = REVIEW_MATERIAL_URL;
        String forgedUrl = "http://evil.example.test/admin-api/infra/file/10/get/review.pdf";
        stubFormalFile(forgedUrl, FileDO.builder().id(9405L).configId(10L)
                .name("review.pdf").path("review.pdf").url(persistedUrl).build());

        assertThrows(ServiceException.class, () -> service.dispose(disposeRequestWithEvent(forgedUrl)));
        verify(fileMapper).selectById(materialIds.get(forgedUrl));
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
    }

    @Test
    void pqcReleaseApplicationCanStartReviewBeforeBatchCreation() {
        when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenReturn(
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7001L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setWorkOrderCode("WO-001")
                        .setBatchCode("BATCH-001"));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), true)).thenReturn(1);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1001L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setSourceType("PQC_RELEASE")
                        .setSourceId(7001L)
                        .setNonconformanceReason("检验结论需要评审")
                        .setSignaturePassword("create-password"));

        assertEquals(1001L, result.getId());
        assertEquals(3001L, result.getWorkOrderId());
        assertEquals("WO-001", result.getWorkOrderCode());
        assertNull(result.getBatchExecutionId());
        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3001L), true);
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
    }

    @Test
    void pqcReleaseApplicationReviewKeepsApplicationScopeWhenBatchExecutionIdIsPresent() {
        when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenReturn(
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7001L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setWorkOrderCode("WO-001")
                        .setBatchCode("BATCH-001")
                        .setBatchExecutionId(9301L));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), true)).thenReturn(1);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1001L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setSourceType("PQC_RELEASE")
                        .setSourceId(7001L)
                        .setBatchExecutionId(9301L)
                        .setNonconformanceReason("检验结论需要评审")
                        .setSignaturePassword("create-password"));

        assertEquals(1001L, result.getId());
        assertEquals(8101L, result.getActiveOrderId());
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(7001L, reviewCaptor.getValue().getSourceId());
        assertNull(reviewCaptor.getValue().getBatchExecutionId());
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
    }

    @Test
    void pqcSubmissionCanStartReviewWithoutBatchExecution() {
        when(processPoolEventMapper.selectByIdForUpdate(160L)).thenReturn(
                new MesProProcessPoolEventDO()
                        .setId(160L)
                        .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .setWorkOrderId(3003L));
        when(workOrderMapper.selectByIdForUpdate(3003L)).thenReturn(
                new MesProWorkOrderDO()
                        .setId(3003L)
                        .setCode("WO-PQC-001")
                        .setBatchCode("BATCH-PQC-001")
                        .setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3003L), true)).thenReturn(1);
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(160L)).thenReturn(
                new MesPqcInspectionTaskDO()
                        .setId(2600L)
                        .setSubmittedEventId(160L)
                        .setActiveOrderId(8103L)
                        .setWorkOrderId(3003L));
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1003L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setSourceType("PQC_SUBMISSION")
                        .setSourceId(160L)
                        .setNonconformanceReason("PQC提交不合格")
                        .setSignaturePassword("create-password"));

        assertEquals(1003L, result.getId());
        assertEquals("PQC_SUBMISSION", result.getSourceType());
        assertEquals(160L, result.getSourceId());
        assertEquals(8103L, result.getActiveOrderId());
        assertEquals(3003L, result.getWorkOrderId());
        assertEquals("WO-PQC-001", result.getWorkOrderCode());
        assertEquals("BATCH-PQC-001", result.getBatchCode());
        assertNull(result.getBatchExecutionId());
        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3003L), true);
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
    }

    @Test
    void pqcSubmissionUsesSourceEventWhenBatchExecutionIdIsStale() {
        when(processPoolEventMapper.selectByIdForUpdate(161L)).thenReturn(
                new MesProProcessPoolEventDO()
                        .setId(161L)
                        .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .setWorkOrderId(3004L));
        when(workOrderMapper.selectByIdForUpdate(3004L)).thenReturn(
                new MesProWorkOrderDO()
                        .setId(3004L)
                        .setCode("WO-PQC-002")
                        .setBatchCode("BATCH-PQC-002")
                        .setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3004L), true)).thenReturn(1);
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(161L)).thenReturn(
                new MesPqcInspectionTaskDO()
                        .setId(2601L)
                        .setSubmittedEventId(161L)
                        .setActiveOrderId(8104L)
                        .setWorkOrderId(3004L));
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1004L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.create(
                new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                        .setSourceType("PQC_SUBMISSION")
                        .setSourceId(161L)
                        .setBatchExecutionId(999_999L)
                        .setNonconformanceReason("PQC提交不合格")
                        .setSignaturePassword("create-password"));

        assertEquals(1004L, result.getId());
        assertEquals("PQC_SUBMISSION", result.getSourceType());
        assertEquals(161L, result.getSourceId());
        assertEquals(8104L, result.getActiveOrderId());
        assertEquals(3004L, result.getWorkOrderId());
        assertNull(result.getBatchExecutionId());
        verify(batchExecutionMapper, never()).selectById(999_999L);
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
    }

    @Test
    void batchReviewFreezesWorkOrderAndCapturesOriginalState() {
        when(batchExecutionMapper.selectById(9001L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9001L)
                .setBatchExecutionCode("BE-9001")
                .setWorkOrderId(3002L)
                .setWorkOrderCode("WO-002")
                .setBatchCode("BATCH-002")
                .setStatus(20));
        when(workOrderMapper.selectByIdForUpdate(3002L)).thenReturn(
                new MesProWorkOrderDO().setId(3002L).setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3002L), true)).thenReturn(1);
        stubBatchOrigin(9001L, 8102L);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1002L);
            return 1;
        });

        service.create(new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                .setSourceType("PQC_RELEASE")
                .setBatchExecutionId(9001L)
                .setNonconformanceReason("批次不合格")
                .setSignaturePassword("create-password"));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(false, reviewCaptor.getValue().getPreviousWorkOrderTemporaryFrozen());
        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3002L), true);
        verify(batchExecutionMapper).updateById(any(MesProEdhrBatchExecutionDO.class));
    }


    @Test
    void releaseOwnerRejectCreatesSignedPendingReviewAndFreezesBatch() {
        when(batchExecutionMapper.selectByIdForUpdate(9002L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9002L)
                .setBatchExecutionCode("BE-9002")
                .setWorkOrderId(3008L)
                .setWorkOrderCode("WO-008")
                .setBatchCode("BATCH-008")
                .setStatus(20));
        when(workOrderMapper.selectByIdForUpdate(3008L)).thenReturn(
                new MesProWorkOrderDO().setId(3008L).setTemporaryFrozen(false));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3008L), true)).thenReturn(1);
        stubBatchOrigin(9002L, 8108L);
        when(signatureService.recordBatchActionSignature(eq(21L), eq(9002L), eq("  release-password  "),
                eq("末检结果不合格"), eq(MesProBatchRecordExecutionSignatureService.ACTION_NONCONFORMANCE_REJECT),
                eq("eDHR不合格评审发起"), any())).thenReturn(9202L);
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1202L);
            return 1;
        });

        MesProEdhrNonconformanceReviewRespVO result = service.rejectBatch(
                new MesProEdhrBatchExecutionRejectReqVO().setQaReviewerUserId(21L)
                        .setBatchExecutionId(9002L)
                        .setNonconformanceReason("末检结果不合格")
                        .setSignaturePassword("  release-password  "));

        assertEquals(1202L, result.getId());
        assertEquals("PQC_RELEASE", result.getSourceType());
        assertEquals(9002L, result.getBatchExecutionId());
        assertEquals("pending_review", result.getReviewStatus());
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertTrue(reviewCaptor.getValue().getRemark().contains("9202"));
        verify(signatureService).recordBatchActionSignature(eq(21L), eq(9002L), eq("  release-password  "),
                eq("末检结果不合格"), eq(MesProBatchRecordExecutionSignatureService.ACTION_NONCONFORMANCE_REJECT),
                eq("eDHR不合格评审发起"), any());
        verify(batchExecutionMapper).updateById(argThat((MesProEdhrBatchExecutionDO batch) ->
                batch.getId().equals(9002L) && batch.getStatus().equals(15)));
        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3008L), true);
        assertCreationAudit("1202", "PQC_RELEASE", null, "9202", "末检结果不合格");
    }

    @Test
    void releaseOwnerRejectWithInvalidSignatureDoesNotCreateReviewOrFreezeBatch() {
        when(batchExecutionMapper.selectByIdForUpdate(9003L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(9003L)
                .setWorkOrderId(3009L)
                .setStatus(20));
        when(signatureService.recordBatchActionSignature(eq(21L), eq(9003L), eq("wrong-password"),
                eq("末检结果不合格"), eq(MesProBatchRecordExecutionSignatureService.ACTION_NONCONFORMANCE_REJECT),
                eq("eDHR不合格评审发起"), any()))
                .thenThrow(exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID));

        assertThrows(ServiceException.class, () -> service.rejectBatch(
                new MesProEdhrBatchExecutionRejectReqVO().setQaReviewerUserId(21L)
                        .setBatchExecutionId(9003L)
                        .setNonconformanceReason("末检结果不合格")
                        .setSignaturePassword("wrong-password")));

        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
    }

    @Test
    void workOrderPendingReviewFreezeErrorIncludesBranchDetail() {
        when(reviewMapper.selectFirstBlockingByWorkOrderId(3005L)).thenReturn(
                MesProEdhrNonconformanceReviewDO.builder()
                        .id(1101L)
                        .reviewCode("NCR-1101")
                        .reviewStatus("pending_review")
                        .workOrderId(3005L)
                        .sourceType("PQC_SUBMISSION")
                        .sourceId(160L)
                        .build());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.ensureWorkOrderNotFrozen(3005L, "报工"));

        assertTrue(exception.getMessage().contains("冻结分支=待处置不合格评审"));
        assertTrue(exception.getMessage().contains("action=报工"));
        assertTrue(exception.getMessage().contains("workOrderId=3005"));
        assertTrue(exception.getMessage().contains("reviewId=1101"));
        assertTrue(exception.getMessage().contains("sourceType=PQC_SUBMISSION"));
    }

    @Test
    void workOrderVoidDispositionFreezeErrorIncludesBranchDetail() {
        when(reviewMapper.selectFirstBlockingByWorkOrderId(3006L)).thenReturn(
                MesProEdhrNonconformanceReviewDO.builder()
                        .id(1102L)
                        .reviewCode("NCR-1102")
                        .reviewStatus("closed")
                        .disposition("void")
                        .workOrderId(3006L)
                        .sourceType("PQC_RELEASE")
                        .sourceId(7001L)
                        .build());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.ensureWorkOrderNotFrozen(3006L, "报工"));

        assertTrue(exception.getMessage().contains("冻结分支=作废处置不合格评审"));
        assertTrue(exception.getMessage().contains("action=报工"));
        assertTrue(exception.getMessage().contains("workOrderId=3006"));
        assertTrue(exception.getMessage().contains("reviewId=1102"));
        assertTrue(exception.getMessage().contains("sourceType=PQC_RELEASE"));
    }

    @Test
    void workOrderTemporaryFrozenErrorIncludesBranchDetail() {
        when(workOrderMapper.selectByIdForUpdate(3007L)).thenReturn(
                new MesProWorkOrderDO().setId(3007L).setTemporaryFrozen(true));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.ensureWorkOrderNotFrozen(3007L, "报工"));

        assertTrue(exception.getMessage().contains("冻结分支=工单临时冻结"));
        assertTrue(exception.getMessage().contains("action=报工"));
        assertTrue(exception.getMessage().contains("workOrderId=3007"));
    }

    @Test
    void pqcSubmissionFreezeCheckUsesActiveOrderAndDoesNotBlockOnPqcReleaseReview() {
        when(reviewMapper.selectFirstBlockingPqcSubmissionByActiveOrderId(8101L)).thenReturn(null);
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));

        service.ensurePqcSubmissionNotFrozen(8101L, 3001L, "PQC提交");

        verify(reviewMapper).selectFirstBlockingPqcSubmissionByActiveOrderId(8101L);
        verify(reviewMapper, never()).selectFirstBlockingByWorkOrderId(3001L);
    }

    @Test
    void pqcSubmissionFreezeCheckFailsFastWithoutActiveOrder() {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.ensurePqcSubmissionNotFrozen(null, 3001L, "PQC提交"));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID.getCode(), exception.getCode());
        verifyNoInteractions(workOrderMapper);
    }

    @Test
    void batchFreezeCheckUsesActiveOrderReviewWhenBatchOriginHasNoReviewBatchId() {
        when(reviewMapper.selectPendingByBatchExecutionId(9004L)).thenReturn(null);
        when(batchExecutionOriginMapper.selectListByBatchExecutionId(9004L)).thenReturn(
                java.util.List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(9004L)
                        .setActiveOrderId(8104L)));
        when(reviewMapper.selectFirstBlockingPqcSubmissionByActiveOrderId(8104L)).thenReturn(
                MesProEdhrNonconformanceReviewDO.builder()
                        .id(1104L)
                        .reviewCode("NCR-1104")
                        .reviewStatus("pending_review")
                        .sourceType("ACTIVE_ORDER")
                        .sourceId(8104L)
                        .activeOrderId(8104L)
                        .batchExecutionId(null)
                        .workOrderId(3004L)
                        .build());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.ensureBatchNotFrozen(9004L, "上市放行"));

        assertTrue(exception.getMessage().contains("reviewId=1104"));
        verify(reviewMapper).selectFirstBlockingPqcSubmissionByActiveOrderId(8104L);
    }

    @Test
    void activeOrderDisposeClosesAssociatedReleaseApplicationAndTodo() {
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .id(2601L)
                .sourceType("ACTIVE_ORDER")
                .sourceId(8101L)
                .activeOrderId(8101L)
                .workOrderId(3001L)
                .workOrderCode("WO-001")
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(LocalDateTime.of(2026, 9, 26, 8, 0))
                .nonconformanceReason("活跃订单评审")
                .build();
        MesProcessPoolActiveOrderReleaseApplicationDO application =
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7601L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setPqcReleaseWorkTaskId(8601L);
        when(reviewMapper.selectByIdForUpdate(2601L)).thenReturn(review);
        when(reviewMapper.selectById(2601L)).thenReturn(review.setDisposition("rework"));
        when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3001L)).thenReturn(java.util.List.of(review));
        when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(java.util.List.of(8101L)))
                .thenReturn(java.util.List.of(application));
        when(releaseApplicationMapper.selectByIdForUpdate(7601L)).thenReturn(application);
        when(workTaskMapper.selectByIdForUpdate(8601L)).thenReturn(new MesProEdhrWorkTaskDO()
                .setId(8601L)
                .setTaskType("PQC_PRODUCTION_RELEASE")
                .setBusinessScopeType("RELEASE_APPLICATION")
                .setBusinessScopeId(7601L)
                .setStatus(MesProEdhrWorkTaskStatus.TODO));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(true));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);
        when(signatureService.recordAuthenticatedQaDispositionSignature(eq(21L), eq(2601L), eq(SIGNER),
                eq("返工处理"), any())).thenReturn(9601L);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7601L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8601L), any(), any(), any(), eq("NONCONFORMANCE_REWORK"))).thenReturn(1);

        service.dispose(disposeRequest(2601L, "rework"));

        verify(releaseApplicationMapper).selectListByActiveOrderIdsForUpdate(java.util.List.of(8101L));
        verify(releaseApplicationMapper).closeLifecycleFromNonconformance(eq(7601L), eq(1), eq("NONCONFORMANCE_REWORK"), any());
        verify(workTaskMapper).completePqcQaClosureTask(eq(8601L), any(), any(), any(), eq("NONCONFORMANCE_REWORK"));
    }

    @Test
    void batchVoidKeepsWorkOrderFrozen() {
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .id(1002L)
                .sourceType("PQC_RELEASE")
                .activeOrderId(8102L)
                .batchExecutionId(9001L)
                .workOrderId(3002L)
                .reviewStatus("pending_review")
                .previousBatchStatus(20)
                .previousWorkOrderTemporaryFrozen(false)
                .nonconformanceReason("批次不合格")
                .build();
        when(reviewMapper.selectByIdForUpdate(1002L)).thenReturn(review);
        when(reviewMapper.selectById(1002L)).thenReturn(review.setDisposition("void"));
        when(batchExecutionMapper.selectByIdForUpdate(9001L)).thenReturn(
                new MesProEdhrBatchExecutionDO().setId(9001L).setStatus(15));
        when(workOrderMapper.selectByIdForUpdate(3002L)).thenReturn(
                new MesProWorkOrderDO().setId(3002L).setTemporaryFrozen(true));
        when(signatureService.recordAuthenticatedQaDispositionSignature(eq(21L), eq(1002L), eq(SIGNER),
                eq("作废处理"), any())).thenReturn(9102L);
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3002L), true)).thenReturn(1);

        service.dispose(disposeRequest(1002L, "void"));

        verify(signatureService).recordAuthenticatedQaDispositionSignature(eq(21L), eq(1002L), eq(SIGNER),
                eq("作废处理"), any());
        verify(reviewMapper).updateById(argThat((MesProEdhrNonconformanceReviewDO update) ->
                update.getId().equals(1002L) && "void".equals(update.getDisposition())
                        && "电子签名#9102".equals(update.getQaSignature()) && update.getVoidedAt() != null
                        && update.getTraceSnapshotJson().contains("\"signatureId\":9102")));
        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3002L), true);
        verify(batchExecutionMapper).updateById(argThat((MesProEdhrBatchExecutionDO batch) ->
                batch.getId().equals(9001L) && batch.getStatus().equals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED)));
    }

    @Test
    void concessionRestoresOriginalWorkOrderStateAndKeepsPqcTaskActive() {
        stubPendingReview("concession_release");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);

        service.dispose(disposeRequest("concession_release"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3001L), false);
        verify(releaseApplicationMapper, never()).closeLifecycleFromNonconformance(any(), any(), any(), any());
        verify(workTaskMapper, never()).completePqcDecisionTask(any(), any(), any());
    }

    @Test
    void qaReworkStartsNewActiveOrderCycleWithoutReusingCompletedOrder() {
        stubPendingReview("rework");
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), false)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK")))
                .thenReturn(1);

        service.dispose(disposeRequest("rework"));

        verify(activeOrderMapper).insert(argThat((MesProcessPoolActiveOrderDO next) ->
                "ACTIVE".equals(next.getActiveStatus()) && "ACTIVE".equals(next.getBusinessStatus())
                        && Long.valueOf(3001L).equals(next.getWorkOrderId())
                        && !Long.valueOf(8101L).equals(next.getId())));
    }

    @Test
    void replayingSameQaReworkReturnsClosedReviewWithoutCreatingAnotherCycle() {
        stubPendingReview("rework");
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), false)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK"))).thenReturn(1);
        service.dispose(disposeRequest("rework"));
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updated = ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updated.capture());
        var closed = updated.getValue().setActiveOrderId(8101L).setWorkOrderId(3001L)
                .setSourceType("PQC_RELEASE").setSourceId(7001L);
        when(reviewMapper.selectByIdForUpdate(1001L)).thenReturn(closed);
        when(reviewMapper.selectById(1001L)).thenReturn(closed);
        lenient().when(activeOrderMapper.selectByReworkReviewId(1001L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(8201L).setReworkSourceActiveOrderId(8101L).setReworkReviewId(1001L).setWorkOrderId(3001L));

        assertEquals(1001L, service.dispose(disposeRequest("rework")).getId());
        assertThrows(ServiceException.class, () -> service.dispose(disposeRequest("rework")
                .setReviewOpinion("changed signed decision")));
        verify(activeOrderMapper, org.mockito.Mockito.times(1)).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(signatureService, org.mockito.Mockito.times(1)).recordAuthenticatedQaDispositionSignature(any(), any(), any(), any(), any());
        verify(unifiedAudit, org.mockito.Mockito.times(1)).append(any());
        verify(reviewMapper, org.mockito.Mockito.times(1)).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verify(operationAuditService, org.mockito.Mockito.times(1)).recordInCallerTransaction(any());
    }

    @Test
    void reworkClosesApplicationAndPqcTaskAndRestoresOriginalWorkOrderState() {
        stubPendingReview("rework");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK")))
                .thenReturn(1);

        service.dispose(disposeRequest("rework"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3001L), false);
        verify(workTaskMapper).completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK"));
    }

    @Test
    void voidClosesApplicationAndPqcTaskAndKeepsWorkOrderFrozen() {
        stubPendingReview("void");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), true)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_VOID"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_VOID")))
                .thenReturn(1);

        service.dispose(disposeRequest("void"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3001L), true);
        verify(workTaskMapper).completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_VOID"));
    }

    @Test
    void disposeRecordsQaElectronicSignatureSnapshot() {
        stubPendingReview("rework");
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3001L), false)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK")))
                .thenReturn(1);

        service.dispose(disposeRequest("rework"));

        verify(signatureService).recordAuthenticatedQaDispositionSignature(eq(21L), eq(1001L), eq(SIGNER),
                eq("返工处理"), any());
        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> updateCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updateCaptor.capture());
        assertEquals("电子签名#9101", updateCaptor.getValue().getQaSignature());
        assertTrue(updateCaptor.getValue().getTraceSnapshotJson().contains("\"qaSignatureSnapshotJson\""));
        assertTrue(updateCaptor.getValue().getTraceSnapshotJson().contains("\"signatureId\":9101"));
        assertTrue(updateCaptor.getValue().getTraceSnapshotJson().contains("\"actionType\":\"QA_DISPOSITION\""));
    }

    @Test
    void disposeWithoutSignaturePasswordFailsBeforeMutation() {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.dispose(new MesProEdhrNonconformanceReviewDisposeReqVO()
                        .setId(1001L)
                        .setDisposition("rework")
                        .setReviewMaterialUrl(REVIEW_MATERIAL_URL)
                        .setReviewMaterials(reviewMaterials(REVIEW_MATERIAL_URL))
                        .setReviewOpinion("返工处理")
                        .setSignaturePassword(" ")));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED.getCode(), exception.getCode());
        verifyNoInteractions(reviewMapper, batchExecutionMapper, releaseApplicationMapper, workOrderMapper,
                workTaskMapper, signatureService);
    }

    @Test
    void overlappingSecondReviewCapturesReviewIntroducedFreezeAsNonExternal() {
        LocalDateTime firstFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 0);
        MesProEdhrNonconformanceReviewDO firstReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2101L)
                .workOrderId(3010L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(firstFrozenAt)
                .build();
        when(processPoolEventMapper.selectByIdForUpdate(171L)).thenReturn(
                new MesProProcessPoolEventDO()
                        .setId(171L)
                        .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .setWorkOrderId(3010L));
        when(workOrderMapper.selectByIdForUpdate(3010L)).thenReturn(
                new MesProWorkOrderDO()
                        .setId(3010L)
                        .setCode("WO-CYCLE")
                        .setBatchCode("BATCH-CYCLE")
                        .setTemporaryFrozen(true));
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3010L)).thenReturn(
                java.util.List.of(firstReview));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3010L), true)).thenReturn(1);
        when(pqcInspectionTaskMapper.selectBySubmittedEventId(171L)).thenReturn(
                new MesPqcInspectionTaskDO()
                        .setId(2701L)
                        .setSubmittedEventId(171L)
                        .setActiveOrderId(8110L)
                        .setWorkOrderId(3010L));
        when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(invocation -> {
            invocation.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(2102L);
            return 1;
        });

        service.create(new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L)
                .setSourceType("PQC_SUBMISSION")
                .setSourceId(171L)
                .setNonconformanceReason("第二份同轮评审")
                .setSignaturePassword("create-password"));

        ArgumentCaptor<MesProEdhrNonconformanceReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(false, reviewCaptor.getValue().getPreviousWorkOrderTemporaryFrozen());
    }

    @Test
    void closingFirstOverlappingReviewKeepsFreezeUntilRemainingReviewCloses() {
        LocalDateTime firstFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 0);
        LocalDateTime secondFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 5);
        MesProEdhrNonconformanceReviewDO firstReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2201L)
                .sourceType("PQC_SUBMISSION")
                .sourceId(181L)
                .activeOrderId(8120L)
                .workOrderId(3020L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(firstFrozenAt)
                .nonconformanceReason("第一份同轮评审")
                .build();
        MesProEdhrNonconformanceReviewDO secondReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2202L)
                .workOrderId(3020L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(secondFrozenAt)
                .build();
        when(reviewMapper.selectByIdForUpdate(2201L)).thenReturn(firstReview);
        when(reviewMapper.selectById(2201L)).thenReturn(firstReview.setDisposition("concession_release"));
        when(workOrderMapper.selectByIdForUpdate(3020L)).thenReturn(
                new MesProWorkOrderDO().setId(3020L).setTemporaryFrozen(true));
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3020L)).thenReturn(
                java.util.List.of(firstReview, secondReview));
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3020L), false)).thenReturn(1);
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3020L), true)).thenReturn(1);

        service.dispose(disposeRequest(2201L, "concession_release"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3020L), true);
    }

    @Test
    void closingLaterOverlappingReviewDoesNotKeepReviewIntroducedFreezeAfterCycleEnds() {
        LocalDateTime firstFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 0);
        LocalDateTime secondFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 5);
        LocalDateTime firstClosedAt = LocalDateTime.of(2026, 9, 13, 9, 10);
        MesProEdhrNonconformanceReviewDO firstReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2301L)
                .workOrderId(3030L)
                .reviewStatus("closed")
                .disposition("concession_release")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(firstFrozenAt)
                .closedAt(firstClosedAt)
                .build();
        MesProEdhrNonconformanceReviewDO laterReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2302L)
                .sourceType("PQC_SUBMISSION")
                .sourceId(191L)
                .activeOrderId(8130L)
                .workOrderId(3030L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(true)
                .frozenAt(secondFrozenAt)
                .nonconformanceReason("第二份同轮评审")
                .build();
        when(reviewMapper.selectByIdForUpdate(2302L)).thenReturn(laterReview);
        when(reviewMapper.selectById(2302L)).thenReturn(laterReview.setDisposition("concession_release"));
        when(workOrderMapper.selectByIdForUpdate(3030L)).thenReturn(
                new MesProWorkOrderDO().setId(3030L).setTemporaryFrozen(true));
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3030L)).thenReturn(
                java.util.List.of(firstReview, laterReview));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3030L), false)).thenReturn(1);
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3030L), true)).thenReturn(1);

        service.dispose(disposeRequest(2302L, "concession_release"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3030L), false);
    }

    @Test
    void secondRoundManualFreezeRemainsAfterLaterReviewCloses() {
        LocalDateTime secondFrozenAt = LocalDateTime.of(2026, 9, 13, 10, 0);
        MesProEdhrNonconformanceReviewDO laterReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2402L)
                .sourceType("PQC_SUBMISSION")
                .sourceId(201L)
                .activeOrderId(8140L)
                .workOrderId(3040L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(true)
                .frozenAt(secondFrozenAt)
                .nonconformanceReason("第二轮评审")
                .build();
        when(reviewMapper.selectByIdForUpdate(2402L)).thenReturn(laterReview);
        when(reviewMapper.selectById(2402L)).thenReturn(laterReview.setDisposition("concession_release"));
        when(workOrderMapper.selectByIdForUpdate(3040L)).thenReturn(
                new MesProWorkOrderDO().setId(3040L).setTemporaryFrozen(true));
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3040L)).thenReturn(
                java.util.List.of(laterReview));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3040L), true)).thenReturn(1);

        service.dispose(disposeRequest(2402L, "concession_release"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3040L), true);
    }

    @Test
    void closedHistoricalExternalFreezeDoesNotRefreezeLaterLifecycle() {
        LocalDateTime firstFrozenAt = LocalDateTime.of(2026, 9, 13, 9, 0);
        LocalDateTime firstClosedAt = LocalDateTime.of(2026, 9, 13, 9, 10);
        LocalDateTime secondFrozenAt = LocalDateTime.of(2026, 9, 13, 10, 0);
        MesProEdhrNonconformanceReviewDO historicalReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2501L)
                .workOrderId(3050L)
                .reviewStatus("closed")
                .disposition("concession_release")
                .previousWorkOrderTemporaryFrozen(true)
                .frozenAt(firstFrozenAt)
                .closedAt(firstClosedAt)
                .build();
        MesProEdhrNonconformanceReviewDO laterReview = MesProEdhrNonconformanceReviewDO.builder()
                .id(2502L)
                .sourceType("PQC_SUBMISSION")
                .sourceId(211L)
                .activeOrderId(8150L)
                .workOrderId(3050L)
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(secondFrozenAt)
                .nonconformanceReason("第二轮评审")
                .build();
        when(reviewMapper.selectByIdForUpdate(2502L)).thenReturn(laterReview);
        when(reviewMapper.selectById(2502L)).thenReturn(laterReview.setDisposition("concession_release"));
        when(workOrderMapper.selectByIdForUpdate(3050L)).thenReturn(
                new MesProWorkOrderDO().setId(3050L).setTemporaryFrozen(true));
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3050L)).thenReturn(
                java.util.List.of(historicalReview, laterReview));
        when(workOrderMapper.updateTemporaryFrozenByIds(java.util.List.of(3050L), false)).thenReturn(1);

        service.dispose(disposeRequest(2502L, "concession_release"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(java.util.List.of(3050L), false);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "concession_release,mes.nonconformance.concession",
            "rework,mes.nonconformance.rework",
            "void,mes.nonconformance.void"})
    void successfulDispositionAppendsOneReadableUnifiedFact(String disposition, String operation) {
        prepareUnifiedDisposition(disposition);
        var response = service.dispose(disposeRequest(disposition));
        assertEquals(lastSignature.getId(), response.getQaDispositionSignatureId());
        assertEquals(lastSignature.getSignedAt(), response.getQaSignedAt());
        assertEquals(lastSignature.getSignedAt(), response.getQaCompletedAt());

        var captured = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(unifiedAudit, org.mockito.Mockito.times(1)).append(captured.capture());
        var command = captured.getValue();
        assertEquals(operation, command.getOperationId());
        assertEquals("1001", command.getSubjectId());
        assertEquals(disposeRequest(disposition).getReviewOpinion(), command.getReason());
        assertEquals("USER", command.getReasonSource());
        assertEquals("SUCCESS", command.getResultStatus());
        assertEquals("9101", command.getSignatureRecordId());
        org.junit.jupiter.api.Assertions.assertNotNull(command.getSignatureContentHash());
        assertEquals(lastSignature.getContentHash(), command.getSignatureContentHash());
        assertEquals("PRESENT", command.getBeforeState().getState());
        assertEquals("PRESENT", command.getAfterState().getState());
        assertTrue(command.getSubjectVersion().matches("sha256:[0-9a-f]{64}"));
        assertTrue(command.getBeforeState().getObjectVersion().matches("sha256:[0-9a-f]{64}"));
        assertTrue(command.getAfterState().getObjectVersion().matches("sha256:[0-9a-f]{64}"));
        assertEquals("sha256:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                command.getBeforeState().getCanonicalJson()), command.getBeforeState().getObjectVersion());
        assertEquals("sha256:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                command.getAfterState().getCanonicalJson()), command.getAfterState().getObjectVersion());
        assertEquals(command.getAfterState().getObjectVersion(), command.getSubjectVersion());
        org.junit.jupiter.api.Assertions.assertNotEquals(command.getBeforeState().getCanonicalJson(),
                command.getAfterState().getCanonicalJson());
        var before = com.alibaba.fastjson.JSON.parseObject(command.getBeforeState().getCanonicalJson());
        var after = com.alibaba.fastjson.JSON.parseObject(command.getAfterState().getCanonicalJson());
        assertEquals("pending_review", before.getString("reviewStatus"));
        assertEquals("closed", after.getString("reviewStatus"));
        assertEquals(disposition, after.getString("disposition"));
        assertEquals("21", before.getString("qaReviewerUserId"));
        assertEquals("21", after.getString("qaReviewerUserId"));
        assertEquals("9102", after.getJSONArray("materials").getJSONObject(0).getString("fileId"));
        assertEquals(java.util.Set.of("reviewId", "sourceType", "sourceId", "activeOrderId",
                "batchExecutionId", "batchStatus", "workOrderId", "previousWorkOrderTemporaryFrozen",
                "temporaryFrozen", "reviewStatus", "disposition", "nonconformanceReason", "reviewOpinion", "qaReviewerUserId",
                "materials", "signatureRecordId", "signatureContentHash", "applicationId",
                "reworkActiveOrderId", "affectedState"), after.keySet());
        assertTrue(command.getLinks().contains(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation(
                "SUBJECT", "NONCONFORMANCE_REVIEW", "1001", null, null)));
        assertTrue(command.getLinks().contains(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation(
                "AFFECTED", "ACTIVE_ORDER", "8101", null, null)));
        assertTrue(command.getLinks().contains(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation(
                "AFFECTED", "RELEASE_APPLICATION", "7001", null, null)));
        assertFalse(command.getLinks().stream().anyMatch(link -> "BATCH_EXECUTION".equals(link.objectType())));
        assertTrue(command.getAfterState().getCanonicalJson().contains("closed"));
        assertTrue(command.getAfterState().getCanonicalJson().contains(disposition));
        assertTrue(command.getAfterState().getCanonicalJson().contains("9102"), "actual material identity");
        assertTrue(command.getLinks().stream().anyMatch(link -> "7001".equals(link.objectId())),
                "actual release application must be linked");
        assertTrue(command.getLinks().stream().anyMatch(link -> "8101".equals(link.objectId())),
                "actual active order must be linked");
        assertTrue(command.getLinks().stream().anyMatch(link -> "1001".equals(link.objectId())),
                "actual review must be linked");
        assertTrue(command.getIdempotencyKey().length() <= 96);
        assertFalse(command.getBeforeState().getCanonicalJson().contains("qa-signature-password"));
        assertFalse(command.getAfterState().getCanonicalJson().contains("qa-signature-password"));
        verify(batchExecutionMapper, never()).insert(any(MesProEdhrBatchExecutionDO.class));
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
        verify(operationAuditService).recordInCallerTransaction(any());
        if (!"concession_release".equals(disposition)) {
            assertTrue(command.getLinks().stream().anyMatch(link -> "8001".equals(link.objectId())
                    && "WORK_TASK".equals(link.objectType()) && "AFFECTED".equals(link.relationType())),
                    "completed PQC task must be linked");
        }
        if ("rework".equals(disposition)) {
            assertTrue(command.getLinks().stream().anyMatch(link -> "8201".equals(link.objectId())
                    && "ACTIVE_ORDER".equals(link.objectType()) && "REWORK_CYCLE".equals(link.relationType())),
                    "new rework cycle must be linked without manufacturing a batch");
        }
    }

    @Test
    void unifiedLedgerLockPrecedesFirstReviewBusinessLock() {
        prepareUnifiedDisposition("concession_release");
        service.dispose(disposeRequest("concession_release"));
        var order = org.mockito.Mockito.inOrder(unifiedAudit, reviewMapper, signatureService);
        order.verify(unifiedAudit).acquireLedgerLock();
        order.verify(reviewMapper).selectByIdForUpdate(1001L);
        order.verify(signatureService).recordAuthenticatedQaDispositionSignature(any(), any(), any(), any(), any());
        order.verify(unifiedAudit).append(any());
    }

    @Test
    void unifiedAppendFailureEscapesAfterBusinessAndSpecializedAuditWrites() {
        stubPendingReview("concession_release", true, false);
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), false)).thenReturn(1);
        IllegalStateException failure = new IllegalStateException("unified-ledger-unavailable");
        org.mockito.Mockito.doThrow(failure).when(unifiedAudit).append(any());
        org.junit.jupiter.api.Assertions.assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.dispose(disposeRequest("concession_release"))));
        var order = org.mockito.Mockito.inOrder(reviewMapper, workOrderMapper, operationAuditService, unifiedAudit);
        order.verify(reviewMapper).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        order.verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), false);
        order.verify(operationAuditService).recordInCallerTransaction(any());
        order.verify(unifiedAudit).append(any());
        // Mockito proves ordering/propagation only; database rollback is a separate integration gate.
    }

    @Test
    void invalidDispositionNeverLeavesASuccessAuditFact() {
        assertThrows(ServiceException.class, () -> service.dispose(disposeRequest("unsupported")));
        verify(unifiedAudit, never()).append(any());
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verifyNoInteractions(signatureService, operationAuditService);
    }

    @Test
    void invalidSignatureNeverWritesReviewOrUnifiedSuccess() {
        stubPendingReview("concession_release", false);
        when(signatureService.recordAuthenticatedQaDispositionSignature(any(), any(), any(), any(), any()))
                .thenThrow(exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID));
        assertEquals(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID.getCode(),
                assertThrows(ServiceException.class,
                        () -> service.dispose(disposeRequest("concession_release"))).getCode());
        verify(unifiedAudit, never()).append(any());
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verifyNoInteractions(operationAuditService);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "tenant", "actor", "action", "subject", "content", "hash"})
    void mismatchedPersistedSignatureRejectsBeforeBusinessWrites(String changedField) {
        stubPendingReview("concession_release", true, false);
        signatureMutation = record -> {
            switch (changedField) {
                case "tenant" -> record.setTenantId(999L);
                case "actor" -> record.setActorId(22L);
                case "action" -> record.setActionCode("NONCONFORMANCE_REVIEW_CREATE");
                case "subject" -> record.setSubjectId(MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
                        0L, "QA_DISPOSITION", null, null, null, null, null, null, null,
                        "EDHR_NONCONFORMANCE_REVIEW", 9999L, "eDHR不合格评审处置",
                        "QA_DISPOSITION", null, null, "different-review", null));
                case "content" -> {
                    var json = com.alibaba.fastjson.JSON.parseObject(record.getCanonicalContentJson());
                    json.put("reviewSourceId", "9999");
                    record.setCanonicalContentJson(json.toJSONString());
                    record.setContentHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex(record.getCanonicalContentJson()));
                }
                case "hash" -> record.setContentHash("0".repeat(64));
                default -> throw new AssertionError(changedField);
            }
            return record;
        };
        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID.getCode(),
                assertThrows(ServiceException.class,
                        () -> service.dispose(disposeRequest("concession_release"))).getCode());
        verify(signatureRecordMapper).selectById(9101L);
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verifyNoInteractions(operationAuditService);
        verify(unifiedAudit, never()).append(any());
    }

    @Test
    void reworkReplayWithMissingUnifiedReceiptRejectsWithoutRepairWrites() {
        prepareClosedReworkForReceiptTest();
        org.mockito.Mockito.doReturn(null).when(auditReceiptMapper)
                .selectByIdempotencyKeyForUpdate(122L, reworkReceiptKey());
        ServiceException error = assertThrows(ServiceException.class, () -> service.dispose(disposeRequest("rework")));
        assertTrue(error.getMessage().contains("GXP_AUDIT_RECEIPT_MISSING"),
                "The specified missing-receipt error must not be replaced by an unrelated source/state error");
        assertReplayHasNoWrites();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"tenant", "operation", "subject", "key"})
    void reworkReplayRejectsMismatchedReceiptIdentity(String changedField) {
        var receipt = prepareClosedReworkForReceiptTest();
        switch (changedField) {
            case "tenant" -> receipt.setTenantId(999L);
            case "operation" -> receipt.setOperationId("mes.nonconformance.void");
            case "subject" -> receipt.setSubjectId("9999");
            case "key" -> receipt.setIdempotencyKey("GXP2:" + "0".repeat(64));
            default -> throw new AssertionError(changedField);
        }
        org.mockito.Mockito.doReturn(receipt).when(auditReceiptMapper)
                .selectByIdempotencyKeyForUpdate(122L, reworkReceiptKey());
        assertEquals(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.GXP_AUDIT_IDEMPOTENCY_CONFLICT.getCode(),
                assertThrows(ServiceException.class, () -> service.dispose(disposeRequest("rework"))).getCode());
        assertReplayHasNoWrites();
    }

    @Test
    void reworkReplayReadsTheOriginalReceiptAndPreservesItsIdentity() {
        var receipt = prepareClosedReworkForReceiptTest();
        org.mockito.Mockito.doReturn(receipt).when(auditReceiptMapper)
                .selectByIdempotencyKeyForUpdate(122L, reworkReceiptKey());
        assertEquals(1001L, service.dispose(disposeRequest("rework")).getId());
        verify(auditReceiptMapper).selectByIdempotencyKeyForUpdate(122L, reworkReceiptKey());
        assertEquals(88001L, receipt.getId());
        assertEquals("saved-event-hash", receipt.getEventHash());
        assertReplayHasNoWrites();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "NULL,NULL,true", "NULL,2026-10-07T08:00:00,false",
            "2026-10-07T08:00:00,NULL,false", "2026-10-07T08:00:00,2026-10-07T08:00:00,true",
            "2026-10-07T08:00:00,2026-10-07T08:00:01,false"}, nullValues = "NULL")
    void reworkReplayRequiresOriginalCompletionTime(String stored, String requested, boolean accepted) {
        var receipt = prepareClosedReworkForReceiptTest(accepted);
        lastSignature.setBusinessOccurredAt(stored == null ? null : LocalDateTime.parse(stored));
        if (accepted) {
            org.mockito.Mockito.doReturn(receipt).when(auditReceiptMapper)
                    .selectByIdempotencyKeyForUpdate(122L, reworkReceiptKey());
        }
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        if (requested != null) request.addHeader(
                cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.HEADER, requested);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));

        if (accepted) assertEquals(1001L, service.dispose(disposeRequest("rework")).getId());
        else {
            assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID.getCode(),
                    assertThrows(ServiceException.class, () -> service.dispose(disposeRequest("rework"))).getCode());
            verify(activeOrderMapper, never()).selectByReworkReviewId(any());
            verifyNoInteractions(auditReceiptMapper);
        }
        assertReplayHasNoWrites();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"concession_release", "rework", "void"})
    void qaDispositionPreservesCredentialWhitespace(String disposition) {
        prepareUnifiedDisposition(disposition, "  qa-signature-password  ");
        service.dispose(disposeRequest(disposition).setSignaturePassword("  qa-signature-password  "));
        verify(signatureService).recordAuthenticatedQaDispositionSignature(
                eq(21L), eq(1001L), eq(SIGNER), any(), any());
        verify(signatureService).authenticateNonconformance(eq(21L), eq("  qa-signature-password  "), any());
    }

    @Test
    void marketRejectionHandoffReusesItsSignatureWithoutAnotherCredential() {
        var request = prepareMarketRejectionHandoff();
        var result = service.createFromMarketReleaseRejection(request, 9301L, 9302L);
        assertEquals(1202L, result.getId());
        assertEquals("ACTIVE_ORDER", result.getSourceType());
        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(9001L, result.getBatchExecutionId());
        assertEquals("pending_review", result.getReviewStatus());
        verifyNoInteractions(signatureService);
        var audit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(unifiedAudit).append(audit.capture());
        assertEquals("9302", audit.getValue().getSignatureRecordId());
        verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), true);
        verify(operationAuditService).recordInCallerTransaction(argThat(command ->
                command.getMetadataJson().contains("\"signatureId\":9302")));
    }

    @Test
    void ordinaryCreationStillRejectsClosedBatchWithoutMarketDecisionHandoff() {
        stubSignedAuditClosureCreation(true);
        batchExecutionMapper.selectByIdForUpdate(9001L)
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED);
        assertThrows(ServiceException.class, () -> service.create(signedAuditClosureRequest()));
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(signatureService).authenticateNonconformance(eq(21L), eq("create-password"), any());
        org.mockito.Mockito.verifyNoMoreInteractions(signatureService);
        verifyNoInteractions(operationAuditService);
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "pending", "application", "batch", "reason", "actor", "signature", "time"})
    void marketRejectionHandoffRejectsDifferentDecisionBeforeCreatingReview(String mismatch) {
        var request = prepareMarketRejectionHandoff();
        var transactions = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper)
                ReflectionTestUtils.getField(service, "releaseTransactionMapper");
        switch (mismatch) {
            case "pending" -> transactions.selectByIdForUpdate(9301L).setReleaseStatus("PENDING_APPROVAL");
            case "application" -> releaseApplicationMapper.selectByReleaseTransactionIdForUpdate(9301L)
                    .setApplicationStatus("MANAGER_RELEASE_PENDING");
            case "batch" -> request.setBatchExecutionId(9002L);
            case "reason" -> request.setNonconformanceReason("another decision");
            case "actor" -> lastSignature.setActorId(22L);
            case "signature" -> lastSignature.setActionCode("NONCONFORMANCE_REVIEW_CREATE");
            case "time" -> {
                var servlet = new org.springframework.mock.web.MockHttpServletRequest();
                servlet.addHeader(cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.HEADER,
                        "2026-10-07T08:00:00");
                org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                        new org.springframework.web.context.request.ServletRequestAttributes(servlet));
            }
            default -> throw new AssertionError(mismatch);
        }
        assertThrows(ServiceException.class,
                () -> service.createFromMarketReleaseRejection(request, 9301L, 9302L));
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verifyNoInteractions(signatureService, operationAuditService);
        verify(unifiedAudit, never()).append(any());
    }

    private MesProEdhrNonconformanceReviewCreateReqVO prepareMarketRejectionHandoff() {
        stubSignedAuditClosureCreation(true);
        batchExecutionMapper.selectByIdForUpdate(9001L)
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED);
        var request = signedAuditClosureRequest().setSignaturePassword(null).setBatchExecutionId(9001L);
        var transactions = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper.class);
        ReflectionTestUtils.setField(service, "releaseTransactionMapper", transactions);
        var transaction = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO()
                .setId(9301L).setTenantId(122L).setBatchExecutionId(9001L).setWorkOrderId(3001L)
                .setReleaseStatus("REJECTED").setRejectedBy(21L).setRejectReason(request.getNonconformanceReason())
                .setReleaseDecisionId(9401L).setFinalizationPayloadHash("market-rejection-payload");
        lenient().when(transactions.selectByIdForUpdate(9301L)).thenReturn(transaction);
        var application = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(7001L)
                .setActiveOrderId(8101L).setWorkOrderId(3001L).setBatchExecutionId(9001L)
                .setReleaseTransactionId(9301L).setApplicationStatus("MARKET_RELEASE_REJECTED");
        application.setTenantId(122L);
        lenient().when(releaseApplicationMapper.selectByReleaseTransactionIdForUpdate(9301L)).thenReturn(application);
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(9001L, "MARKET_RELEASE_REJECT",
                null, null, null, null, null, null, null, "EDHR_BATCH", 9001L, "不予上市放行",
                "MARKET_RELEASE_REJECT", null, null, transaction.getFinalizationPayloadHash(), null);
        String canonical = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(21L, "MES", "MARKET_RELEASE_REJECT",
                        "MES_BATCH_RECORD", subject, MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject),
                        request.getNonconformanceReason())).canonicalContentJson();
        lastSignature = cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO.builder()
                .id(9302L).moduleCode("MES").actionCode("MARKET_RELEASE_REJECT").subjectType("MES_BATCH_RECORD")
                .subjectId(subject).subjectVersion(MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                .actorId(21L).reason(request.getNonconformanceReason()).canonicalContentJson(canonical)
                .authenticationMethod("SESSION_PLUS_PASSWORD").signedAt(LocalDateTime.of(2026, 10, 7, 8, 59))
                .contentHash(cn.hutool.crypto.digest.DigestUtil.sha256Hex(canonical))
                .evidenceHash("fixture-evidence").verificationStatus("VALID").build();
        lastSignature.setTenantId(122L);
        lenient().when(signatureRecordMapper.selectById(9302L)).thenAnswer(call -> lastSignature);
        return request;
    }

    private cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO prepareClosedReworkForReceiptTest() {
        return prepareClosedReworkForReceiptTest(true);
    }

    private cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO prepareClosedReworkForReceiptTest(
            boolean reachesCycleLookup) {
        prepareUnifiedDisposition("rework");
        service.dispose(disposeRequest("rework"));
        var receipt = receiptFromLastAppend();
        var updated = ArgumentCaptor.forClass(MesProEdhrNonconformanceReviewDO.class);
        verify(reviewMapper).updateById(updated.capture());
        var closed = updated.getValue().setActiveOrderId(8101L).setWorkOrderId(3001L)
                .setSourceType("PQC_RELEASE").setSourceId(7001L);
        when(reviewMapper.selectByIdForUpdate(1001L)).thenReturn(closed);
        when(reviewMapper.selectById(1001L)).thenReturn(closed);
        if (reachesCycleLookup) {
            when(activeOrderMapper.selectByReworkReviewId(1001L)).thenReturn(new MesProcessPoolActiveOrderDO()
                    .setId(8201L).setReworkSourceActiveOrderId(8101L).setReworkReviewId(1001L).setWorkOrderId(3001L));
        }
        org.mockito.Mockito.clearInvocations(unifiedAudit, reviewMapper, signatureService, workOrderMapper,
                operationAuditService, activeOrderMapper, releaseApplicationMapper, workTaskMapper, auditReceiptMapper);
        return receipt;
    }

    private void assertReplayHasNoWrites() {
        verify(unifiedAudit, never()).append(any());
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verify(reviewMapper, never()).insert(any(MesProEdhrNonconformanceReviewDO.class));
        verify(workOrderMapper, never()).updateTemporaryFrozenByIds(any(), any());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(releaseApplicationMapper, never()).closeLifecycleFromNonconformance(any(), any(), any(), any());
        verify(workTaskMapper, never()).completePqcDecisionTask(any(), any(), any());
        verify(signatureService).authenticateNonconformance(eq(21L), eq("qa-signature-password"), any());
        org.mockito.Mockito.verifyNoMoreInteractions(signatureService);
        verifyNoInteractions(operationAuditService);
    }

    private String reworkReceiptKey() {
        var identity = new java.util.TreeMap<String, Object>();
        identity.put("tenantId", "122");
        identity.put("operationId", "mes.nonconformance.rework");
        identity.put("identity", List.of("1001", "rework"));
        return "GXP2:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(identity));
    }

    private cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO receiptFromLastAppend() {
        var command = org.mockito.Mockito.mockingDetails(unifiedAudit).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("append")).reduce((a, b) -> b)
                .orElseThrow().<cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand>getArgument(0);
        var receipt = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO();
        receipt.setId(88001L);
        receipt.setTenantId(122L);
        receipt.setOperationId(command.getOperationId());
        receipt.setSubjectType("NONCONFORMANCE_REVIEW");
        receipt.setSubjectId(command.getSubjectId());
        receipt.setSubjectVersion(command.getSubjectVersion());
        receipt.setIdempotencyKey(command.getIdempotencyKey());
        receipt.setSignatureRecordId(command.getSignatureRecordId());
        receipt.setSignatureContentHash(command.getSignatureContentHash());
        receipt.setResultStatus("SUCCESS");
        receipt.setActorId(21L);
        receipt.setEventHash("saved-event-hash");
        receipt.setAfterStateJson(command.getAfterState().getCanonicalJson());
        return receipt;
    }


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void ncr02SignedCreationRecordsActualFreezeState(boolean withBatch) {
        stubSignedAuditClosureCreation(withBatch);

        var result = service.create(signedAuditClosureRequest());

        assertEquals(1202L, result.getId());
        var command = captureAuditClosureCommand();
        assertEquals("mes.nonconformance.create", command.getOperationId());
        assertEquals(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#create",
                command.getSourceLocator());
        assertEquals("ABSENT", command.getBeforeState().getState());
        assertEquals("PRESENT", command.getAfterState().getState());
        assertEquals("USER", command.getReasonSource());
        assertEquals(signedAuditClosureRequest().getNonconformanceReason(), command.getReason());
        assertEquals("9200", command.getSignatureRecordId());
        org.junit.jupiter.api.Assertions.assertNotNull(command.getSignatureContentHash());
        assertTrue(command.getLinks().stream().anyMatch(link -> "SIGNATURE".equals(link.relationType())));
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(any(), any(), any(), any(), any());
        var before = com.alibaba.fastjson.JSON.parseObject(command.getBeforeState().getCanonicalJson());
        var after = com.alibaba.fastjson.JSON.parseObject(command.getAfterState().getCanonicalJson());
        org.junit.jupiter.api.Assertions.assertNotNull(before.getJSONObject("affectedState"));
        org.junit.jupiter.api.Assertions.assertNotNull(after.getJSONObject("affectedState"));
        assertFalse(before.getJSONObject("affectedState").getJSONObject("workOrder").getBooleanValue("temporaryFrozen"));
        assertTrue(after.getJSONObject("affectedState").getJSONObject("workOrder").getBooleanValue("temporaryFrozen"));
        assertEquals("1202", after.getString("reviewId"));
        assertEquals("pending_review", after.getString("reviewStatus"));
        if (withBatch) {
            assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS,
                    before.getJSONObject("affectedState").getJSONObject("batchExecution").getInteger("status"));
            assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN,
                    after.getJSONObject("affectedState").getJSONObject("batchExecution").getInteger("status"));
        } else {
            assertNull(before.getJSONObject("affectedState").get("batchExecution"));
            assertNull(after.getJSONObject("affectedState").get("batchExecution"));
        }
        assertTrue(command.getIdempotencyKey().length() <= 96);
        assertEquals("sha256:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                command.getAfterState().getCanonicalJson()), command.getSubjectVersion());
    }

    @Test
    void ncr02SignedAuditFailureEscapesAfterBusinessAndSpecializedWrites() {
        stubSignedAuditClosureCreation(false);
        var failure = new IllegalStateException("ncr-unified-append-failure");
        org.mockito.Mockito.doThrow(failure).when(unifiedAudit).append(any());

        org.junit.jupiter.api.Assertions.assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.create(signedAuditClosureRequest())));

        var order = org.mockito.Mockito.inOrder(reviewMapper, workOrderMapper, operationAuditService, unifiedAudit);
        order.verify(reviewMapper).insert(any(MesProEdhrNonconformanceReviewDO.class));
        order.verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), true);
        order.verify(operationAuditService).recordInCallerTransaction(any());
        order.verify(unifiedAudit).append(any());
        verify(signatureService).recordAuthenticatedNonconformanceReviewCreateSignature(any(), any(), any(), any(), any());
        // This proves propagation/order. A separate physical-transaction test must prove rollback.
    }

    @Test
    void ncr02SignedCreationTakesLedgerLockBeforeActiveOrderLock() {
        stubSignedAuditClosureCreation(false);
        service.create(signedAuditClosureRequest());

        var order = org.mockito.Mockito.inOrder(unifiedAudit, activeOrderMapper, reviewMapper);
        order.verify(unifiedAudit).acquireLedgerLock();
        order.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        order.verify(reviewMapper).insert(any(MesProEdhrNonconformanceReviewDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"rework", "void"})
    void ncr05DispositionRecordsActualReleaseAndTaskTransitions(String disposition) {
        stubDispositionAuditClosure(disposition);

        service.dispose(disposeRequest(disposition));

        var command = captureAuditClosureCommand();
        var before = auditClosureAffectedState(command.getBeforeState());
        var after = auditClosureAffectedState(command.getAfterState());
        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING,
                before.getJSONObject("releaseApplication").getString("applicationStatus"));
        assertEquals("NONCONFORMANCE_" + disposition.toUpperCase(java.util.Locale.ROOT),
                after.getJSONObject("releaseApplication").getString("applicationStatus"));
        assertEquals(1, before.getJSONObject("releaseApplication").getIntValue("version"));
        assertEquals(2, after.getJSONObject("releaseApplication").getIntValue("version"));
        assertEquals(before.getJSONObject("releaseApplication").getString("pqcDecision"),
                after.getJSONObject("releaseApplication").getString("pqcDecision"));
        assertEquals(MesProEdhrWorkTaskStatus.TODO, before.getJSONObject("pqcReleaseTask").getString("status"));
        assertEquals(MesProEdhrWorkTaskStatus.DONE, after.getJSONObject("pqcReleaseTask").getString("status"));
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL,
                before.getJSONObject("managerReleaseTransaction").getString("releaseStatus"));
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_REJECTED,
                after.getJSONObject("managerReleaseTransaction").getString("releaseStatus"));
        assertEquals(4, before.getJSONObject("managerReleaseTransaction").getIntValue("version"));
        assertEquals(5, after.getJSONObject("managerReleaseTransaction").getIntValue("version"));
        assertEquals(MesProEdhrWorkTaskStatus.TODO, before.getJSONObject("managerReleaseTask").getString("status"));
        assertEquals(MesProEdhrWorkTaskStatus.CANCELED, after.getJSONObject("managerReleaseTask").getString("status"));
        org.junit.jupiter.api.Assertions.assertNotNull(after.getJSONObject("managerReleaseTask").get("completedAt"));
        assertEquals(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#dispose",
                command.getSourceLocator());
        assertEquals("9101", command.getSignatureRecordId());
        assertFalse(command.getAfterState().getCanonicalJson().contains("qa-signature-password"));
        if ("void".equals(disposition)) {
            assertNull(after.get("reworkActiveOrder"));
            assertEquals(0, after.getJSONArray("reworkProcessSnapshots").size());
            assertEquals(0, after.getJSONArray("reworkPqcTasks").size());
            assertEquals("ACTIVE", after.getJSONObject("sourceActiveOrder").getString("activeStatus"));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"rework", "void"})
    void marketRejectedDispositionKeepsCompletedManagerDecisionAndTask(String disposition) {
        var application = stubDispositionAuditClosure(disposition);
        application.setApplicationStatus(MesReleaseFlowStatus.MARKET_RELEASE_REJECTED);
        var transactions = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper)
                ReflectionTestUtils.getField(service, "releaseTransactionMapper");
        var transaction = transactions.selectByIdForUpdate(9301L);
        transaction.setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_REJECTED)
                .setReleaseDecisionId(9401L).setRejectReason("正式不予上市");
        var manager = workTaskMapper.selectByIdForUpdate(8002L);
        manager.setStatus(MesProEdhrWorkTaskStatus.DONE).setReason("REJECT");
        var tasks = (MesProEdhrWorkTaskService) ReflectionTestUtils.getField(service, "workTaskService");
        org.mockito.Mockito.lenient().doThrow(new ServiceException(1040751400, "eDHR 工作任务不存在"))
                .when(tasks).cancelReleaseApprovalTask(eq(9301L), any());

        service.dispose(disposeRequest(disposition));

        verify(tasks).cancelReleaseApprovalTaskById(eq(8002L), any());
        verify(tasks, never()).cancelReleaseApprovalTask(any(), any());
        assertEquals(MesProEdhrWorkTaskStatus.DONE, manager.getStatus());
        assertEquals("REJECT", manager.getReason());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_REJECTED, transaction.getReleaseStatus());
        assertEquals(9401L, transaction.getReleaseDecisionId());
        assertEquals(4, transaction.getVersion());
        assertEquals("正式不予上市", transaction.getRejectReason());
        var after = auditClosureAffectedState(captureAuditClosureCommand().getAfterState());
        assertEquals(MesProEdhrWorkTaskStatus.DONE, after.getJSONObject("managerReleaseTask").getString("status"));
        assertEquals("NONCONFORMANCE_" + disposition.toUpperCase(java.util.Locale.ROOT),
                after.getJSONObject("releaseApplication").getString("applicationStatus"));
        assertEquals("rework".equals(disposition), after.getJSONObject("reworkActiveOrder") != null);
    }

    @Test
    void ncr05ReworkRecordsRetiredSourceAndEveryPersistedCycleChild() {
        stubDispositionAuditClosure("rework");

        service.dispose(disposeRequest("rework"));

        var command = captureAuditClosureCommand();
        var before = auditClosureAffectedState(command.getBeforeState());
        var after = auditClosureAffectedState(command.getAfterState());
        assertEquals("ACTIVE", before.getJSONObject("sourceActiveOrder").getString("activeStatus"));
        assertEquals("COMPLETED", before.getJSONObject("sourceActiveOrder").getString("businessStatus"));
        assertEquals(1, before.getJSONObject("sourceActiveOrder").getIntValue("version"));
        assertNull(before.get("reworkActiveOrder"));
        assertEquals(0, before.getJSONArray("reworkProcessSnapshots").size());
        assertEquals(0, before.getJSONArray("reworkPqcTasks").size());
        assertEquals("REMOVED", after.getJSONObject("sourceActiveOrder").getString("activeStatus"));
        assertEquals("REWORKED", after.getJSONObject("sourceActiveOrder").getString("businessStatus"));
        assertEquals(2, after.getJSONObject("sourceActiveOrder").getIntValue("version"));
        var next = after.getJSONObject("reworkActiveOrder");
        assertEquals("8201", next.getString("id"));
        assertEquals("8101", next.getString("reworkSourceActiveOrderId"));
        assertEquals("1001", next.getString("reworkReviewId"));
        assertEquals("ACTIVE", next.getString("businessStatus"));
        assertEquals("4002", next.getString("routeVersionId"));
        assertEquals(0, next.getIntValue("version"));
        var snapshots = after.getJSONArray("reworkProcessSnapshots");
        var tasks = after.getJSONArray("reworkPqcTasks");
        assertEquals(2, snapshots.size());
        assertEquals(2, tasks.size());
        for (int i = 0; i < 2; i++) {
            assertEquals("8201", snapshots.getJSONObject(i).getString("activeOrderId"));
            assertEquals("8201", tasks.getJSONObject(i).getString("activeOrderId"));
            assertEquals("frozen-config-" + (i + 1), snapshots.getJSONObject(i).getString("productionConfigSnapshotJson"));
            assertEquals(MesPqcInspectionTaskDO.TASK_STATUS_PENDING, tasks.getJSONObject(i).getString("taskStatus"));
            assertEquals(0, tasks.getJSONObject(i).getIntValue("actualInspectionQuantity"));
            assertNull(tasks.getJSONObject(i).get("submittedEventId"));
            assertNull(tasks.getJSONObject(i).get("submittedContentHash"));
        }
        verify(activeOrderMapper, org.mockito.Mockito.atLeastOnce()).selectByIdForUpdate(8201L);
        verify(processSnapshotMapper).selectListByActiveOrderIdForUpdate(8201L);
        verify(pqcInspectionTaskMapper).selectInitialListByActiveOrderIdForUpdate(8101L);
        verify(pqcInspectionTaskMapper).selectListByActiveOrderIdForUpdate(8201L);
    }

    @Test
    void ncr05MissingPersistedAfterApplicationCannotProduceSuccessAudit() {
        var application = stubDispositionAuditClosure("void", false);
        lenient().when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenAnswer(call ->
                MesReleaseFlowStatus.NONCONFORMANCE_VOID.equals(application.getApplicationStatus()) ? null : application);

        assertThrows(RuntimeException.class, () -> service.dispose(disposeRequest("void")));
        verify(unifiedAudit, never()).append(any());
    }

    private MesProEdhrNonconformanceReviewCreateReqVO signedAuditClosureRequest() {
        return new MesProEdhrNonconformanceReviewCreateReqVO().setSignaturePassword("create-password").setQaReviewerUserId(21L).setActiveOrderId(8101L)
                .setNonconformanceReason("Signed active-order NCR audit closure");
    }

    private void stubSignedAuditClosureCreation(boolean withBatch) {
        var active = new MesProcessPoolActiveOrderDO().setId(8101L).setWorkOrderId(3001L)
                .setActiveStatus("ACTIVE").setBusinessStatus("ACTIVE").setVersion(1);
        var work = new MesProWorkOrderDO().setId(3001L).setCode("WO-001")
                .setBatchCode("BATCH-001").setTemporaryFrozen(false);
        var batch = new MesProEdhrBatchExecutionDO().setId(9001L).setWorkOrderId(3001L)
                .setBatchExecutionCode("EXEC-001").setWorkOrderCode("WO-001").setBatchCode("BATCH-001")
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS);
        lenient().when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(active);
        lenient().when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(work);
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), true)).thenAnswer(call -> {
            work.setTemporaryFrozen(true);
            return 1;
        });
        lenient().when(batchExecutionOriginMapper.selectListByTraceFilter(8101L, 3001L, null, null))
                .thenReturn(withBatch ? List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(9001L).setActiveOrderId(8101L).setWorkOrderId(3001L)
                        .setEntryType(MesProEdhrBatchTraceFormalSourceResolver.ACTIVE_ORDER_COMPLETION)) : List.of());
        lenient().when(batchExecutionMapper.selectByIdForUpdate(9001L)).thenReturn(batch);
        lenient().when(batchExecutionMapper.updateById(any(MesProEdhrBatchExecutionDO.class))).thenAnswer(call -> {
            batch.setStatus(call.<MesProEdhrBatchExecutionDO>getArgument(0).getStatus());
            return 1;
        });
        lenient().when(reviewMapper.insert(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(call -> {
            var persisted = call.<MesProEdhrNonconformanceReviewDO>getArgument(0).setId(1202L);
            lenient().when(reviewMapper.selectByIdForUpdate(1202L)).thenReturn(persisted);
            lenient().when(reviewMapper.selectById(1202L)).thenReturn(persisted);
            return 1;
        });
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO stubDispositionAuditClosure(String disposition) {
        return stubDispositionAuditClosure(disposition, true);
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO stubDispositionAuditClosure(String disposition,
                                                                                    boolean returnsResponse) {
        stubPendingReview(disposition, true, returnsResponse);
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), "void".equals(disposition))).thenReturn(1);
        var review = reviewMapper.selectByIdForUpdate(1001L);
        review.setSourceType("ACTIVE_ORDER").setSourceId(8101L);
        lenient().when(reviewMapper.updateById(any(MesProEdhrNonconformanceReviewDO.class))).thenAnswer(call -> {
            var update = call.<MesProEdhrNonconformanceReviewDO>getArgument(0);
            review.setActiveOrderId(update.getActiveOrderId()).setReviewStatus(update.getReviewStatus())
                    .setDisposition(update.getDisposition()).setReviewOpinion(update.getReviewOpinion())
                    .setReviewMaterialsJson(update.getReviewMaterialsJson()).setQaUserId(update.getQaUserId())
                    .setQaSignature(update.getQaSignature()).setClosedAt(update.getClosedAt())
                    .setTraceSnapshotJson(update.getTraceSnapshotJson());
            return 1;
        });
        var application = releaseApplicationMapper.selectByIdForUpdate(7001L);
        application.setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING)
                .setReleaseTransactionId(9301L).setReleaseApprovalWorkTaskId(8002L);
        lenient().when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L)))
                .thenReturn(List.of(application));
        var pqc = workTaskMapper.selectByIdForUpdate(8001L);
        var manager = new MesProEdhrWorkTaskDO().setId(8002L).setTaskType("RELEASE_APPROVE")
                .setBusinessScopeType("RELEASE_TRANSACTION").setBusinessScopeId(9301L)
                .setStatus(MesProEdhrWorkTaskStatus.TODO).setCandidateUserSnapshot("[21]");
        lenient().when(workTaskMapper.selectByIdForUpdate(8002L)).thenReturn(manager);
        lenient().when(workTaskMapper.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenAnswer(call -> MesProEdhrWorkTaskStatus.TODO.equals(manager.getStatus()) ? manager : null);
        lenient().when(workTaskMapper.selectActiveByBusinessScopeAndType("RELEASE_TRANSACTION", 9301L, "RELEASE_APPROVE"))
                .thenAnswer(call -> MesProEdhrWorkTaskStatus.TODO.equals(manager.getStatus()) ? manager : null);
        var transactions = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper.class);
        var transaction = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO()
                .setId(9301L).setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL).setVersion(4);
        ReflectionTestUtils.setField(service, "releaseTransactionMapper", transactions);
        lenient().when(transactions.selectByIdForUpdate(9301L)).thenReturn(transaction);
        lenient().when(transactions.updateById(any(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO.class)))
                .thenAnswer(call -> {
                    var update = call.<cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO>getArgument(0);
                    transaction.setReleaseStatus(update.getReleaseStatus()).setVersion(update.getVersion())
                            .setRejectedBy(update.getRejectedBy()).setRejectedAt(update.getRejectedAt())
                            .setRejectReason(update.getRejectReason());
                    return 1;
                });
        var tasks = org.mockito.Mockito.mock(MesProEdhrWorkTaskService.class);
        ReflectionTestUtils.setField(service, "workTaskService", tasks);
        org.mockito.Mockito.lenient().doAnswer(call -> {
            manager.setStatus(MesProEdhrWorkTaskStatus.CANCELED).setReason(call.getArgument(1))
                    .setCompletedAt(LocalDateTime.of(2026, 9, 29, 14, 0));
            return null;
        }).when(tasks).cancelReleaseApprovalTask(eq(9301L), any());
        String decision = "NONCONFORMANCE_" + disposition.toUpperCase(java.util.Locale.ROOT);
        lenient().when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq(decision), any())).thenAnswer(call -> {
                    application.setApplicationStatus(call.getArgument(2)).setVersion(2).setQaClosureReviewId(call.getArgument(3));
                    return 1;
                });
        lenient().when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq(decision))).thenAnswer(call -> {
            pqc.setStatus(MesProEdhrWorkTaskStatus.DONE).setCompletedAt(call.getArgument(3)).setReason(call.getArgument(4)).setReviewSourceType("EDHR_NONCONFORMANCE_REVIEW").setReviewSourceId(call.getArgument(2));
            return 1;
        });
        var source = activeOrderMapper.selectByIdForUpdate(8101L);
        lenient().when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(source);
        var nextOrder = new java.util.concurrent.atomic.AtomicReference<MesProcessPoolActiveOrderDO>();
        lenient().when(activeOrderMapper.selectByIdForUpdate(8201L)).thenAnswer(call -> nextOrder.get());
        lenient().when(activeOrderMapper.selectByReworkReviewId(1001L)).thenAnswer(call -> nextOrder.get());
        lenient().when(activeOrderMapper.retireForRework(eq(8101L), eq(1), any())).thenAnswer(call -> {
            source.setActiveStatus("REMOVED").setBusinessStatus("REWORKED").setVersion(2).setRemovedAt(call.getArgument(2));
            return 1;
        });
        lenient().when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(call -> {
            nextOrder.set(call.<MesProcessPoolActiveOrderDO>getArgument(0).setId(8201L));
            return 1;
        });
        var copiedSnapshots = new java.util.ArrayList<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO>();
        var copiedTasks = new java.util.ArrayList<MesPqcInspectionTaskDO>();
        var sourceSnapshots = new java.util.ArrayList<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO>();
        var sourceTasks = new java.util.ArrayList<MesPqcInspectionTaskDO>();
        for (long i = 1; i <= 2; i++) {
            sourceSnapshots.add(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO()
                    .setId(4100L + i).setActiveOrderId(8101L).setWorkOrderId(3001L)
                    .setRouteProcessId(5100L + i).setProductionConfigSnapshotJson("frozen-config-" + i));
            sourceTasks.add(new MesPqcInspectionTaskDO().setId(6100L + i).setActiveOrderId(8101L).setWorkOrderId(3001L)
                    .setBusinessDate(source.getJoinedAt().toLocalDate()).setInspectionGroupNo(1).setRoundNo(1)
                    .setRouteProcessId(5100L + i).setTaskStatus("CONFIRMED").setActualInspectionQuantity(10)
                    .setQaItemCode("ITEM-" + i).setInspectionType("FIRST").setPlannedInspectionQuantity(10)
                    .setInspectionItemPlanJson("{\"ITEM-" + i + "\":10}")
                    .setSubmittedEventId(7100L + i).setSubmittedContentHash("previous-inspection-" + i));
        }
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(sourceSnapshots);
        lenient().when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIdForUpdate(8101L)).thenReturn(sourceTasks);
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(copiedSnapshots);
        lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(copiedTasks);
        lenient().when(processSnapshotMapper.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO.class)))
                .thenAnswer(call -> {
                    copiedSnapshots.add(call.<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO>getArgument(0)
                            .setId(4201L + copiedSnapshots.size()));
                    return 1;
                });
        lenient().when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            copiedTasks.add(call.<MesPqcInspectionTaskDO>getArgument(0).setId(6201L + copiedTasks.size()));
            return 1;
        });
        org.springframework.util.ReflectionUtils.doWithFields(service.getClass(), field -> {
            if (field.getType() == cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper.class) {
                org.springframework.util.ReflectionUtils.makeAccessible(field);
                field.set(service, processSnapshotMapper);
            }
        });
        return application;
    }

    private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand captureAuditClosureCommand() {
        var captured = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(unifiedAudit).append(captured.capture());
        return captured.getValue();
    }

    private com.alibaba.fastjson.JSONObject auditClosureAffectedState(
            cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope envelope) {
        var state = com.alibaba.fastjson.JSON.parseObject(envelope.getCanonicalJson()).getJSONObject("affectedState");
        org.junit.jupiter.api.Assertions.assertNotNull(state, "actual persisted downstream state must be recorded");
        return state;
    }

    private void assertCreationAudit(String reviewId, String sourceType, String sourceId, String signatureId, String reason) {
        var captured = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(unifiedAudit).append(captured.capture());
        var command = captured.getValue();
        assertEquals("mes.nonconformance.create", command.getOperationId());
        assertEquals(reviewId, command.getSubjectId());
        assertEquals(reason, command.getReason());
        assertEquals("USER", command.getReasonSource());
        assertEquals("ABSENT", command.getBeforeState().getState());
        assertEquals("PRESENT", command.getAfterState().getState());
        assertEquals(signatureId, command.getSignatureRecordId());
        var after = com.alibaba.fastjson.JSON.parseObject(command.getAfterState().getCanonicalJson());
        assertEquals(reviewId, after.getString("reviewId"));
        assertEquals(sourceType, after.getString("sourceType"));
        assertEquals(sourceId, after.getString("sourceId"));
        assertEquals("pending_review", after.getString("reviewStatus"));
        assertEquals("sha256:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(command.getAfterState().getCanonicalJson()),
                command.getSubjectVersion());
    }

    private void prepareUnifiedDisposition(String disposition) {
        prepareUnifiedDisposition(disposition, "qa-signature-password");
    }

    private void prepareUnifiedDisposition(String disposition, String credential) {
        stubPendingReview(disposition, true, true, credential);
        lenient().when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), "void".equals(disposition))).thenReturn(1);
        // Return a separate post-write review, so before-state capture cannot rely on a mutated stub.
        org.mockito.Mockito.lenient().doAnswer(invocation -> {
            MesProEdhrNonconformanceReviewDO update = invocation.getArgument(0);
            MesProEdhrNonconformanceReviewDO persisted = new MesProEdhrNonconformanceReviewDO();
            org.springframework.beans.BeanUtils.copyProperties(reviewMapper.selectByIdForUpdate(1001L), persisted);
            persisted.setReviewStatus(update.getReviewStatus()).setDisposition(update.getDisposition())
                    .setReviewOpinion(update.getReviewOpinion()).setReviewMaterialsJson(update.getReviewMaterialsJson())
                    .setReviewMaterialFileId(update.getReviewMaterialFileId()).setQaSignature(update.getQaSignature())
                    .setQaUserId(update.getQaUserId())
                    .setTraceSnapshotJson(update.getTraceSnapshotJson()).setClosedAt(update.getClosedAt());
            when(reviewMapper.selectById(1001L)).thenReturn(persisted);
            lenient().when(reviewMapper.selectByIdForUpdate(1001L)).thenReturn(persisted);
            return 1;
        }).when(reviewMapper).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        if (!"concession_release".equals(disposition)) {
            String decision = "NONCONFORMANCE_" + disposition.toUpperCase(java.util.Locale.ROOT);
            when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq(decision), any())).thenReturn(1);
            when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq(decision))).thenReturn(1);
        }
    }

    private static void copyPersistedUpdate(Object update, Object persisted) {
        var source = new org.springframework.beans.BeanWrapperImpl(update);
        var target = new org.springframework.beans.BeanWrapperImpl(persisted);
        for (var property : source.getPropertyDescriptors()) {
            String name = property.getName();
            if (!"class".equals(name) && source.isReadableProperty(name) && target.isWritableProperty(name)) {
                Object value = source.getPropertyValue(name);
                if (value != null) {
                    target.setPropertyValue(name, value);
                }
            }
        }
    }

    private void stubPendingReview(String disposition) {
        stubPendingReview(disposition, true);
    }

    private void stubPendingReview(String disposition, boolean successfulSignature) {
        stubPendingReview(disposition, successfulSignature, successfulSignature);
    }

    private void stubPendingReview(String disposition, boolean successfulSignature, boolean returnsResponse) {
        stubPendingReview(disposition, successfulSignature, returnsResponse, "qa-signature-password");
    }

    private void stubPendingReview(String disposition, boolean successfulSignature, boolean returnsResponse,
            String credential) {
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .id(1001L)
                .qaReviewerUserId(21L)
                .sourceType("PQC_RELEASE")
                .sourceId(7001L)
                .activeOrderId(8101L)
                .workOrderId(3001L)
                .workOrderCode("WO-001")
                .reviewStatus("pending_review")
                .previousWorkOrderTemporaryFrozen(false)
                .frozenAt(LocalDateTime.of(2026, 9, 13, 8, 0))
                .nonconformanceReason("检验结论需要评审")
                .build();
        when(reviewMapper.selectByIdForUpdate(1001L)).thenReturn(review);
        lenient().when(reviewMapper.selectById(1001L)).thenReturn(review);
        if (returnsResponse) {
            when(reviewMapper.selectById(1001L)).thenReturn(review.setDisposition(disposition));
        }
        lenient().when(reviewMapper.selectFreezeLifecycleByWorkOrderId(3001L)).thenReturn(
                java.util.List.of(review));
        when(releaseApplicationMapper.selectByIdForUpdate(7001L)).thenReturn(
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setId(7001L)
                        .setActiveOrderId(8101L)
                        .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .setVersion(1)
                        .setWorkOrderId(3001L)
                        .setPqcReleaseWorkTaskId(8001L));
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenReturn(
                new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(true));
        if (successfulSignature) {
            when(signatureService.recordAuthenticatedQaDispositionSignature(eq(21L), eq(1001L), eq(SIGNER),
                    eq("void".equals(disposition) ? "作废处理" :
                            "rework".equals(disposition) ? "返工处理" : "让步放行"), any()))
                    .thenReturn(9101L);
        }
        if (!"concession_release".equals(disposition)) {
            when(workTaskMapper.selectByIdForUpdate(8001L)).thenReturn(new MesProEdhrWorkTaskDO()
                    .setId(8001L)
                    .setTaskType("PQC_PRODUCTION_RELEASE")
                    .setBusinessScopeType("RELEASE_APPLICATION")
                    .setBusinessScopeId(7001L)
                    .setStatus(MesProEdhrWorkTaskStatus.TODO));
        }
    }

    private MesProEdhrNonconformanceReviewDisposeReqVO disposeRequest(String disposition) {
        return new MesProEdhrNonconformanceReviewDisposeReqVO()
                .setId(1001L)
                .setDisposition(disposition)
                .setReviewMaterialUrl(REVIEW_MATERIAL_URL)
                .setReviewMaterials(reviewMaterials(REVIEW_MATERIAL_URL))
                .setReviewOpinion("void".equals(disposition) ? "作废处理" :
                        "rework".equals(disposition) ? "返工处理" : "让步放行")
                .setSignaturePassword("qa-signature-password");
    }

    @Test
    void reworkKeepsIndependentWorkOrderFreezeAndNewCycleCannotBypassIt() {
        stubPendingReview("rework");
        var review = reviewMapper.selectByIdForUpdate(1001L);
        review.setPreviousWorkOrderTemporaryFrozen(true);
        when(workOrderMapper.updateTemporaryFrozenByIds(List.of(3001L), true)).thenReturn(1);
        when(releaseApplicationMapper.closeLifecycleFromNonconformance(eq(7001L), eq(1), eq("NONCONFORMANCE_REWORK"), any())).thenReturn(1);
        when(workTaskMapper.completePqcQaClosureTask(eq(8001L), any(), any(), any(), eq("NONCONFORMANCE_REWORK"))).thenReturn(1);

        service.dispose(disposeRequest("rework"));

        verify(workOrderMapper).updateTemporaryFrozenByIds(List.of(3001L), true);
        verify(activeOrderMapper).insert(argThat((MesProcessPoolActiveOrderDO next) ->
                "ACTIVE".equals(next.getBusinessStatus()) && Long.valueOf(3001L).equals(next.getWorkOrderId())));
        assertThrows(ServiceException.class, () -> service.ensureWorkOrderNotFrozen(3001L, "返工生产"));
    }

    private List<MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO> reviewMaterials(String url) {
        return java.util.List.of(new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO()
                .setFileId(materialIds.get(url)).setUrl(url)
                .setFileName("review.pdf")
                .setSortNo(1));
    }

    private void stubFormalFile(String requestedUrl, FileDO file) {
        file.setPath("tenants/122/mes/edhr-ncr/reviews/1001/upload-" + file.getId() + "/" + file.getPath());
        materialIds.put(requestedUrl, file.getId());
        lenient().when(fileMapper.selectById(file.getId())).thenReturn(file);
    }
    private MesProEdhrNonconformanceReviewDisposeReqVO disposeRequestWithEvent(String url) {
        return new MesProEdhrNonconformanceReviewDisposeReqVO()
                .setId(1001L)
                .setDisposition("concession_release")
                .setReviewMaterialUrl(url)
                .setReviewMaterials(reviewMaterials(url))
                .setReviewMaterialEvents(java.util.List.of(
                        new MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO()
                                .setAction("UPLOAD").setFileId(materialIds.get(url)).setUrl(url).setFileName("review.pdf").setSequence(1)))
                .setReviewOpinion("让步放行")
                .setSignaturePassword("qa-signature-password");
    }

    private void stubBatchOrigin(Long batchExecutionId, Long activeOrderId) {
        when(batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId)).thenReturn(
                java.util.List.of(new MesProEdhrBatchExecutionOriginDO()
                        .setBatchExecutionId(batchExecutionId)
                        .setActiveOrderId(activeOrderId)));
    }

    private MesProEdhrNonconformanceReviewDisposeReqVO disposeRequest(Long reviewId, String disposition) {
        var request = disposeRequest(disposition).setId(reviewId);
        Long fileId = 100000L + reviewId;
        lenient().when(fileMapper.selectById(fileId)).thenReturn(FileDO.builder().id(fileId)
                .configId(10L).name("review.pdf").url(REVIEW_MATERIAL_URL)
                .path("tenants/122/mes/edhr-ncr/reviews/" + reviewId + "/upload-1/review.pdf").build());
        request.getReviewMaterials().get(0).setFileId(fileId);
        return request;
    }
}
