package cn.iocoder.yudao.module.mes.approval.content;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;

/** Hand-authored business examples. No schema traversal or production-rule fixture generation. */
final class EdhrReleaseContentFixtures {
    static final String H="a".repeat(64), TIME="2026-10-10T10:00:00+08:00";
    static final byte[] BYTES="approved laboratory report".getBytes(StandardCharsets.UTF_8);
    static final String FILE_HASH=cn.hutool.crypto.digest.DigestUtil.sha256Hex(BYTES);
    static final String[] CHECKS={"DEVIATION_CLOSED","DHR_COMPLETENESS","DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD","DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT","DOSSIER_INCOMING_INSPECTION_REPORT","DOSSIER_STERILIZATION_REPORT","INSPECTION_RESULT","INVENTORY_CONSISTENCY","REWORK_CLOSED","SCRAP_RECORDED"};
    static final String[] TYPES={"FINISHED_PRODUCT_INSPECTION_RECORD","FINISHED_PRODUCT_INSPECTION_REPORT","INCOMING_INSPECTION_REPORT","STERILIZATION_REPORT"};
    static final ObjectMapper MAPPER=new ObjectMapper().registerModule(new JavaTimeModule()).disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    static ObjectNode o(Object... values) {
        ObjectNode n=JsonNodeFactory.instance.objectNode();
        for(int i=0;i<values.length;i+=2) n.set((String)values[i],MAPPER.valueToTree(values[i+1]));
        return n;
    }
    static ArrayNode a(Object... values) { ArrayNode n=JsonNodeFactory.instance.arrayNode(); for(Object value:values)n.add(MAPPER.valueToTree(value));return n; }
    static ObjectNode content(boolean active,boolean managed) {
        var items=a(); int i=0;
        for(String code:CHECKS)items.add(o("code",code,"result","PASS","evidenceRefs",a(o("checkItemId",String.valueOf(100+i++),"releaseTransactionId","20","sourceObjectType","REPORT","sourceObjectId","report-1","evidenceHash",H))));
        var materials=a();i=0;
        for(String type:TYPES)materials.add(o("type",type,"attachmentId",String.valueOf(200+i),"batchExecutionId","30","batchTaskId","40","fieldKey",type,"attachmentGroupKey","LAB","versionNo","1","fileId",String.valueOf(300+i++),"fileName",type+".pdf","fileSize",String.valueOf(BYTES.length),"contentType","application/pdf","sha256",FILE_HASH,"attachmentHash",H,"sourceSnapshotHash",H));
        var origin=o("id","50","tenantId","1","batchExecutionId","30","entryType",active?"ACTIVE_ORDER_COMPLETION":"MANUAL","originKey","origin-50","activeOrderId",active?"60":null,"workOrderId","70","completionTransactionId",active?"completion-1":null,"completionVersion",active?"1":null,"completionBackfillReceiptId",active?"80":null,"completionBackfillReceiptHash",active?H:null,"pickListBindingId",null,"pickListId",null,"pickListBindingVersion",null,"hasActualLoss",false,"sourceSnapshotHash",H,"batchProvisionReceiptId",null,"batchProvisionStatus","READY","sourceCredentialId",active?null:"independent-80","sourceCredentialHash",active?null:H,"sourceBundleHash",null,"idempotencyKey","origin-key","relationStatus","BOUND");
        var evidence=a(o("sourceType","REPORT","sourceId","report-1","sourceVersion","1","sourceSnapshotHash",H,"payloadHash",H,"signature","issuer-attestation"));
        var completion=o("receiptId","80","tenantId","1","activeOrderId","60","workOrderId","70","workOrderCode","WO-70","batchCode","LOT-30","routeId","90","routeVersionId","91","requestIdempotencyKey","completion-key","createdAt",TIME,"sourceSnapshotHash",H,"formalSourceSnapshotJsonRaw","{\"order\":70}","signatureSnapshotJsonRaw","{\"signature\":81}","completionVersion","1","expectedActiveOrderVersion","1","completionTransactionId","completion-1","completionEventId","event-81","sourceVersion","1","sourceBundleHash",null,"receiptVersion","1","payloadHash",H,"auditEventId","81","receiptHash",H,"status","BACKFILL_SUCCEEDED","batchRecordStatus","SUCCESS","processInspectionStatus","SUCCESS","batchRecordId","82","processInspectionId","83","batchRecordSourceIds",a("82"),"processInspectionSourceIds",a("83"),"hasActualLoss",false,"lossConditionFactsJsonRaw","[]","lossQuantity","0","lossReportStatus","NOT_REQUIRED","lossRecordId",null,"zeroLossConfirmationSnapshotRaw","{\"confirmed\":true}","pickListSources",a(o("pickListBindingId","84","pickListId","85","bindingVersion","1","sourceSnapshotHash",H)),"sourceEvidence",null);
        var independent=o("receiptId","independent-80","tenantId","1","entryType","MANUAL","workOrderId","70","workOrderCode","WO-70","routeId","90","routeVersionId","91","routeVersion","1","batchCode","LOT-30","sourceRelationId","relation-1","sourceRelationVersion","1","sourceRelationSnapshotHash",H,"sourceObjectType","REPORT","sourceObjectId","report-1","materialSourceType","REPORT","materialSourceId","report-1","sourceContextHash",H,"sourceSnapshotHash",H,"businessReason","approved independent manufacturing","issuerSystem","MES","issuerUserId","2","issuerUserRole","QA","issuedAt",TIME,"expiresAt","2026-10-11T10:00:00+08:00","revokedAt",null,"revocationReason",null,"credentialVersion","1","status","VALID","canonicalPayloadRaw","{\"order\":70}","receiptHash",H,"payloadHash",H,"signature","issuer-attestation","auditEventId","81","idempotencyKey","independent-key","sourceEvidence",evidence);
        return o("contentPolicyVersion","approval-content-v1","scopeCode","EDHR_RELEASE","identity",o("tenantId","1","ownerCode","EDHR","sourceTaskType","EDHR_WORK_TASK","sourceTaskId","10","processInstanceId",null,"domainSubjectType","EDHR_RELEASE","domainSubjectId","20"),"workTask",o("id","10","type","RELEASE_APPROVE","businessScopeType","RELEASE_TRANSACTION","businessScopeId","20","batchExecutionId","30","workOrderId","70","status","TODO","assignmentBranch",managed?"MANAGED":"GENERAL","assigneeUserId",managed?"2":null,"candidate",o("sourceType",managed?"ROLE_GROUP":"USER","sourceId","2","userSnapshot","2,3","userIds",a("2","3")),"responsibility",o("sourceType","ROLE","sourceKey",managed?"MES_MANAGEMENT_REPRESENTATIVE":"QA","sourceVersion",H,"sourceDigest",H,"scopeJsonRaw",null)),"release",o("id","20","version","1","releaseCode","REL-20","batch",o("id","30","batchExecutionCode","EXEC-30","batchCode","LOT-30","workOrderId","70","workOrderCode","WO-70"),"product",o("id","92","code","PRODUCT-92","name","device"),"route",o("id","90","code","ROUTE-90","name","device route","versionId","91","versionNo","1"),"dhrStatus","READY","inspectionStatus","PASS","deviationStatus","CLOSED","reworkStatus","CLOSED","scrapStatus","RECORDED","inventoryStatus","CONSISTENT","releaseStatus","PENDING_APPROVAL","checkCount",o("required",10,"failed",0,"blocking",0),"precheckSnapshot",o("items",items)),"finalization",o("sourceKind",active?"ACTIVE_ORDER":"INDEPENDENT","authorizationBranch",managed?"MANAGED":"GENERAL","applicationId",managed?"95":null,"origin",origin,"trace",o("originLinkId","50","traceLinkHash",H,"sourceSnapshotHash",H,"relationStatus","BOUND"),"sourceRelation",active?"FLOW4_COMPLETION_BACKFILL_RECEIPT":"INDEPENDENT_PREREQUISITE_RECEIPT","sourceSnapshotHash",H,"activeOrderVersion",active?"1":null,"completionBackfillReceipt",active?completion:null,"independentPrerequisiteReceipt",active?null:independent,"materialManifest",o("receiptId","materials-1","batchExecutionId","30","gateStatus","MATERIALS_READY","materialTypeKeys",a((Object[])TYPES),"manifestHash",H,"sourceSnapshotHash",H,"materialVersionSetHash",H,"receiptHash",H,"issuedBy","2","auditEventId","96","version","1","materials",materials)));
    }
    static ObjectNode missingPickSnapshot() {
        return o("activeOrderBinding", o("id", "60", "tenantId", 1, "workOrderId", 70, "routeId", 90,
                        "routeVersionId", "90", "leaderUserId", 2),
                "workOrderBinding", o("id", 70, "productId", 92, "batchCode", "LOT-30"),
                "orderExceptions", a(o("code", "MATERIAL_LIST_MISSING", "message", "No material list"),
                        o("code", "PICK_LIST_MISSING", "message", "No bound pick list")),
                "pickListBindings", a(), "pickListBindingItems", o());
    }
    static ObjectNode missingPickContent(ObjectNode snapshot) {
        var root = content(true, true).put("contentPolicyVersion", "approval-content-active-order-v3");
        var release = (ObjectNode) root.get("release");
        release.put("inventoryStatus", "WARNING");
        ((ObjectNode) release.get("checkCount")).put("required", 6);
        var checks = (ArrayNode) release.at("/precheckSnapshot/items");
        for (int i = checks.size() - 1; i >= 0; i--) {
            var check = (ObjectNode) checks.get(i);
            String code = check.get("code").textValue();
            if (code.startsWith("DOSSIER_")) { checks.remove(i); continue; }
            if ("INVENTORY_CONSISTENCY".equals(code)) check.put("result", "WARNING");
        }
        var end = (ObjectNode) root.get("finalization");
        ((ObjectNode) end.get("origin")).put("completionTransactionId", "completion-key");
        ((ObjectNode) end.get("completionBackfillReceipt")).putNull("workOrderCode").put("routeVersionId", "90")
                .put("completionEventId", "81").put("formalSourceSnapshotJsonRaw", snapshot.toString()).putArray("pickListSources");
        ((ObjectNode) release.get("route")).put("versionId", "116");
        end.set("activeOrderFormalFacts", o("applicationId", "95", "batchExecutionId", "30", "formalFactsHash", "ACTIVE_ORDER_FACTS:" + H,
                "sourceSnapshotHash", H, "completionReceiptId", "80", "completionReceiptHash", H, "completionCreationEventId", "81",
                "completionCreationEventHash", H, "pqcSignatureId", "96", "pqcEvidenceHash", H, "pqcCreationEventId", "97"));
        var manifest = o("tenantId", "1", "activeOrderId", "60", "applicationId", "95", "batchExecutionId", "30", "revision", "0",
                "files", a(o("attachmentId", "501", "activeOrderId", "60", "applicationId", "94", "categoryKey", "STERILIZATION_FILE",
                        "fileId", "601", "fileName", "report.pdf", "fileSize", "12", "contentType", "application/pdf", "sha256", H)));
        manifest.put("manifestHash", ApprovalContentJson.hash(manifest));
        end.set("materialManifest", manifest);
        return root;
    }
    static ObjectNode guard(){return o("id","30","tenantId","1","workOrderId","70","status",1,"provisioningStatus","READY","aggregateHash",H,"routeVersionId","91","routeVersionNo","1","routeSnapshotJsonRaw","{}","attemptNo",1,"activeContextKey","context-30","sourceRejectedBatchExecutionId",null,"supersededByBatchExecutionId",null,"reexecutedByChangeEventId",null);}
    static <T>T map(JsonNode n,Class<T> type){return MAPPER.convertValue(n,type);}
}
