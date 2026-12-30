package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesReleasedRecordCorrectionServiceTest {
    private final MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
    private final MesProEdhrReleaseTransactionMapper releases = mock(MesProEdhrReleaseTransactionMapper.class);
    private final MesProEdhrBatchActiveOrderDetailService details = mock(MesProEdhrBatchActiveOrderDetailService.class);
    private final MesMarketReleaseAccess access = mock(MesMarketReleaseAccess.class);
    private final MesProBatchRecordExecutionSignatureService signatures = mock(MesProBatchRecordExecutionSignatureService.class);
    private final MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO().setStatus(40);
    private final MesProEdhrReleaseTransactionDO release = new MesProEdhrReleaseTransactionDO().setId(9L).setReleaseStatus("RELEASED");
    private final MesTeamLeaderActiveOrderDetail snapshot = new MesTeamLeaderActiveOrderDetail();
    private JdbcTemplate jdbc;
    private MesReleasedRecordCorrectionService service;

    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(4L);
        jdbc = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa",""));
        // H2 stores a bound JSON string as a JSON string literal; use text to represent MySQL's returned JSON document.
        for (String name : List.of("20261130_mes_released_parameter_revision.sql","20261130_mes_released_record_revision.sql"))
            jdbc.execute(Files.readString(Path.of("../sql/mysql/"+name)).replace("JSON NOT NULL","VARCHAR NOT NULL"));
        jdbc.execute("CREATE TABLE system_electronic_signature(id BIGINT,tenant_id BIGINT,actor_id BIGINT,deleted INT,module_code VARCHAR,action_code VARCHAR,signed_at TIMESTAMP,business_occurred_at TIMESTAMP)");
        jdbc.execute("INSERT INTO system_electronic_signature VALUES(99,4,3,0,'MES','FIELD_CHANGE','2026-12-30 11:00:00','2026-12-29 09:00:00')");
        snapshot.setWorkOrderCode("VALUE-001");
        var p = new MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail().setDeviceId(2L).setParameterCode("TEMP").setValue(new BigDecimal("12.0"));
        snapshot.setProcesses(List.of(new MesTeamLeaderActiveOrderDetail.ProcessDetail().setRouteProcessId(7L)
                .setSubmissions(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionDetail().setEventId(8L).setDeviceParameters(List.of(p))))));
        when(batches.selectById(1L)).thenReturn(batch);
        when(batches.selectByTenantIdAndIdForUpdate(4L,1L)).thenReturn(batch);
        when(releases.selectByBatchExecutionId(1L)).thenReturn(release);
        when(details.getReadableDetail(1L)).thenReturn(snapshot);
        when(signatures.recordFieldChangeSignature(any())).thenReturn(new MesProBatchRecordExecutionFieldAuditSignatureResult()
                .setActorId(3L).setActorName("审核员").setSignedAt(LocalDateTime.now()).setSignatureId(99L));
        service = new MesReleasedRecordCorrectionService(jdbc,batches,releases,details,access,signatures,List.of((MesReleasedCorrectionFieldProvider) (id, view) -> List.of(new MesReleasedCorrectionField(
                "{\"scope\":\"test\",\"field\":\"text\"}", "基本信息", "测试字段", "text", view.getWorkOrderCode(), List.of(), null,
                true, "测试复核", value -> {}, value -> view.setWorkOrderCode((String) value)))));
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); }
    private MesReleasedRecordCorrectionService.FieldView field(String group) {
        return service.list(1L).stream().filter(f -> f.group().startsWith(group)).findFirst().orElseThrow();
    }
    private void change(MesReleasedRecordCorrectionService.FieldView field,Object value) {
        service.change(new MesReleasedRecordCorrectionService.Change(1L,field.fieldKey(),field.revision(),value,"核对原始记录","test"));
    }
    @Test void appendsHistoryAndPreservesSignedSourceAndTenantBoundary() {
        var original = field("基本信息");
        change(original,"VALUE-002");
        assertThrows(ServiceException.class,() -> change(original,"VALUE-003"));
        change(field("基本信息"),"VALUE-003");
        var current = field("基本信息");
        assertEquals("VALUE-001",current.originalValue());
        assertEquals("VALUE-003",current.currentValue());
        assertEquals(2,current.history().size());
        assertEquals("VALUE-002",current.history().get(1).beforeValue());
        assertEquals("审核员",current.history().get(1).actorName());
        assertEquals("VALUE-001",snapshot.getWorkOrderCode());
        TenantContextHolder.setTenantId(5L);
        assertEquals(0,field("基本信息").revision());
        assertThrows(ServiceException.class,() -> change(field("基本信息"),"VALUE-004"));
    }
    @Test void retiredUdiHistoryDoesNotAppearOrBlockOtherFields() {
        String identity = "{\"scope\":\"basic\",\"field\":\"udiControlDocumentNo\"}";
        jdbc.update("INSERT INTO mes_released_record_revision (tenant_id,batch_id,field_key,field_identity,revision,release_id,before_value,after_value,reason,actor_id,actor_name,signed_at,signature_id,review_required,review_reason) VALUES (4,1,?,?,1,9,?,?,'原始更正',3,'审核员',CURRENT_TIMESTAMP,99,TRUE,'复核')",
                MesReleasedRecordCorrectionService.key(identity), identity, "\"OLD\"", "\"NEW\"");
        assertTrue(service.list(1L).stream().noneMatch(f -> f.identity().contains("udiControlDocumentNo")));
        assertThrows(ServiceException.class, () -> service.change(new MesReleasedRecordCorrectionService.Change(
                1L, MesReleasedRecordCorrectionService.key(identity), 1, "X", "原因", "test")));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_released_record_revision", Integer.class));
    }
    @Test void continuesExistingEquipmentHistoryAndRejectsNumericalNoop() {
        var f = field("生产设备参数");
        jdbc.update("INSERT INTO mes_released_parameter_revision (tenant_id,batch_id,field_key,revision,field_identity,release_id,before_value,after_value,reason,actor_id,actor_name,signed_at,signature_id) VALUES (4,1,?,1,?,9,'12.0','13','原始更正',3,'审核员',CURRENT_TIMESTAMP,99)",f.fieldKey(),f.identity().replace(",",", "));
        assertEquals(1,field("生产设备参数").revision());
        assertThrows(ServiceException.class,() -> change(field("生产设备参数"),"13.00"));
        change(field("生产设备参数"),"14");
        var current = field("生产设备参数");
        assertEquals(2,current.revision());
        assertEquals("13",current.history().get(1).beforeValue());
        assertEquals("14",current.currentValue());
        assertEquals(new BigDecimal("12.0"),snapshot.getProcesses().get(0).getSubmissions().get(0).getDeviceParameters().get(0).getValue());
    }
    @Test void rejectsUnreleasedFrozenUnknownAndDeniedActions() {
        var f = field("基本信息");
        release.setReleaseStatus("PENDING");
        assertThrows(ServiceException.class,() -> change(f,"A"));
        release.setReleaseStatus("RELEASED");
        batch.setStatus(60);
        assertNotNull(field("基本信息").blockedReason());
        assertThrows(ServiceException.class,() -> change(f,"A"));
        batch.setStatus(40);
        assertThrows(ServiceException.class,() -> service.change(new MesReleasedRecordCorrectionService.Change(1L,"0".repeat(64),0,"A","原因","test")));
        doThrow(new ServiceException(403,"只读")).when(access).requireWritable(1L);
        assertThrows(ServiceException.class,() -> change(f,"A"));
        verifyNoInteractions(signatures);
    }
    @Test void signatureFailureOrMissingEvidenceCannotAppendHistory() {
        var f = field("基本信息");
        change(f,"VALUE-002");
        when(signatures.recordFieldChangeSignature(any())).thenThrow(new ServiceException(403,"签名失败"));
        assertThrows(ServiceException.class,() -> change(field("基本信息"),"VALUE-003"));
        doReturn(new MesProBatchRecordExecutionFieldAuditSignatureResult()).when(signatures).recordFieldChangeSignature(any());
        assertThrows(IllegalStateException.class,() -> change(field("基本信息"),"VALUE-003"));
        assertEquals(1,field("基本信息").revision());
        assertEquals("VALUE-002",field("基本信息").currentValue());
    }
    @Test void corruptIdentityAndRevisionAreExplicitFailures() {
        change(field("基本信息"),"VALUE-002");
        jdbc.update("UPDATE mes_released_record_revision SET field_identity='{}'");
        assertThrows(ServiceException.class,() -> service.list(1L));
        assertThrows(ServiceException.class,() -> service.change(new MesReleasedRecordCorrectionService.Change(1L,MesReleasedRecordCorrectionService.key("{\"scope\":\"test\",\"field\":\"text\"}"),1,"X","原因","test")));
        jdbc.update("UPDATE mes_released_record_revision SET revision=3");
        assertThrows(ServiceException.class,() -> service.list(1L));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"success", "signatureFailure", "missingEvidence", "staleRevision", "bindFailure", "foreignSource", "staleContext", "invalidStoredFile"})
    void releasedAttachmentUploadSignsExactVersionAndStopsOnFailure(String scenario) {
        var actor = new cn.iocoder.yudao.framework.security.core.LoginUser();
        actor.setId(3L);
        actor.setTenantId(4L);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(actor, null, List.of()));
        try {
            var originals = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDossierFileMapper.class);
            var files = mock(MesReleasedAttachmentFileMapper.class);
            var applications = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper.class);
            var staging = mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesDossierUploadStagingService.class);
            var transactions = new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource());
            snapshot.setActiveOrderId(10L);
            var source = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDossierFileDO();
            source.setId(7L); source.setActiveOrderId(10L); source.setCategoryKey("OTHER_FILE");
            source.setFileId(70L); source.setFileName("original.pdf"); source.setSha256("original-hash");
            when(originals.selectById(7L)).thenReturn(source);
            when(originals.selectListByActiveOrderId(10L)).thenReturn(List.of(source));
            var binding = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO();
            binding.setActiveOrderId(10L); binding.setBatchExecutionId(1L);
            when(applications.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(binding));
            var provider = new MesReleasedAttachmentFieldProvider(originals, files);
            service = new MesReleasedRecordCorrectionService(jdbc, batches, releases, details, access, signatures, List.of(provider));
            var upload = new MesReleasedAttachmentService(service, staging, files, applications, originals, transactions);
            byte[] content = new byte[]{1, 2, 3, 4};
            var stored = cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO.builder().id(80L).configId(1L)
                    .path("released/test.pdf").url("/test/released.pdf").name("replacement.pdf")
                    .type("application/pdf").size(4L).build();
            var staged = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesDossierUploadStagingService.Staged(90L, stored);
            when(staging.upload(3L, 10L, "OTHER_FILE", "replacement.pdf", "application/pdf", content)).thenAnswer(call -> {
                if ("staleContext".equals(scenario)) source.setActiveOrderId(11L);
                return staged;
            });
            jdbc.execute("CREATE TABLE released_attachment_test_version (id BIGINT PRIMARY KEY)");
            when(files.insert(any(MesReleasedAttachmentFileDO.class))).thenAnswer(call -> {
                assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                MesReleasedAttachmentFileDO row = call.getArgument(0);
                row.setId(8L); row.setTenantId(4L);
                jdbc.update("INSERT INTO released_attachment_test_version VALUES (8)");
                when(files.selectById(8L)).thenReturn(row);
                return 1;
            });
            var signedAt = LocalDateTime.of(2026, 1, 2, 10, 0);
            when(signatures.recordFieldChangeSignature(any())).thenAnswer(call -> {
                assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                return new MesProBatchRecordExecutionFieldAuditSignatureResult().setActorId(3L).setActorName("审核员")
                        .setSignedAt(signedAt).setSignatureId(99L);
            });
            if ("signatureFailure".equals(scenario))
                doThrow(new ServiceException(403, "签名失败")).when(signatures).recordFieldChangeSignature(any());
            if ("missingEvidence".equals(scenario))
                doReturn(new MesProBatchRecordExecutionFieldAuditSignatureResult()).when(signatures).recordFieldChangeSignature(any());
            if ("bindFailure".equals(scenario))
                doThrow(new IllegalStateException("文件绑定失败")).when(staging).bind(staged, 3L, 10L);
            if ("foreignSource".equals(scenario)) source.setActiveOrderId(11L);
            if ("invalidStoredFile".equals(scenario)) stored.setSize(5L);
            int revision = "staleRevision".equals(scenario) ? 1 : 0;
            Runnable command = () -> upload.upload(1L, 10L, "OTHER_FILE", 7L, revision,
                    "替换放行后附件", " exact credential ", "replacement.pdf", "application/pdf", content);
            if ("success".equals(scenario)) {
                command.run();
                var signature = org.mockito.ArgumentCaptor.forClass(MesProBatchRecordExecutionFieldAuditSignatureCommand.class);
                verify(signatures).recordFieldChangeSignature(signature.capture());
                assertEquals(" exact credential ", signature.getValue().getPassword());
                assertEquals("RELEASED_RECORD", signature.getValue().getReasonCategory());
                assertEquals("替换放行后附件", signature.getValue().getReasonText());
                assertTrue(signature.getValue().getSignatureChallengeHash().matches("[0-9a-f]{64}"));
                assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mes_released_record_revision", Integer.class));
                assertEquals(99L, jdbc.queryForObject("SELECT signature_id FROM mes_released_record_revision", Long.class));
                assertEquals(signedAt, jdbc.queryForObject("SELECT signed_at FROM mes_released_record_revision", java.sql.Timestamp.class).toLocalDateTime());
                assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM released_attachment_test_version", Integer.class));
                var field = service.list(1L).stream().filter(f -> f.identity().equals(
                        MesReleasedAttachmentFieldProvider.identity("OTHER_FILE", 7L))).findFirst().orElseThrow();
                assertEquals(1, field.revision());
                assertEquals(8, ((Number)((Map<?,?>)field.currentValue()).get("attachmentVersionId")).intValue());
                var version = org.mockito.ArgumentCaptor.forClass(MesReleasedAttachmentFileDO.class);
                verify(files).insert(version.capture());
                assertEquals(1L, version.getValue().getBatchId());
                assertEquals(10L, version.getValue().getActiveOrderId());
                assertEquals(7L, version.getValue().getSourceAttachmentId());
                assertEquals(80L, version.getValue().getFileId());
                assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex(content), version.getValue().getSha256());
                verify(staging).bind(staged, 3L, 10L);
            } else {
                var failure = assertThrows(RuntimeException.class, command::run);
                String expectedMessage = switch (scenario) {
                    case "signatureFailure" -> "签名失败";
                    case "missingEvidence" -> "更正签名结果缺少必要凭证";
                    case "staleRevision" -> "内容已被更正，请刷新后核对最新版本";
                    case "bindFailure" -> "文件绑定失败";
                    case "foreignSource", "staleContext" -> "被替换文件不属于当前订单或文件类别。";
                    case "invalidStoredFile" -> "文件存储返回的更正文件元数据不完整或不一致。";
                    default -> throw new AssertionError(scenario);
                };
                assertEquals(expectedMessage, failure.getMessage());
                assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM mes_released_record_revision", Integer.class));
                assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM released_attachment_test_version", Integer.class));
                if (!"bindFailure".equals(scenario)) verify(staging, never()).bind(any(), any(), any());
                if (Set.of("foreignSource", "staleContext", "invalidStoredFile", "staleRevision").contains(scenario))
                    verify(signatures, never()).recordFieldChangeSignature(any());
                if ("foreignSource".equals(scenario)) verifyNoInteractions(staging);
            }
            assertEquals(70L, source.getFileId());
            assertEquals("original.pdf", source.getFileName());
            verify(originals, never()).updateById(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDossierFileDO.class));
            verify(originals, never()).deleteById(anyLong());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

}
