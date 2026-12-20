package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentVersions;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionAuthoritativeContextResolver;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionPickListSource;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionProvisionCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationEvidence;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrVerifiedMaterialGateFact;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrVerifiedMaterialSelection;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesIndependentBatchPrerequisiteReceipt;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceLinkType;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceabilityService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesReleaseAuthoritativeContextPortImplTest {

    @Mock MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Mock MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Mock MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock MesProEdhrBatchExecutionOriginMapper originMapper;
    @Mock MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    @Mock MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    @Mock ObjectProvider<MesReleaseMaterialGateReceiptPort> materialGateReceiptPort;
    @Mock MesReleaseMaterialGateReceiptPort materialGatePort;
    @Mock MesProEdhrBatchTraceabilityService traceabilityService;


    @Mock cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper approvalTasks;
    @Mock cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrReleaseMaterialSelectionRegistry selections;
    private MesReleaseAuthoritativeContextPortImpl port() {
        var port=new MesReleaseAuthoritativeContextPortImpl(releaseTransactionMapper,batchExecutionMapper,
            applicationMapper,originMapper,activeOrderMapper,backfillMapper,pickListBindingMapper,
            completionReceiptPort,materialGateReceiptPort,traceabilityService);
        org.springframework.test.util.ReflectionTestUtils.setField(port,"approvalTasks",approvalTasks);
        org.springframework.test.util.ReflectionTestUtils.setField(port,"materialSelections",selections);
        org.mockito.Mockito.lenient().when(approvalTasks.selectById(50L)).thenReturn(
            new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO().setId(50L));
        org.mockito.Mockito.lenient().when(selections.requireCurrentVerified(org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyBoolean()))
            .thenAnswer(call -> {
                var origin=originMapper.selectListByBatchExecutionId(20L).get(0);
                return materialSelection(origin.getActiveOrderId() == null ? "independent-gate" : "active-gate");
            });
        return port;
    }

    private MesEdhrVerifiedMaterialSelection materialSelection(String gateId) {
        var gate = completeGate(gateId, 20L, "source-snapshot");
        var proof = new MesEdhrSourceCreationEvidence(
                "MATERIAL_GATE_V1", 12L, gate.getReceiptId(), "1", "b".repeat(64), 13L, "c".repeat(64));
        return new MesEdhrVerifiedMaterialSelection("MANAGED", 10L, 50L, "precheck",
                new MesEdhrVerifiedMaterialGateFact(gate, proof), null);
    }

    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesEdhrVerifiedCompletionReceiptFact verifiedCompletion(MesFlow6CompletionBackfillReceipt receipt) {
        return new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesEdhrVerifiedCompletionReceiptFact(receipt,
            new MesEdhrSourceCreationEvidence(
                "COMPLETION_MAIN_V1",900L,"900","1",receipt.getReceiptHash(),13L,"c".repeat(64)),receipt.getCompletionTransactionId());
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void independentEntryIsRejectedBeforeReceiptOrMaterialLoading() {
        TenantContextHolder.setTenantId(1L);
        MesProEdhrReleaseTransactionDO transaction = new MesProEdhrReleaseTransactionDO()
                .setId(10L).setBatchExecutionId(20L).setReleaseStatus("PENDING_APPROVAL").setVersion(3);
        MesProcessPoolActiveOrderReleaseApplicationDO application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(30L).setBatchExecutionId(20L).setReleaseTransactionId(10L)
                .setWorkOrderId(40L).setReleaseApprovalWorkTaskId(50L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setId(20L).setStatus(20).setProvisioningStatus("BATCH_READY");
        MesProEdhrBatchExecutionOriginDO origin = new MesProEdhrBatchExecutionOriginDO()
                .setId(60L).setBatchExecutionId(20L).setEntryType("MANUAL")
                .setWorkOrderId(40L).setSourceSnapshotHash("source-snapshot")
                .setSourceCredentialHash("independent-hash");
        MesProEdhrBatchTraceSourcePrecheckRespVO source = new MesProEdhrBatchTraceSourcePrecheckRespVO()
                .setBatchExecutionId(20L).setOriginLinkId(61L).setTraceLinkHash("trace-hash")
                .setSourceSnapshotHash("source-snapshot").setRelationStatus("CAPTURED");
        when(releaseTransactionMapper.selectById(10L)).thenReturn(transaction);
        when(applicationMapper.selectListByReleaseTransactionId(10L)).thenReturn(List.of(application));
        when(batchExecutionMapper.selectById(20L)).thenReturn(batch);
        when(originMapper.selectListByBatchExecutionId(20L)).thenReturn(List.of(origin));
        MesReleaseFinalizationCommand command = new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(10L).setReleaseApplicationId(30L).setBatchExecutionId(20L)
                .setWorkTaskId(50L).setOrigin(MesReleaseOrigin.MANUAL).setEntryType("MANUAL")
                .setIndependentPrerequisiteReceiptId("independent-1")
                .setMaterialGateReceiptId("independent-gate").setActorUserId(100L)
                .setExpectedVersion(3).setIdempotencyKey("release-idem").setSignoffEvidenceHash("signoff");

        assertThrows(MesReleaseFlowBlockerException.class, () -> port().require(command));
        org.mockito.Mockito.verifyNoInteractions(completionReceiptPort, materialGateReceiptPort, traceabilityService);

    }

    @Test
    void activeOrderEntryHydratesTheFormalCompletionEntryType() {
        TenantContextHolder.setTenantId(1L);
        MesProEdhrReleaseTransactionDO transaction = new MesProEdhrReleaseTransactionDO()
                .setId(10L).setBatchExecutionId(20L).setReleaseStatus("PENDING_APPROVAL").setVersion(3);
        MesProcessPoolActiveOrderReleaseApplicationDO application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(30L).setBatchExecutionId(20L).setReleaseTransactionId(10L)
                .setActiveOrderId(70L).setWorkOrderId(40L).setReleaseApprovalWorkTaskId(50L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setId(20L).setStatus(20).setProvisioningStatus("BATCH_READY");
        MesProEdhrBatchExecutionOriginDO origin = new MesProEdhrBatchExecutionOriginDO()
                .setId(60L).setBatchExecutionId(20L).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(70L).setWorkOrderId(40L).setSourceSnapshotHash("source-snapshot")
                .setCompletionBackfillReceiptId(900L).setCompletionVersion(1)
                .setPickListBindingId(55L).setPickListId(66L).setPickListBindingVersion(1)
                .setHasActualLoss(false);
        MesProEdhrBatchTraceSourcePrecheckRespVO source = new MesProEdhrBatchTraceSourcePrecheckRespVO()
                .setBatchExecutionId(20L).setOriginLinkId(61L).setTraceLinkHash("trace-hash")
                .setSourceSnapshotHash("source-snapshot").setRelationStatus("CAPTURED");
        MesReleaseMaterialGateReceipt gate = completeGate("active-gate", 20L, "source-snapshot");
        MesFlow6CompletionBackfillReceipt completionReceipt = activeCompletionReceipt().setFormalSourceSnapshotJson("""
                {"activeOrderBinding":{"tenantId":1,"id":70,"workOrderId":40},
                 "workOrderBinding":{"id":40,"productId":901},
                 "finishedOutput":{"snapshotId":100,"productId":901,"wholeOrderRework":false,"quantity":9.123456}}
                """);

        when(releaseTransactionMapper.selectById(10L)).thenReturn(transaction);
        when(applicationMapper.selectListByReleaseTransactionId(10L)).thenReturn(List.of(application));
        when(batchExecutionMapper.selectById(20L)).thenReturn(batch);
        when(originMapper.selectListByBatchExecutionId(20L)).thenReturn(List.of(origin));
        when(traceabilityService.resolveSourcePrecheck(org.mockito.ArgumentMatchers.any())).thenReturn(source);
        when(materialGateReceiptPort.orderedStream()).thenReturn(Stream.of(materialGatePort));
        when(materialGatePort.getVerifiedByReceiptId(1L,20L,"active-gate","source-snapshot")).thenReturn(gate);
        when(activeOrderMapper.selectById(70L)).thenReturn(new MesProcessPoolActiveOrderDO().setId(70L).setVersion(3));
        when(completionReceiptPort.requireVerifiedByReceiptId(900L, 1L)).thenReturn(verifiedCompletion(completionReceipt));
        when(backfillMapper.selectListByActiveOrderIdForUpdate(70L)).thenReturn(List.of(
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD).setId(completionReceipt.getBatchRecordId()),
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION).setId(completionReceipt.getProcessInspectionId())));
        when(pickListBindingMapper.selectListByActiveOrderId(70L))
                .thenReturn(List.of(binding(70L, 40L, 55L, 66L, "pick-source")));
        when(traceabilityService.getTraceability(20L)).thenReturn(traceability(20L, 60L,
                binding(70L, 40L, 55L, 66L, "pick-source")));

        MesReleaseFinalizationCommand command = new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(10L).setReleaseApplicationId(30L).setBatchExecutionId(20L)
                .setWorkTaskId(50L);

        MesReleaseFinalizationEvidence evidence = port().require(command);

        assertSame(gate, evidence.getMaterialGateReceipt());
        assertEquals(100L, evidence.getFinishedOutput().snapshotId());
        assertEquals(new java.math.BigDecimal("9.123456"), evidence.getFinishedOutput().quantity());
        assertEquals(MesReleaseOrigin.ACTIVE_ORDER, command.getOrigin());
        assertEquals("ACTIVE_ORDER_COMPLETION", command.getEntryType());
        assertEquals("900", evidence.getCompletionBackfillReceipt().getReceiptId());
        assertEquals(70L, command.getActiveOrderId());
        assertEquals(1, command.getPickListSources().size());
    }

    @Test
    void activeOrderFormalFactsUseProvisioningReadinessWhenLegacyBatchStatusIsCreated() {
        var binding = binding(70L, 40L, 55L, 66L, "pick-source");
        var receipt = activeCompletionReceipt().setPickListSources(List.of(new MesBatchExecutionPickListSource()
                .setPickListBindingId(55L).setPickListId(66L).setBindingVersion(1L).setSourceSnapshotHash("pick-source")));
        var context = managedContext(receipt, List.of(binding), traceability(20L, 60L, binding));
        context.origin().setPickListBindingId(55L).setPickListId(66L).setPickListBindingVersion(1);
        var command = context.command();
        var actualPort = context.port();
        assertThrows(MesReleaseFlowBlockerException.class, () -> actualPort.require(command));
        command.setMaterialGateRequired(false).setApprovalContentPolicyVersion(EdhrReleaseContentVersions.MISSING_PICK_V3);
        assertThrows(MesReleaseFlowBlockerException.class, () -> actualPort.require(command));
        command.setApprovalContentPolicyVersion(EdhrReleaseContentVersions.ACTIVE_V2);
        MesReleaseFinalizationEvidence evidence = actualPort.require(command);

        assertNull(evidence.getMaterialGateReceipt());
        assertFalse(evidence.getCompletionBackfillReceipt().isVerifiedMissingPickList());
        assertEquals(receipt.getPickListSources(), command.getPickListSources());
        org.mockito.Mockito.verifyNoInteractions(materialGateReceiptPort,materialGatePort);
        assertEquals(70L, command.getActiveOrderId());
    }

    @Test
    void noProductionDoesNotTurnPickIdsIntoProductionOrPendingIntoZero() {
        var binding = binding(70L, 40L, 55L, 66L, "pick-source");
        var receipt = MesPendingReleaseFixture.pending(activeCompletionReceipt()).setBatchRecordSourceIdsJson("[55]")
                .setPickListSources(List.of(new MesBatchExecutionPickListSource().setPickListBindingId(55L)
                        .setPickListId(66L).setBindingVersion(1L).setSourceSnapshotHash("pick-source")));
        var context = managedContext(receipt, List.of(binding), traceability(20L, 60L, binding));
        context.origin().setHasActualLoss(null).setPickListBindingId(55L).setPickListId(66L).setPickListBindingVersion(1);
        var command = context.command().setMaterialGateRequired(false).setApprovalContentPolicyVersion(EdhrReleaseContentVersions.ACTIVE_V2)
                .setActorUserId(9L).setIdempotencyKey("approval").setSignoffEvidenceHash("signed").setSignatureId(19L)
                .setSignedDossierManifestJson("{\"revision\":\"1\"}");
        var evidence = context.port().require(command);
        var completion = evidence.getCompletionBackfillReceipt();
        assertTrue(completion.isSuccessfulFor(70L, "source-snapshot"));
        assertFalse(command.getDualProgressCompleted());
        assertFalse(command.getThreeBackfillsSucceeded());
        assertEquals("PENDING", completion.getLossDecision());
        assertNull(completion.getHasActualLoss());
        assertNull(completion.getLossQuantity());
        assertNull(completion.getLossRecordId());
        assertNull(evidence.getFinishedOutput());
        assertEquals("13", completion.getAuditEventId());
        assertEquals("13", command.getCompletionEventId());
        assertEquals("completion-event", completion.getIdempotencyKey());
        assertEquals(List.of(), completion.getProcessInspectionSourceIds());
        MesReleaseFinalizationValidator.validate(command, evidence, java.time.Clock.systemUTC(), false);
        command.setSignatureId(null);
        assertThrows(MesReleaseFlowBlockerException.class, () ->
                MesReleaseFinalizationValidator.validate(command, evidence, java.time.Clock.systemUTC(), false));
        command.setSignatureId(19L).setThreeBackfillsSucceeded(true);
        assertThrows(MesReleaseFlowBlockerException.class, () ->
                MesReleaseFinalizationValidator.validate(command, evidence, java.time.Clock.systemUTC(), false));
        completion.setLossQuantity("0");
        assertFalse(completion.isSuccessfulFor(70L, "source-snapshot"));
    }

    @Test
    void eachEmptySourceNeedsItsOwnFrozenConfirmation() {
        var receipt = MesPendingReleaseFixture.pending(activeCompletionReceipt());
        assertTrue(MesReleaseCompletionSources.read(receipt).pendingLoss());
        for (String code : List.of("PQC_INCOMPLETE", "PRODUCTION_INCOMPLETE", "LOSS_SOURCE_NOT_FORMED", "confirmIncompleteProgress")) {
            receipt.setFormalSourceSnapshotJson(MesPendingReleaseFixture.SNAPSHOT.replace(code, "OTHER"));
            assertThrows(IllegalArgumentException.class, () -> MesReleaseCompletionSources.read(receipt), code);
        }
        MesPendingReleaseFixture.pending(receipt).setProcessInspectionSourceIdsJson(null);
        assertThrows(IllegalArgumentException.class, () -> MesReleaseCompletionSources.read(receipt));
        MesPendingReleaseFixture.pending(receipt).setBatchRecordSourceIdsJson("[0]");
        assertThrows(IllegalArgumentException.class, () -> MesReleaseCompletionSources.read(receipt));
        MesPendingReleaseFixture.pending(receipt).setLossRecordId(1L);
        assertThrows(IllegalArgumentException.class, () -> MesReleaseCompletionSources.read(receipt));
    }

    private record ManagedContext(MesReleaseAuthoritativeContextPortImpl port, MesReleaseFinalizationCommand command,
                                  MesProEdhrBatchExecutionOriginDO origin, MesFlow6CompletionBackfillReceipt receipt,
                                  MesProEdhrBatchTraceabilityRespVO trace) {
        MesProEdhrBatchTraceabilityRespVO.TraceLink link(String type) {
            return trace.getTraceLinks().stream().filter(link -> type.equals(link.getLinkType())).findFirst().orElseThrow();
        }
    }

    private ManagedContext managedContext(MesFlow6CompletionBackfillReceipt completionReceipt,
                                          List<MesProcessPoolActiveOrderPickListBindingDO> bindings,
                                          MesProEdhrBatchTraceabilityRespVO trace) {
        TenantContextHolder.setTenantId(1L);
        MesProEdhrReleaseTransactionDO transaction = new MesProEdhrReleaseTransactionDO()
                .setId(10L).setBatchExecutionId(20L).setReleaseStatus("PENDING_APPROVAL").setVersion(3);
        MesProcessPoolActiveOrderReleaseApplicationDO application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(30L).setBatchExecutionId(20L).setReleaseTransactionId(10L)
                .setActiveOrderId(70L).setWorkOrderId(40L).setReleaseApprovalWorkTaskId(50L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setId(20L).setStatus(0).setProvisioningStatus("BATCH_READY");
        MesProEdhrBatchExecutionOriginDO origin = new MesProEdhrBatchExecutionOriginDO()
                .setId(60L).setBatchExecutionId(20L).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(70L).setWorkOrderId(40L).setSourceSnapshotHash("source-snapshot")
                .setCompletionBackfillReceiptId(900L).setCompletionVersion(1)
                .setCompletionBackfillReceiptHash(completionReceipt.getReceiptHash())
                .setCompletionTransactionId(completionReceipt.getRequestIdempotencyKey())
                .setHasActualLoss(false);
        MesProEdhrBatchTraceSourcePrecheckRespVO source = new MesProEdhrBatchTraceSourcePrecheckRespVO()
                .setBatchExecutionId(20L).setOriginLinkId(61L).setTraceLinkHash("trace-hash")
                .setSourceSnapshotHash("source-snapshot").setRelationStatus("BOUND");

        when(releaseTransactionMapper.selectById(10L)).thenReturn(transaction);
        when(applicationMapper.selectListByReleaseTransactionId(10L)).thenReturn(List.of(application));
        when(batchExecutionMapper.selectById(20L)).thenReturn(batch);
        when(originMapper.selectListByBatchExecutionId(20L)).thenReturn(List.of(origin));
        when(traceabilityService.resolveSourcePrecheck(org.mockito.ArgumentMatchers.any())).thenReturn(source);
        when(activeOrderMapper.selectById(70L)).thenReturn(new MesProcessPoolActiveOrderDO().setId(70L).setVersion(3));
        when(completionReceiptPort.requireVerifiedByReceiptId(900L, 1L)).thenReturn(verifiedCompletion(completionReceipt));
        when(backfillMapper.selectListByActiveOrderIdForUpdate(70L)).thenReturn(List.of(
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD).setId(completionReceipt.getBatchRecordId()),
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION).setId(completionReceipt.getProcessInspectionId())));
        when(pickListBindingMapper.selectListByActiveOrderId(70L)).thenReturn(bindings);
        when(traceabilityService.getTraceability(20L)).thenReturn(trace);

        MesReleaseFinalizationCommand command = new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(10L).setReleaseApplicationId(30L).setBatchExecutionId(20L)
                .setWorkTaskId(50L);

        var actualPort=port();
        var fact=new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrVerifiedActiveOrderReleaseFact(
            30L,20L,"ACTIVE_ORDER_FACTS:"+"a".repeat(64),"source-snapshot",verifiedCompletion(completionReceipt).creation(),14L,"b".repeat(64),15L);
        when(selections.requireCurrentVerified(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(
            new MesEdhrVerifiedMaterialSelection("MANAGED_ACTIVE_ORDER",10L,50L,"p",null,fact));
        return new ManagedContext(actualPort, command, origin, completionReceipt, trace);
    }

    private static final String MISSING_EXCEPTION = """
            "orderExceptions":[{"code":"PICK_LIST_MISSING","message":"未关联领料单"}]
            """;

    private ManagedContext missingPickListContext() {
        var receipt = activeCompletionReceipt().setReceiptHash("b".repeat(64)).setPickListSources(List.of())
                .setCompletionTransactionId("DEVELOPMENT_DISABLED:COMPLETION:900").setSourceVersion("1")
                .setLossQuantity(java.math.BigDecimal.ZERO).setZeroLossConfirmationSnapshot("{}")
                .setFormalSourceSnapshotJson("{\"pickListBindings\":[],\"pickListBindingItems\":{}," + MISSING_EXCEPTION + "}");
        var trace = new MesProEdhrBatchTraceabilityRespVO().setBatchExecutionId(20L);
        var context = managedContext(receipt, List.of(), trace);
        // Use the real Flow-6 conversion: the open request carries the audit transaction, not the batch key.
        when(completionReceiptPort.getByReceiptId(900L, 1L)).thenReturn(receipt);
        var provision = new MesBatchExecutionAuthoritativeContextResolver(completionReceiptPort, pickListBindingMapper)
                .resolve(new MesBatchExecutionProvisionCommand().setEntryType("ACTIVE_ORDER_COMPLETION")
                        .setSourceCredentialId("900").setCompletionTransactionId(receipt.getCompletionTransactionId()), 1L)
                .getProvisionCommand();
        var origin = new MesProEdhrBatchTraceabilityRespVO.Origin().setId(60L).setBatchExecutionId(20L)
                .setEntryType("ACTIVE_ORDER_COMPLETION").setActiveOrderId(70L).setWorkOrderId(40L)
                .setCompletionBackfillReceiptId(900L).setCompletionBackfillReceiptHash(receipt.getReceiptHash())
                .setCompletionVersion(1).setCompletionTransactionId(provision.getCompletionTransactionId())
                .setSourceSnapshotHash("source-snapshot").setRelationStatus("CAPTURED")
                .setRelationReason(MesOrderException.PICK_LIST_MISSING);
        trace.setOrigins(List.of(origin)).setTraceLinks(provision.getSourceEvidence().stream()
                .map(item -> traceLink(20L, 60L, item.getSourceType(), Long.valueOf(item.getSourceObjectId()),
                        item.getSourceSnapshotHash()).setRelationStatus(item.getRelationStatus()).setSnapshotJson(item.getSnapshotJson()))
                .toList());
        context.origin().setCompletionTransactionId(provision.getCompletionTransactionId())
                .setRelationStatus("CAPTURED").setRelationReason(MesOrderException.PICK_LIST_MISSING);
        context.command().setMaterialGateRequired(false).setApprovalContentPolicyVersion(EdhrReleaseContentVersions.MISSING_PICK_V3);
        return context;
    }

    @Test
    void v3HydratesExplicitEmptySourcesFromVerifiedCompletionAndMatchingTraceOnly() {
        var context = missingPickListContext();
        var completion = context.port().require(context.command()).getCompletionBackfillReceipt();

        assertEquals("DEVELOPMENT_DISABLED:COMPLETION:900", context.receipt().getCompletionTransactionId());
        assertEquals(context.receipt().getRequestIdempotencyKey(), completion.getCompletionTransactionId());
        var receiptLink = context.link(MesProEdhrBatchTraceLinkType.COMPLETION_BACKFILL_RECEIPT);
        assertEquals(context.receipt().getReceiptHash(), receiptLink.getSnapshotHash());
        assertTrue(completion.isVerifiedMissingPickList());
        assertTrue(completion.isSuccessfulFor(70L, "source-snapshot"));
        assertEquals(List.of(), completion.getPickListSources());
        assertEquals(List.of(), context.command().getPickListSources());
        assertNull(completion.getPickListBindingId());
        assertNull(completion.getPickListId());
        assertNull(completion.getBindingVersion());
        org.mockito.Mockito.verifyNoInteractions(materialGateReceiptPort, materialGatePort);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {EdhrReleaseContentVersions.ACTIVE_V2, "approval-content-v1", "unknown"})
    void missingPickListRequiresV3EvenWhenCommandSuppliesAnEmptyList(String policy) {
        var context = missingPickListContext();
        context.command().setApprovalContentPolicyVersion(policy).setPickListSources(List.of());
        assertThrows(MesReleaseFlowBlockerException.class, () -> context.port().require(context.command()));
    }

    @Test
    void v3RequiresTheManagedActiveOrderAssignmentEvenWhenAnApplicationExists() {
        var context = missingPickListContext();
        when(selections.requireCurrentVerified(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(materialSelection("active-gate"));
        assertThrows(MesReleaseFlowBlockerException.class, () -> context.port().require(context.command()));
    }

    @Test
    void v3RejectsMissingBindingQueryResultAndAnyCurrentBinding() {
        var context = missingPickListContext();
        when(pickListBindingMapper.selectListByActiveOrderId(70L)).thenReturn(null)
                .thenReturn(List.of(binding(70L, 40L, 55L, 66L, "pick-source")));
        assertThrows(MesReleaseFlowBlockerException.class, () -> context.port().require(context.command()));
        assertThrows(MesReleaseFlowBlockerException.class, () -> context.port().require(context.command()));
    }

    @ParameterizedTest(name = "V3 rejects {0}")
    @MethodSource("missingPickListConflicts")
    void v3RejectsConflictingOrIncompleteEvidence(String name, Consumer<ManagedContext> change) {
        var context = missingPickListContext();
        change.accept(context);
        assertThrows(MesReleaseFlowBlockerException.class, () -> context.port().require(context.command()), name);
    }

    private static Arguments conflict(String name, Consumer<ManagedContext> change) {
        return Arguments.of(name, change);
    }

    private static Stream<Arguments> missingPickListConflicts() {
        return Stream.of(
                conflict("omitted sources", c -> c.receipt().setPickListSources(null)),
                conflict("nonempty sources", c -> c.receipt().setPickListSources(List.of(new MesBatchExecutionPickListSource()))),
                conflict("absent exception", c -> c.receipt().setFormalSourceSnapshotJson(
                        "{\"pickListBindings\":[],\"pickListBindingItems\":{}}")),
                conflict("absent frozen bindings", c -> c.receipt().setFormalSourceSnapshotJson(
                        "{\"pickListBindingItems\":{}," + MISSING_EXCEPTION + "}")),
                conflict("nonempty frozen items", c -> c.receipt().setFormalSourceSnapshotJson(
                        "{\"pickListBindings\":[],\"pickListBindingItems\":{\"55\":[]}," + MISSING_EXCEPTION + "}")),
                conflict("invalid JSON", c -> c.receipt().setFormalSourceSnapshotJson("{")),
                conflict("wrong receipt", c -> c.receipt().setReceiptId(901L)),
                conflict("audit transaction used as origin key", c -> c.origin().setCompletionTransactionId(c.receipt().getCompletionTransactionId())),
                conflict("wrong audit transaction", c -> c.receipt().setCompletionTransactionId("different")),
                conflict("wrong receipt hash", c -> c.origin().setCompletionBackfillReceiptHash("different")),
                conflict("receipt binding", c -> c.receipt().setPickListBindingId(55L)),
                conflict("receipt list", c -> c.receipt().setPickListId(66L)),
                conflict("receipt relation", c -> c.receipt().setBatchPickListRelationId(55L)),
                conflict("receipt version", c -> c.receipt().setBindingVersion(1L)),
                conflict("header hash", c -> c.receipt().setPickListHeaderSnapshotHash("header")),
                conflict("line hash", c -> c.receipt().setPickListLineSnapshotHash("line")),
                conflict("origin binding", c -> c.origin().setPickListBindingVersion(1)),
                conflict("origin reason missing", c -> c.origin().setRelationReason(null)),
                conflict("trace origin mismatch", c -> c.trace().getOrigins().get(0).setRelationReason(null)),
                conflict("trace list", c -> c.trace().getOrigins().get(0).setPickListId(66L)),
                conflict("foreign link", c -> c.link(MesProEdhrBatchTraceLinkType.ACTIVE_ORDER).setOriginId(61L)),
                conflict("trace exception missing", c -> c.link(MesProEdhrBatchTraceLinkType.ACTIVE_ORDER).setSnapshotJson("{}")),
                conflict("different exception", c -> {
                    var active = c.link(MesProEdhrBatchTraceLinkType.ACTIVE_ORDER);
                    active.setSnapshotJson(active.getSnapshotJson().replace("未关联领料单", "不同说明"));
                }),
                conflict("wrong traced receipt", c -> c.trace().getOrigins().get(0).setCompletionBackfillReceiptHash("other")),
                conflict("material link", c -> c.trace().setTraceLinks(Stream.concat(c.trace().getTraceLinks().stream(),
                        Stream.of(new MesProEdhrBatchTraceabilityRespVO.TraceLink().setOriginId(60L).setBatchExecutionId(20L)
                                .setLinkType(MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE))).toList())),
                conflict("request list", c -> c.command().setPickListId(66L)),
                conflict("request sources", c -> c.command().setPickListSources(List.of(new MesBatchExecutionPickListSource()))));
    }

    @Test
    void activeOrderEntryUsesMaterializedBackfillIdsWhenReceiptCarriesMultipleSourceIds() {
        TenantContextHolder.setTenantId(1L);
        MesProEdhrReleaseTransactionDO transaction = new MesProEdhrReleaseTransactionDO()
                .setId(10L).setBatchExecutionId(20L).setReleaseStatus("PENDING_APPROVAL").setVersion(3);
        MesProcessPoolActiveOrderReleaseApplicationDO application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(30L).setBatchExecutionId(20L).setReleaseTransactionId(10L)
                .setActiveOrderId(70L).setWorkOrderId(40L).setReleaseApprovalWorkTaskId(50L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setId(20L).setStatus(20).setProvisioningStatus("BATCH_READY");
        MesProEdhrBatchExecutionOriginDO origin = new MesProEdhrBatchExecutionOriginDO()
                .setId(60L).setBatchExecutionId(20L).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(70L).setWorkOrderId(40L).setSourceSnapshotHash("source-snapshot")
                .setCompletionBackfillReceiptId(900L).setCompletionVersion(1)
                .setPickListBindingId(55L).setPickListId(66L).setPickListBindingVersion(1)
                .setHasActualLoss(false);
        MesProEdhrBatchTraceSourcePrecheckRespVO source = new MesProEdhrBatchTraceSourcePrecheckRespVO()
                .setBatchExecutionId(20L).setOriginLinkId(61L).setTraceLinkHash("trace-hash")
                .setSourceSnapshotHash("source-snapshot").setRelationStatus("CAPTURED");
        MesReleaseMaterialGateReceipt gate = completeGate("active-gate", 20L, "source-snapshot");
        MesFlow6CompletionBackfillReceipt completionReceipt = activeCompletionReceipt()
                .setBatchRecordId(140L)
                .setProcessInspectionId(150L)
                .setBatchRecordSourceIdsJson("[40,41,55,56,57,58]")
                .setProcessInspectionSourceIdsJson("[50,51]");

        when(releaseTransactionMapper.selectById(10L)).thenReturn(transaction);
        when(applicationMapper.selectListByReleaseTransactionId(10L)).thenReturn(List.of(application));
        when(batchExecutionMapper.selectById(20L)).thenReturn(batch);
        when(originMapper.selectListByBatchExecutionId(20L)).thenReturn(List.of(origin));
        when(traceabilityService.resolveSourcePrecheck(org.mockito.ArgumentMatchers.any())).thenReturn(source);
        when(materialGateReceiptPort.orderedStream()).thenReturn(Stream.of(materialGatePort));
        when(materialGatePort.getVerifiedByReceiptId(1L,20L,"active-gate","source-snapshot")).thenReturn(gate);
        when(activeOrderMapper.selectById(70L)).thenReturn(new MesProcessPoolActiveOrderDO().setId(70L).setVersion(3));
        when(completionReceiptPort.requireVerifiedByReceiptId(900L, 1L)).thenReturn(verifiedCompletion(completionReceipt));
        when(backfillMapper.selectListByActiveOrderIdForUpdate(70L)).thenReturn(List.of(
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD).setId(completionReceipt.getBatchRecordId()),
                backfill(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION).setId(completionReceipt.getProcessInspectionId())));
        when(pickListBindingMapper.selectListByActiveOrderId(70L))
                .thenReturn(List.of(binding(70L, 40L, 55L, 66L, "pick-source")));
        when(traceabilityService.getTraceability(20L)).thenReturn(traceability(20L, 60L,
                binding(70L, 40L, 55L, 66L, "pick-source")));

        MesReleaseFinalizationCommand command = new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(10L).setReleaseApplicationId(30L).setBatchExecutionId(20L)
                .setWorkTaskId(50L).setOrigin(MesReleaseOrigin.ACTIVE_ORDER);

        MesReleaseFinalizationEvidence evidence = port().require(command);

        assertEquals(140L, evidence.getCompletionBackfillReceipt().getBatchRecordId());
        assertEquals(150L, evidence.getCompletionBackfillReceipt().getProcessInspectionId());
        assertEquals(List.of(40L, 41L, 55L, 56L, 57L, 58L),
                evidence.getCompletionBackfillReceipt().getBatchRecordSourceIds());
        assertEquals(List.of(50L, 51L),
                evidence.getCompletionBackfillReceipt().getProcessInspectionSourceIds());
    }

    @Test
    void missingPersistedMaterialReceiptBlocksInsteadOfUsingRequestPayload() {
        TenantContextHolder.setTenantId(1L);
        when(releaseTransactionMapper.selectById(10L)).thenReturn(new MesProEdhrReleaseTransactionDO()
                .setId(10L).setBatchExecutionId(20L).setReleaseStatus("PENDING_APPROVAL").setVersion(1));
        when(applicationMapper.selectListByReleaseTransactionId(10L)).thenReturn(List.of(
                new MesProcessPoolActiveOrderReleaseApplicationDO().setId(30L).setBatchExecutionId(20L)
                        .setReleaseTransactionId(10L).setReleaseApprovalWorkTaskId(50L)
                        .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING)));
        when(batchExecutionMapper.selectById(20L)).thenReturn(new MesProEdhrBatchExecutionDO().setId(20L).setStatus(20)
                .setProvisioningStatus("BATCH_READY"));
        when(originMapper.selectListByBatchExecutionId(20L)).thenReturn(List.of(
                new MesProEdhrBatchExecutionOriginDO().setId(60L).setBatchExecutionId(20L)
                        .setEntryType("ACTIVE_ORDER_COMPLETION").setWorkOrderId(40L).setSourceSnapshotHash("source-snapshot")
                        .setSourceCredentialHash("independent-hash")));
        when(traceabilityService.resolveSourcePrecheck(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new MesProEdhrBatchTraceSourcePrecheckRespVO().setBatchExecutionId(20L)
                        .setOriginLinkId(61L).setTraceLinkHash("trace-hash")
                        .setSourceSnapshotHash("source-snapshot").setRelationStatus("CAPTURED"));

        MesReleaseFinalizationCommand command = new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(10L).setReleaseApplicationId(30L).setBatchExecutionId(20L)
                .setWorkTaskId(50L).setOrigin(MesReleaseOrigin.ACTIVE_ORDER).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setIndependentPrerequisiteReceiptId("independent-1").setMaterialGateReceiptId("client-fake")
                .setMaterialGateReceipt(completeGate("client-fake", 20L, "source-snapshot"));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class, () ->
                port().require(command));

        assertEquals(MesReleaseFlowBlockerType.AUTHORITATIVE_RECEIPT_CONTEXT_REQUIRED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    private MesReleaseMaterialGateReceipt completeGate(String id, Long batchId, String sourceHash) {
        return new MesReleaseMaterialGateReceipt().setReceiptId(id).setBatchExecutionId(batchId)
                .setGateStatus(MesReleaseMaterialGateReceipt.STATUS_MATERIALS_READY)
                .setMaterialTypeKeys(MesReleaseMaterialGateReceipt.REQUIRED_MATERIAL_TYPES)
                .setManifestHash("manifest").setSourceSnapshotHash(sourceHash)
                .setMaterialVersionSetHash("version-set").setReceiptHash("gate-hash")
                .setIssuedBy(100L).setAuditEventId("gate-audit").setVersion(1);
    }

    private MesFlow6CompletionBackfillReceipt activeCompletionReceipt() {
        return new MesFlow6CompletionBackfillReceipt()
                .setReceiptId(900L)
                .setTenantId(1L)
                .setActiveOrderId(70L)
                .setWorkOrderId(40L)
                .setBatchCode("B-20")
                .setRouteId(41L)
                .setRouteVersionId(42L)
                .setRequestIdempotencyKey("completion-event")
                .setCompletionEventId("13").setAuditEventId("13").setFormalSourceSnapshotJson("{}")
                .setCompletionTransactionId("completion-tx")
                .setCreatedAt(LocalDateTime.now().minusMinutes(1))
                .setSourceSnapshotHash("source-snapshot")
                .setCompletionVersion(1)
                .setStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setBatchRecordStatus("SUCCESS")
                .setProcessInspectionStatus("SUCCESS")
                .setBatchRecordId(40L)
                .setProcessInspectionId(50L)
                .setBatchRecordSourceIdsJson("[40]")
                .setProcessInspectionSourceIdsJson("[50]")
                .setHasActualLoss(false)
                .setLossReportStatus("NOT_REQUIRED")
                .setReceiptHash("completion-receipt")
                .setPayloadHash("completion-payload");
    }

    private MesProcessPoolActiveOrderPickListBindingDO binding(Long activeOrderId, Long workOrderId,
                                                               Long bindingId, Long pickListId,
                                                               String sourceSnapshotHash) {
        MesProcessPoolActiveOrderPickListBindingDO binding = new MesProcessPoolActiveOrderPickListBindingDO()
                .setId(bindingId).setActiveOrderId(activeOrderId).setWorkOrderId(workOrderId)
                .setPickListId(pickListId).setBindingVersion(1)
                .setBindingStatus("BOUND").setSourceSnapshotHash(sourceSnapshotHash);
        binding.setTenantId(1L);
        return binding;
    }

    private MesProEdhrBatchTraceabilityRespVO traceability(
            Long batchExecutionId, Long originId, MesProcessPoolActiveOrderPickListBindingDO... bindings) {
        List<MesProEdhrBatchTraceabilityRespVO.TraceLink> links = java.util.Arrays.stream(bindings)
                .flatMap(binding -> Stream.of(
                        traceLink(batchExecutionId, originId, MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE,
                                binding.getPickListId(), binding.getSourceSnapshotHash()),
                        traceLink(batchExecutionId, originId, MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE,
                                binding.getId(), binding.getSourceSnapshotHash())))
                .toList();
        return new MesProEdhrBatchTraceabilityRespVO()
                .setBatchExecutionId(batchExecutionId)
                .setTraceLinks(links);
    }

    private MesProEdhrBatchTraceabilityRespVO.TraceLink traceLink(
            Long batchExecutionId, Long originId, String linkType, Long sourceObjectId, String snapshotHash) {
        return new MesProEdhrBatchTraceabilityRespVO.TraceLink()
                .setBatchExecutionId(batchExecutionId)
                .setOriginId(originId)
                .setLinkType(linkType)
                .setSourceObjectId(sourceObjectId)
                .setSnapshotHash(snapshotHash)
                .setRelationStatus("CAPTURED");
    }

    private MesProcessPoolActiveOrderCompletionBackfillDO backfill(String type) {
        return new MesProcessPoolActiveOrderCompletionBackfillDO()
                .setActiveOrderId(70L)
                .setWorkOrderId(40L)
                .setBackfillType(type)
                .setStatus("SUCCESS");
    }

    private MesIndependentBatchPrerequisiteReceipt independentReceipt() {
        return new MesIndependentBatchPrerequisiteReceipt()
                .setReceiptId("independent-1").setTenantId(1L).setEntryType("MANUAL")
                .setWorkOrderId(40L).setWorkOrderCode("WO-40").setRouteId(41L).setRouteVersionId(42L)
                .setRouteVersion("1").setBatchCode("B-20").setSourceRelationId("MANUAL-SOURCE")
                .setSourceRelationVersion("1").setSourceRelationSnapshotHash("source-snapshot")
                .setSourceObjectType("MANUAL_BATCH_ENTRY").setSourceObjectId("source-1")
                .setMaterialSourceType("WORK_ORDER").setMaterialSourceId("40")
                .setSourceContextHash("context").setSourceSnapshotHash("source-snapshot")
                .setBusinessReason("controlled").setIssuerSystem("mes").setIssuerUserId(100L)
                .setIssuerUserRole("BACKEND_CONTROLLED").setIssuedAt(LocalDateTime.now().minusMinutes(1))
                .setExpiresAt(LocalDateTime.now().plusHours(1)).setCredentialVersion(1L)
                .setStatus("ISSUED").setReceiptHash("independent-hash").setPayloadHash("payload")
                .setSignature("signature").setAuditEventId("audit").setIdempotencyKey("independent-idem")
                .setSourceEvidence(List.of(new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchExecutionSourceEvidence()
                        .setSourceType("MANUAL").setSourceId("source-1").setSourceVersion("1")
                        .setSourceSnapshotHash("source-snapshot").setPayloadHash("payload").setSignature("signature")));
    }
}
