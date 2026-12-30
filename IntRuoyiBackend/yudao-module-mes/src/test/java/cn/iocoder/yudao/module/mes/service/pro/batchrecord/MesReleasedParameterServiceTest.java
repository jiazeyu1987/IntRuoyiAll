package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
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

class MesReleasedParameterServiceTest {
    private final MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
    private final MesProEdhrReleaseTransactionMapper releases = mock(MesProEdhrReleaseTransactionMapper.class);
    private final MesProEdhrBatchActiveOrderDetailService details = mock(MesProEdhrBatchActiveOrderDetailService.class);
    private final MesMarketReleaseAccess access = mock(MesMarketReleaseAccess.class);
    private final MesProBatchRecordExecutionSignatureService signatures = mock(MesProBatchRecordExecutionSignatureService.class);
    private final MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO().setStatus(40);
    private final MesProEdhrReleaseTransactionDO release = new MesProEdhrReleaseTransactionDO().setId(9L).setReleaseStatus("RELEASED");
    private final MesTeamLeaderActiveOrderDetail snapshot = new MesTeamLeaderActiveOrderDetail();
    private MesReleasedParameterService service;

    @BeforeEach void setUp() throws Exception {
        TenantContextHolder.setTenantId(4L);
        var jdbc = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa",""));
        jdbc.execute(Files.readString(Path.of("../sql/mysql/20261130_mes_released_parameter_revision.sql")));
        jdbc.execute("CREATE TABLE system_electronic_signature(id BIGINT,tenant_id BIGINT,actor_id BIGINT,deleted INT,module_code VARCHAR,action_code VARCHAR,signed_at TIMESTAMP,business_occurred_at TIMESTAMP)");
        jdbc.execute("INSERT INTO system_electronic_signature VALUES(99,4,3,0,'MES','FIELD_CHANGE','2026-12-30 11:00:00','2026-12-29 09:00:00')");
        service = new MesReleasedParameterService(jdbc, batches, releases, details, access, signatures);
        var parameter = new MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail()
                .setDeviceId(2L).setParameterCode("TEMP").setValue(new BigDecimal("12.0"));
        snapshot.setProcesses(List.of(new MesTeamLeaderActiveOrderDetail.ProcessDetail().setRouteProcessId(7L)
                .setSubmissions(List.of(new MesTeamLeaderActiveOrderDetail.SubmissionDetail()
                        .setEventId(8L).setDeviceParameters(List.of(parameter))))));
        when(batches.selectById(1L)).thenReturn(batch);
        when(batches.selectByTenantIdAndIdForUpdate(4L,1L)).thenReturn(batch);
        when(releases.selectByBatchExecutionId(1L)).thenReturn(release);
        when(details.getReadableDetail(1L)).thenReturn(snapshot);
        when(signatures.recordFieldChangeSignature(any())).thenReturn(new MesProBatchRecordExecutionFieldAuditSignatureResult()
                .setActorId(3L).setActorName("审核员").setSignedAt(LocalDateTime.now()).setSignatureId(99L));
    }

    @AfterEach void cleanUp() { TenantContextHolder.clear(); }

    private MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceParameterDetail read() {
        var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(snapshot);
        service.present(1L,view);
        return view.getProcesses().get(0).getSubmissions().get(0).getDeviceParameters().get(0);
    }

    private void change(String key,int version,String value) {
        service.change(new MesReleasedParameterService.Change(1L,key,version,value,"核对原始仪表","test"));
    }

    @Test void appendsTwoRevisionsWithoutChangingSignedReadingOrAcceptingStaleUpdates() {
        var key = read().getCorrectionKey();
        assertNotNull(key);
        change(key,0,"13");
        assertThrows(ServiceException.class, () -> change(key,0,"99"));
        assertThrows(ServiceException.class, () -> change(key,1,"13.0"));
        change(key,1,"14");
        var result = read();
        assertEquals("12.0",result.getValue().toPlainString());
        var history = result.getCorrectionHistory();
        assertEquals(2,history.size());
        assertEquals("12.0",history.get(0).beforeValue());
        assertEquals("13",history.get(1).beforeValue());
        assertEquals("14",history.get(1).afterValue());
        assertEquals("审核员",history.get(1).actorName());
        assertEquals("核对原始仪表",history.get(1).reason());
        batch.setStatus(60);
        assertNull(read().getCorrectionKey());
        assertEquals(2,read().getCorrectionHistory().size());
        verify(signatures,times(2)).recordFieldChangeSignature(any());
    }

    @Test void failedSignatureLeavesPriorRevisionIntact() {
        var key = read().getCorrectionKey();
        change(key, 0, "13");
        when(signatures.recordFieldChangeSignature(any())).thenThrow(new ServiceException(403, "签名失败"));
        assertThrows(ServiceException.class, () -> change(key, 1, "16"));
        var history = read().getCorrectionHistory();
        assertEquals(1, history.size());
        assertEquals("13", history.get(0).afterValue());
    }

    @Test void duplicateReadingsRemainVisibleButCannotBeCorrectedByGuessing() {
        var originalKey = read().getCorrectionKey();
        var submission = snapshot.getProcesses().get(0).getSubmissions().get(0);
        var p = submission.getDeviceParameters().get(0);
        submission.setDeviceParameters(List.of(p, p));
        assertNull(read().getCorrectionKey());
        assertNotNull(read().getCorrectionBlockedReason());
        assertThrows(ServiceException.class, () -> change(originalKey, 0, "15"));
        verifyNoInteractions(signatures);
    }

    @Test void requiresReleasedWritableBatchRecognizedFieldAndValidReading() {
        var key = read().getCorrectionKey();
        assertThrows(ServiceException.class, () -> change(key,0,"不是数值"));
        assertThrows(ServiceException.class, () -> change("unknown",0,"1"));
        release.setReleaseStatus("PENDING");
        assertThrows(ServiceException.class, () -> change(key,0,"1"));
        assertNull(read().getCorrectionKey());
        release.setReleaseStatus("RELEASED");
        for(int status : List.of(15,60)) {
            batch.setStatus(status);
            assertThrows(ServiceException.class, () -> change(key,0,"1"));
        }
        batch.setStatus(40);
        doThrow(new ServiceException(403,"只读")).when(access).requireWritable(1L);
        assertThrows(ServiceException.class, () -> change(key,0,"1"));
        verifyNoInteractions(signatures);
    }
}
