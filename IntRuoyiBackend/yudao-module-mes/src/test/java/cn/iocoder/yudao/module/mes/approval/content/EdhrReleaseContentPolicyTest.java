package cn.iocoder.yudao.module.mes.approval.content;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import static cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
class EdhrReleaseContentPolicyTest {
    @Test void failedPreviewIdentifiesTheActualRuleButNeverLogsUnknownKeysOrPayloads() {
        var policy = new EdhrReleaseContentPolicy();
        var logger = (Logger) LoggerFactory.getLogger(ApprovalReviewDiagnostics.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            var root = missingPickContent(missingPickSnapshot());
            root.put("contentPolicyVersion", EdhrReleaseContentVersions.ACTIVE_V2);
            var failure = assertThrows(IllegalArgumentException.class, () -> validateForPreview(policy, root));
            assertTrue(failure.getMessage().contains("pickListSources: too few items"));
            assertTrue(events.list.stream().map(ILoggingEvent::getFormattedMessage).anyMatch(line ->
                    line.contains("taskId=82") && line.contains("event=FAILED stage=VALIDATE_SIGNED_CONTENT")
                            && line.contains("check=SCHEMA_TOO_FEW_ITEMS field=$.finalization.completionBackfillReceipt.pickListSources")));
            var unknown = missingPickContent(missingPickSnapshot()).put("privateFieldName", "privateFieldValue");
            assertThrows(IllegalArgumentException.class, () -> validateForPreview(policy, unknown));
            var messages = events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertTrue(messages.stream().anyMatch(line -> line.contains("check=SCHEMA_UNKNOWN_KEY")));
            assertFalse(messages.stream().anyMatch(line -> line.contains("privateField") || line.contains("EDHR_CONTENT_INVALID:")));
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    private void validateForPreview(EdhrReleaseContentPolicy policy, ObjectNode root) {
        ApprovalReviewDiagnostics.observe("MARKET_RELEASE_PREVIEW", 9L, null, null, "82", diagnostic -> {
            diagnostic.stage("VALIDATE_SIGNED_CONTENT");
            policy.validate(root);
            return null;
        });
    }

    @Test void onlyV3RequiresAnExplicitEmptyPickListAndNullOriginScalars() {
        var policy = new EdhrReleaseContentPolicy();
        var root = missingPickContent(missingPickSnapshot());
        assertDoesNotThrow(() -> policy.validate(root));
        var receipt = (ObjectNode) root.at("/finalization/completionBackfillReceipt");
        receipt.remove("pickListSources");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        receipt.putNull("pickListSources");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        receipt.putObject("pickListSources");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        receipt.set("pickListSources", content(true, true).at("/finalization/completionBackfillReceipt/pickListSources"));
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        root.put("contentPolicyVersion", "approval-content-active-order-v2");
        assertDoesNotThrow(() -> policy.validate(root));
        receipt.putArray("pickListSources");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        root.put("contentPolicyVersion", "approval-content-active-order-v1");
        ((ObjectNode) root.get("finalization")).putNull("materialManifest");
        ((ObjectNode) root.at("/release/precheckSnapshot/items/3")).put("result", "PASS");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(root));
        var legacy = content(true, true);
        ((ObjectNode) legacy.at("/finalization/completionBackfillReceipt")).putArray("pickListSources");
        assertThrows(IllegalArgumentException.class, () -> policy.validate(legacy));
        for (String key : new String[]{"pickListBindingId", "pickListId", "pickListBindingVersion"}) {
            var invalid = missingPickContent(missingPickSnapshot());
            var origin = (ObjectNode) invalid.at("/finalization/origin");
            origin.put(key, "1");
            assertThrows(IllegalArgumentException.class, () -> policy.validate(invalid), key);
            origin.remove(key);
            assertThrows(IllegalArgumentException.class, () -> policy.validate(invalid), key);
        }
    }
    @Test void absentFormalRootsCannotBeUsedAsApprovalEvidence() {
        var policy=new EdhrReleaseContentPolicy();
        assertThrows(IllegalArgumentException.class,()->policy.validate(ApprovalContentJson.parse("{}")));
        assertThrows(IllegalArgumentException.class,()->policy.validate(ApprovalContentJson.parse("{\"contentPolicyVersion\":\"approval-content-v1\",\"scopeCode\":\"EDHR_RELEASE\",\"identity\":{},\"workTask\":{},\"release\":{},\"finalization\":{}}")));
    }
    @Test void aDifferentPolicyCannotSilentlyUseTheAcceptedSchema() {
        assertThrows(IllegalArgumentException.class,()->new EdhrReleaseContentPolicy().validate(ApprovalContentJson.parse("{\"contentPolicyVersion\":\"future-policy\",\"scopeCode\":\"EDHR_RELEASE\"}")));
    }
}
