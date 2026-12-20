package cn.iocoder.yudao.module.mes.approval.content;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseCompletionSources;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPendingLossFacts;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;

/** The closed accepted policy; unsupported schema constructs fail at validation. */
@Component
public final class EdhrReleaseContentPolicy {
    private final JsonNode schema;
    private final JsonNode activeOrderSchema;
    private final JsonNode activeOrderV2Schema;
    private final JsonNode missingPickV3Schema;
    private final JsonNode pendingV2Schema;
    private final JsonNode pendingV3Schema;
    public EdhrReleaseContentPolicy() {
        schema=load("/approval/edhr-release-content-v1.schema.json");
        var changes=load("/approval/edhr-release-content-active-order-v1.schema.json");
        var active=(ObjectNode)schema.deepCopy();
        active.set("properties",changes.get("properties"));
        var definitions=(ObjectNode)active.get("$defs");
        changes.get("$defs").fields().forEachRemaining(field -> definitions.set(field.getKey(),field.getValue()));
        activeOrderSchema=active;
        var v2 = (ObjectNode) active.deepCopy();
        var v2Changes = load("/approval/edhr-release-content-active-order-v2.schema.json");
        v2.set("properties", v2Changes.get("properties"));
        var v2Definitions = (ObjectNode) v2.get("$defs");
        v2Changes.get("$defs").fields().forEachRemaining(field -> v2Definitions.set(field.getKey(), field.getValue()));
        // Only the signed active-order policies support confirmed gaps. Check each empty list below.
        var fields = (ObjectNode) v2.at("/$defs/completionReceipt/properties");
        ((ObjectNode) fields.get("batchRecordSourceIds")).put("minItems", 0);
        ((ObjectNode) fields.get("processInspectionSourceIds")).put("minItems", 0);
        activeOrderV2Schema = v2;
        // V3 is a disjoint shape, not a relaxation of the signed V2 contract.
        ObjectNode v3 = v2.deepCopy();
        ((ObjectNode) v3.at("/properties/contentPolicyVersion")).put("const", EdhrReleaseContentVersions.MISSING_PICK_V3);
        ((ObjectNode) v3.at("/$defs/completionReceipt/properties/pickListSources")).put("minItems", 0).put("maxItems", 0);
        var origin = (ObjectNode) v3.at("/$defs/origin/properties");
        for (String field : new String[]{"pickListBindingId", "pickListId", "pickListBindingVersion"}) {
            origin.putObject(field).put("type", "null");
        }
        missingPickV3Schema = v3;
        pendingV2Schema = pendingSchema(v2);
        pendingV3Schema = pendingSchema(v3);
    }

    private static ObjectNode pendingSchema(ObjectNode base) {
        var pending = base.deepCopy();
        var fields = (ObjectNode) pending.at("/$defs/completionReceipt/properties");
        fields.putObject("lossReportStatus").put("const", MesPendingLossFacts.PENDING);
        for (String key : new String[]{"hasActualLoss", "lossQuantity", "lossRecordId", "zeroLossConfirmationSnapshotRaw"}) {
            fields.putObject(key).put("type", "null");
        }
        ((ObjectNode) pending.at("/$defs/origin/properties")).putObject("hasActualLoss").put("type", "null");
        ((ArrayNode) pending.at("/$defs/checkItem/then/properties/code/enum")).add("SCRAP_RECORDED");
        return pending;
    }

