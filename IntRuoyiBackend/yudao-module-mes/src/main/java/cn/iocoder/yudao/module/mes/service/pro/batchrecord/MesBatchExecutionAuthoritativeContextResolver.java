package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import com.alibaba.fastjson.JSON;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_CREDENTIAL_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_SCENARIO_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_TENANT_REQUIRED;

/** Resolves receiptId through the owning process before Flow 6 validates or writes anything. */
@Service
public class MesBatchExecutionAuthoritativeContextResolver {

    private static final String ACTIVE_RECEIPT_TYPE = "CompletionBackfillReceipt";
    private static final Set<String> ACTIVE_ENTRY_TYPES = Set.of(
            "ACTIVE_ORDER_COMPLETION", "ACTIVE_ORDER_SCHEDULED", "ACTIVE_ORDER_PQC", "MANUAL_CONTROLLED_RETRY");

    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;

    public MesBatchExecutionAuthoritativeContextResolver(
            MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort,
            MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper) {
        this.completionReceiptPort = completionReceiptPort;
        this.pickListBindingMapper = pickListBindingMapper;
    }

    public MesBatchExecutionAuthoritativeContext resolve(MesBatchExecutionProvisionCommand request, Long tenantId) {
        if (tenantId == null) {
            throw exception(PRO_EDHR_BATCH_ENTRY_TENANT_REQUIRED);
        }
        if (request == null || StrUtil.isBlank(request.getEntryType())) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SCENARIO_MISMATCH);
        }
        if (!ACTIVE_ENTRY_TYPES.contains(request.getEntryType())) {
            throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);
        }
        if (request.getCompletionBackfillReceipt() != null || request.getIndependentReceipt() != null) {
            throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        }
        if (StrUtil.isBlank(request.getSourceCredentialId())) {
            throw exception(PRO_EDHR_BATCH_ENTRY_CREDENTIAL_REQUIRED);
        }
        return resolveActive(request, tenantId);
    }

    private MesBatchExecutionAuthoritativeContext resolveActive(
            MesBatchExecutionProvisionCommand request, Long tenantId) {
        Long receiptId = parseReceiptId(request.getSourceCredentialId());
        MesFlow6CompletionBackfillReceipt receipt = completionReceiptPort.getByReceiptId(receiptId, tenantId);
        if (receipt == null || !Objects.equals(receiptId, receipt.getReceiptId())
                || !Objects.equals(tenantId, receipt.getTenantId()) || !isCompleteSuccessfulReceipt(receipt)) {
            throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        }
        var gaps = MesCompletionSourceGaps.fromReceipt(receipt);
        if (gaps == null) throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        requireMatch(request.getSourceCredentialType(), ACTIVE_RECEIPT_TYPE);
        requireMatch(request.getActiveOrderId(), receipt.getActiveOrderId());
        requireMatch(request.getWorkOrderId(), receipt.getWorkOrderId());
        requireMatch(request.getBatchCode(), receipt.getBatchCode());
        requireMatch(request.getRouteId(), receipt.getRouteId());
        requireMatch(request.getRouteVersionId(), receipt.getRouteVersionId());
        requireMatch(request.getSourceContextHash(), receipt.getSourceSnapshotHash());
        requireMatch(request.getSourceSnapshotHash(), receipt.getSourceSnapshotHash());
        requireMatch(request.getCompletionBackfillReceiptId(), String.valueOf(receipt.getReceiptId()));
        requireMatch(request.getCompletionBackfillReceiptHash(), receipt.getReceiptHash());
        if (request.getTenantId() != null && !Objects.equals(request.getTenantId(), tenantId)) {
            throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        }
        List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings = resolvePickListBindings(receipt, tenantId);
        List<MesBatchExecutionPickListSource> pickListSources = toPickListSources(pickListBindings);
        List<MesOrderException> exceptions = MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson());
        if (!MesProEdhrBatchTraceFormalSourceResolver.matchesFrozenSources(receipt, pickListSources, exceptions)) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
        if (pickListSources.isEmpty() && (!"ACTIVE_ORDER_COMPLETION".equals(request.getEntryType())
                || request.getPickListBindingId() != null || request.getPickListId() != null
                || request.getBatchPickListRelationId() != null || request.getBindingVersion() != null
                || request.getPickListHeaderSnapshotHash() != null || request.getPickListLineSnapshotHash() != null
                || (request.getPickListSources() != null && !request.getPickListSources().isEmpty())
                || (request.getSourceEvidence() != null && request.getSourceEvidence().stream().anyMatch(item ->
                        item == null || MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE.equals(item.getSourceType())
                                || MesProEdhrBatchTraceLinkType.MATERIAL_ISSUE_LINE.equals(item.getSourceType()))))) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
        List<MesBatchExecutionSourceEvidence> evidence = traceEvidence(receipt, pickListBindings, exceptions, gaps);
        MesProcessPoolActiveOrderPickListBindingDO singlePickListBinding =
                pickListBindings.size() == 1 ? pickListBindings.iterator().next() : null;
        MesCompletionBackfillReceipt canonicalReceipt = new MesCompletionBackfillReceipt()
                .setReceiptId(String.valueOf(receipt.getReceiptId())).setTenantId(receipt.getTenantId())
                .setActiveOrderId(receipt.getActiveOrderId()).setWorkOrderId(receipt.getWorkOrderId())
                .setBatchCode(receipt.getBatchCode()).setRouteId(receipt.getRouteId())
                .setRouteVersionId(receipt.getRouteVersionId()).setSourceContextHash(receipt.getSourceSnapshotHash())
                .setSourceSnapshotHash(receipt.getSourceSnapshotHash())
                .setCompletionVersion(receipt.getCompletionVersion() == null ? null : receipt.getCompletionVersion().longValue())
                .setExpectedActiveOrderVersion(receipt.getExpectedActiveOrderVersion() == null ? null : receipt.getExpectedActiveOrderVersion().longValue())
                .setCompletionTransactionId(receipt.getRequestIdempotencyKey())
                .setCompletionEventId(receipt.getRequestIdempotencyKey())
                .setStatus(receipt.getStatus()).setReceiptHash(receipt.getReceiptHash())
                .setIdempotencyKey(receipt.getRequestIdempotencyKey())
                .setPayloadHash(receipt.getPayloadHash())
                .setAuditEventId("ACTIVE_ORDER_COMPLETION_RECEIPT:" + receipt.getReceiptId())
                .setReceiptVersion("1")
                .setInspectionBackfillStatus(receipt.getProcessInspectionStatus())
                .setProductionBackfillStatus(receipt.getBatchRecordStatus())
                .setLossBackfillStatus(Boolean.FALSE.equals(receipt.getHasActualLoss())
                        ? "NO_LOSS" : receipt.getLossReportStatus())
                .setFormalSourceSnapshotJson(receipt.getFormalSourceSnapshotJson())
                .setBatchRecordId(receipt.getBatchRecordId()).setProcessInspectionId(receipt.getProcessInspectionId())
                .setHasActualLoss(receipt.getHasActualLoss()).setLossQuantity(receipt.getLossQuantity())
                .setLossConditionFactsJson(receipt.getLossConditionFactsJson())
                .setLossRecordId(receipt.getLossRecordId()).setLossReportStatus(receipt.getLossReportStatus())
                .setLossDecision(gaps.pendingLoss() ? "PENDING" : receipt.getHasActualLoss() ? "ACTUAL_LOSS" : "NO_LOSS")
                .setSourceVersion(String.valueOf(receipt.getCompletionVersion()))
                .setSourceBundleHash(traceSourceBundleHash(evidence))
                .setOrderExceptions(exceptions)
                .setPickListBindingId(singlePickListBinding == null ? null : singlePickListBinding.getId())
                .setPickListId(singlePickListBinding == null ? null : singlePickListBinding.getPickListId())
                .setPickListSources(pickListSources)
                .setBatchPickListRelationId(singlePickListBinding == null ? null : singlePickListBinding.getId())
                .setBindingVersion(singlePickListBinding == null || singlePickListBinding.getBindingVersion() == null
                        ? null : singlePickListBinding.getBindingVersion().longValue())
                .setPickListHeaderSnapshotHash(singlePickListBinding == null ? null
                        : singlePickListBinding.getSourceSnapshotHash())
                .setPickListLineSnapshotHash(singlePickListBinding == null ? null
                        : singlePickListBinding.getSourceSnapshotHash())
                .setSourceEvidence(evidence);
        MesBatchExecutionProvisionCommand canonical = new MesBatchExecutionProvisionCommand()
                .setEntryType(request.getEntryType()).setEntryBusinessId(request.getEntryBusinessId())
                .setSourceCredentialType(ACTIVE_RECEIPT_TYPE).setSourceCredentialId(String.valueOf(receipt.getReceiptId()))
                .setSourceContextHash(receipt.getSourceSnapshotHash()).setTenantId(receipt.getTenantId())
                .setActiveOrderId(receipt.getActiveOrderId()).setWorkOrderId(receipt.getWorkOrderId())
                .setWorkOrderCode(request.getWorkOrderCode()).setBatchCode(receipt.getBatchCode())
                .setRouteId(receipt.getRouteId()).setRouteVersionId(receipt.getRouteVersionId())
                .setSourceSnapshotHash(receipt.getSourceSnapshotHash()).setIdempotencyKey(request.getIdempotencyKey())
                .setCompletionVersion(receipt.getCompletionVersion() == null ? null : receipt.getCompletionVersion().longValue())
                .setExpectedActiveOrderVersion(receipt.getExpectedActiveOrderVersion() == null ? null : receipt.getExpectedActiveOrderVersion().longValue())
                .setCompletionTransactionId(receipt.getRequestIdempotencyKey())
                .setCompletionBackfillReceiptId(String.valueOf(receipt.getReceiptId()))
                .setCompletionBackfillReceiptHash(receipt.getReceiptHash())
                .setSourceVersion(canonicalReceipt.getSourceVersion()).setSourceBundleHash(canonicalReceipt.getSourceBundleHash())
                .setPickListBindingId(canonicalReceipt.getPickListBindingId())
                .setPickListId(canonicalReceipt.getPickListId())
                .setPickListSources(pickListSources).setOrderExceptions(exceptions)
                .setBindingVersion(canonicalReceipt.getBindingVersion())
                .setBatchPickListRelationId(canonicalReceipt.getBatchPickListRelationId())
                .setPickListHeaderSnapshotHash(canonicalReceipt.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(canonicalReceipt.getPickListLineSnapshotHash())
                .setSourceEvidence(canonicalReceipt.getSourceEvidence())
                .setExpectedSourceVersion(canonicalReceipt.getSourceVersion())
                .setPayloadHash(canonicalReceipt.getPayloadHash())
                .setCompletionBackfillReceipt(canonicalReceipt);
        return new MesBatchExecutionAuthoritativeContext().setProvisionCommand(canonical)
                .setCompletionReceipt(receipt).setPickListBindings(pickListBindings);
    }

    private Long parseReceiptId(String value) {
        try {
            return Long.valueOf(value);
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        }
    }

    private void requireMatch(Object requested, Object authoritative) {
        if (requested != null && !Objects.equals(requested, authoritative)) {
            throw exception(PRO_EDHR_BATCH_ENTRY_RECEIPT_INVALID);
        }
    }

    private List<MesProcessPoolActiveOrderPickListBindingDO> resolvePickListBindings(
            MesFlow6CompletionBackfillReceipt receipt, Long tenantId) {
        if (receipt.getActiveOrderId() == null || pickListBindingMapper == null) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
        List<MesProcessPoolActiveOrderPickListBindingDO> bindings =
                pickListBindingMapper.selectListByActiveOrderId(receipt.getActiveOrderId());
        if (bindings == null) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
        for (MesProcessPoolActiveOrderPickListBindingDO binding : bindings) {
            if (binding == null || !Objects.equals(binding.getTenantId(), tenantId)
                    || !Objects.equals(binding.getActiveOrderId(), receipt.getActiveOrderId())
                    || !Objects.equals(binding.getWorkOrderId(), receipt.getWorkOrderId())
                    || binding.getId() == null || binding.getPickListId() == null
                    || binding.getBindingVersion() == null || binding.getBindingVersion() <= 0
                    || StrUtil.isBlank(binding.getSourceSnapshotHash())
                    || !"BOUND".equalsIgnoreCase(binding.getBindingStatus())) {
                throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
            }
        }
        return List.copyOf(bindings);
    }

    private List<MesBatchExecutionPickListSource> toPickListSources(
            List<MesProcessPoolActiveOrderPickListBindingDO> bindings) {
        return bindings.stream()
                .map(binding -> new MesBatchExecutionPickListSource()
                        .setPickListBindingId(binding.getId())
                        .setPickListId(binding.getPickListId())
                        .setBindingVersion(binding.getBindingVersion() == null ? null
                                : binding.getBindingVersion().longValue())
                        .setSourceSnapshotHash(binding.getSourceSnapshotHash()))
                .toList();
    }

    private boolean isCompleteSuccessfulReceipt(MesFlow6CompletionBackfillReceipt receipt) {
        if (!MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED.equals(receipt.getStatus())
                || receipt.getWorkOrderId() == null || StrUtil.isBlank(receipt.getBatchCode())
                || receipt.getRouteId() == null || receipt.getRouteVersionId() == null
                || receipt.getCompletionVersion() == null || receipt.getCompletionVersion() <= 0
                || StrUtil.isBlank(receipt.getSourceSnapshotHash()) || StrUtil.isBlank(receipt.getReceiptHash())
                || StrUtil.isBlank(receipt.getRequestIdempotencyKey()) || receipt.getBatchRecordId() == null
                || receipt.getProcessInspectionId() == null || StrUtil.isBlank(receipt.getLossReportStatus())) {
            return false;
        }
        // The full pending contract is checked by MesCompletionSourceGaps.fromReceipt before resolution.
        if (receipt.getHasActualLoss() == null) return "PENDING".equals(receipt.getLossReportStatus());
        if (receipt.getLossQuantity() == null) return false;
        if (receipt.getHasActualLoss()) {
            return receipt.getLossQuantity().signum() > 0 && receipt.getLossRecordId() != null
                    && MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_SUCCESS
                    .equals(receipt.getLossReportStatus());
        }
        return receipt.getLossQuantity().signum() == 0 && receipt.getLossRecordId() == null
                && MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_NOT_REQUIRED
                .equals(receipt.getLossReportStatus()) && !StrUtil.isBlank(receipt.getZeroLossConfirmationSnapshot());
    }

    private List<MesBatchExecutionSourceEvidence> traceEvidence(
            MesFlow6CompletionBackfillReceipt receipt,
            List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings, List<MesOrderException> exceptions,
            MesCompletionSourceGaps gaps) {
        List<MesBatchExecutionSourceEvidence> evidence = new ArrayList<>();
        evidence.add(simpleEvidence("ACTIVE_ORDER", receipt.getActiveOrderId(), receipt.getSourceSnapshotHash(),
                "BOUND", exceptions, gaps));
        evidence.add(simpleEvidence("WORK_ORDER", receipt.getWorkOrderId(), receipt.getSourceSnapshotHash(), "BOUND"));
        for (MesProcessPoolActiveOrderPickListBindingDO binding : pickListBindings) {
            evidence.add(simpleEvidence("MATERIAL_ISSUE", binding.getPickListId(),
                    binding.getSourceSnapshotHash(), "BOUND"));
            evidence.add(simpleEvidence("MATERIAL_ISSUE_LINE", binding.getId(),
                    binding.getSourceSnapshotHash(), "BOUND"));
        }
        if (!gaps.productionEmpty()) {
            for (String type : MesCompletionSourceGaps.PRODUCTION) {
                evidence.add(simpleEvidence(type, receipt.getBatchRecordId(), receipt.getReceiptHash(), "BOUND"));
            }
        }
        if (!gaps.inspectionEmpty()) {
            for (String type : MesCompletionSourceGaps.INSPECTION) {
                evidence.add(simpleEvidence(type, receipt.getProcessInspectionId(), receipt.getReceiptHash(), "BOUND"));
            }
        }
        evidence.add(simpleEvidence("BATCH_RECORD_RECEIPT", receipt.getBatchRecordId(), receipt.getReceiptHash(), "BOUND"));
        evidence.add(simpleEvidence("PROCESS_INSPECTION_RECEIPT", receipt.getProcessInspectionId(), receipt.getReceiptHash(), "BOUND"));
        evidence.add(simpleEvidence("COMPLETION_BACKFILL_RECEIPT", receipt.getReceiptId(), receipt.getReceiptHash(), "BOUND"));
        if (Boolean.TRUE.equals(receipt.getHasActualLoss())) {
            evidence.add(simpleEvidence("LOSS_FACT", receipt.getLossRecordId(), receipt.getReceiptHash(), "HAS_LOSS"));
            evidence.add(simpleEvidence("LOSS_REPORT_RECEIPT", receipt.getLossRecordId(), receipt.getReceiptHash(), "BOUND"));
        } else if (Boolean.FALSE.equals(receipt.getHasActualLoss())) {
            evidence.add(simpleEvidence("NO_LOSS_CONFIRMED", receipt.getReceiptId(), receipt.getReceiptHash(), "NO_LOSS"));
        }
        return evidence;
    }

    private MesBatchExecutionSourceEvidence simpleEvidence(String type, Long id, String witnessHash,
                                                            String relationStatus) {
        return simpleEvidence(type, id, witnessHash, relationStatus, List.of(), MesCompletionSourceGaps.NONE);
    }

    private MesBatchExecutionSourceEvidence simpleEvidence(String type, Long id, String witnessHash,
                                                            String relationStatus, List<MesOrderException> exceptions,
                                                            MesCompletionSourceGaps gaps) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("sourceType", type);
        snapshot.put("sourceId", id);
        snapshot.put("witnessHash", witnessHash);
        if (!exceptions.isEmpty()) {
            // The active-order link is content-hashed, unlike the external receipt witness.
            snapshot.put("orderExceptions", exceptions.stream()
                    .map(item -> Map.of("code", item.code(), "message", item.message())).toList());
        }
        gaps.writeEvidence(snapshot);
        String snapshotJson = JSON.toJSONString(snapshot);
        String calculatedHash = MesProEdhrBatchTraceSourceHash.calculate(type, snapshotJson);
        boolean materialSource = "MATERIAL_ISSUE".equals(type) || "MATERIAL_ISSUE_LINE".equals(type);
        boolean receiptSource = type.endsWith("RECEIPT") || "LOSS_REPORT_RECEIPT".equals(type);
        return new MesBatchExecutionSourceEvidence().setSourceType(type).setSourceId(String.valueOf(id))
                .setSourceVersion("1").setSourceSnapshotHash(materialSource
                        ? witnessHash : receiptSource ? witnessHash : calculatedHash)
                .setPayloadHash(witnessHash).setSignature(witnessHash)
                .setSourceObjectType(type).setSourceObjectId(String.valueOf(id)).setSnapshotJson(snapshotJson)
                .setSourceIdentityKey(type + ":" + type + ":" + id + "::").setRelationStatus(relationStatus);
    }

    private String traceSourceBundleHash(List<MesBatchExecutionSourceEvidence> evidence) {
        MesProEdhrBatchTraceabilityValidator validator = new MesProEdhrBatchTraceabilityValidator();
        List<MesProEdhrBatchTraceSource> sources = evidence.stream().map(item ->
                new MesProEdhrBatchTraceSource().setLinkType(item.getSourceType())
                        .setSourceObjectType(item.getSourceObjectType())
                        .setSourceObjectId(parseEvidenceId(item.getSourceObjectId()))
                        .setSourceVersion(parseEvidenceVersion(item.getSourceVersion()))
                        .setSourceIdentityKey(item.getSourceIdentityKey())
                        .setSnapshotHash(item.getSourceSnapshotHash())
                        .setRelationStatus(item.getRelationStatus())
                        .setRelationReason(item.getRelationReason())).toList();
        return validator.calculateSourceBundleHash(sources);
    }

    private Long parseEvidenceId(String value) {
        try {
            return Long.valueOf(value);
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
    }

    private Integer parseEvidenceVersion(String value) {
        try {
            return Integer.valueOf(value);
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SOURCE_RELATION_REQUIRED);
        }
    }

}
