package cn.iocoder.yudao.module.mes.approval.content;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.VerifiedSignatureFact;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseDecisionDO;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentFixtures.*;
class EdhrSignedDossierReaderTest {
    @ParameterizedTest
    @ValueSource(strings = {EdhrReleaseContentVersions.ACTIVE_V2, EdhrReleaseContentVersions.MISSING_PICK_V3})
    void traceReadsImmutableSignedManifestAndRejectsDifferentSnapshotOrTenant(String version) {
        var signatures=mock(ElectronicSignatureVerifiedFactService.class);
        var semantic=mock(EdhrReleaseContentSemanticValidator.class);
        var fact=mock(VerifiedSignatureFact.class);
        var reader=new EdhrSignedDossierReader(signatures,semantic);
        String manifest=ApprovalContentJson.canonical(o("revision","3","files",a(o("fileId","9","sha256",H))));
        var snapshot=o("approvalContentPolicyVersion",version,"signatureId","8","signedDossierManifestJson",manifest);
        var decision=MesProEdhrReleaseDecisionDO.builder().id(5L).releaseTransactionId(20L).batchExecutionId(30L)
                .signoffEvidenceHash(H).auditSnapshotJson(snapshot.toString()).build();
        var content=o("contentPolicyVersion",version,"workTask",o("batchExecutionId","30"),
                "finalization",o("materialManifest",ApprovalContentJson.parse(manifest)));
        when(signatures.requireVerifiedFact(8L)).thenReturn(fact);when(fact.tenantId()).thenReturn(1L);
        when(fact.subjectId()).thenReturn("EDHR_RELEASE:20");when(fact.evidenceHash()).thenReturn(H);
        when(fact.canonicalContentJson()).thenReturn(o("action","APPROVE","approvalContent",content).toString());
        assertEquals(manifest,reader.read(decision,20L,30L,1L));verify(semantic).validate(content);
        assertThrows(IllegalStateException.class,()->reader.read(decision,20L,30L,2L));
        snapshot.put("approvalContentPolicyVersion",version.equals(EdhrReleaseContentVersions.ACTIVE_V2)
                ? EdhrReleaseContentVersions.MISSING_PICK_V3 : EdhrReleaseContentVersions.ACTIVE_V2);
        decision.setAuditSnapshotJson(snapshot.toString());
        assertThrows(IllegalStateException.class,()->reader.read(decision,20L,30L,1L));
        snapshot.put("approvalContentPolicyVersion",version);
        snapshot.put("signedDossierManifestJson","{}");decision.setAuditSnapshotJson(snapshot.toString());
        assertThrows(IllegalStateException.class,()->reader.read(decision,20L,30L,1L));
    }
    @Test
    void historyValidatesTheFrozenMissingPickSnapshotWithoutConsultingLiveBindings() {
        var signatures = mock(ElectronicSignatureVerifiedFactService.class);
        var reader = new EdhrSignedDossierReader(signatures,
                new EdhrReleaseContentSemanticValidator(new EdhrReleaseContentPolicy()));
        var fact = mock(VerifiedSignatureFact.class);
        when(signatures.requireVerifiedFact(8L)).thenReturn(fact);
        when(fact.tenantId()).thenReturn(1L);
        when(fact.subjectId()).thenReturn("EDHR_RELEASE:20");
        when(fact.evidenceHash()).thenReturn(H);
        var frozen = missingPickSnapshot();
        var exceptions = frozen.withArray("orderExceptions");
        exceptions.add(o("code", "ROUTE_VERSION_CHANGED", "message", "90 -> 116"));
        for (int i = 1; i <= 9; i++) {
            exceptions.add(o("code", "PICK_LIST_MATERIAL_CONFLICT", "message", "Material " + i + ": unit mismatch"));
        }
        var content = missingPickContent(frozen);
        var dossier = (com.fasterxml.jackson.databind.node.ObjectNode) content.at("/finalization/materialManifest");
        dossier.putArray("files");
        dossier.remove("manifestHash");
        dossier.put("manifestHash", ApprovalContentJson.hash(dossier));
        String manifest = ApprovalContentJson.canonical(dossier);
        var snapshot = o("approvalContentPolicyVersion", EdhrReleaseContentVersions.MISSING_PICK_V3,
                "signatureId", "8", "signedDossierManifestJson", manifest);
        var decision = MesProEdhrReleaseDecisionDO.builder().id(5L).releaseTransactionId(20L).batchExecutionId(30L)
                .signoffEvidenceHash(H).auditSnapshotJson(snapshot.toString()).build();
        when(fact.canonicalContentJson()).thenReturn(ApprovalContentJson.canonical(o("action", "APPROVE", "approvalContent", content)));
        assertEquals(manifest, reader.read(decision, 20L, 30L, 1L));

        var frozenText = content.at("/finalization/completionBackfillReceipt/formalSourceSnapshotJsonRaw").textValue();
        assertEquals(12, ApprovalContentJson.parse(frozenText).path("orderExceptions").size());
        frozen.remove("orderExceptions");
        ((com.fasterxml.jackson.databind.node.ObjectNode) content.at("/finalization/completionBackfillReceipt"))
                .put("formalSourceSnapshotJsonRaw", frozen.toString());
        when(fact.canonicalContentJson()).thenReturn(ApprovalContentJson.canonical(
                o("action", "APPROVE", "approvalContent", content)));
        assertThrows(IllegalArgumentException.class, () -> reader.read(decision, 20L, 30L, 1L));
    }

    @Test void historicalAbsenceIsExplicitAndUnknownPolicyFails() {
        var signatures=mock(ElectronicSignatureVerifiedFactService.class);
        var reader=new EdhrSignedDossierReader(signatures,mock(EdhrReleaseContentSemanticValidator.class));
        var decision=MesProEdhrReleaseDecisionDO.builder().releaseTransactionId(20L).batchExecutionId(30L).auditSnapshotJson("{}").build();
        assertNull(reader.read(decision,20L,30L,1L));verifyNoInteractions(signatures);
        decision.setAuditSnapshotJson(o("approvalContentPolicyVersion","unknown").toString());
        assertThrows(IllegalStateException.class,()->reader.read(decision,20L,30L,1L));
    }
}