    private void validateSigned(JsonNode value, JsonNode normalSchema, JsonNode pendingSchema) {
        var receipt = value.at("/finalization/completionBackfillReceipt");
        boolean pending = MesPendingLossFacts.PENDING.equals(receipt.path("lossReportStatus").textValue());
        var selected = pending ? pendingSchema : normalSchema;
        validate(selected, selected, value, "$", true);
        String snapshot = receipt.path("formalSourceSnapshotJsonRaw").textValue();
        if (MesReleaseCompletionSources.productionEmpty(ApprovalContentJson.parse(snapshot), receipt.get("batchRecordSourceIds").isEmpty())
                && !MesOrderException.confirmedIncomplete(snapshot, MesOrderException.PRODUCTION_INCOMPLETE)) {
            fail(true, "$.finalization.completionBackfillReceipt.batchRecordSourceIds", "unconfirmed production gap");
        }
        if (receipt.path("processInspectionSourceIds").isEmpty()
                && !MesOrderException.confirmedIncomplete(snapshot, MesOrderException.PQC_INCOMPLETE)) {
            fail(true, "$.finalization.completionBackfillReceipt.processInspectionSourceIds", "unconfirmed inspection gap");
        }
        // The pending schema above requires explicit JSON nulls, not absent keys or coerced zeroes.
        if (pending && !MesPendingLossFacts.isPending(receipt.get("lossReportStatus").textValue(), null, null, null,
                null, receipt.get("lossConditionFactsJsonRaw").textValue(), snapshot)) {
            fail(true, "$.finalization.completionBackfillReceipt.lossReportStatus", "invalid pending loss sources");
        }
    }
    private JsonNode load(String path) {
        try (var input = getClass().getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("EDHR_CONTENT_POLICY_RESOURCE_MISSING");
            return ApprovalContentJson.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("EDHR_CONTENT_POLICY_RESOURCE_UNREADABLE", e); }
    }
    public void validate(JsonNode value) {
        String version=value==null?null:value.path("contentPolicyVersion").asText();
        if("approval-content-v1".equals(version)) validate(schema,schema,value,"$",true);
        else if("approval-content-active-order-v1".equals(version)) validate(activeOrderSchema,activeOrderSchema,value,"$",true);
        else if(EdhrReleaseContentVersions.ACTIVE_V2.equals(version)) validateSigned(value, activeOrderV2Schema, pendingV2Schema);
        else if(EdhrReleaseContentVersions.MISSING_PICK_V3.equals(version)) validateSigned(value, missingPickV3Schema, pendingV3Schema);
        else fail(true, "$", "unregistered content policy");
    }
    public void validateBatchGuard(JsonNode value) { validate(schema,schema.at("/$defs/batchGuard"),value,"$.batchGuard",true); }

