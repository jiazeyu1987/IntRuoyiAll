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
}
