package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Executes the actual public field-save method, formal MES writer, subject adapter, link binding and chain verifier.
 * Repository doubles retain rows in memory and emulate the FIELD_AUDIT view join. The unified signature kernel,
 * user/task authorization services, attachment verifier and audit ledger are doubles. These tests do not prove SQL,
 * cryptographic verification, database rollback, credentials, controller authorization or a reachable browser entry.
 */
class MesFormalFieldChangeSignatureTest {
    private static final long EXECUTION_ID = 900L;
    private static final long SIGNATURE_ID = 7001L;
    private static final long ACTOR_ID = 99L;
    private static final long TASK_ID = 8001L;
    private static final String FIELD_PATH = "sheet[0].rows[1].cells[2].temperature";
    private static final LocalDateTime RECEIPT_TIME = LocalDateTime.of(2026, 12, 24, 10, 30, 15);

    private final MesProBatchRecordExecutionFieldAuditServiceImpl service =
            new MesProBatchRecordExecutionFieldAuditServiceImpl();
    private final MesProBatchRecordExecutionSignatureService writer =
            new MesProBatchRecordExecutionSignatureService();
    private final MesProBatchRecordExecutionMapper executions = mock(MesProBatchRecordExecutionMapper.class);
    private final MesProBatchRecordExecutionFieldAuditBatchMapper batches =
            mock(MesProBatchRecordExecutionFieldAuditBatchMapper.class);
    private final MesProBatchRecordExecutionFieldAuditItemMapper items =
            mock(MesProBatchRecordExecutionFieldAuditItemMapper.class);
    private final MesProBatchRecordExecutionSignatureMapper signatures =
            mock(MesProBatchRecordExecutionSignatureMapper.class);
    private final MesProEdhrWorkTaskService tasks = mock(MesProEdhrWorkTaskService.class);
    private final ElectronicSignatureService kernel = mock(ElectronicSignatureService.class);
    private final DccElectronicSignatureAuthorizationService authorization =
            mock(DccElectronicSignatureAuthorizationService.class);
    private final AdminUserService users = mock(AdminUserService.class);
    private final GxpAuditService ledger = mock(GxpAuditService.class);
    private final MesProEdhrOperationAuditService operations = mock(MesProEdhrOperationAuditService.class);
    private final List<MesProBatchRecordExecutionFieldAuditBatchDO> batchRows = new ArrayList<>();
    private final List<MesProBatchRecordExecutionFieldAuditItemDO> itemRows = new ArrayList<>();
    private MesProBatchRecordExecutionDO storedExecution;
    private MesProBatchRecordExecutionSignatureDO storedSignature;
    private AdminUserDO signer;
    private MockedStatic<SecurityFrameworkUtils> security;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(122L);
        security = mockStatic(SecurityFrameworkUtils.class);
        security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR_ID);
        security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("field-operator");
        signer = new AdminUserDO().setId(ACTOR_ID).setNickname("字段填写人").setSignatureCredentialType("PASSWORD");
        when(users.getUser(ACTOR_ID)).thenReturn(signer);
        when(authorization.isElectronicSignatureEnabled(ACTOR_ID)).thenReturn(true);
        inject(writer, "adminUserService", users, "authorizationService", authorization,
                "electronicSignatureService", kernel, "signatureMapper", signatures, "gxpAuditService", ledger);
        inject(service, "executionMapper", executions, "batchMapper", batches, "itemMapper", items,
                "signatureMapper", signatures, "signatureService", writer, "workTaskService", tasks,
                "gxpAuditService", ledger, "operationAuditService", operations,
                "marketReleaseAccess", mock(MesMarketReleaseAccess.class),
                "goldenFingerPermissionService", mock(MesProEdhrGoldenFingerPermissionService.class));
        var attachments = mock(MesProBatchRecordExecutionAttachmentService.class);
        inject(service, "attachmentService", attachments);
        when(attachments.verifyAttachmentChain(EXECUTION_ID)).thenReturn(
                MesProBatchRecordExecutionAttachmentChainVerifyResult.builder().valid(true)
                        .checkedEventCount(0).headHash(MesProBatchRecordExecutionFieldAuditHasher.GENESIS_HEAD_HASH)
                        .issues(List.of()).build());
        when(tasks.validateWritableFillTaskForExecution(TASK_ID, EXECUTION_ID))
                .thenReturn(new MesProEdhrWorkTaskDO().setId(TASK_ID).setExecutionId(EXECUTION_ID));
        storedExecution = draftExecution();
        when(executions.selectByIdForUpdate(EXECUTION_ID)).thenAnswer(call -> copyExecution());
        when(executions.selectById(EXECUTION_ID)).thenAnswer(call -> copyExecution());
        when(batches.selectListByExecutionId(EXECUTION_ID)).thenAnswer(call -> List.copyOf(batchRows));
        when(items.selectListByExecutionId(EXECUTION_ID)).thenAnswer(call -> List.copyOf(itemRows));
        when(batches.selectByIdempotencyKey(eq(122L), eq(EXECUTION_ID), anyString())).thenAnswer(call ->
                batchRows.stream().filter(row -> Objects.equals(row.getIdempotencyKey(), call.getArgument(2)))
                        .findFirst().orElse(null));
        when(batches.insert(any(MesProBatchRecordExecutionFieldAuditBatchDO.class))).thenAnswer(call -> {
            batchRows.add(call.getArgument(0));
            return 1;
        });
        when(items.insert(any(MesProBatchRecordExecutionFieldAuditItemDO.class))).thenAnswer(call -> {
            itemRows.add(call.getArgument(0));
            return 1;
        });
        when(executions.updateFieldAuditProjection(eq(EXECUTION_ID), anyString(), anyString(), anyString(),
                anyLong(), anyLong(), anyString(), anyString(), anyLong())).thenAnswer(call -> {
            assertEquals(storedExecution.getCellValuesHash(), call.getArgument(2, String.class));
            assertEquals(storedExecution.getFieldAuditRevision(), call.getArgument(4, Long.class));
            assertEquals(storedExecution.getFieldAuditHeadHash(), call.getArgument(6, String.class));
            storedExecution.setCellValuesJson(call.getArgument(1)).setCellValuesHash(call.getArgument(3))
                    .setFieldAuditRevision(call.getArgument(5)).setFieldAuditHeadHash(call.getArgument(7))
                    .setFieldAuditLastBatchId(call.getArgument(8));
            return 1;
        });
        when(signatures.selectFieldEvidence(SIGNATURE_ID)).thenAnswer(call -> storedSignature);
        when(signatures.bindFieldAudit(eq(122L), eq(SIGNATURE_ID), eq(EXECUTION_ID), anyLong(), anyLong(),
                anyString(), anyString())).thenAnswer(call -> {
            var batch = batchRows.stream().filter(row -> Objects.equals(row.getId(), call.getArgument(3)))
                    .findFirst().orElseThrow();
            // Models mes_batch_signature_fact joining the append-only link and the persisted audit batch.
            storedSignature.setAuditBatchId(call.getArgument(3)).setFieldAuditRevision(call.getArgument(4))
                    .setFieldAuditHeadHash(call.getArgument(5)).setCellValuesHash(call.getArgument(6))
                    .setReasonCategory(batch.getReasonCategory());
            return 1;
        });
        when(kernel.sign(any(ElectronicSignatureCommand.class))).thenAnswer(call -> {
            ElectronicSignatureCommand command = call.getArgument(0);
            var content = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(new SignatureSubjectCommand(
                    ACTOR_ID, command.moduleCode(), command.actionCode(), command.subjectType(), command.subjectId(),
                    command.expectedSubjectVersion(), command.reason()));
            var json = JsonUtils.parseTree(content.canonicalContentJson());
            storedSignature = MesProBatchRecordExecutionSignatureDO.builder().id(SIGNATURE_ID)
                    .executionId(json.path("executionId").asLong()).actorId(ACTOR_ID).actorName(signer.getNickname())
                    .actionType(command.actionCode()).signatureMode(signer.getSignatureCredentialType())
                    .passwordVerified(true).reason(command.reason()).signedAt(RECEIPT_TIME)
                    .businessOccurredAt(SignatureBusinessTime.fromRequest(RECEIPT_TIME))
                    .signatureDisplayAt(RECEIPT_TIME).signatureTimeMode("SERVER_TIME")
                    .signatureChallengeHash(json.path("signatureChallengeHash").asText()).build();
            return new ElectronicSignatureResult(SIGNATURE_ID, "VALID", RECEIPT_TIME, storedSignature.getBusinessOccurredAt(), "time-1",
                    command.expectedSubjectVersion(), "content-hash", "evidence-hash", "test", "key-1");
        });
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        security.close();
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PASSWORD", "PIN"})
    void formalSaveUsesActualWriterAndBindsVerifiableFieldEvidence(String credentialType) {
        signer.setSignatureCredentialType(credentialType);
        var command = command();
        var result = service.saveChanges(command);

        assertEquals(SIGNATURE_ID, result.getSignatureId());
        assertEquals(RECEIPT_TIME, result.getChangedAt());
        assertEquals(1L, result.getFieldAuditRevision());
        assertEquals(1, batchRows.size());
        assertEquals(1, itemRows.size());
        assertEquals("FIELD_CHANGE", batchRows.get(0).getActionType());
        assertEquals(credentialType, storedSignature.getSignatureMode());
        assertTrue(storedSignature.getPasswordVerified());
        assertEquals(result.getAuditBatchId(), storedSignature.getAuditBatchId());
        assertEquals(result.getFieldAuditHeadHash(), storedSignature.getFieldAuditHeadHash());
        assertEquals(result.getCellValuesHash(), storedSignature.getCellValuesHash());
        assertEquals("CORRECTION", storedSignature.getReasonCategory());
        assertNull(storedSignature.getSelectedSignedAt());
        assertNull(storedSignature.getSelectedTimeZone());
        assertEquals("SERVER_TIME", storedSignature.getSignatureTimeMode());
        assertEquals("VALID", service.verifyChain(EXECUTION_ID).getStatus().name());
        var signed = ArgumentCaptor.forClass(ElectronicSignatureCommand.class);
        verify(kernel).sign(signed.capture());
        assertEquals("FIELD_CHANGE", signed.getValue().actionCode());
        assertEquals("credential-from-request", signed.getValue().credential());
        assertEquals(command.getReasonText(), signed.getValue().reason());
        assertEquals(MesProBatchRecordExecutionFieldAuditHasher.hashSignatureChallenge(command, ACTOR_ID),
                storedSignature.getSignatureChallengeHash());
        verify(signatures, never()).insert(any(MesProBatchRecordExecutionSignatureDO.class));
        verify(operations).recordInCallerTransaction(argThat(audit ->
                "FIELD_CHANGE".equals(audit.getOperationType()) && "SUCCESS".equals(audit.getResultStatus())));
        var audits = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(ledger, times(2)).append(audits.capture());
        var fieldAudit = audits.getAllValues().stream()
                .filter(audit -> "edhr.execution.field.update".equals(audit.getOperationId())).findFirst().orElseThrow();
        assertEquals(String.valueOf(SIGNATURE_ID), fieldAudit.getSignatureRecordId());
        assertEquals(batchRows.get(0).getSignatureProjectionHash(), fieldAudit.getSignatureContentHash());
    }

    @Test
    void identicalFormalRetryReturnsOriginalReceiptWithoutSigningAgain() {
        var command = command();
        var first = service.saveChanges(command);
        // The original request retains its pre-save baseline, as with a lost HTTP response and exact retry.
        var retry = service.saveChanges(command);
        assertEquals(first.getAuditBatchId(), retry.getAuditBatchId());
        assertEquals(first.getSignatureId(), retry.getSignatureId());
        assertEquals(first.getFieldAuditHeadHash(), retry.getFieldAuditHeadHash());
        assertEquals(1, batchRows.size());
        assertEquals(1, itemRows.size());
        verify(kernel).sign(any(ElectronicSignatureCommand.class));
    }

    private static void declareCompletion(String time) {
        var request = new MockHttpServletRequest();
        if (time != null) {
            request.addHeader(SignatureBusinessTime.HEADER, time);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void previousDayCompletionSurvivesReplayAndRemainsDistinctFromServerTime() {
        declareCompletion("2026-12-23T20:22:01");
        var command = command();
        var first = service.saveChanges(command);
        assertEquals(RECEIPT_TIME, first.getChangedAt());
        assertEquals(LocalDateTime.of(2026, 12, 23, 20, 22, 1), storedSignature.getBusinessOccurredAt());
        declareCompletion("2026-12-23T20:22:01");
        assertEquals(first.getAuditBatchId(), service.saveChanges(command).getAuditBatchId());
        verify(kernel, times(1)).sign(any());
        storedSignature.setBusinessOccurredAt(null);
        assertEquals("SIGNATURE_MISMATCH", service.verifyChain(EXECUTION_ID).getStatus().name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"add", "remove", "change", "reason", "task", "actor", "missing", "draft"})
    void changedFormalRetryCannotReuseOrDuplicateReceipt(String change) {
        if (!"add".equals(change)) {
            declareCompletion("2026-12-23T20:22:01");
        }
        var command = command();
        var first = service.saveChanges(command);
        switch (change) {
            case "add", "change" -> declareCompletion("2026-12-23T20:22:02");
            case "remove" -> declareCompletion(null);
            case "reason" -> command.setReasonText("different correction");
            case "task" -> {
                command.setWorkTaskId(8002L);
                when(tasks.validateWritableFillTaskForExecution(8002L, EXECUTION_ID))
                        .thenReturn(new MesProEdhrWorkTaskDO().setId(8002L).setExecutionId(EXECUTION_ID));
            }
            case "actor" -> security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(100L);
            case "missing" -> storedSignature = null;
            case "draft" -> command.setSignature(null);
            default -> fail(change);
        }
        var conflict = assertThrows(ServiceException.class, () -> service.saveChanges(command));
        assertEquals(MesProBatchRecordExecutionErrorCodeConstants
                .PRO_BATCH_RECORD_EXECUTION_FIELD_AUDIT_IDEMPOTENCY_CONFLICT.getCode(), conflict.getCode());
        assertEquals(first.getFieldAuditHeadHash(), storedExecution.getFieldAuditHeadHash());
        assertEquals(1, batchRows.size());
        assertEquals(1, itemRows.size());
        verify(kernel, times(1)).sign(any());
    }

    @Test
    void attachmentOnlySaveCannotVerifyWithoutItsOriginalSignature() {
        var command = command().setChanges(List.of()).setAttachmentChanges(List.of(
                new MesProBatchRecordExecutionFieldAuditAttachmentChange().setWorkTaskId(TASK_ID)
                        .setFieldPath(FIELD_PATH).setFileId(123L).setAttachmentAction("ADD")));
        var result = service.saveChanges(command);
        assertEquals(0, result.getChangedFieldCount());
        assertEquals("VALID", service.verifyChain(EXECUTION_ID).getStatus().name());
        storedSignature = null;
        assertEquals("SIGNATURE_MISMATCH", service.verifyChain(EXECUTION_ID).getStatus().name());
    }

    @Test
    void kernelFailureLeavesFieldValuesAndAuditRowsUnchanged() {
        var failure = new IllegalStateException("unified signature rejected");
        when(kernel.sign(any(ElectronicSignatureCommand.class))).thenThrow(failure);
        var before = copyExecution();
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.saveChanges(command())));
        assertUnchanged(before);
        assertNull(storedSignature);
        verify(signatures, never()).bindFieldAudit(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString());
        verifyNoInteractions(operations);
        verify(ledger, never()).append(any());
    }

    @Test
    void disabledSignerCannotReachKernelOrAdvanceFields() {
        when(authorization.isElectronicSignatureEnabled(ACTOR_ID)).thenReturn(false);
        var before = copyExecution();
        assertThrows(ServiceException.class, () -> service.saveChanges(command()));
        assertUnchanged(before);
        verifyNoInteractions(kernel, operations);
    }

    @Test
    void unwritableFillTaskStopsBeforeFormalSignature() {
        var failure = new IllegalStateException("not the writable fill task");
        when(tasks.validateWritableFillTaskForExecution(TASK_ID, EXECUTION_ID)).thenThrow(failure);
        var before = copyExecution();
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.saveChanges(command())));
        assertUnchanged(before);
        verifyNoInteractions(kernel, authorization, operations);
    }

    @Test
    void explicitEmptyCredentialCannotBecomeDraftActivity() {
        var command = command();
        command.getSignature().setPassword(" ");
        var before = copyExecution();
        assertThrows(ServiceException.class, () -> service.saveChanges(command));
        assertUnchanged(before);
        verifyNoInteractions(kernel, authorization, operations, users);
    }

    @Test
    void legacySelectedSigningTimeIsRejectedBeforeKernelAndFieldWrites() {
        var command = command();
        command.getSignature().setSignatureTimeCommand(new MesProBatchRecordExecutionSignatureTimeCommand()
                .setSelectedSignedAt(RECEIPT_TIME.minusDays(1)).setSelectedTimeZone("Asia/Shanghai")
                .setSelectedTimeReason("backdated signature"));
        var before = copyExecution();
        assertThrows(ServiceException.class, () -> service.saveChanges(command));
        assertUnchanged(before);
        verifyNoInteractions(kernel, authorization, operations);
    }

    @Test
    void changedFieldEvidenceCannotVerifyAsOriginalFormalSignature() {
        service.saveChanges(command());
        storedSignature.setFieldAuditHeadHash("tampered");
        assertEquals("SIGNATURE_MISMATCH", service.verifyChain(EXECUTION_ID).getStatus().name());
    }

    private void assertUnchanged(MesProBatchRecordExecutionDO before) {
        assertEquals(before.getCellValuesJson(), storedExecution.getCellValuesJson());
        assertEquals(before.getCellValuesHash(), storedExecution.getCellValuesHash());
        assertEquals(before.getFieldAuditRevision(), storedExecution.getFieldAuditRevision());
        assertEquals(before.getFieldAuditHeadHash(), storedExecution.getFieldAuditHeadHash());
        assertTrue(batchRows.isEmpty());
        assertTrue(itemRows.isEmpty());
    }

    private MesProBatchRecordExecutionDO copyExecution() {
        return JsonUtils.parseObject(JsonUtils.toJsonString(storedExecution), MesProBatchRecordExecutionDO.class);
    }

    private static MesProBatchRecordExecutionDO draftExecution() {
        String cells = JsonUtils.toJsonString(List.of(Map.of("rowIndex", 1, "columnIndex", 2, "value", "36.6")));
        return MesProBatchRecordExecutionDO.builder().id(EXECUTION_ID).executionCode("BRE-FORMAL-FIELD")
                .workOrderId(1001L).workOrderCode("WO-FORMAL-FIELD").batchCode("BATCH-FORMAL-FIELD")
                .status(0).sheetLayoutJson("{}").metaJson("{}")
                .executionSnapshotJson(JsonUtils.toJsonString(Map.of("fields", List.of(Map.of(
                        "fieldPath", FIELD_PATH, "fieldKey", "temperature", "label", "Temperature",
                        "rowIndex", 1, "columnIndex", 2, "component", "input-number")))))
                .cellValuesJson(cells).cellValuesHash(MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(cells))
                .fieldAuditRevision(0L).fieldAuditHeadHash(MesProBatchRecordExecutionFieldAuditHasher.GENESIS_HEAD_HASH)
                .build();
    }

    private MesProBatchRecordExecutionFieldAuditSaveChangesCommand command() {
        return new MesProBatchRecordExecutionFieldAuditSaveChangesCommand()
                .setExecutionId(EXECUTION_ID).setWorkTaskId(TASK_ID).setIdempotencyKey("formal-field-change-1")
                .setBaseCellValuesHash(storedExecution.getCellValuesHash()).setBaseFieldAuditRevision(0L)
                .setBaseFieldAuditHeadHash(MesProBatchRecordExecutionFieldAuditHasher.GENESIS_HEAD_HASH)
                .setReasonCategory("CORRECTION").setReasonText("operator correction")
                .setSignature(new MesProBatchRecordExecutionFieldAuditSaveChangesCommand.Signature()
                        .setPassword("credential-from-request"))
                .setChanges(List.of(new MesProBatchRecordExecutionFieldAuditChange().setFieldPath(FIELD_PATH)
                        .setFieldKey("temperature").setRowIndex(1).setColumnIndex(2)
                        .setValueType(MesProBatchRecordExecutionFieldAuditValueType.NUMBER)
                        .setNewValueJson(new BigDecimal("37.5")).setNewValueDisplay("37.5")
                        .setExpectedOldValueJson(new BigDecimal("36.6"))
                        .setExpectedOldValueHash(MesProBatchRecordExecutionFieldAuditHasher.hashTypedValue(
                                MesProBatchRecordExecutionFieldAuditValueType.NUMBER, new BigDecimal("36.6")))));
    }

    private static void inject(Object target, Object... fields) {
        for (int index = 0; index < fields.length; index += 2) {
            ReflectionTestUtils.setField(target, (String) fields[index], fields[index + 1]);
        }
    }
}
