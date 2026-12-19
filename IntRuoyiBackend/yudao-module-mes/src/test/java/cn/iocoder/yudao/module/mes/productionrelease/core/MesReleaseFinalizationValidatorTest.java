package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentVersions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionPickListSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MesReleaseFinalizationValidatorTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-22T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void activeOrderRequiresCompletionAndBackfillReceipts() {
        MesReleaseFinalizationCommand command = base(MesReleaseOrigin.ACTIVE_ORDER)
                .setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(10L)
                .setPickListBindingId("pick-binding-1")
                .setCompletionEventId("completion-1")
                .setCompletionBackfillReceiptId("backfill-1")
                .setDualProgressCompleted(false)
                .setThreeBackfillsSucceeded(true);

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, CLOCK));

        assertEquals(MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    @Test
    void activeOrderReleaseAcceptsCompletionEntryType() {
        MesReleaseFinalizationCommand command = activeOrderCommand()
                .setDualProgressCompleted(true)
                .setThreeBackfillsSucceeded(true)
                .setActiveOrderExpectedVersion(3);

        assertDoesNotThrow(() -> MesReleaseFinalizationValidator.validate(
                command, activeOrderEvidence(command), CLOCK));
    }

    private MesReleaseFinalizationCommand missingPickCommand() {
        return activeOrderCommand().setReleaseApplicationId(8L).setWorkTaskId(82L)
                .setApprovalContentPolicyVersion(EdhrReleaseContentVersions.MISSING_PICK_V3)
                .setPickListBindingId(null).setPickListId(null).setPickListSources(List.of())
                .setDualProgressCompleted(true).setThreeBackfillsSucceeded(true).setActiveOrderExpectedVersion(3);
    }

    private MesReleaseFinalizationEvidence missingPickEvidence(MesReleaseFinalizationCommand command) {
        var evidence = activeOrderEvidence(command);
        evidence.getCompletionBackfillReceipt().setPickListId(null).setPickListBindingId(null)
                .setBindingVersion(null).setPickListSources(List.of()).setVerifiedMissingPickList(true);
        return evidence;
    }

    @Test
    void managedReleaseAcceptsVerifiedMissingPickListButStillRequiresCompletedProgress() {
        var command = missingPickCommand();
        var evidence = missingPickEvidence(command);
        assertDoesNotThrow(() -> MesReleaseFinalizationValidator.validate(command, evidence, CLOCK, false));
        command.setDualProgressCompleted(false);
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, evidence, CLOCK, false));
        assertEquals(MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"unverified", "other-policy", "normal-receipt", "application", "task", "order",
            "missing-command-list", "command-binding", "command-id", "command-source", "missing-receipt-list",
            "receipt-id", "receipt-binding", "receipt-version", "receipt-source", "source-hash"})
    void missingPickListNeverWaivesSourceConsistency(String mismatch) {
        var command = missingPickCommand();
        var evidence = missingPickEvidence(command);
        var receipt = evidence.getCompletionBackfillReceipt();
        switch (mismatch) {
            case "unverified" -> receipt.setVerifiedMissingPickList(false);
            case "other-policy" -> command.setApprovalContentPolicyVersion(EdhrReleaseContentVersions.ACTIVE_V2);
            case "normal-receipt" -> {
                evidence.setCompletionBackfillReceipt(activeOrderEvidence(command).getCompletionBackfillReceipt());
                command.setPickListSources(List.of(pickListSource())).setPickListBindingId("1").setPickListId(30L);
            }
            case "application" -> command.setReleaseApplicationId(null);
            case "task" -> command.setWorkTaskId(null);
            case "order" -> command.setWorkOrderId(99L);
            case "missing-command-list" -> command.setPickListSources(null);
            case "command-binding" -> command.setPickListBindingId("1");
            case "command-id" -> command.setPickListId(30L);
            case "command-source" -> command.setPickListSources(List.of(pickListSource()));
            case "missing-receipt-list" -> receipt.setPickListSources(null);
            case "receipt-id" -> receipt.setPickListId(30L);
            case "receipt-binding" -> receipt.setPickListBindingId("1");
            case "receipt-version" -> receipt.setBindingVersion(1);
            case "receipt-source" -> receipt.setPickListSources(List.of(pickListSource()));
            case "source-hash" -> receipt.setSourceSnapshotHash("other");
            default -> throw new AssertionError(mismatch);
        }
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, evidence, CLOCK, false));
        assertEquals(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    @Test
    void activeOrderReleaseRejectsOriginNameAsEntryType() {
        MesReleaseFinalizationCommand command = activeOrderCommand()
                .setEntryType("ACTIVE_ORDER")
                .setDualProgressCompleted(true)
                .setThreeBackfillsSucceeded(true)
                .setActiveOrderExpectedVersion(3);

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, activeOrderEvidence(command), CLOCK));

        assertEquals(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    @Test
    void retiredIndependentOriginsCannotFinalizeWithPreviouslyValidReceipts() {
        for (MesReleaseOrigin origin : List.of(MesReleaseOrigin.MANUAL, MesReleaseOrigin.SCHEDULED, MesReleaseOrigin.PQC_INDEPENDENT)) {
            MesReleaseFinalizationCommand command = base(origin).setIndependentPrerequisiteReceipt(validIndependentReceipt());
            assertThrows(MesReleaseFlowBlockerException.class, () -> MesReleaseFinalizationValidator.validate(command, CLOCK));
            assertThrows(MesReleaseFlowBlockerException.class, () -> MesReleaseFinalizationValidator.validate(command, authoritativeEvidence(command), CLOCK));
        }
    }

    @Test
    void materialGateMustContainExactlyFourOfficialTypes() {
        MesReleaseFinalizationCommand command = activeOrderCommand();
        command.getMaterialGateReceipt().setMaterialTypeKeys(Set.of("INCOMING_INSPECTION_REPORT"));

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, CLOCK));

        assertEquals(MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    @Test
    void materialGateSourceSnapshotMustMatchRequestWhenProvided() {
        MesReleaseFinalizationCommand command = activeOrderCommand()
                .setMaterialGateSourceSnapshotHash("different-gate-source");

        assertThrows(MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, authoritativeEvidence(command), CLOCK));
    }

    @Test
    void entryTypeMustMatchOrigin() {
        MesReleaseFinalizationCommand command = base(MesReleaseOrigin.MANUAL)
                .setIndependentPrerequisiteReceipt(validIndependentReceipt())
                .setEntryType("SCHEDULED");

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> MesReleaseFinalizationValidator.validate(command, CLOCK));

        assertEquals(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    private MesReleaseFinalizationCommand base(MesReleaseOrigin origin) {
        return new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(1L)
                .setBatchExecutionId(20L)
                .setOrigin(origin)
                .setEntryType(origin.name())
                .setSourceRelation("formal-source")
                .setSourceSnapshotHash("source-hash")
                .setIdempotencyKey("release-1")
                .setActorUserId(100L)
                .setWorkTaskId(200L)
                .setExpectedVersion(1)
                .setSignoffEvidenceHash("signoff-hash")
                .setIndependentPrerequisiteReceiptId("independent-1")
                .setMaterialGateReceiptId("gate-1")
                .setMaterialGateReceipt(new MesReleaseMaterialGateReceipt()
                        .setReceiptId("gate-1")
                        .setBatchExecutionId(20L)
                        .setGateStatus(MesReleaseMaterialGateReceipt.STATUS_MATERIALS_READY)
                        .setMaterialTypeKeys(MesReleaseMaterialGateReceipt.REQUIRED_MATERIAL_TYPES)
                        .setManifestHash("gate-hash")
                        .setSourceSnapshotHash("source-hash")
                        .setMaterialVersionSetHash("version-set-hash")
                        .setReceiptHash("gate-receipt-hash")
                        .setIssuedBy(100L)
                        .setAuditEventId("gate-audit")
                        .setVersion(1));
    }

    private MesReleaseFinalizationCommand activeOrderCommand() {
        return base(MesReleaseOrigin.ACTIVE_ORDER)
                .setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(10L)
                .setWorkOrderId(20L)
                .setPickListBindingId("1")
                .setPickListSources(List.of(pickListSource()))
                .setPickListId(30L)
                .setCompletionEventId("completion-1")
                .setCompletionBackfillReceiptId("backfill-1")
                .setIndependentPrerequisiteReceiptId(null);
    }

    private MesReleaseFinalizationEvidence activeOrderEvidence(MesReleaseFinalizationCommand command) {
        return new MesReleaseFinalizationEvidence()
                .setMaterialGateReceipt(command.getMaterialGateReceipt())
                .setCompletionBackfillReceipt(new CompletionBackfillReceipt()
                        .setReceiptId("backfill-1")
                        .setTenantId(1L)
                        .setActiveOrderId(10L)
                        .setWorkOrderId(20L)
                        .setPickListBindingId("1")
                        .setPickListId(30L)
                        .setPickListSources(List.of(pickListSource()))
                        .setSourceSnapshotHash("source-hash")
                        .setBindingVersion(1)
                        .setCompletionVersion(1)
                        .setCompletionTransactionId("completion-tx")
                        .setCompletionEventId("completion-1")
                        .setBatchRecordId(40L)
                        .setProcessInspectionId(50L)
                        .setBatchRecordSourceIds(List.of(40L))
                        .setProcessInspectionSourceIds(List.of(50L))
                        .setHasActualLoss(false)
                        .setLossDecision("NO_LOSS")
                        .setLossReportStatus("NOT_REQUIRED")
                        .setReceiptHash("receipt-hash")
                        .setIdempotencyKey("completion-idempotency")
                        .setAuditEventId("completion-audit")
                        .setStatus(CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                        .setIssuedAt(LocalDateTime.of(2026, 8, 21, 0, 0)));
    }

    private MesReleaseFinalizationEvidence authoritativeEvidence(MesReleaseFinalizationCommand command) {
        return new MesReleaseFinalizationEvidence()
                .setIndependentPrerequisiteReceipt(validIndependentReceipt())
                .setMaterialGateReceipt(command.getMaterialGateReceipt());
    }

    private IndependentBatchPrerequisiteReceipt validIndependentReceipt() {
        return new IndependentBatchPrerequisiteReceipt()
                .setReceiptId("independent-1")
                .setBatchExecutionId(20L)
                .setSourceRelation("formal-source")
                .setSourceSnapshotHash("source-hash")
                .setReceiptHash("receipt-hash")
                .setIssuedBy(100L)
                .setIssuedAt(LocalDateTime.of(2026, 8, 21, 0, 0))
                .setExpiresAt(LocalDateTime.of(2026, 8, 23, 0, 0))
                .setVersion(1);
    }

    private MesBatchExecutionPickListSource pickListSource() {
        return new MesBatchExecutionPickListSource()
                .setPickListBindingId(1L)
                .setPickListId(30L)
                .setBindingVersion(1L)
                .setSourceSnapshotHash("pick-source-hash");
    }
}