    private void validate(JsonNode definitions, JsonNode spec, JsonNode value, String path, boolean enforce) {
        if (developmentAuditMarker(value, path)) return;
        if (spec.has("$ref")) {
            validate(definitions,definitions.at(spec.get("$ref").asText().substring(1)),value,path,enforce);
        }
        if (spec.has("allOf")) for (var item : spec.get("allOf")) validate(definitions,item, value, path, enforce);
        if (spec.has("if")) {
            String branch = matches(definitions,spec.get("if"), value, path) ? "then" : "else";
            if (spec.has(branch)) validate(definitions,spec.get(branch), value, path, enforce);
        }
        if (spec.has("anyOf")) {
            for (var item : spec.get("anyOf")) if (matches(definitions,item, value, path)) return;
            fail(enforce, path, "no permitted shape");
        }
        if (value == null || value.isMissingNode()) fail(enforce, path, "missing value");
        if (spec.has("const") && !spec.get("const").equals(value)) fail(enforce, path, "constant mismatch");
        if (spec.has("enum")) { boolean found = false; for (var item : spec.get("enum")) found |= item.equals(value); if (!found) fail(enforce, path, "enum mismatch"); }
        if (spec.has("type")) {
            boolean good = switch (spec.get("type").asText()) {
                case "object" -> value.isObject(); case "array" -> value.isArray(); case "string" -> value.isTextual();
                case "integer" -> value.isIntegralNumber(); case "boolean" -> value.isBoolean(); case "null" -> value.isNull();
                default -> throw new IllegalStateException("EDHR_CONTENT_POLICY_TYPE_UNSUPPORTED");
            }; if (!good) fail(enforce, path, "type mismatch");
        }
        if (value.isObject()) {
            if (spec.has("required")) for (var key : spec.get("required")) if (!value.has(key.asText())) fail(enforce, path + "." + key.asText(), "missing key");
            var fields = value.fields(); while (fields.hasNext()) {
                var field = fields.next(); var property = spec.path("properties").get(field.getKey());
                if (property == null && spec.path("additionalProperties").isBoolean() && !spec.path("additionalProperties").asBoolean()) fail(enforce, path + "." + field.getKey(), "unknown key");
                if (property != null) validate(definitions,property, field.getValue(), path + "." + field.getKey(), enforce);
            }
        }
        if (value.isTextual()) {
            String text = value.textValue();
            if (spec.has("pattern") && !text.matches(spec.get("pattern").asText())) fail(enforce, path, "pattern mismatch");
            if (spec.has("minLength") && text.length() < spec.get("minLength").asInt()) fail(enforce, path, "too short");
            if (spec.has("maxLength") && text.length() > spec.get("maxLength").asInt()) fail(enforce, path, "too long");
            if (spec.path("pattern").asText().equals("^[1-9][0-9]*$")) {
                try { if (Long.parseLong(text) <= 0) fail(enforce, path, "positive Long required"); }
                catch (NumberFormatException e) { fail(enforce, path, "Long overflow"); }
            }
        }
        if (value.isIntegralNumber() && spec.has("minimum") && value.bigIntegerValue().compareTo(spec.get("minimum").bigIntegerValue()) < 0) fail(enforce, path, "below minimum");
        if (value.isArray()) {
            if (spec.has("minItems") && value.size() < spec.get("minItems").asInt()) fail(enforce, path, "too few items");
            if (spec.has("maxItems") && value.size() > spec.get("maxItems").asInt()) fail(enforce, path, "too many items");
            var seen = new HashSet<JsonNode>(); for (int i = 0; i < value.size(); i++) {
                if (spec.path("uniqueItems").asBoolean() && !seen.add(value.get(i))) fail(enforce, path, "duplicate item");
                if (spec.has("items")) validate(definitions,spec.get("items"), value.get(i), path + "[" + i + "]", enforce);
            }
        }
    }
    /** Only the existing explicit development markers of GXP provenance are exempt.
     * Business IDs, real signature IDs, source hashes and dossier checks remain strict. */
    private static boolean developmentAuditMarker(JsonNode value, String path) {
        if (!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()
                || value == null || !value.isTextual()) return false;
        if ("$.finalization.activeOrderFormalFacts.completionCreationEventHash".equals(path))
            return "DEVELOPMENT_DISABLED".equals(value.textValue());
        if (!java.util.Set.of("$.finalization.activeOrderFormalFacts.completionCreationEventId",
                "$.finalization.activeOrderFormalFacts.pqcCreationEventId").contains(path)) return false;
        if (!value.textValue().matches("^-[1-9][0-9]*$")) return false;
        try { return Long.parseLong(value.textValue()) < 0; }
        catch (NumberFormatException e) { return false; }
    }
    private boolean matches(JsonNode definitions, JsonNode spec, JsonNode value, String path) {
        try { validate(definitions,spec, value, path, false); return true; } catch (IllegalArgumentException e) { return false; }
    }
    private static void fail(boolean enforce, String path, String reason) {
        // anyOf / if probes are not rejections. An unknown field name comes from the payload, never log it.
        if (enforce) {
            String knownPath = "unknown key".equals(reason) ? null : path;
            ApprovalReviewDiagnostics.checkpoint("SCHEMA_" + reason.toUpperCase(java.util.Locale.ROOT).replace(' ', '_'), knownPath);
        }
        throw new IllegalArgumentException("EDHR_CONTENT_INVALID: " + path + ": " + reason);
    }
}
