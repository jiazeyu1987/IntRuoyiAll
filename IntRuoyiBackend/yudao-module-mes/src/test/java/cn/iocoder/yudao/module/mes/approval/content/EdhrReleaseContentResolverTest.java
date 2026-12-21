package cn.iocoder.yudao.module.mes.approval.content;

import cn.iocoder.yudao.module.bpm.approval.content.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseCheckItemMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseMaterialGateReceipt;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import com.fasterxml.jackson.databind.node.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real projection/validators/precheck reader. Owner provenance and file APIs are explicit boundary doubles. */
class EdhrReleaseContentResolverTest {
    @Test void activePrecheckAcceptsProducerOmittedNullButNeverAnIndependentGateHash() throws Exception {
        var f = new Fixture(true, true);
        f.checks.removeIf(row -> row.getCheckCode().startsWith("DOSSIER_"));
        f.release.setRequiredCheckCount(6);
        var raw = (ObjectNode) ApprovalContentJson.parse(f.release.getPrecheckSnapshotJson());
        var items = a();
        for (var row : f.checks) items.add(o("checkCode", row.getCheckCode(), "checkResult", row.getCheckResult(),
                "severity", row.getSeverity(), "responsibilityModule", row.getResponsibilityModule(), "sourceObjectCode", row.getSourceObjectCode()));
        raw.set("items", items);
        var producerTime = ApprovalContentJson.parse(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                Map.of("checkedAt", f.release.getLastPrecheckAt()))).get("checkedAt");
        assertTrue(producerTime.isIntegralNumber());
        raw.set("checkedAt", producerTime);
        raw.put("evidencePolicy", "ACTIVE_ORDER_FORMAL_FACTS_V1").put("formalFactsHash", "ACTIVE_ORDER_FACTS:" + H);
        var mapper = mock(MesProEdhrReleaseCheckItemMapper.class);
        when(mapper.selectCurrentOpen(f.release.getId(), false)).thenReturn(f.checks);
        var reader = new EdhrReleasePrecheckContentReader(mapper);
        raw.remove("materialGateManifestHash");
        f.release.setPrecheckSnapshotJson(raw.toString());
        assertEquals(6, reader.read(f.release, false).path("items").size());
        raw.put("checkedAt", producerTime.longValue() + 1000);
        f.release.setPrecheckSnapshotJson(raw.toString());
        assertThrows(IllegalArgumentException.class, () -> reader.read(f.release, false));
        raw.set("checkedAt", producerTime);
        raw.putNull("materialGateManifestHash");
        f.release.setPrecheckSnapshotJson(raw.toString());
        assertEquals(6, reader.read(f.release, false).path("items").size());
        raw.put("materialGateManifestHash", H);
        f.release.setPrecheckSnapshotJson(raw.toString());
        assertThrows(IllegalArgumentException.class, () -> reader.read(f.release, false));
        raw.remove("materialGateManifestHash"); raw.remove("evidencePolicy"); raw.remove("formalFactsHash");
        f.release.setPrecheckSnapshotJson(raw.toString());
        assertThrows(IllegalArgumentException.class, () -> reader.read(f.release, false));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"95","94"})
    void activeOrderFactsBindDossierFilesRevisionAndHashWithoutMaterialGate(String uploadApplicationId) throws Exception {
        var f = activeFixture(uploadApplicationId);
        var prepared=f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null);
        assertEquals("approval-content-active-order-v2",prepared.contentPolicyVersion());
        assertEquals(1,prepared.attachments().size());
        var content=ApprovalContentJson.parse(prepared.canonicalBusinessContentJson());
        assertTrue(content.at("/finalization/materialManifest/files").isArray());
        assertEquals(uploadApplicationId,content.at("/finalization/materialManifest/files/0/applicationId").asText());
        assertEquals("95",content.at("/finalization/applicationId").asText());
        var withoutOptionalFiles=content.deepCopy();
        var emptyManifest=(ObjectNode)withoutOptionalFiles.at("/finalization/materialManifest");
        emptyManifest.set("files",a());emptyManifest.remove("manifestHash");
        emptyManifest.put("manifestHash",ApprovalContentJson.hash(emptyManifest));
        assertDoesNotThrow(()->f.semantic.validate(withoutOptionalFiles));
        var foreign=content.deepCopy();
        ((ObjectNode)foreign.at("/finalization/materialManifest/files/0")).put("activeOrderId","61");
        var foreignManifest=(ObjectNode)foreign.at("/finalization/materialManifest");
        foreignManifest.remove("manifestHash");foreignManifest.put("manifestHash",ApprovalContentJson.hash(foreignManifest));
        assertThrows(IllegalArgumentException.class,()->f.semantic.validate(foreign));
        assertEquals(6,content.at("/release/precheckSnapshot/items").size());
        // 上市审批保留完工异常，不能把有异常的结果改写为通过。
        var warned = withoutOptionalFiles.deepCopy();
        for (var item : warned.at("/release/precheckSnapshot/items")) {
            var row = (ObjectNode) item;
            var original = row.path("result").asText();
            row.put("result", "WARNING");
            if (java.util.Set.of("DHR_COMPLETENESS", "DEVIATION_CLOSED", "INVENTORY_CONSISTENCY")
                    .contains(row.path("code").asText())) {
                assertNotEquals(f.semantic.subjectVersion(withoutOptionalFiles, guard()),
                        f.semantic.subjectVersion(warned, guard()));
            } else {
                assertThrows(IllegalArgumentException.class, () -> f.semantic.validate(warned));
            }
            row.put("result", "UNKNOWN");
            assertThrows(IllegalArgumentException.class, () -> f.semantic.validate(warned));
            row.put("result", original);
        }
        assertDevelopmentAuditScope(f, content);
        verifyNoInteractions(f.materials,f.files);
        String beforeVersion = f.semantic.subjectVersion(content, guard());
        var manifest = (ObjectNode) content.at("/finalization/materialManifest");
        manifest.put("revision","1");manifest.remove("manifestHash");manifest.put("manifestHash",ApprovalContentJson.hash(manifest));
        assertNotEquals(beforeVersion,f.semantic.subjectVersion(content,guard()));
        ((ObjectNode)content.at("/finalization/materialManifest/files/0")).put("sha256","b".repeat(64));
        assertThrows(IllegalArgumentException.class,()->f.semantic.validate(content));
        ((ObjectNode)content).put("contentPolicyVersion","approval-content-v1");
        assertThrows(IllegalArgumentException.class,()->f.semantic.validate(content));
    }
    private static Fixture activeFixture(String uploadApplicationId) throws Exception {
        var f=new Fixture(true,true);
        var old=f.releases.readForApproval(10L,2L,false);
        f.checks.removeIf(row -> row.getCheckCode().startsWith("DOSSIER_"));
        f.release.setRequiredCheckCount(6);
        var raw=(ObjectNode)ApprovalContentJson.parse(f.release.getPrecheckSnapshotJson());
        var items=a();
        for(var row:f.checks) items.add(o("checkCode",row.getCheckCode(),"checkResult",row.getCheckResult(),
                "severity",row.getSeverity(),"responsibilityModule",row.getResponsibilityModule(),"sourceObjectCode",row.getSourceObjectCode()));
        String factsHash="ACTIVE_ORDER_FACTS:"+H;
        raw.set("items",items);raw.putNull("materialGateManifestHash");raw.put("evidencePolicy","ACTIVE_ORDER_FORMAL_FACTS_V1").put("formalFactsHash",factsHash);
        f.release.setPrecheckSnapshotJson(raw.toString());
        var proof=new MesEdhrSourceCreationEvidence("COMPLETION_MAIN_V1",80L,"80","1",H,81L,H);
        var fact=new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrVerifiedActiveOrderReleaseFact(
                95L,30L,factsHash,H,proof,96L,H,97L);
        var graph=new MesEdhrApprovalFinalizationGraph(old.tenantId(),old.task(),old.transaction(),old.batch(),true,
                old.origin(),old.sourceContext(),null,old.sourceCreationEvidence(),95L,1L,fact);
        when(f.releases.readForApproval(10L,2L,false)).thenReturn(graph);
        when(f.releases.readForApproval(10L,2L,true)).thenReturn(graph);
        var manifest=o("tenantId","1","activeOrderId","60","applicationId","95","batchExecutionId","30","revision","0","files",a(o("attachmentId","501","activeOrderId","60","applicationId",uploadApplicationId,
                "categoryKey","STERILIZATION_FILE","fileId","601","fileName","灭菌报告.pdf","fileSize","12","contentType","application/pdf","sha256",H)));
        manifest.put("manifestHash",ApprovalContentJson.hash(manifest));
        var dossiers=mock(EdhrActiveOrderDossierManifest.class);
        when(dossiers.read(eq(1L),eq(60L),eq(95L),eq(30L),anyBoolean())).thenReturn(new EdhrActiveOrderDossierManifest.Snapshot(manifest,List.of(new PreviewAttachment("601","灭菌报告.pdf","501",H,"12","application/pdf","https://test.invalid/601"))));
        org.springframework.test.util.ReflectionTestUtils.setField(f.resolver,"dossierManifest",dossiers);
        clearInvocations(f.materials,f.files);
        return f;
    }
    private void assertDevelopmentAuditScope(Fixture f, com.fasterxml.jackson.databind.JsonNode content) {
        var developmentContent = content.deepCopy();
        var developmentFacts = (ObjectNode) developmentContent.at("/finalization/activeOrderFormalFacts");
        developmentFacts.put("completionCreationEventId", "-80").put("completionCreationEventHash", "DEVELOPMENT_DISABLED")
                .put("pqcCreationEventId", "-96");
        assertThrows(IllegalArgumentException.class, () -> f.semantic.validate(developmentContent));
        try (var mode = mockStatic(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.class)) {
            mode.when(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode::disabled).thenReturn(true);
            assertDoesNotThrow(() -> f.semantic.validate(developmentContent));
            developmentFacts.put("pqcSignatureId", "-96");
            assertThrows(IllegalArgumentException.class, () -> f.semantic.validate(developmentContent));
            developmentFacts.put("pqcSignatureId", "96").put("sourceSnapshotHash", "DEVELOPMENT_DISABLED");
            assertThrows(IllegalArgumentException.class, () -> f.semantic.validate(developmentContent));
        }
    }

    @Test void conflictingPickEvidenceLogsOnlySafeReferencesAndTheFailedCheck() throws Exception {
        var f = activeFixture("94");
        var receipt = f.completion.requireVerifiedByReceiptId(80L, 1L).receipt();
        receipt.setPickListSources(List.of()).setFormalSourceSnapshotJson("private-frozen-snapshot");
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ApprovalReviewDiagnostics.class);
        var events = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> f.resolver.prepare(2L, "EDHR_WORK_TASK", "10", null));
            assertEquals("EDHR_PICKLIST_EXCEPTION_MISMATCH", failure.getMessage());
            String line = events.list.stream().map(e -> e.getFormattedMessage())
                    .filter(message -> message.contains("event=FAILED")).findFirst().orElseThrow();
            for (String expected : List.of("operation=MARKET_RELEASE_PREVIEW", "taskId=10", "batchId=30",
                    "applicationId=95", "completionReceiptId=80", "pickSourceCount=0", "missingPickOrigin=0",
                    "stage=SELECT_CONTENT_POLICY", "check=EMPTY_PICKS_WITHOUT_MISSING_ORIGIN")) {
                assertTrue(line.contains(expected), expected);
            }
            assertFalse(line.contains("private-frozen-snapshot"));
            assertFalse(line.contains(failure.getMessage()));
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    @Test void onlyVerifiedMissingPickProjectsV3ForPreviewAndLock() throws Exception {
        var f = activeFixture("94");
        var graph = f.releases.readForApproval(10L, 2L, false);
        var receipt = f.completion.requireVerifiedByReceiptId(80L, 1L).receipt();
        receipt.setFormalSourceSnapshotJson(missingPickSnapshot().toString()).setRouteVersionId(90L);
        graph.batch().setRouteVersionId(116L);
        assertThrows(IllegalArgumentException.class, () -> f.resolver.prepare(2L, "EDHR_WORK_TASK", "10", null));
        receipt.setPickListSources(List.of());
        graph.origin().setRelationReason("PICK_LIST_MISSING");
        f.release.setInventoryStatus("WARNING");
        var raw = (ObjectNode) ApprovalContentJson.parse(f.release.getPrecheckSnapshotJson());
        for (var check : f.checks) if ("INVENTORY_CONSISTENCY".equals(check.getCheckCode())) {
            check.setCheckResult("WARNING").setSeverity("WARNING");
        }
        for (var item : raw.get("items")) if ("INVENTORY_CONSISTENCY".equals(item.path("checkCode").textValue())) {
            ((ObjectNode) item).put("checkResult", "WARNING").put("severity", "WARNING");
        }
        f.release.setPrecheckSnapshotJson(raw.toString());
        var prepared = f.resolver.prepare(2L, "EDHR_WORK_TASK", "10", null);
        assertEquals("approval-content-active-order-v3", prepared.contentPolicyVersion());
        assertEquals(1, prepared.attachments().size());
        assertEquals(prepared.contentHash(), f.resolver.lockAndAuthorize(2L, prepared.identity()).contentHash());
        var projected = ApprovalContentJson.parse(prepared.canonicalBusinessContentJson());
        assertDevelopmentAuditScope(f, projected);
        assertEquals(a(), projected.at("/finalization/completionBackfillReceipt/pickListSources"));
        assertEquals("WARNING", projected.at("/release/precheckSnapshot/items/3/result").textValue());
        receipt.setBatchPickListRelationId(84L);
        assertThrows(IllegalArgumentException.class, () -> f.resolver.prepare(2L, "EDHR_WORK_TASK", "10", null));
        receipt.setBatchPickListRelationId(null).setPickListSources(null);
        assertThrows(IllegalArgumentException.class, () -> f.resolver.prepare(2L, "EDHR_WORK_TASK", "10", null));
        verifyNoInteractions(f.materials, f.files);
    }
    @Test void activeBranchesProjectExactOwnerReceiptAndFourVerifiedFileContents() throws Exception {
        for(boolean active:new boolean[]{true})for(boolean managed:new boolean[]{true,false}){
            var f=new Fixture(active,managed);var result=f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null);
            assertEquals(ApprovalContentJson.canonical(f.root),result.canonicalBusinessContentJson());
            assertEquals(ApprovalContentJson.hash(f.root),result.contentHash());
            assertEquals(f.semantic.subjectVersion(f.root,guard()),result.subjectVersion());
            assertEquals(4,result.attachments().size());assertEquals(List.of("APPROVE"),result.allowedActions());
            verify(f.completion).requireVerifiedByReceiptId(80L,1L);
            verify(f.rows).selectCurrentOpen(20L,false);
            for(int i=0;i<4;i++)verify(f.files).getFileContent(1L,"report-"+i);
            assertEquals(result.contentHash(),f.resolver.lockAndAuthorize(2L,result.identity()).contentHash());
            verify(f.rows).selectCurrentOpen(20L,true);
            verify(f.releases).readForApproval(10L,2L,true);
        }
    }
    @Test void retiredIndependentApprovalCannotLoadOrApproveReceipt() throws Exception {
        var f=new Fixture(false,true);
        assertThrows(IllegalArgumentException.class,()->f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
        verifyNoInteractions(f.completion,f.materials,f.files);
    }
    @Test void changedFilesAndChangedMaterialManifestAreRejected() throws Exception {
        var f=new Fixture(true,false);when(f.files.getFileContent(1L,"report-0")).thenReturn("tampered".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var tampered=f;assertThrows(IllegalArgumentException.class,()->tampered.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
        f=new Fixture(true,true);when(f.materials.evaluate(30L)).thenReturn(new MesProEdhrFourMaterialGateResult("MATERIALS_READY",true,"b".repeat(64),f.attachments));
        var changed=f;assertThrows(IllegalArgumentException.class,()->changed.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
    }
    @Test void currentRowsMustMatchFrozenSnapshotAndPersistedCounts() throws Exception {
        var f=new Fixture(true,false);f.checks.get(0).setCheckResult("FAIL");var changed=f;
        assertThrows(IllegalArgumentException.class,()->changed.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
        f=new Fixture(true,false);f.release.setRequiredCheckCount(9);var wrongCount=f;
        assertThrows(IllegalArgumentException.class,()->wrongCount.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
    }
    @Test void unregisteredScopeAndDifferentTaskIdentityCannotBePrepared() throws Exception {
        var f=new Fixture(true,false);f.task.setResponsibilityScopeJson("{}");
        assertThrows(IllegalArgumentException.class,()->f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null));
        assertThrows(IllegalArgumentException.class,()->f.resolver.prepare(2L,"EDHR_WORK_TASK","010",null));
        assertThrows(IllegalArgumentException.class,()->f.resolver.prepare(2L,"EDHR_WORK_TASK","10","bpm-1"));
    }
    @Test void formalLargeLongStringsAndIntegralIdsProjectWithoutPrecisionLoss() throws Exception {
        var f=new Fixture(true,false);
        var fact=f.completion.requireVerifiedByReceiptId(80L,1L);
        fact.receipt().setBatchRecordSourceIdsJson("[\"9223372036854775807\",82]");
        fact.receipt().setProcessInspectionSourceIdsJson("[\"9007199254740992\"]");
        var result=f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null);
        var projected=ApprovalContentJson.parse(result.canonicalBusinessContentJson());
        assertEquals(a("9223372036854775807","82"),projected.at("/finalization/completionBackfillReceipt/batchRecordSourceIds"));
        assertEquals(a("9007199254740992"),projected.at("/finalization/completionBackfillReceipt/processInspectionSourceIds"));
        assertEquals(ApprovalContentJson.hash(projected),result.contentHash());
        assertEquals(H,projected.at("/finalization/completionBackfillReceipt/receiptHash").asText());
        assertEquals(FILE_HASH,projected.at("/finalization/materialManifest/materials/0/sha256").asText());
    }
    @Test void malformedFormalSourceIdArraysFailActualResolver() throws Exception {
        for(String raw:new String[]{"[\"0\"]","[\"01\"]","[\"-1\"]","[\"1.0\"]","[\"\"]","[\" 1\"]","[\"9223372036854775808\"]","[-1]","[0]","[1.5]","[9223372036854775808]","[null]","[true]","[{}]","{}","[]"}){
            var f=new Fixture(true,false);f.completion.requireVerifiedByReceiptId(80L,1L).receipt().setBatchRecordSourceIdsJson(raw);
            assertThrows(IllegalArgumentException.class,()->f.resolver.prepare(2L,"EDHR_WORK_TASK","10",null),raw);
        }
    }
    private static final class Fixture {
        final ObjectNode root;
        final MesProEdhrReleaseService releases=mock(MesProEdhrReleaseService.class);
        final MesProEdhrReleaseCheckItemMapper rows=mock(MesProEdhrReleaseCheckItemMapper.class);
        final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completion=mock(MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort.class);
        final MesProEdhrFourMaterialGateService materials=mock(MesProEdhrFourMaterialGateService.class);
        final FileService files=mock(FileService.class);
        final EdhrReleaseContentSemanticValidator semantic=new EdhrReleaseContentSemanticValidator(new EdhrReleaseContentPolicy());
        final List<MesProEdhrReleaseCheckItemDO> checks=new ArrayList<>();
        final List<MesProBatchRecordExecutionAttachmentDO> attachments=new ArrayList<>();
        final MesProEdhrReleaseTransactionDO release;
        final MesProEdhrWorkTaskDO task;
        final EdhrReleaseContentResolver resolver;
        Fixture(boolean active,boolean managed) throws Exception {
            root=content(active,managed);
            var t=root.get("workTask").deepCopy();((ObjectNode)t).put("taskType","RELEASE_APPROVE");
            ((ObjectNode)t).put("candidateSourceType",managed?"ROLE_GROUP":"USER").put("candidateSourceId",2L).put("candidateUserSnapshot","2,3")
                .put("responsibilitySourceType","ROLE").put("responsibilitySourceKey",managed?"MES_MANAGEMENT_REPRESENTATIVE":"QA").put("responsibilitySourceVersion",H).put("responsibilitySourceDigest",H);
            task=map(t,MesProEdhrWorkTaskDO.class);
            var r=(ObjectNode)root.get("release").deepCopy();
            r.put("batchExecutionId",30L).put("workOrderId",70L).put("batchExecutionCode","EXEC-30").put("batchCode","LOT-30").put("workOrderCode","WO-70")
                .put("productId",92L).put("productCode","PRODUCT-92").put("productName","device").put("routeId",90L).put("routeCode","ROUTE-90").put("routeName","device route")
                .put("requiredCheckCount",10).put("failedCheckCount",0).put("blockingCheckCount",0);
            release=map(r,MesProEdhrReleaseTransactionDO.class);release.setLastPrecheckAt(LocalDateTime.of(2026,10,10,10,0));
            var rawItems=a();int index=0;
            for(String code:CHECKS){
                checks.add(map(o("id",100+index++,"releaseTransactionId",20,"checkCode",code,"checkResult","PASS","severity","INFO","responsibilityModule","MES","sourceObjectCode","report-1","sourceObjectType","REPORT","sourceObjectId","report-1","evidenceHash",H),MesProEdhrReleaseCheckItemDO.class));
                checks.get(checks.size()-1).setCheckedAt(release.getLastPrecheckAt());
                rawItems.add(o("checkCode",code,"checkResult","PASS","severity","INFO","responsibilityModule","MES","sourceObjectCode","report-1"));
            }
            release.setPrecheckSnapshotJson(o("batchExecutionId",30,"releaseStatus","PENDING_APPROVAL","checkedAt","2026-10-10T10:00:00","materialGateManifestHash",H,"items",rawItems).toString());
            when(rows.selectCurrentOpen(20L,false)).thenReturn(checks);when(rows.selectCurrentOpen(20L,true)).thenReturn(checks);
            var batch=map(guard(),MesProEdhrBatchExecutionDO.class);batch.setRouteSnapshotJson("{}");
            var origin=map(root.at("/finalization/origin"),MesProEdhrBatchExecutionOriginDO.class);
            var trace=map(root.at("/finalization/trace"),MesProEdhrBatchTraceSourcePrecheckRespVO.class);
            var materialReceipt=map(root.at("/finalization/materialManifest"),MesReleaseMaterialGateReceipt.class);
            var provenance=new MesEdhrSourceCreationEvidence("TEST_BOUNDARY",50L,"receipt-50","1",H,81L,H);
            var graph=new MesEdhrApprovalFinalizationGraph(1L,task,release,batch,managed,origin,trace,new MesEdhrVerifiedMaterialGateFact(materialReceipt,provenance),provenance,managed?95L:null,active?1L:null);
            when(releases.readForApproval(10L,2L,false)).thenReturn(graph);when(releases.readForApproval(10L,2L,true)).thenReturn(graph);
            if(active){
                var c=(ObjectNode)root.at("/finalization/completionBackfillReceipt").deepCopy();
                c.put("createdAt","2026-10-10T10:00:00").put("formalSourceSnapshotJson",c.get("formalSourceSnapshotJsonRaw").asText()).put("signatureSnapshotJson",c.get("signatureSnapshotJsonRaw").asText()).put("lossConditionFactsJson","[]").put("zeroLossConfirmationSnapshot",c.get("zeroLossConfirmationSnapshotRaw").asText()).put("batchRecordSourceIdsJson","[82]").put("processInspectionSourceIdsJson","[83]");
                when(completion.requireVerifiedByReceiptId(80L,1L)).thenReturn(new MesEdhrVerifiedCompletionReceiptFact(map(c,MesFlow6CompletionBackfillReceipt.class),provenance,"completion-1"));
            }
            index=0;for(var m:root.at("/finalization/materialManifest/materials")){
                var n=(ObjectNode)m.deepCopy();n.put("id",200+index);
                attachments.add(map(n,MesProBatchRecordExecutionAttachmentDO.class));
                var file=map(o("id",300+index,"configId",1,"path","report-"+index,"size",BYTES.length,"url","https://files.invalid/report-"+index),FileDO.class);
                when(files.getFile(300L+index)).thenReturn(file);when(files.getFileContent(1L,"report-"+index)).thenReturn(BYTES);
                when(files.presignGetUrl(file.getUrl(),900)).thenReturn("https://files.invalid/signed-"+index++);
            }
            when(materials.evaluate(30L)).thenReturn(new MesProEdhrFourMaterialGateResult("MATERIALS_READY",true,H,attachments));
            resolver=new EdhrReleaseContentResolver(releases,new EdhrReleasePrecheckContentReader(rows),semantic,completion,materials,files);
        }
    }
}
