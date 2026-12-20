package cn.iocoder.yudao.module.mes.approval.content;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesPendingReleaseFixture;
import com.fasterxml.jackson.databind.node.*;
import org.junit.jupiter.api.Test;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentFixtures.*;

class EdhrReleaseContentSemanticValidatorTest {
    private final EdhrReleaseContentPolicy policy=new EdhrReleaseContentPolicy();
    private final EdhrReleaseContentSemanticValidator validator=new EdhrReleaseContentSemanticValidator(policy);
    @Test void fourSourceAndAuthorizationQuadrantsAreValidBusinessContent(){
        for(boolean active:new boolean[]{true,false})for(boolean managed:new boolean[]{true,false}){
            var root=content(active,managed);
            assertDoesNotThrow(()->policy.validate(root));
            assertDoesNotThrow(()->validator.validate(root));
            String token=validator.subjectVersion(root,guard());
            assertTrue(token.matches("EDHR1:[0-9a-f]{64}"));
            assertEquals(token,validator.subjectVersion(ApprovalContentJson.parse(ApprovalContentJson.canonical(root)),guard()));
        }
    }
    @Test void everyFormalRootIsRequiredAndUnknownKeysAreRejected(){
        for(String key:new String[]{"contentPolicyVersion","scopeCode","identity","workTask","release","finalization"}){
            var root=content(true,false);root.remove(key);assertThrows(IllegalArgumentException.class,()->validator.validate(root),key);
        }
        bad(true,false,r->r.put("unregistered",true));
        bad(true,false,r->obj(r,"/release").put("unregistered",true));
        bad(true,false,r->obj(r,"/identity").put("tenantId","9223372036854775808"));
    }
    @Test void mismatchedIdentitiesBranchesAndReceiptLinksFail(){
        bad(true,false,r->obj(r,"/workTask").put("businessScopeId","21"));
        bad(true,true,r->obj(r,"/finalization").putNull("applicationId"));
        bad(true,true,r->obj(r,"/workTask").putNull("assigneeUserId"));
        bad(true,true,r->obj(r,"/workTask/candidate").put("sourceType","USER"));
        bad(true,true,r->obj(r,"/workTask/responsibility").put("sourceKey","QA"));
        bad(true,false,r->obj(r,"/finalization").put("applicationId","95"));
        bad(true,false,r->obj(r,"/finalization/completionBackfillReceipt").put("receiptId","89"));
        bad(false,false,r->obj(r,"/finalization/independentPrerequisiteReceipt").put("receiptHash","b".repeat(64)));
        bad(true,false,r->obj(r,"/finalization").set("independentPrerequisiteReceipt",content(false,false).at("/finalization/independentPrerequisiteReceipt")));
        bad(false,false,r->obj(r,"/finalization").put("activeOrderVersion","1"));
    }
    @Test void orderingCountsAndFourMaterialIdentityRemainAuthoritative(){
        bad(true,false,r->obj(r,"/workTask/candidate").put("userSnapshot","3,2"));
        bad(true,false,r->obj(r,"/release/checkCount").put("required",9));
        bad(true,false,r->obj(r,"/release/precheckSnapshot/items/0").put("result","BLOCKER"));
        bad(true,false,r->obj(r,"/release/precheckSnapshot/items/1").put("code","DEVIATION_CLOSED"));
        bad(true,false,r->obj(r,"/finalization/materialManifest/materials/1").put("type",TYPES[0]));
        bad(true,false,r->obj(r,"/finalization/materialManifest/materials/0").put("batchExecutionId","31"));
        bad(false,false,r->((ArrayNode)r.at("/finalization/independentPrerequisiteReceipt/sourceEvidence")).add(r.at("/finalization/independentPrerequisiteReceipt/sourceEvidence/0").deepCopy()));
    }
    @Test void lossFactsRawSnapshotAndBusinessCalendarMustAgree(){
        bad(true,false,r->obj(r,"/finalization/completionBackfillReceipt").put("lossQuantity","1"));
        bad(true,false,r->obj(r,"/finalization/completionBackfillReceipt").put("hasActualLoss",true));
        bad(true,false,r->obj(r,"/finalization/completionBackfillReceipt").put("formalSourceSnapshotJsonRaw","[]"));
        bad(false,false,r->obj(r,"/finalization/independentPrerequisiteReceipt").put("issuedAt","2026-02-30T10:00:00+08:00"));
        var root=content(true,false);var receipt=obj(root,"/finalization/completionBackfillReceipt");
        receipt.put("hasActualLoss",true).put("lossQuantity","2.5").put("lossReportStatus","SUCCESS").put("lossRecordId","97").putNull("zeroLossConfirmationSnapshotRaw");
        assertDoesNotThrow(()->validator.validate(root));
    }
    @Test void changingFrozenBusinessOrBatchGuardChangesSubjectVersion(){
        var root=content(true,false);String before=validator.subjectVersion(root,guard());
        obj(root,"/release/product").put("name","revised device");assertNotEquals(before,validator.subjectVersion(root,guard()));
        var batch=guard();batch.put("attemptNo",2);assertNotEquals(validator.subjectVersion(root,guard()),validator.subjectVersion(root,batch));
    }
    @Test void completionExpectedVersionPreservesRealZeroAndIntegerBounds(){
        for(String version:new String[]{"0","2147483647"}){
            var root=content(true,false);obj(root,"/finalization/completionBackfillReceipt").put("expectedActiveOrderVersion",version);
            assertDoesNotThrow(()->validator.validate(root));
        }
        for(String version:new String[]{"-1","00","01","2147483648","9223372036854775808"})
            bad(true,false,r->obj(r,"/finalization/completionBackfillReceipt").put("expectedActiveOrderVersion",version));
    }
    @Test void missingPickRequiresExplicitFrozenCollectionsAndAFormalException() {
        for (String key : new String[]{"orderExceptions", "pickListBindings", "pickListBindingItems", "activeOrderBinding", "workOrderBinding"}) {
            invalidFrozen(s -> s.remove(key));
            invalidFrozen(s -> s.putNull(key));
        }
        invalidFrozen(s -> s.putArray("orderExceptions"));
        invalidFrozen(s -> obj(s, "/orderExceptions/1").put("code", "PICK_LIST_CHANGED"));
        invalidFrozen(s -> obj(s, "/orderExceptions/1").putNull("message"));
        invalidFrozen(s -> s.putObject("pickListBindings"));
        invalidFrozen(s -> s.putArray("pickListBindings").add(o("id", 84)));
        invalidFrozen(s -> s.putArray("pickListBindingItems"));
        invalidFrozen(s -> s.putObject("pickListBindingItems").putArray("84"));
        for (String key : new String[]{"id", "tenantId", "workOrderId"}) {
            invalidFrozen(s -> obj(s, "/activeOrderBinding").put(key, 99));
            invalidFrozen(s -> obj(s, "/activeOrderBinding").putNull(key));
        }
        invalidFrozen(s -> obj(s, "/activeOrderBinding").put("id", "060"));
        invalidFrozen(s -> obj(s, "/activeOrderBinding").put("tenantId", true));
        invalidFrozen(s -> obj(s, "/workOrderBinding").put("id", "71"));
    }
    @Test void missingPickBindsReceiptWarningsFormalEvidenceAndSignedDossier() {
        var root = missingPickContent(missingPickSnapshot());
        var version = validator.subjectVersion(root, guard());
        assertEquals(version, validator.subjectVersion(ApprovalContentJson.parse(ApprovalContentJson.canonical(root)), guard()));
        assertThrows(IllegalArgumentException.class, () -> validator.subjectVersion(root, guard().put("tenantId", "2")));
        assertThrows(IllegalArgumentException.class, () -> validator.subjectVersion(root, guard().put("workOrderId", "71")));
        for (String key : new String[]{"tenantId", "activeOrderId", "workOrderId", "receiptId"}) {
            invalidV3(r -> obj(r, "/finalization/completionBackfillReceipt").put(key, "99"));
        }
        invalidV3(r -> obj(r, "/finalization/completionBackfillReceipt").put("sourceSnapshotHash", "b".repeat(64)));
        invalidV3(r -> obj(r, "/finalization/completionBackfillReceipt").putArray("sourceEvidence").add(
                o("sourceType", "MATERIAL_ISSUE_LINE", "sourceId", "84", "sourceVersion", "1", "sourceSnapshotHash", H,
                        "payloadHash", H, "signature", "signature")));
        invalidV3(r -> obj(r, "/release").put("inventoryStatus", "PASS"));
        invalidV3(r -> obj(r, "/release/precheckSnapshot/items/3").put("result", "PASS"));
        invalidV3(r -> obj(r, "/finalization/activeOrderFormalFacts").put("completionReceiptHash", "b".repeat(64)));
        invalidV3(r -> obj(r, "/finalization/materialManifest/files/0").put("sha256", "b".repeat(64)));
        invalidV3(r -> obj(r, "/finalization").put("authorizationBranch", "GENERAL"));
        invalidV3(r -> obj(r, "/finalization").put("sourceKind", "INDEPENDENT"));
    }
    private ObjectNode pendingContent(boolean missingPick) {
        var snapshot = missingPickSnapshot();
        var pending = (ObjectNode) ApprovalContentJson.parse(MesPendingReleaseFixture.SNAPSHOT);
        if (missingPick) ((ArrayNode) pending.get("orderExceptions")).addAll((ArrayNode) snapshot.get("orderExceptions"));
        snapshot.setAll(pending);
        var root = missingPickContent(snapshot);
        var completion = obj(root, "/finalization/completionBackfillReceipt");
        if (!missingPick) {
            root.put("contentPolicyVersion", EdhrReleaseContentVersions.ACTIVE_V2);
            completion.set("pickListSources", content(true, true).at("/finalization/completionBackfillReceipt/pickListSources"));
        }
        completion.putArray("batchRecordSourceIds");
        completion.putArray("processInspectionSourceIds");
        completion.put("lossReportStatus", "PENDING").putNull("hasActualLoss").putNull("lossQuantity")
                .putNull("zeroLossConfirmationSnapshotRaw");
        obj(root, "/finalization/origin").putNull("hasActualLoss");
        obj(root, "/release").put("scrapStatus", "WARNING").put("dhrStatus", "WARNING");
        for (var item : root.at("/release/precheckSnapshot/items")) {
            if (java.util.Set.of("SCRAP_RECORDED", "DHR_COMPLETENESS").contains(item.get("code").textValue())) {
                ((ObjectNode) item).put("result", "WARNING");
            }
        }
        return root;
    }

