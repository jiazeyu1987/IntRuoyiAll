package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationHandlingSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationHandlingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrOperationAuditEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationHandlingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import com.alibaba.fastjson.JSON;

import java.time.LocalDateTime;

import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_HANDLING_SIGNATURE_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_HANDLING_REVISION_REASON_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_HANDLING_VERSION_CONFLICT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProEdhrDeviationHandlingServiceTest {

    @Mock
    private MesProEdhrDeviationMapper deviationMapper;
    @Mock
    private MesProEdhrDeviationHandlingMapper handlingMapper;
    @Mock
    private ElectronicSignatureRecordMapper signatureRecordMapper;
    @Mock
    private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock
    private MesProEdhrOperationAuditService operationAuditService;
    @Mock
    private MesProEdhrOperationAuditEventMapper operationAuditEventMapper;
    @Mock
    private ElectronicSignatureQueryService signatureQueryService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private MesProEdhrWorkTaskService workTaskService;
    @Mock
    private MesProEdhrDeviationReviewTaskService reviewTaskService;

    @Mock private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService gxpAuditService;
    @Mock private MesProEdhrDeviationAccessService accessService;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper workTaskMapper;
    private MesProEdhrDeviationHandlingServiceImpl service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(71L);
        service = new MesProEdhrDeviationHandlingServiceImpl(
                deviationMapper, handlingMapper, signatureRecordMapper, signatureService, operationAuditService);
        ReflectionTestUtils.setField(service, "accessService", accessService);
        ReflectionTestUtils.setField(service, "workTaskMapper", workTaskMapper);
        lenient().when(accessService.canEditInvestigation(any(), any(), any())).thenReturn(true);
        ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        ReflectionTestUtils.setField(service, "signatureQueryService", signatureQueryService);
        ReflectionTestUtils.setField(service, "operationAuditEventMapper", operationAuditEventMapper);
        ReflectionTestUtils.setField(service, "securityFrameworkService", securityFrameworkService);
        ReflectionTestUtils.setField(service, "workTaskService", workTaskService);
        ReflectionTestUtils.setField(service, "reviewTaskService", reviewTaskService);
        lenient().when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        lenient().when(securityFrameworkService.hasAnyPermissions(any(String[].class))).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "NULL,NULL,review,review,true",
            "2026-01-23T12:00:00,2026-01-23T12:00:00,review,' review ',true",
            "NULL,2026-01-23T12:00:00,review,review,false",
            "2026-01-23T12:00:00,NULL,review,review,false",
            "2026-01-23T12:00:00,2026-01-24T12:00:00,review,review,false",
            "NULL,NULL,review,changed,false",
            "NULL,NULL,review,NULL,false",
            "NULL,NULL,DEFAULT,NULL,true",
            "NULL,NULL,DEFAULT,'   ',true"
    }, nullValues = "NULL")
    void signedNodeRetryRequiresOriginalCompletionTimeAndOpinion(String storedTime, String requestedTime,
            String storedReason, String requestedReason, boolean accepted) {
        var deviation = openDeviation("NORMAL");
        var handling = newHandling(7701L, 1, "current-hash")
                .setInvestigationSubmitted(true).setCorrectiveStatus("VERIFIED");
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        String intent = "偏差 " + deviation.getDeviationCode() + " 处理节点 QA";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, actionFor("QA"),
                null, null, null, null, null, null, null,
                MesProEdhrDeviationHandlingServiceImpl.SOURCE_TYPE, 7701L, intent, "QA", 1L,
                "current-hash", "current-hash", null);
        var recorded = ElectronicSignatureRecordDO.builder().id(9901L).actorId(201L)
                .subjectVersion(MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                .reason("DEFAULT".equals(storedReason) ? intent : storedReason)
                .businessOccurredAt(storedTime == null ? null : LocalDateTime.parse(storedTime))
                .verificationStatus("VALID").build();
        when(signatureRecordMapper.selectOne(any())).thenReturn(recorded);
        when(signatureRecordMapper.selectById(9901L)).thenReturn(recorded);
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        if (requestedTime != null) request.addHeader(
                cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.HEADER, requestedTime);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));

        if (accepted) {
            assertEquals(9901L, service.sign(201L, 901L, "QA", "password", requestedReason, 1, "current-hash"));
        } else {
            var error = assertThrows(ServiceException.class,
                    () -> service.sign(201L, 901L, "QA", "password", requestedReason, 1, "current-hash"));
            assertEquals(cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants
                    .ESIGN_DUPLICATE_IDEMPOTENCY_KEY.getCode(), error.getCode());
            String completed = storedTime == null ? "未填写" : "为 " + storedTime.replace('T', ' ') + "（北京时间）";
            assertEquals("此节点已签署，原记录的实际完成时间" + completed
                    + "。本次时间或意见有变化，原签名未修改。请关闭弹框，刷新后查看签名记录。", error.getMessage());
        }
        org.mockito.Mockito.verifyNoInteractions(signatureService, reviewTaskService);
        verify(signatureRecordMapper, never()).insert(any(ElectronicSignatureRecordDO.class));
    }

    @Test
    void ledgerLockPrecedesBusinessLocks() {
        assertThrows(ServiceException.class, () -> service.sign(201L, 901L, "QA", "signature", "review", 1, "current-hash"));
        var order = org.mockito.Mockito.inOrder(gxpAuditService, deviationMapper);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(deviationMapper).selectByTenantAndIdForUpdate(71L, 901L);
    }

    @Test
    void firstSaveAndRevisionReuseOneHandlingRowAndChangeContentVersion() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL");
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L))
                .thenReturn(null)
                .thenReturn(newHandling(7701L, 1, "old-hash"));
        doAnswer(invocation -> {
            MesProEdhrDeviationHandlingDO inserted = invocation.getArgument(0);
            inserted.setId(7701L);
            return 1;
        }).when(handlingMapper).insert(any(MesProEdhrDeviationHandlingDO.class));
        when(handlingMapper.updateContent(eq(71L), eq(901L), eq(1), any(MesProEdhrDeviationHandlingDO.class)))
                .thenReturn(1);

        var first = service.save(201L, 901L, completeRequest(0));
        var revised = service.save(201L, 901L, completeRequest(1)
                .setRootCauseAnalysis("修订后的根因")
                .setRevisionReason("验证不合格后修订调查结论"));

        assertEquals(7701L, first.getId());
        assertEquals(1, first.getContentVersion());
        assertEquals(7701L, revised.getId());
        assertEquals(2, revised.getContentVersion());
        assertNotEquals(first.getContentHash(), revised.getContentHash());
        verify(handlingMapper).updateContent(eq(71L), eq(901L), eq(1), any(MesProEdhrDeviationHandlingDO.class));
        verify(operationAuditService).recordInCallerTransaction(any(MesProEdhrOperationAuditCommand.class));
        verify(workTaskService, never()).completeDeviationTask(901L,
                MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE, "已提交偏差调查记录");
        verify(reviewTaskService).cancelAll(901L, "偏差处理内容已修订，原版本签署任务失效");
        verify(reviewTaskService, never()).assign(any(), any(), anyString(), anyLong());
        assertEquals(false, first.getInvestigationSubmitted());
        assertEquals(null, first.getVerificationResult());
    }

    @Test
    void staleContentVersionIsRejectedWithoutCreatingAnotherHandlingRow() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L))
                .thenReturn(newHandling(7701L, 2, "current-hash"));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.save(201L, 901L, completeRequest(1)));

        assertEquals(PRO_EDHR_DEVIATION_HANDLING_VERSION_CONFLICT.getCode(), error.getCode());
        verify(handlingMapper, never()).insert(any(MesProEdhrDeviationHandlingDO.class));
        verify(handlingMapper, never()).updateContent(anyLong(), anyLong(), anyInt(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1})
    void investigationDraftCannotSubmitAnotherPersonsCorrection(int version) {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L))
                .thenReturn(version == 0 ? null : newHandling(7701L, 1, "old-hash"));
        if (version == 0) {
            doAnswer(invocation -> {
                ((MesProEdhrDeviationHandlingDO) invocation.getArgument(0)).setId(7701L);
                return 1;
            }).when(handlingMapper).insert(any(MesProEdhrDeviationHandlingDO.class));
        } else {
            when(handlingMapper.updateContent(eq(71L), eq(901L), eq(1), any())).thenReturn(1);
        }
        var result = service.save(201L, 901L, completeRequest(version).setCorrectiveOwnerId(202L)
                .setCompletedAt(LocalDateTime.of(2026, 10, 27, 12, 0))
                .setRevisionReason("完成纠正措施"));

        assertEquals(null, result.getCompletedAt());
        assertEquals("DRAFT", result.getCorrectiveStatus());
        assertEquals(null, result.getVerificationResult());
        verify(workTaskService, never()).completeDeviationTask(eq(901L),
                eq(MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_CORRECT), anyString());
    }

    @Test
    void revisionRequiresReasonAndDoesNotWriteCurrentContentWithoutIt() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L))
                .thenReturn(newHandling(7701L, 1, "current-hash"));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.save(201L, 901L, completeRequest(1)));

        assertEquals(PRO_EDHR_DEVIATION_HANDLING_REVISION_REASON_REQUIRED.getCode(), error.getCode());
        verify(handlingMapper, never()).updateContent(anyLong(), anyLong(), anyInt(), any());
        verify(operationAuditService, never()).recordInCallerTransaction(any());
    }

    @Test
    void normalCloseAllowsQaAndQualityInEitherOrderButRequiresEveryCommonNode() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL").setInitiatorSignatureId(8801L);
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 1);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, handling, MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QA);
        when(deviationMapper.closeNormally(eq(71L), eq(901L), eq("NORMAL_COMPLETED"), any(), eq(201L), eq(1), eq(handling.getContentHash()), anyString()))
                .thenReturn(1);

        service.closeNormally(201L, 901L, handling.getContentVersion(), handling.getContentHash());
        verify(workTaskService).completeDeviationTask(901L,
                MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE, "偏差已正式关闭");
        verify(workTaskService).completeDeviationTask(901L,
                MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_CORRECT, "偏差已正式关闭");
        verify(workTaskService, never()).assignDeviationTask(any(), anyString(),
                org.mockito.ArgumentMatchers.nullable(Long.class), anyString());

        var signatures=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(deviationMapper).closeNormally(eq(71L),eq(901L),eq("NORMAL_COMPLETED"),any(),eq(201L),eq(1),eq(handling.getContentHash()),signatures.capture());
        assertEquals(8801L,JSON.parseObject(signatures.getValue()).getLong("INITIATOR"));
        var audit=org.mockito.ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(audit.capture());
        assertEquals(201L,audit.getValue().getActorUserId());
        assertEquals(handling.getContentHash(),JSON.parseObject(audit.getValue().getMetadataJson()).getString("contentHash"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void closeFactsAndAuditCommitOrRollBackTogether(boolean failAudit) {
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:close_" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        var db = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        db.execute("CREATE TABLE close_fact(id BIGINT PRIMARY KEY, status VARCHAR, actor BIGINT, revision INT, hash VARCHAR, signatures VARCHAR)");
        db.execute("CREATE TABLE close_audit(actor BIGINT)");
        db.update("INSERT INTO close_fact(id,status) VALUES(901,'OPEN')");
        var deviation = openDeviation("NORMAL").setInitiatorSignatureId(8801L);
        var handling = completeHandling(7701L, 1);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L,901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L,901L)).thenReturn(handling);
        stubSignatures(deviation, handling, MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER, MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QA, MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER);
        when(deviationMapper.closeNormally(eq(71L),eq(901L),anyString(),any(),eq(201L),eq(1),anyString(),anyString()))
                .thenAnswer(call -> db.update("UPDATE close_fact SET status='CLOSED',actor=?,revision=?,hash=?,signatures=? WHERE id=901 AND status='OPEN'",
                        call.getArgument(4),call.getArgument(5),call.getArgument(6),call.getArgument(7)));
        doAnswer(call -> {
            var audit = call.getArgument(0, MesProEdhrOperationAuditCommand.class);
            db.update("INSERT INTO close_audit VALUES(?)",audit.getActorUserId());
            if (failAudit) throw new IllegalStateException("audit persistence failed");
            return null;
        }).when(operationAuditService).recordInCallerTransaction(any());
        var tx = new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource);
        var proxyFactory = new org.springframework.aop.framework.ProxyFactory(service);
        proxyFactory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(tx,
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        var proxy = (MesProEdhrDeviationHandlingService) proxyFactory.getProxy();
        if (failAudit) assertThrows(IllegalStateException.class, () -> proxy.closeNormally(201L,901L,1,handling.getContentHash()));
        else proxy.closeNormally(201L,901L,1,handling.getContentHash());
        var fact = db.queryForMap("SELECT * FROM close_fact WHERE id=901");
        assertEquals(failAudit ? "OPEN" : "CLOSED", fact.get("STATUS"));
        assertEquals(failAudit ? null : 201L, fact.get("ACTOR"));
        assertEquals(failAudit ? null : handling.getContentHash(), fact.get("HASH"));
        assertEquals(failAudit ? 0 : 1, db.queryForObject("SELECT COUNT(*) FROM close_audit", Integer.class));
    }

    @Test
    void staleCloseDoesNotConsumeLatestCompletedSignaturesOrWriteAudit() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L,901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L,901L)).thenReturn(completeHandling(7701L,2));
        var failure=assertThrows(ServiceException.class,()->service.closeNormally(201L,901L,1,"old-hash"));
        assertEquals(PRO_EDHR_DEVIATION_HANDLING_VERSION_CONFLICT.getCode(),failure.getCode());
        verify(deviationMapper,never()).closeNormally(anyLong(),anyLong(),anyString(),any(),anyLong(),anyInt(),anyString(),anyString());
        verify(operationAuditService,never()).recordInCallerTransaction(any());
    }

    @Test
    void criticalCloseRequiresManagementRepresentativeSignature() {
        MesProEdhrDeviationDO deviation = openDeviation("CRITICAL").setInitiatorSignatureId(8801L);
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 1);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, handling, MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QA,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.closeNormally(201L, 901L, handling.getContentVersion(), handling.getContentHash()));

        assertEquals(PRO_EDHR_DEVIATION_HANDLING_SIGNATURE_REQUIRED.getCode(), error.getCode());
        verify(deviationMapper, never()).closeNormally(anyLong(), anyLong(), anyString(), any(), anyLong(), anyInt(), anyString(), anyString());
    }

    @Test
    void signatureFromPreviousContentVersionCannotCloseCurrentRevision() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL").setInitiatorSignatureId(8801L);
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 2);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, newHandling(7701L, 1, "old-hash"),
                MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QA,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.closeNormally(201L, 901L, handling.getContentVersion(), handling.getContentHash()));

        assertEquals(PRO_EDHR_DEVIATION_HANDLING_SIGNATURE_REQUIRED.getCode(), error.getCode());
        verify(deviationMapper, never()).closeNormally(anyLong(), anyLong(), anyString(), any(), anyLong(), anyInt(), anyString(), anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "1,current-hash", "2,old-hash", "NULL,current-hash", "2,NULL", "2,''"
    }, nullValues = "NULL")
    void reviewedContentMustMatchLockedVersionBeforeSigning(Integer version, String hash) {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L))
                .thenReturn(newHandling(7701L, 2, "current-hash"));
        var error = assertThrows(ServiceException.class,
                () -> service.sign(201L, 901L, "QA", "password", "review", version, hash));

        assertEquals(PRO_EDHR_DEVIATION_HANDLING_VERSION_CONFLICT.getCode(), error.getCode());
        org.mockito.Mockito.verifyNoInteractions(signatureService);
    }

    @Test
    void sameActorCanSignMultipleIndependentHandlingNodes() {
        MesProEdhrDeviationDO deviation = openDeviation("CRITICAL");
        MesProEdhrDeviationHandlingDO handling = newHandling(7701L, 1, "current-hash")
                .setInvestigationSubmitted(true).setCorrectiveStatus("VERIFIED");
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        var signer = new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(
                71L, "SYSTEM_USER", 201L, 201L, "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "deviation-test");
        when(signatureService.authenticateDeviation(eq(201L), eq("password"), anyString())).thenReturn(signer);
        when(signatureService.recordDeviationHandlingSignature(eq(201L), eq(901L), eq(7701L),
                eq("PC-202609-0001"), anyString(), eq(1), eq("current-hash"), eq(signer), anyString()))
                .thenReturn(9901L, 9902L);

        Long first = service.sign(201L, 901L, MesProEdhrDeviationHandlingServiceImpl.NODE_QA,
                "password", "QA确认", 1, "current-hash");
        Long second = service.sign(201L, 901L, MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER,
                "password", "质量批准", 1, "current-hash");

        assertEquals(9901L, first);
        assertEquals(9902L, second);
        verify(signatureService).recordDeviationHandlingSignature(eq(201L), eq(901L), eq(7701L),
                eq("PC-202609-0001"), eq(MesProEdhrDeviationHandlingServiceImpl.NODE_QA), eq(1),
                eq("current-hash"), eq(signer), eq("QA确认"));
        verify(signatureService).recordDeviationHandlingSignature(eq(201L), eq(901L), eq(7701L),
                eq("PC-202609-0001"), eq(MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER), eq(1),
                eq("current-hash"), eq(signer), eq("质量批准"));
    }

    @Test
    void permittedUserCannotSignAnotherPersonsExplicitResponsibility() {
        var handling = newHandling(7701L, 1, "current-hash")
                .setInvestigationSubmitted(true).setCorrectiveStatus("VERIFIED");
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        assertThrows(ServiceException.class,
                () -> service.sign(202L, 901L, "QA", "password", "review", 1, "current-hash"));
        org.mockito.Mockito.verifyNoInteractions(signatureService, reviewTaskService);
    }

    @Test
    void completeHandlingCannotBeSubmittedWithoutExplicitResponsibilityOwners() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        var current = newHandling(7701L, 1, "hash").setReviewerAssignmentsJson("{}");
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(current);
        assertThrows(ServiceException.class, () -> service.submitInvestigation(201L,
                new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationHandlingSubmitReqVO()
                        .setDeviationId(901L).setExpectedContentVersion(1).setExpectedContentHash("hash")));
        verify(handlingMapper, never()).updateContent(any(), any(), any(), any());
    }

    @Test
    void openCorrectiveActionPreventsDispatchingPrematureReviewTasks() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        doAnswer(call -> { ((MesProEdhrDeviationHandlingDO) call.getArgument(0)).setId(7701L); return 1; })
                .when(handlingMapper).insert(any(MesProEdhrDeviationHandlingDO.class));
        var result = service.save(201L, 901L, completeRequest(0).setCorrectiveOwnerId(202L));
        assertEquals(false, result.getReviewReady());
        verify(workTaskService).assignDeviationTask(any(), eq(MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_CORRECT),
                org.mockito.ArgumentMatchers.isNull(), anyString());
        verify(reviewTaskService, never()).assign(any(), any(), anyString(), anyLong());
    }

    @Test
    void finalSignatureCompletesOnlyItsTaskAndDispatchesQaClosureResponsibility() {
        var deviation = openDeviation("NORMAL");
        var handling = newHandling(7701L, 1, "current-hash")
                .setInvestigationSubmitted(true).setCorrectiveStatus("VERIFIED");
        var task = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO().setId(6001L);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, handling, "PREPARER", "VERIFIER", "DEPARTMENT_OWNER", "QA");
        when(reviewTaskService.require(901L, handling, "QUALITY_OWNER", 201L)).thenReturn(task);
        var signer = new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(
                71L, "SYSTEM_USER", 201L, 201L, "46bcfeb1-bd42-4536-973f-51a73ce8ed80", 1L, "deviation-test");
        when(signatureService.authenticateDeviation(eq(201L), eq("password"), anyString())).thenReturn(signer);
        when(signatureService.recordDeviationHandlingSignature(eq(201L), eq(901L), eq(7701L), anyString(),
                eq("QUALITY_OWNER"), eq(1), eq("current-hash"), eq(signer), anyString())).thenReturn(9901L);

        assertEquals(9901L, service.sign(201L, 901L, "QUALITY_OWNER", "password", "review", 1, "current-hash"));
        verify(reviewTaskService).completeSigned(task, 9901L, "review");
        verify(reviewTaskService).assign(deviation, handling, "CLOSE", 201L);
    }

    @Test
    void detailReadReturnsOnlyCurrentVersionSignaturesFromUnifiedStore() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL");
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 1);
        when(deviationMapper.selectByTenantAndId(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationId(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, handling, MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER);

        var result = service.get(901L);

        assertEquals(7701L, result.getId());
        assertEquals(1000L, result.getEffectiveSignatureIds()
                .get(MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER));
        assertEquals(1, result.getEffectiveSignatureIds().size());
    }

    @Test
    void detailReadReturnsRealSignerNameInSignatureEvidence() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL");
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 1);
        when(deviationMapper.selectByTenantAndId(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationId(71L, 901L)).thenReturn(handling);
        stubSignatures(deviation, handling, MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER);
        when(signatureQueryService.listBySubject(anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    String subjectId = invocation.getArgument(2);
                    return List.of(new ElectronicSignatureEvidenceDTO(1000L, "MES", "DEVIATION_HANDLING_PREPARE",
                        "BATCH_EXECUTION", subjectId,
                        MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId), 201L, "PREPARE", "编制", "核对完成✅\n保留原始意见",
                        LocalDateTime.of(2026, 9, 25, 4, 0), "SERVER_CLOCK:2026-09-25T04:00", "SESSION_PLUS_PASSWORD",
                        "content-hash", "evidence-hash", "SHA-256", "v1", "policy-v1", "VALID", null, null,
                        "PREPARER", 1, "{}", null, null, null, "张三", "Asia/Shanghai",
                        LocalDateTime.of(2026, 9, 23, 23, 59, 58), "V2"));
                });

        var result = service.get(901L);

        var evidence = result.getSignatureEvidence().get(0);
        assertEquals("张三", evidence.getActorDisplayName());
        assertEquals("核对完成✅\n保留原始意见", evidence.getReason());
        assertEquals(LocalDateTime.of(2026, 9, 23, 23, 59, 58), evidence.getBusinessOccurredAt());
        assertEquals(LocalDateTime.of(2026, 9, 25, 4, 0), evidence.getSignedAt());
        assertEquals(evidence.getBusinessOccurredAt(), result.getSignatureHistory().get(0).getBusinessOccurredAt());
        assertEquals(evidence.getReason(), result.getSignatureHistory().get(0).getReason());
        verify(signatureQueryService, org.mockito.Mockito.times(5)).listBySubject(anyString(), anyString(), anyString());
    }

    @Test
    void detailReadReturnsRevisionHistoryAndDistinguishesSupersededSignatures() {
        MesProEdhrDeviationDO deviation = openDeviation("NORMAL");
        MesProEdhrDeviationHandlingDO handling = completeHandling(7701L, 2)
                .setContentHash("current-hash");
        when(deviationMapper.selectByTenantAndId(71L, 901L)).thenReturn(deviation);
        when(handlingMapper.selectByTenantAndDeviationId(71L, 901L)).thenReturn(handling);
        when(operationAuditEventMapper.selectRevisionListByObject(
                eq("EDHR_DEVIATION_HANDLING"), eq("7701")))
                .thenReturn(List.of(MesProEdhrOperationAuditEventDO.builder()
                        .id(5001L)
                        .objectType("EDHR_DEVIATION_HANDLING")
                        .objectId("7701")
                        .operationType("UPDATE")
                        .resultStatus("SUCCESS")
                        .actorUserId(201L)
                        .actorUsername("qa-user")
                        .occurredAt(LocalDateTime.of(2026, 9, 25, 4, 10))
                        .beforeSummaryHash("old-hash")
                        .afterSummaryHash("current-hash")
                        .previousAuditHash("previous-audit")
                        .auditHash("current-audit")
                        .metadataJson(JSON.toJSONString(java.util.Map.of(
                                "revisionReason", "验证不合格后修订",
                                "beforeContent", "{\"rootCauseAnalysis\":\"旧根因\"}",
                                "afterContent", "{\"rootCauseAnalysis\":\"新根因\"}",
                                "beforeContentVersion", 1,
                                "beforeContentHash", "old-hash")))
                        .build()));
        when(signatureQueryService.listBySubject(anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    String subjectId = invocation.getArgument(2);
                    String version = MesBatchRecordSignatureSubjectAdapter.decodeFrozenSubject(subjectId).fieldAuditRevision();
                    return List.of(new ElectronicSignatureEvidenceDTO(1000L, "MES", "DEVIATION_HANDLING_PREPARE",
                            "MES_BATCH_RECORD", subjectId,
                            MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId), 201L,
                            "PREPARE", "偏差处理编制", "1".equals(version) ? "旧版签署意见" : "新版签署意见", LocalDateTime.of(2026, 9, 25, 4, 0),
                            "SERVER_CLOCK:2026-09-25T04:00", "SESSION_PLUS_PASSWORD", "current-hash",
                            "evidence-hash", "SHA-256", "v1", "policy-v1", "VALID", null, null,
                            "PREPARER", 1, "{}", null, null, null, "张三"));
                });

        var result = service.get(901L);

        assertEquals(1, result.getRevisionHistory().size());
        var revision = result.getRevisionHistory().get(0);
        assertEquals(5001L, revision.getAuditId());
        assertEquals("验证不合格后修订", revision.getRevisionReason());
        assertEquals("{\"rootCauseAnalysis\":\"旧根因\"}", revision.getBeforeContent());
        assertEquals("{\"rootCauseAnalysis\":\"新根因\"}", revision.getAfterContent());
        assertEquals(201L, revision.getActorUserId());
        assertEquals("previous-audit", revision.getPreviousAuditHash());
        assertEquals("current-audit", revision.getAuditHash());
        assertEquals(0, result.getSignatureHistory().stream().filter(item -> item.getBusinessOccurredAt() != null).count());
        assertEquals(5, result.getSignatureHistory().stream()
                .filter(signature -> "SUPERSEDED_INVALID".equals(signature.getValidityStatus())).count());
        assertEquals(5, result.getSignatureHistory().stream()
                .filter(signature -> "CURRENT_VALID".equals(signature.getValidityStatus())).count());
        assertEquals(5, result.getSignatureHistory().stream()
                .filter(signature -> "SUPERSEDED_INVALID".equals(signature.getValidityStatus())
                        && "旧版签署意见".equals(signature.getReason())).count());
        assertEquals(5, result.getSignatureEvidence().stream()
                .filter(signature -> "新版签署意见".equals(signature.getReason())).count());
    }


    @Test
    void draftCanBeSavedWithoutAnySignatureOwners() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        doAnswer(call -> { ((MesProEdhrDeviationHandlingDO)call.getArgument(0)).setId(7701L); return 1; })
                .when(handlingMapper).insert(any(MesProEdhrDeviationHandlingDO.class));
        var saved = service.save(201L, 901L, completeRequest(0).setReviewerAssignments(java.util.Map.of()));
        assertEquals(false, saved.getInvestigationSubmitted());
        assertEquals(false, saved.getReviewReady());
        verify(reviewTaskService, never()).assign(any(), any(), anyString(), anyLong());
    }

    @Test
    void unrelatedHandlerCannotEditInvestigation() {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(accessService.canEditInvestigation(any(), any(), any())).thenReturn(false);
        assertThrows(ServiceException.class, () -> service.save(202L, 901L, completeRequest(0)));
        verify(handlingMapper, never()).insert(any(MesProEdhrDeviationHandlingDO.class));
    }

    @Test
    void correctionSubmissionNeedsNoGlobalHandlingPermissionAndDispatchesOnlyVerification() {
        var current = correction("DRAFT");
        stubMutation(current);
        when(workTaskMapper.selectActiveByBusinessScopeAndType("EDHR_DEVIATION", 901L, "DEVIATION_CORRECT"))
                .thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO().setAssigneeUserId(202L));
        var result = service.submitCorrective(202L, correctionRequest());
        assertEquals("SUBMITTED", result.getCorrectiveStatus());
        assertEquals("已完成设备调整", result.getCorrectiveResult());
        assertEquals(2, result.getContentVersion());
        assertEquals(false, result.getReviewReady());
        verify(reviewTaskService).assign(any(), any(), eq("CORRECTIVE_VERIFIER"), eq(201L));
        verify(reviewTaskService, never()).assign(any(), any(), eq("QA"), anyLong());
        verify(operationAuditService).recordInCallerTransaction(any());
        verify(securityFrameworkService, never()).hasPermission("mes:pro-edhr-deviation:handle");
    }

    @Test
    void correctionOwnerCannotSubmitForAnotherOwnerOrReuseOldVersion() {
        var current = correction("DRAFT");
        when(deviationMapper.selectByTenantAndIdForUpdate(71L, 901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L, 901L)).thenReturn(current);
        assertThrows(ServiceException.class, () -> service.submitCorrective(203L, correctionRequest()));
        assertThrows(ServiceException.class, () -> service.submitCorrective(202L, correctionRequest().setExpectedContentVersion(99)));
        verify(handlingMapper, never()).updateContent(any(), any(), any(), any());
    }

    @Test
    void returnedCorrectionIsReassignedAndCanBeResubmitted() {
        var current = correction("SUBMITTED").setCorrectiveResult("初次整改");
        stubMutation(current);
        var result = service.verifyCorrective(201L, verifyRequest(false));
        assertEquals("RETURNED", result.getCorrectiveStatus());
        assertEquals("FAIL", result.getVerificationResult());
        assertEquals("补充设备验证证据", result.getVerificationContent());
        verify(workTaskService).assignDeviationTask(any(), eq("DEVIATION_CORRECT"), eq(202L), eq("退回整改：补充设备验证证据"));
        verify(reviewTaskService, never()).assign(any(), any(), anyString(), anyLong());
    }

    @Test
    void verificationOnlyUserCanApproveAndThenSignatureTasksAreDispatched() {
        var current = correction("SUBMITTED").setCorrectiveResult("完成整改").setCompletedAt(LocalDateTime.now());
        stubMutation(current);
        var result = service.verifyCorrective(201L, verifyRequest(true));
        assertEquals("VERIFIED", result.getCorrectiveStatus());
        assertEquals(true, result.getReviewReady());
        verify(reviewTaskService, org.mockito.Mockito.times(5)).assign(any(), any(), anyString(), eq(201L));
    }

    @Test
    void noCorrectionInvestigationStillRequiresIndependentVerification() {
        var current = correction("SUBMITTED").setCorrectiveOwnerId(null);
        stubMutation(current);
        var result = service.verifyCorrective(201L, verifyRequest(true));
        assertEquals(true, result.getReviewReady());
        assertEquals("VERIFIED", result.getCorrectiveStatus());
    }

    @Test
    void designatedVerifierCannotApproveOwnCorrectionOrWrongResponsibility() {
        var current = correction("SUBMITTED").setCorrectiveOwnerId(201L);
        when(deviationMapper.selectByTenantAndIdForUpdate(71L,901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L,901L)).thenReturn(current);
        assertThrows(ServiceException.class, () -> service.verifyCorrective(201L, verifyRequest(true)));
        assertThrows(ServiceException.class, () -> service.verifyCorrective(203L, verifyRequest(true)));
        verify(handlingMapper, never()).updateContent(any(),any(),any(),any());
    }

    private MesProEdhrDeviationHandlingDO correction(String status) {
        return newHandling(7701L,1,"hash").setInvestigationSubmitted(true)
                .setCorrectiveOwnerId(202L).setCorrectiveStatus(status);
    }
    private void stubMutation(MesProEdhrDeviationHandlingDO current) {
        when(deviationMapper.selectByTenantAndIdForUpdate(71L,901L)).thenReturn(openDeviation("NORMAL"));
        when(handlingMapper.selectByTenantAndDeviationIdForUpdate(71L,901L)).thenReturn(current);
        when(handlingMapper.updateContent(eq(71L),eq(901L),eq(1),any())).thenReturn(1);
    }
    private cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCorrectiveReqVO correctionRequest() {
        return new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCorrectiveReqVO()
                .setDeviationId(901L).setExpectedContentVersion(1).setExpectedContentHash("hash")
                .setResult("已完成设备调整").setCompletedAt(LocalDateTime.of(2026,11,17,10,0))
                .setEvidenceUrls(List.of("https://example.com/correction.pdf"));
    }
    private cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCorrectiveVerifyReqVO verifyRequest(boolean passed) {
        return new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCorrectiveVerifyReqVO()
                .setDeviationId(901L).setExpectedContentVersion(1).setExpectedContentHash("hash")
                .setPassed(passed).setComment("补充设备验证证据");
    }

    private MesProEdhrDeviationDO openDeviation(String level) {
        return new MesProEdhrDeviationDO().setId(901L).setTenantId(71L)
                .setActiveOrderId(991L).setWorkOrderId(801L).setWorkOrderCode("WO-801")
                .setDeviationCode("PC-202609-0001").setLevel(level).setStatus("OPEN");
    }

    private MesProEdhrDeviationHandlingDO completeHandling(Long id, int version) {
        MesProEdhrDeviationHandlingDO handling = newHandling(id, version, null)
                .setInvestigationSubmitted(true).setCorrectiveStatus("VERIFIED");
        handling.setContentHash(service.contentHash(handling));
        return handling;
    }

    private MesProEdhrDeviationHandlingDO newHandling(Long id, int version, String hash) {
        return new MesProEdhrDeviationHandlingDO().setId(id).setTenantId(71L).setDeviationId(901L)
                .setReviewerAssignmentsJson(JSON.toJSONString(assignments()))
                .setContentVersion(version).setContentHash(hash)
                .setRootCauseAnalysis("根因").setImpactScope("影响范围")
                .setRiskAssessment("风险评估").setProductDisposition("产品处置")
                .setHandlingConclusion(MesProEdhrDeviationHandlingServiceImpl.HANDLING_CONCLUSION_CLOSED_LOOP)
                .setVerificationResult(MesProEdhrDeviationHandlingServiceImpl.VERIFICATION_RESULT_PASS)
                .setVerificationContent("验证完成");
    }

    private MesProEdhrDeviationHandlingSaveReqVO completeRequest(int version) {
        return new MesProEdhrDeviationHandlingSaveReqVO()
                .setReviewerAssignments(assignments())
                .setExpectedContentVersion(version)
                .setRootCauseAnalysis("根因").setImpactScope("影响范围")
                .setRiskAssessment("风险评估").setProductDisposition("产品处置")
                .setHandlingConclusion(MesProEdhrDeviationHandlingServiceImpl.HANDLING_CONCLUSION_CLOSED_LOOP)
                .setVerificationResult(MesProEdhrDeviationHandlingServiceImpl.VERIFICATION_RESULT_PASS)
                .setVerificationContent("验证完成");
    }

    private java.util.Map<String, Long> assignments() {
        return java.util.Map.of("PREPARER", 201L, "VERIFIER", 201L, "DEPARTMENT_OWNER", 201L,
                "QA", 201L, "QUALITY_OWNER", 201L);
    }

    private void stubSignatures(MesProEdhrDeviationDO deviation, MesProEdhrDeviationHandlingDO handling,
                                String... nodes) {
        List<ElectronicSignatureRecordDO> result = new java.util.ArrayList<>();
        List<String> orderedNodes = List.of(
                MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QA,
                MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER);
        int index = 0;
        for (String node : orderedNodes) {
            if (!java.util.Arrays.asList(nodes).contains(node)) {
                continue;
            }
            String intent = "偏差 " + deviation.getDeviationCode() + " 处理节点 " + node;
            String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
                    0L, actionFor(node), null, null, null, null, null, null, null,
                    MesProEdhrDeviationHandlingServiceImpl.SOURCE_TYPE, handling.getId(), intent, node,
                    (long) handling.getContentVersion(), handling.getContentHash(), handling.getContentHash(), null);
            result.add(ElectronicSignatureRecordDO.builder().id(1000L + index++)
                    .actorId(201L)
                    .subjectVersion(MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId))
                    .verificationStatus("VALID").build());
        }
        when(signatureRecordMapper.selectOne(any())).thenAnswer(invocation ->
                result.isEmpty() ? null : result.remove(0));
    }

    private String actionFor(String node) {
        return switch (node) {
            case MesProEdhrDeviationHandlingServiceImpl.NODE_PREPARER -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_PREPARE;
            case MesProEdhrDeviationHandlingServiceImpl.NODE_VERIFIER -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_VERIFY;
            case MesProEdhrDeviationHandlingServiceImpl.NODE_DEPARTMENT_OWNER -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_DEPARTMENT;
            case MesProEdhrDeviationHandlingServiceImpl.NODE_QA -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_QA;
            case MesProEdhrDeviationHandlingServiceImpl.NODE_QUALITY_OWNER -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_QUALITY;
            case MesProEdhrDeviationHandlingServiceImpl.NODE_MANAGEMENT_REP -> MesProBatchRecordExecutionSignatureService.ACTION_DEVIATION_HANDLING_MANAGEMENT;
            default -> throw new IllegalArgumentException(node);
        };
    }
}
