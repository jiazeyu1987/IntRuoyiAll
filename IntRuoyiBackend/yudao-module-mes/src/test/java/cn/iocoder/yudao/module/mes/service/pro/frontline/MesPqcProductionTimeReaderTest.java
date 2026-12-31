package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO.PqcTaskOption;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelinePqcGroupSqlTest;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcProductionTimeReaderTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 23);
    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshots = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
    private final MesProcessPoolReportAllocationMapper allocations = mock(MesProcessPoolReportAllocationMapper.class);
    private final MesProcessPoolSubmissionReviewMapper reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
    private final MesProProcessPoolEventMapper events = mock(MesProProcessPoolEventMapper.class);
    private final MesPqcProductionTimeReader reader = new MesPqcProductionTimeReader(snapshots, allocations, reviews, events);
    private final MesFrontlinePqcProcessRespVO process = new MesFrontlinePqcProcessRespVO();
    private final PqcTaskOption first = new PqcTaskOption();
    private final PqcTaskOption second = new PqcTaskOption();

    @BeforeEach
    void prepare() {
        when(snapshots.selectListByActiveOrderId(1L)).thenReturn(List.of(step(2L)));
        first.setDailyProductionQuantity(5000L);
        first.setBusinessDate(DAY);
        second.setDailyProductionQuantity(5000L);
        second.setBusinessDate(DAY.plusDays(1));
        process.setQaProcessName("组装I");
        process.setPqcTaskOptions(List.of(first, second));
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO step(long node) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(1L)
                .routeProcessId(node).processId(3L).processNameSnapshot("组装Ⅰ工序").build();
    }

    private MesProcessPoolReportAllocationDO allocation(long id) {
        return MesProcessPoolReportAllocationDO.builder().activeOrderId(1L).routeProcessId(2L)
                .processId(3L).eventId(id).reviewId(id + 10).build();
    }

    private MesProcessPoolSubmissionReviewDO approval(long id) {
        return MesProcessPoolSubmissionReviewDO.builder().id(id + 10).eventId(id).reviewStatus("APPROVED")
                .leaderType("PRODUCTION").reviewedAt(DAY.atTime(19, 0)).reviewSignatureId(44L)
                .reviewSignatureUserId(55L).reviewSignatureSnapshotJson("{}").build();
    }

    private MesProProcessPoolEventDO report(long id, int hour) {
        return MesProProcessPoolEventDO.builder().id(id).routeProcessId(2L).processId(3L)
                .serverSubmitTime(DAY.atTime(hour, 0)).build();
    }

    @Test void noReportAndPendingReviewWarnWithoutChangingTaskIdentity() {
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertNull(first.getRouteProcessId());
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4).setReviewStatus("PENDING")));
        reader.apply(1L, List.of(process));
        assertTrue(second.isProductionTimeWarning());
        verifyNoInteractions(events);
    }

    @Test void approvedEventsUseSignatureTimesNotSubmissionOrReviewTimes() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5)));
        when(reviews.selectBatchIds(List.of(14L, 15L))).thenReturn(List.of(approval(4), approval(5)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L))).thenReturn(List.of(report(5, 15), report(4, 9)));
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(18, 0));
        var morning = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(9, 0), null);
        var afternoon = new MesProProcessPoolEventMapper.CompletionTime(5L, DAY.atTime(15, 0), null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(morning, afternoon));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertTrue(second.isProductionTimeWarning());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(morning, afternoon,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(14, 59), null)));
        second.setDailyProductionQuantity(null);
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertFalse(second.isProductionTimeWarning());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(morning, afternoon,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(16, 0), null)));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
    }

    @Test void compareBothActualTimesWithoutChangingSignatureTimeOrBinding() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 12)));
        first.setSubmittedAt(DAY.atTime(15, 0));
        first.setSubmittedEventId(6L);
        var production = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(10, 0), null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(production,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.minusDays(1).atTime(20, 0), null)));
        reader.apply(1L, List.of(process));
        verify(events).selectCompletionTimes(java.util.Set.of(4L, 6L));
        assertTrue(first.isProductionTimeWarning());
        assertEquals(DAY.minusDays(1).atTime(20, 0), first.getBusinessOccurredAt());
        assertNull(second.getBusinessOccurredAt());
        assertEquals(DAY.atTime(15, 0), first.getSubmittedAt());
        assertNull(first.getRouteProcessId());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(production,
                new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(10, 0), null)));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertEquals(DAY.atTime(10, 0), first.getBusinessOccurredAt());
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(
                new MesProProcessPoolEventMapper.CompletionTime(6L, null, null),
                new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.minusDays(1).atTime(10, 0), null)));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertNull(first.getBusinessOccurredAt());
        assertEquals(DAY.atTime(15, 0), first.getSubmittedAt());
    }

    @Test void completionQueryUsesTheInspectorsCurrentSignatureIncludingAnEmptyResignTime() throws Exception {
        var configuration = new Configuration();
        configuration.addMapper(MesProProcessPoolEventMapper.class);
        var sql = configuration.getMappedStatement(MesProProcessPoolEventMapper.class.getName() + ".selectCompletionTimes")
                .getBoundSql(Map.of("ids", List.of(1L, 2L, 3L, 4L)));
        try (var db = DriverManager.getConnection("jdbc:h2:mem:;MODE=MySQL"); var s = db.createStatement()) {
            var json = ProcessPoolTimelinePqcGroupSqlTest.class.getName();
            s.execute("CREATE ALIAS JSON_VALID FOR '" + json + ".jsonValid'");
            s.execute("CREATE ALIAS JSON_EXTRACT FOR '" + json + ".jsonExtract'");
            s.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + json + ".jsonUnquote'");
            s.execute("CREATE ALIAS JSON_TYPE FOR '" + json + ".jsonType'");
            s.execute("""
                    CREATE TABLE mes_pro_process_pool_event(id BIGINT, tenant_id BIGINT, deleted INT, simulated INT,
                        event_type VARCHAR, actual_employee_id BIGINT, signature_id BIGINT, raw_payload VARCHAR);
                    CREATE TABLE mes_batch_signature_fact(id BIGINT, tenant_id BIGINT, actor_id BIGINT,
                        action_type VARCHAR, business_occurred_at TIMESTAMP, signed_at TIMESTAMP);
                    CREATE TABLE mes_pro_process_pool_event_revision(tenant_id BIGINT, event_id BIGINT, deleted INT,
                        revision_signature_id BIGINT, revision_signature_user_id BIGINT, modified_by_user_id BIGINT,
                        server_revision_time TIMESTAMP, revision_status VARCHAR, before_payload VARCHAR, after_payload VARCHAR);
                    CREATE TABLE mes_pro_process_pool_submission_review(id BIGINT, tenant_id BIGINT, event_id BIGINT,
                        deleted INT, leader_type VARCHAR, review_status VARCHAR, reviewed_at TIMESTAMP);
                    CREATE TABLE system_electronic_signature(id BIGINT, tenant_id BIGINT, actor_id BIGINT, deleted INT,
                        module_code VARCHAR, action_code VARCHAR, verification_status VARCHAR, business_occurred_at TIMESTAMP, signed_at TIMESTAMP);
                    INSERT INTO mes_batch_signature_fact VALUES (10,1,8,'PQC_SUBMIT','2026-12-28 14:30:00','2026-12-29 09:15:00'),
                        (11,1,8,'PRODUCTION_SUBMIT','2026-12-27 09:00:00','2026-12-28 00:00:01');
                    INSERT INTO mes_pro_process_pool_event VALUES (1,1,0,0,'PQC_INSPECTION',8,10,'{}'),
                        (2,1,0,0,'PQC_INSPECTION',8,10,'{"pqcResubmissionRejectedReviewId":21}'),
                        (3,1,0,0,'PRODUCTION_SUBMIT',8,11,'{}'), (4,1,0,0,'PQC_INSPECTION',9,10,'{}');
                    INSERT INTO mes_pro_process_pool_submission_review VALUES (21,1,2,0,'PQC','REJECTED','2026-12-29 09:00:00');
                    INSERT INTO mes_pro_process_pool_event_revision VALUES (1,2,0,30,8,8,'2026-12-29 11:00:00','EFFECTIVE',
                        '{}','{"pqcResubmissionRejectedReviewId":21,"supersededReviewId":21}');
                    INSERT INTO system_electronic_signature VALUES (30,1,8,0,'MES','FIELD_CHANGE','VALID','2026-12-28 19:30:00','2026-12-29 10:59:59');
                    """);
            try (var query = db.prepareStatement(sql.getSql())) {
                for (int i = 1; i <= 4; i++) query.setLong(i, i);
                for (int pass = 0; pass < 2; pass++) {
                    var times = new java.util.HashMap<Long, java.time.LocalDateTime>();
                    try (var rows = query.executeQuery()) {
                        while (rows.next()) times.put(rows.getLong("event_id"), rows.getObject("completed_at", java.time.LocalDateTime.class));
                    }
                    assertEquals(java.util.Set.of(1L, 2L, 3L), times.keySet());
                    assertEquals(java.time.LocalDateTime.parse(pass == 0 ? "2026-12-28T14:30:00" : "2026-12-29T09:15:00"), times.get(1L));
                    assertEquals(java.time.LocalDateTime.parse(pass == 0 ? "2026-12-28T19:30:00" : "2026-12-29T10:59:59"), times.get(2L));
                    assertEquals(java.time.LocalDateTime.parse(pass == 0 ? "2026-12-27T09:00:00" : "2026-12-28T00:00:01"), times.get(3L));
                    s.execute("UPDATE mes_batch_signature_fact SET business_occurred_at = NULL");
                    s.execute("UPDATE system_electronic_signature SET business_occurred_at = NULL WHERE id = 30");
                }
            }
        }
    }

    @Test void dailyReportDatesUseOnlyTheOperatorsOwnProductionSignature() throws Exception {
        var configuration = new Configuration();
        configuration.addMapper(MesProProcessPoolEventMapper.class);
        var sql = configuration.getMappedStatement(MesProProcessPoolEventMapper.class.getName() + ".selectReportDays")
                .getBoundSql(Map.of("ids", List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L)));
        try (var db = DriverManager.getConnection("jdbc:h2:mem:;MODE=MySQL"); var s = db.createStatement()) {
            s.execute("""
                    CREATE TABLE mes_pro_process_pool_event(id BIGINT, tenant_id BIGINT, deleted INT, simulated INT,
                        event_type VARCHAR, actual_employee_id BIGINT, signature_id BIGINT);
                    CREATE TABLE mes_batch_signature_fact(id BIGINT, tenant_id BIGINT, actor_id BIGINT,
                        action_type VARCHAR, business_occurred_at TIMESTAMP, signed_at TIMESTAMP);
                    INSERT INTO mes_batch_signature_fact VALUES
                        (10,1,8,'PRODUCTION_SUBMIT','2026-12-27 23:59:59','2026-12-28 00:00:01'),
                        (11,1,8,'PRODUCTION_SUBMIT',NULL,'2026-12-28 00:00:01'),
                        (12,1,8,'PRODUCTION_SUBMIT',NULL,NULL),
                        (13,1,8,'TEAM_LEADER_REVIEW',NULL,'2026-12-29 12:00:00');
                    INSERT INTO mes_pro_process_pool_event VALUES
                        (1,1,0,0,'PRODUCTION_SUBMIT',8,10), (2,1,0,0,'PRODUCTION_SUBMIT',8,11),
                        (3,1,0,0,'PRODUCTION_SUBMIT',8,12), (4,1,0,0,'PRODUCTION_SUBMIT',9,11),
                        (5,1,0,0,'PRODUCTION_SUBMIT',8,13), (6,1,0,1,'PRODUCTION_SUBMIT',8,11),
                        (7,2,0,0,'PRODUCTION_SUBMIT',8,11), (8,1,0,0,'PRODUCTION_SUBMIT',8,99);
                    """);
            try (var query = db.prepareStatement(sql.getSql())) {
                for (int i = 1; i <= 8; i++) query.setLong(i, i);
                var days = new java.util.HashMap<Long, LocalDate>();
                try (var rows = query.executeQuery()) {
                    while (rows.next()) days.put(rows.getLong("eventId"), rows.getObject("productionDate", LocalDate.class));
                }
                assertEquals(Map.of(1L, LocalDate.of(2026, 12, 27), 2L, LocalDate.of(2026, 12, 28)), days);
            }
        }
    }

    @Test void approvalKeepsEarlyUndatedSignaturesRedEvenWhenSignedAfterProduction() {
        first.setDailyProductionQuantity(null);
        first.setTaskStatus("SUBMITTED");
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(18, 35, 10));
        second.setDailyProductionQuantity(null);
        second.setTaskStatus("CONFIRMED");
        second.setSubmittedEventId(7L);
        second.setSubmittedAt(DAY.atTime(18, 35, 51));
        var early = new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(17, 55), null);
        var onTime = new MesProProcessPoolEventMapper.CompletionTime(7L, DAY.atTime(18, 33), null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(early, onTime));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertTrue(second.isProductionTimeWarning());

        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 19)));
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(early, onTime,
                new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(18, 32, 1), null)));
        first.setProductionTimeWarning(false); // 重新加载的任务没有本地颜色状态。
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertFalse(second.isProductionTimeWarning());
        assertEquals(DAY.atTime(18, 35, 10), first.getSubmittedAt());
        assertEquals("SUBMITTED", first.getTaskStatus());
        assertEquals("CONFIRMED", second.getTaskStatus());
    }

    private String signedReports() {
        return JsonUtils.toJsonString(new MesPqcDailyProduction.Evidence("2", List.of("2"), List.of(
                new MesPqcDailyProduction.Line("4", "24", "14", "5000"),
                new MesPqcDailyProduction.Line("5", "25", "15", "2013"))));
    }

    @Test void dailySignaturesUseLatestLinkedActualTimeEvenWhenInspectionHasAnotherName() {
        process.setQaProcessName("外观首检");
        first.setDailyProductionQuantity(7013L);
        first.setTaskStatus("SUBMITTED");
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(18, 38, 27));
        first.setProductionEvidence(signedReports());
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5), allocation(8)));
        when(reviews.selectBatchIds(List.of(14L, 15L, 18L))).thenReturn(List.of(approval(4), approval(5), approval(8)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L, 8L))).thenReturn(List.of(report(4, 19), report(5, 19), report(8, 20)));
        var later = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(18, 33, 9), null);
        var earlier = new MesProProcessPoolEventMapper.CompletionTime(5L, DAY.atTime(17, 30), null);
        var unrelated = new MesProProcessPoolEventMapper.CompletionTime(8L, DAY.atTime(19, 50), null);
        for (var time : List.of(DAY.minusDays(1).atTime(20, 15), DAY.atTime(17, 55), later.completedAt())) {
            when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(earlier, later, unrelated,
                    new MesProProcessPoolEventMapper.CompletionTime(6L, time, null)));
            reader.apply(1L, List.of(process));
            assertEquals(time.isBefore(later.completedAt()), first.isProductionTimeWarning());
            assertEquals(DAY.atTime(18, 38, 27), first.getSubmittedAt());
            assertEquals(signedReports(), first.getProductionEvidence());
        }
    }

    @Test void dailyInspectionUsesSameSignatureTimeAndMissingProductionTimeCannotSupplyADay() {
        first.setSubmittedEventId(6L);
        first.setSubmittedAt(DAY.atTime(17, 55));
        first.setProductionEvidence(signedReports());
        first.setProductionNotice("生产日期待核对");
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4), allocation(5)));
        when(reviews.selectBatchIds(List.of(14L, 15L))).thenReturn(List.of(approval(4), approval(5)));
        when(events.selectProductionSubmitsByIds(List.of(4L, 5L))).thenReturn(List.of(report(4, 18), report(5, 19)));
        var previous = new MesProProcessPoolEventMapper.CompletionTime(4L, DAY.atTime(17, 0), null);
        var inspected = new MesProProcessPoolEventMapper.CompletionTime(6L, DAY.atTime(17, 54), null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(previous, inspected));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertEquals("生产日期待核对", first.getProductionNotice());

        first.setProductionNotice(null);
        when(events.selectCompletionTimes(anyCollection())).thenReturn(List.of(previous, inspected,
                new MesProProcessPoolEventMapper.CompletionTime(5L, DAY.atTime(18, 0), null)));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
        assertEquals(DAY.atTime(17, 55), first.getSubmittedAt());
    }

    @Test void linkedInspectionOnlyShowsTheNoticeEvenWhenReportWasWithdrawn() {
        first.setProductionEvidence(signedReports());
        first.setProductionNotice("生产已撤回");
        first.setSubmittedAt(DAY.atTime(10, 0));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        assertEquals("生产已撤回", first.getProductionNotice());
        assertTrue(second.isProductionTimeWarning());
    }

    @Test void otherStepsCannotClearTheWarning() {
        when(allocations.selectListByActiveOrderIds(List.of(1L))).thenReturn(List.of(allocation(4)));
        when(reviews.selectBatchIds(List.of(14L))).thenReturn(List.of(approval(4)));
        when(events.selectProductionSubmitsByIds(List.of(4L))).thenReturn(List.of(report(4, 9).setRouteProcessId(7L)));
        reader.apply(1L, List.of(process));
        assertTrue(first.isProductionTimeWarning());
    }

    @Test void unknownAndAmbiguousNamesKeepNormalColor() {
        process.setQaProcessName("组装Ⅱ");
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
        process.setQaProcessName("组装I");
        when(snapshots.selectListByActiveOrderId(1L)).thenReturn(List.of(step(2L), step(7L)));
        reader.apply(1L, List.of(process));
        assertFalse(first.isProductionTimeWarning());
    }
}