    @Test void signedDossiersPreservePendingNullsAndRequireWarningsAndFrozenExceptions() {
        for (boolean missingPick : new boolean[]{false, true}) {
            var root = pendingContent(missingPick);
            var before = validator.subjectVersion(root, guard());
            assertEquals(before, validator.subjectVersion(ApprovalContentJson.parse(ApprovalContentJson.canonical(root)), guard()));
            String path = "/finalization/completionBackfillReceipt";
            for (String field : new String[]{"hasActualLoss", "lossQuantity", "lossRecordId", "zeroLossConfirmationSnapshotRaw"}) {
                var changed = root.deepCopy();
                obj(changed, path).remove(field);
                assertThrows(IllegalArgumentException.class, () -> validator.validate(changed), field);
            }
            var zero = root.deepCopy();
            obj(zero, path).put("lossQuantity", "0");
            assertThrows(IllegalArgumentException.class, () -> validator.validate(zero));
            var falseOrigin = root.deepCopy();
            obj(falseOrigin, "/finalization/origin").put("hasActualLoss", false);
            assertThrows(IllegalArgumentException.class, () -> validator.validate(falseOrigin));
            var unconfirmed = root.deepCopy();
            var receipt = obj(unconfirmed, path);
            receipt.put("formalSourceSnapshotJsonRaw", receipt.get("formalSourceSnapshotJsonRaw").textValue()
                    .replace("PRODUCTION_INCOMPLETE", "OTHER"));
            assertThrows(IllegalArgumentException.class, () -> validator.validate(unconfirmed));
            var noInspection = root.deepCopy();
            obj(noInspection, "/release").put("inspectionStatus", "NOT_APPLICABLE");
            assertThrows(IllegalArgumentException.class, () -> validator.validate(noInspection));
            var noWarning = root.deepCopy();
            for (var row : noWarning.at("/release/precheckSnapshot/items")) {
                if ("SCRAP_RECORDED".equals(row.path("code").asText())) ((ObjectNode) row).put("result", "PASS");
            }
            assertThrows(IllegalArgumentException.class, () -> validator.validate(noWarning));
            obj(root, path).put("lossConditionFactsJsonRaw", "[{}]");
            assertThrows(IllegalArgumentException.class, () -> validator.validate(root));
        }
    }

    private void invalidFrozen(Consumer<ObjectNode> mutate) {
        var snapshot = missingPickSnapshot();
        mutate.accept(snapshot);
        var root = missingPickContent(snapshot);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(root), snapshot.toString());
    }
    private void invalidV3(Consumer<ObjectNode> mutate) {
        var root = missingPickContent(missingPickSnapshot());
        mutate.accept(root);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(root));
    }
    private void bad(boolean active,boolean managed,Consumer<ObjectNode> mutate){var root=content(active,managed);mutate.accept(root);assertThrows(IllegalArgumentException.class,()->validator.validate(root));}
    static ObjectNode obj(ObjectNode root,String pointer){return (ObjectNode)root.at(pointer);}
}
