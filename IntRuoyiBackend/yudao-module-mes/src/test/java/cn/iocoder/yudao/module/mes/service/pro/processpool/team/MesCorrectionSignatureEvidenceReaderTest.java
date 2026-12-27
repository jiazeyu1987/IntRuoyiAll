package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionDiffMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolProductionReportCorrectionService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolPqcInspectionCorrectionService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO;
import cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Verification DTOs are consumer-port fixtures, not evidence of the creation-audit algorithm.
class MesCorrectionSignatureEvidenceReaderTest {
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @ParameterizedTest @org.junit.jupiter.params.provider.MethodSource("releasedProtocols")
    void releasedCorrectionProtocolUsesVerifiedFrozenFormatAndPreservesOriginalEvidence(
            String format, boolean pqc, boolean developmentDisabled, long baselineRevisionId) {
        var f = new Fixture("{\"outputQuantity\":11}", pqc, false, format, baselineRevisionId,
                "V1".equals(format) ? "V2" : "V3");
        var original = f.signatures.getById(11L);
        String frozenCanonical = original.canonicalContentJson();
        try (var mode = mockStatic(GxpAuditDevelopmentMode.class)) {
            mode.when(GxpAuditDevelopmentMode::disabled).thenReturn(developmentDisabled);
            var result = f.reader.read(f.event, f.revision);
            assertSame(original, result.evidence());
            assertEquals(format, result.verification().evidenceFormatVersion());
            assertEquals(frozenCanonical, result.evidence().canonicalContentJson());
            assertEquals(original.subjectId(), result.evidence().subjectId());
            assertEquals(original.subjectVersion(), result.evidence().subjectVersion());
            assertEquals(original.contentHash(), result.evidence().contentHash());
            assertEquals(original.evidenceHash(), result.evidence().evidenceHash());
            assertEquals(original.signedAt(), result.evidence().signedAt());
            verify(f.revisions, times(1)).selectListByEventId(1L);
            if (developmentDisabled) verify(f.audits, never()).selectList(any());
            else verify(f.audits, times(1)).selectList(any());
            verify(f.revisions, never()).updateById(any(MesProProcessPoolEventRevisionDO.class));
            verify(f.diffs, never()).insert(any(MesProProcessPoolEventRevisionDiffDO.class));
            verify(f.audits, never()).insert(any(GxpAuditEventDO.class));
        }
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.MethodSource("releasedProtocols")
    void rejectsOtherCorrectionFormulaEvenWhenItMatchesTheSignedChallenge(
            String format, boolean pqc, boolean developmentDisabled, long baselineRevisionId) {
        String required = "V1".equals(format) ? "V2" : "V3";
        String crossed = "V1".equals(format) ? "V3" : "V2";
        var f = new Fixture("{\"outputQuantity\":11}", pqc, false, format, baselineRevisionId, crossed);
        // Keep the audit's declared protocol correct. Its challenge still came from the wrong writer.
        f.audit.setEvidenceManifestJson(f.audit.getEvidenceManifestJson()
                .replace("SIGNED_CORRECTION_REQUEST_" + crossed, "SIGNED_CORRECTION_REQUEST_" + required));
        try (var mode = mockStatic(GxpAuditDevelopmentMode.class)) {
            mode.when(GxpAuditDevelopmentMode::disabled).thenReturn(developmentDisabled);
            var failure = assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
            assertTrue(failure.getMessage().contains("修订签名挑战与"));
        }
    }

    @ParameterizedTest @ValueSource(strings = {"V1", "V2"})
    void formalAuditMustDeclareTheProtocolSelectedByVerifiedSignatureFormat(String format) {
        String required = "V1".equals(format) ? "V2" : "V3";
        String crossed = "V1".equals(format) ? "V3" : "V2";
        var f = new Fixture("{\"outputQuantity\":11}", true, false, format, 0L, required);
        f.audit.setEvidenceManifestJson(f.audit.getEvidenceManifestJson()
                .replace("SIGNED_CORRECTION_REQUEST_" + required, "SIGNED_CORRECTION_REQUEST_" + crossed));
        var failure = assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
        assertTrue(failure.getMessage().contains("修订签名挑战缺失"));
    }

    @ParameterizedTest @ValueSource(strings = {"before", "after", "reason"})
    void legacyCorrectionStillRejectsChangedSignedBusinessFacts(String changed) {
        var f = new Fixture("{\"outputQuantity\":11}", true, false, "V1", 0L, "V2");
        switch (changed) {
            case "before" -> f.revision.setBeforePayload("{\"outputQuantity\":9}");
            case "after" -> f.revision.setAfterPayload("{\"outputQuantity\":12}");
            case "reason" -> f.revision.setChangeReason("其他原因");
            default -> throw new AssertionError(changed);
        }
        try (var mode = mockStatic(GxpAuditDevelopmentMode.class)) {
            mode.when(GxpAuditDevelopmentMode::disabled).thenReturn(true);
            assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
        }
    }

    @ParameterizedTest @ValueSource(strings = {"V1", "V3", "UNKNOWN"})
    void cannotRelabelModernFrozenContentAsAnotherEvidenceFormat(String claimedFormat) {
        var f = new Fixture();
        var verification = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(
                JsonUtils.toJsonString(f.signatures.verifyEvidence(11L)));
        verification.put("evidenceFormatVersion", claimedFormat);
        when(f.signatures.verifyEvidence(11L)).thenReturn(JsonUtils.parseObject(
                verification.toString(), ElectronicSignatureVerificationDTO.class));
        assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
    }

    private static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> releasedProtocols() {
        return java.util.stream.Stream.of("V1", "V2").flatMap(format ->
                java.util.stream.Stream.of(false, true).flatMap(pqc ->
                    java.util.stream.Stream.of(false, true).flatMap(developmentDisabled ->
                        java.util.stream.Stream.of(0L, 9L).map(baseline ->
                            org.junit.jupiter.params.provider.Arguments.of(format, pqc, developmentDisabled, baseline)))));
    }

    @Test void immutableHistoricalRevisionReadsFrozenSignerWithoutCurrentAccountOrCurrentPayload() {
        var f = new Fixture();
        f.event.setRawPayload("{\"outputQuantity\":99}");
        var read = f.reader.read(f.event, f.revision);
        assertEquals("冻结本人", read.signerName()); assertEquals(11L, read.evidence().id());
        assertEquals("10", read.changes().get(0).getBeforeValue()); assertEquals("11", read.changes().get(0).getAfterValue());
        assertEquals("VALID", read.verification().verificationStatus());
        verify(f.diffs, never()).insert(any(MesProProcessPoolEventRevisionDiffDO.class));
        verify(f.audits, never()).insert(any(GxpAuditEventDO.class));
    }
    @Test void independentQaCorrectionNeedsNoProductionProcess() {
        var f = new Fixture("{\"outputQuantity\":11}", true);
        assertEquals("VALID", f.reader.read(f.event, f.revision).verification().verificationStatus());
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void correctionChallengeBindsTheActualPreviousRevision(boolean pqc) {
        var f = new Fixture("{\"outputQuantity\":11}", pqc);
        var predecessor = new MesProProcessPoolEventRevisionDO().setId(9L).setEventId(1L);
        predecessor.setTenantId(1L);
        when(f.revisions.selectListByEventId(1L)).thenReturn(List.of(f.revision,
                predecessor));
        var error = assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
        assertTrue(error.getMessage().contains("修订签名挑战"));
    }
    @Test void laterRevisionDoesNotChangeHistoricalCorrectionBaseline() {
        var f = new Fixture();
        var later = new MesProProcessPoolEventRevisionDO().setId(30L).setEventId(1L);
        later.setTenantId(1L);
        when(f.revisions.selectListByEventId(1L)).thenReturn(List.of(
                later, f.revision));
        assertEquals(11L, f.reader.read(f.event, f.revision).evidence().id());
    }
    @Test void patrolSignatureEvidenceRemainsReadableAndRejectsQualityFieldChanges() {
        var f = new Fixture("{\"roundNo\":4,\"pqcTaskId\":31}", true, true);
        assertEquals("PQC_PATROL_ROUND_CORRECTION", f.reader.read(f.event, f.revision).evidence().actionCode());
        f.diff.setFieldCode("inspectionResult");
        assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
    }
    @ParameterizedTest @ValueSource(strings = {"qa", "source", "eventRouteProcess", "eventProcess", "revisionRouteProcess", "revisionProcess"})
    void rejectsInvalidIndependentQaCorrectionIdentity(String broken) {
        var f = new Fixture("{\"outputQuantity\":11}", true);
        switch (broken) {
            case "qa" -> f.event.setQaProcessId(null);
            case "source" -> f.event.setFeedbackSourceType("FEEDBACK");
            case "eventRouteProcess" -> f.event.setRouteProcessId(5L);
            case "eventProcess" -> f.event.setProcessId(6L);
            case "revisionRouteProcess" -> f.revision.setRouteProcessId(5L);
            case "revisionProcess" -> f.revision.setProcessId(6L);
            default -> throw new AssertionError(broken);
        }
        assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
    }
    @ParameterizedTest @ValueSource(strings = {"routeProcess", "process"})
    void productionCorrectionStillRequiresProductionProcess(String missing) {
        var f = new Fixture();
        if ("routeProcess".equals(missing)) {
            f.event.setRouteProcessId(null); f.revision.setRouteProcessId(null);
        } else {
            f.event.setProcessId(null); f.revision.setProcessId(null);
        }
        assertThrows(IllegalStateException.class, () -> f.reader.read(f.event, f.revision));
    }
    @ParameterizedTest @ValueSource(strings = {"tenant", "event", "actor", "snapshot", "missingSignature", "canonical", "hash", "auditTenant", "auditSource", "auditSignature", "auditPayload", "duplicateAudit", "diffTenant", "diffEvent", "noDiff", "unchanged", "challenge", "duplicateDiff", "simulated"})
    void rejectsBrokenFormalAssociation(String broken) {
        var f = new Fixture();
        switch (broken) {
            case "tenant" -> f.revision.setTenantId(2L);
            case "event" -> f.revision.setEventId(888L);
            case "actor" -> f.revision.setModifiedByUserId(999L);
            case "snapshot" -> f.revision.setRevisionSignatureSnapshot("{}");
            case "missingSignature" -> when(f.signatures.getById(11L)).thenReturn(null);
            case "canonical" -> f.stubEvidence("{\"actionType\":\"PQC_SUBMIT\"}");
            case "hash" -> when(f.signatures.verifyEvidence(11L)).thenReturn(new ElectronicSignatureVerificationDTO(11L,"VALID","content","changed","evidence","evidence","SHA-256","1",
                    "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "MISMATCH", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
                    "CONSISTENT", List.of("DIGEST_MISMATCH"), LocalDateTime.of(2026, 10, 7, 12, 0), "V1"));
            case "auditTenant" -> f.audit.setTenantId(2L);
            case "auditSource" -> f.audit.setSourceLocator("another.writer#correct");
            case "auditSignature" -> f.audit.setSignatureRecordId("12");
            case "auditPayload" -> f.revision.setAfterPayload("{\"outputQuantity\":12}");
            case "duplicateAudit" -> when(f.audits.selectList(any())).thenReturn(List.of(f.audit,f.audit));
            case "diffTenant" -> f.diff.setTenantId(2L);
            case "diffEvent" -> f.diff.setEventId(888L);
            case "noDiff" -> when(f.diffs.selectListByRevisionIds(List.of(10L))).thenReturn(List.of());
            case "unchanged" -> f.revision.setBeforePayload(f.revision.getAfterPayload());
            case "challenge" -> f.audit.setEvidenceManifestJson(f.audit.getEvidenceManifestJson().replace(f.challenge, "b".repeat(64)));
            case "duplicateDiff" -> when(f.diffs.selectListByRevisionIds(List.of(10L))).thenReturn(List.of(f.diff,f.diff));
            case "simulated" -> f.event.setSimulated(true);
            default -> throw new AssertionError(broken);
        }
        if ("hash".equals(broken)) {
            var port = (cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService) org.springframework.test.util.ReflectionTestUtils.getField(f.reader, "verifiedSignatureFacts");
            doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_COMMAND_INVALID, "签名事实未通过完整核验")).when(port).requireVerifiedFact(11L);
        }
        var failure = assertThrows(IllegalStateException.class, () -> f.reader.require(f.event, f.revision));
        assertTrue(failure.getMessage().startsWith("CORRECTION_EVIDENCE_INVALID:"));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void canonicalChallengeSurvivesPersistedObjectKeyOrderAndWhitespace(boolean pqc) {
        String signed = "{\"z\":3,\"a\":2,\"outputQuantity\":11,\"ordered\":[1,2],\"meta\":{\"zz\":\"中文\",\"a\":true}}";
        var f = new Fixture(signed, pqc);
        String persisted = "{\n  \"meta\": {\"a\": true, \"zz\": \"中文\"}, \"ordered\": [1, 2],"
                + "\n  \"outputQuantity\": 11, \"a\": 2, \"z\": 3\n}";
        assertNotEquals(signed, persisted);
        assertEquals(JsonUtils.parseTree(signed), JsonUtils.parseTree(persisted));
        f.revision.setAfterPayload(persisted);

        assertEquals("冻结本人", f.reader.read(f.event, f.revision).signerName());
        assertEquals(f.challenge, cn.iocoder.yudao.module.mes.service.pro.processpool.MesCorrectionBaselineGuard.challenge(
                1L, 0L, f.revision.getBeforePayload(), persisted, "核对记录"));
        verify(f.signatures, times(2)).verifyEvidence(11L);
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.MethodSource("canonicalPayloadChanges")
    void canonicalChallengeRejectsRealJsonFactChangesEvenWithMatchingPayloadAudit(boolean pqc, String change) {
        var f = new Fixture("{\"z\":3,\"a\":2,\"outputQuantity\":11,\"ordered\":[1,2]}", pqc);
        var changed = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(f.revision.getAfterPayload());
        switch (change) {
            case "VALUE" -> changed.put("z", 4);
            case "TYPE" -> changed.put("z", "3");
            case "ARRAY_ORDER" -> changed.set("ordered", JsonUtils.parseTree("[2,1]"));
            case "MISSING" -> changed.remove("a");
            case "EXTRA" -> changed.put("unrequestedFact", true);
            case "NULL" -> changed.putNull("z");
            default -> throw new AssertionError(change);
        }
        String oldPayloadHash = MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(f.revision.getAfterPayload());
        f.revision.setAfterPayload(changed.toString());
        f.audit.setEvidenceManifestJson(f.audit.getEvidenceManifestJson().replace(oldPayloadHash,
                MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(f.revision.getAfterPayload())));

        var failure = assertThrows(IllegalStateException.class, () -> f.reader.require(f.event, f.revision));
        assertTrue(failure.getMessage().contains("修订签名挑战与正式修订正文不一致"));
    }

    private static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> canonicalPayloadChanges() {
        return java.util.stream.Stream.of(false, true).flatMap(pqc ->
                java.util.stream.Stream.of("VALUE", "TYPE", "ARRAY_ORDER", "MISSING", "EXTRA", "NULL")
                        .map(change -> org.junit.jupiter.params.provider.Arguments.of(pqc, change)));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void rejectsUncanonicalByteChallengeWithoutCompatibilityPath(boolean pqc) {
        String signed = "{\"z\":3,\"a\":2,\"outputQuantity\":11}";
        var f = new Fixture(signed, pqc);
        String rawChallenge = MesProBatchRecordExecutionFieldAuditHasher.sha256("1|" + signed + "|核对记录");
        assertNotEquals(f.challenge, rawChallenge);
        f.audit.setEvidenceManifestJson(f.audit.getEvidenceManifestJson().replace(f.challenge, rawChallenge));
        var failure = assertThrows(IllegalStateException.class, () -> f.reader.require(f.event, f.revision));
        assertTrue(failure.getMessage().contains("修订签名挑战与正式修订正文不一致"));
    }

    static class Fixture {
        final LocalDateTime time = LocalDateTime.of(2026,10,5,2,0);
        final MesProProcessPoolEventRevisionDiffMapper diffs = mock(MesProProcessPoolEventRevisionDiffMapper.class);
        final ElectronicSignatureQueryService signatures = mock(ElectronicSignatureQueryService.class);
        final GxpAuditEventMapper audits = mock(GxpAuditEventMapper.class);
        final MesCorrectionSignatureEvidenceReader reader = new MesCorrectionSignatureEvidenceReader(diffs,signatures,audits);
        final cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper revisions = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper.class);
        final MesProProcessPoolEventDO event = new MesProProcessPoolEventDO().setId(1L).setPoolId(2L).setWorkOrderId(3L)
                .setRouteId(4L).setRouteProcessId(5L).setProcessId(6L).setFeedbackSourceId(31L).setEventType("PRODUCTION_SUBMIT");
        final MesProProcessPoolEventRevisionDO revision = new MesProProcessPoolEventRevisionDO().setId(10L).setEventId(1L)
                .setPoolId(2L).setWorkOrderId(3L).setRouteId(4L).setRouteProcessId(5L).setProcessId(6L)
                .setBeforePayload("{\"outputQuantity\":10}").setAfterPayload("{\"outputQuantity\":11}")
                .setRevisionStatus("EFFECTIVE").setServerRevisionTime(time).setModifiedByUserId(7L).setRevisionSignatureUserId(7L)
                .setRevisionSignatureId(11L).setChangeReason("核对记录");
        final MesProProcessPoolEventRevisionDiffDO diff = new MesProProcessPoolEventRevisionDiffDO().setId(20L)
                .setEventId(1L).setRevisionId(10L).setFieldCode("outputQuantity").setFieldName("完成数量").setBeforeValue("10").setAfterValue("11");
        final GxpAuditEventDO audit = new GxpAuditEventDO();
        final String challenge;
        final String subject;
        final String action;
        final String authentication;
        final String format;
        Fixture() { this("{\"outputQuantity\":11}", false); }
        Fixture(String afterPayload, boolean pqc) { this(afterPayload, pqc, false); }
        Fixture(String afterPayload, boolean pqc, boolean round) {
            this(afterPayload, pqc, round, "V2", 0L, "V3");
        }
        Fixture(String afterPayload, boolean pqc, boolean round, String format, long baselineRevisionId,
                String challengeProtocol) {
            this.format = format;
            action = round ? "PQC_PATROL_ROUND_CORRECTION" : "FIELD_CHANGE";
            authentication = round ? "SESSION_PLUS_PIN" : "SESSION_PLUS_PASSWORD";
            cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(reader, signatures, 1L);
            org.springframework.test.util.ReflectionTestUtils.setField(reader, "revisions", revisions);
            if (baselineRevisionId == 0L) when(revisions.selectListByEventId(1L)).thenReturn(List.of(revision));
            else {
                var predecessor = new MesProProcessPoolEventRevisionDO().setId(baselineRevisionId).setEventId(1L);
                predecessor.setTenantId(1L);
                when(revisions.selectListByEventId(1L)).thenReturn(List.of(revision, predecessor));
            }
            revision.setAfterPayload(afterPayload);
            var before = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(afterPayload);
            if (round) before.put("roundNo", 3).put("pqcTaskId", 30);
            else before.put("outputQuantity", 10);
            revision.setBeforePayload(before.toString());
            challenge = "V2".equals(challengeProtocol)
                    ? cn.iocoder.yudao.module.mes.service.pro.processpool.MesCorrectionBaselineGuard.challenge(
                        1L, revision.getBeforePayload(), afterPayload, "核对记录")
                    : cn.iocoder.yudao.module.mes.service.pro.processpool.MesCorrectionBaselineGuard.challenge(
                        1L, baselineRevisionId, revision.getBeforePayload(), afterPayload, "核对记录");
            subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L,action,null,null,null,null,null,null,null,null,null,null,null,null,null,null,challenge);
            TenantContextHolder.setTenantId(1L); event.setTenantId(1L); revision.setTenantId(1L); diff.setTenantId(1L);
            revision.setRevisionSignatureSnapshot(JsonUtils.toJsonString(new MesProBatchRecordExecutionFieldAuditSignatureResult()
                    .setSignatureId(11L).setActorId(7L).setActorName("冻结本人").setSignedAt(time)));
            when(diffs.selectListByRevisionIds(List.of(10L))).thenReturn(List.of(diff));
            var canonical = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(new SignatureSubjectCommand(7L,"MES",action,"MES_BATCH_RECORD",subject,MesProBatchRecordExecutionFieldAuditHasher.sha256(subject),"核对记录")).canonicalContentJson();
            stubEvidence(canonical);
            when(signatures.verifyEvidence(11L)).thenReturn(new ElectronicSignatureVerificationDTO(11L,"VALID","content","content","evidence","evidence","SHA-256","1",
                    "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
                    "CONSISTENT", List.of(), LocalDateTime.of(2026, 10, 7, 12, 0), format));
            audit.setId(40L);audit.setTenantId(1L);audit.setOperationId("mes.production-report.correct");audit.setSubjectId("MES_PROCESS_POOL_EVENT:1");
            audit.setRequestId("MES-PRODUCTION-CORRECTION:10");audit.setActorId(7L);audit.setSignatureRecordId("11");audit.setSignatureContentHash("content");
            audit.setReason("核对记录");audit.setReasonSource("USER");audit.setReasonCode("MES_PRODUCTION_REPORT_CORRECT");audit.setResultStatus("SUCCESS");audit.setEventSchemaVersion(2);
            audit.setSourceType("SERVICE_METHOD");audit.setSourceLocator(MesProcessPoolProductionReportCorrectionService.class.getName()+"#correct");
            audit.setEvidenceManifestJson(JsonUtils.toJsonString(List.of(new GxpAuditEvidence("SIGNATURE","11",null,"content","PRODUCTION_REPORT_CORRECTION"),
                    new GxpAuditEvidence("SIGNATURE_CHALLENGE","11",null,challenge,"SIGNED_CORRECTION_REQUEST_" + challengeProtocol),
                    new GxpAuditEvidence("REVISION","10",null,MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(revision.getAfterPayload()),"CORRECTED_PAYLOAD"))));
            audit.setRelationManifestJson(JsonUtils.toJsonString(List.of(new GxpAuditRelation("SUBJECT","PROCESS_POOL_EVENT","1",null,null),
                    new GxpAuditRelation("SOURCE","WORK_ORDER","3",null,null),new GxpAuditRelation("SOURCE","FEEDBACK","31",null,null),
                    new GxpAuditRelation("REVISION","REVISION","10",null,null),new GxpAuditRelation("SIGNATURE","SIGNATURE","11",null,null))));
            when(audits.selectList(any())).thenReturn(List.of(audit));
            if (pqc) pqc();
            if (round) {
                diff.setFieldCode("PQC.PATROL_ROUND").setBeforeValue("3").setAfterValue("4");
                var target = new MesProProcessPoolEventRevisionDiffDO().setId(21L).setEventId(1L).setRevisionId(10L)
                    .setFieldCode("PQC.TASK_ID").setFieldName("巡检任务归属").setBeforeValue("30").setAfterValue("31");
                target.setTenantId(1L);
                when(diffs.selectListByRevisionIds(List.of(10L))).thenReturn(List.of(diff,target));
            }
        }
        void stubEvidence(String canonical) {
            if ("V2".equals(format)) {
                var content = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(canonical);
                content.put("evidenceFormatVersion", "V2").put("commandHashVersion", "V2");
                content.putObject("signatureIdentity").put("domain", "SYSTEM_USER")
                        .put("tenantId", "1").put("signerId", "7").put("operatorId", "7").put("displayName", "冻结本人");
                content.putObject("signatureTime");
                content.putObject("signatureImage");
                content.putObject("nodePosition");
                canonical = content.toString();
            }
            when(signatures.getById(11L)).thenReturn(new ElectronicSignatureEvidenceDTO(11L,"MES",action,"MES_BATCH_RECORD",subject,
                    MesProBatchRecordExecutionFieldAuditHasher.sha256(subject),7L,"CHANGE","更正","核对记录",time,null,authentication,"content","evidence","SHA-256","1","1","VALID",
                    null,null,null,null,canonical,null,null,null,"当前名字不同"));
        }
        void pqc() {
            event.setEventType("PQC_INSPECTION");
            event.setQaProcessId(60L).setFeedbackSourceType("MES_PQC_INSPECTION_TASK")
                    .setRouteProcessId(null).setProcessId(null);
            revision.setRouteProcessId(null).setProcessId(null);
            audit.setOperationId("mes.pqc-inspection.correct");
            audit.setRequestId("MES-PQC-CORRECTION:10");
            audit.setReasonCode("MES_PQC_INSPECTION_CORRECT");
            audit.setSourceLocator(MesProcessPoolPqcInspectionCorrectionService.class.getName()+"#correct");
            audit.setEvidenceManifestJson(audit.getEvidenceManifestJson().replace("PRODUCTION_REPORT_CORRECTION", "PQC_INSPECTION_CORRECTION"));
            audit.setRelationManifestJson(audit.getRelationManifestJson().replace("FEEDBACK", "PQC_INSPECTION_TASK"));
        }
    }
}
