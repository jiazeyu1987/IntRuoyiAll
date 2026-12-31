package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineSignatureReadDO;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.event;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.pageReq;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProcessPoolTimelineSignatureProjectionTest {
    @Test
    void groupedRowsKeepEveryRealSignatureAndDeduplicateSharedSignatures() {
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        var first = event(101L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setEventType("PQC_INSPECTION").setPqcSubmissionGroupId("g");
        var second = event(102L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setEventType("PQC_INSPECTION").setPqcSubmissionGroupId("g");
        var request = pageReq().setEventType("PQC_INSPECTION").setEventIds(Set.of(101L, 102L));
        when(mapper.selectTimelineCount(any(), any())).thenReturn(1L);
        when(mapper.selectTimelinePage(any(), any())).thenReturn(List.of(first));
        when(mapper.selectPqcSubmissionGroupPayloadsByGroupIds(List.of("g"), false))
                .thenReturn(List.of(first, second));
        when(mapper.selectSignaturesByEventIds(List.of(101L, 102L))).thenReturn(List.of(
                signature(101L, "SUBMISSION", 501L), signature(102L, "SUBMISSION", 502L),
                signature(101L, "REVIEW", 601L), signature(102L, "REVIEW", 601L)));

        var row = service(mapper).getTimelinePage(request).getList().get(0);

        assertEquals(List.of(501L, 502L), row.getSubmissionSignatures().stream().map(s -> s.getSignatureId()).toList());
        assertEquals(List.of(601L), row.getReviewSignatures().stream().map(s -> s.getSignatureId()).toList());
        assertEquals(LocalDateTime.parse("2026-07-30T08:25:00"), row.getSubmissionSignatures().get(0).getSignedAt());
        assertEquals(LocalDateTime.parse("2026-07-30T08:20:00"), row.getSubmissionSignatures().get(0).getCompletedAt());
        verify(mapper).selectSignaturesByEventIds(List.of(101L, 102L));
    }

    @Test
    void detailInheritsRealSignaturesAndMissingSignatureDoesNotCreateALinkOrHideTheRecord() {
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        var event = event(101L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PRODUCTION", 30001L);
        when(mapper.selectTimelineDetailById(101L)).thenReturn(event);
        when(mapper.selectSignaturesByEventIds(List.of(101L))).thenReturn(List.of(signature(101L, "REVIEW", 601L)));

        var detail = service(mapper).getTimelineDetail(101L);

        assertEquals(101L, detail.getId());
        assertTrue(detail.getSubmissionSignatures().isEmpty());
        assertEquals(601L, detail.getReviewSignatures().get(0).getSignatureId());
        assertEquals(event.getSubmittedAt(), detail.getSubmittedAt());
    }

    @Test
    void mapperUsesExactResubmissionAndLatestFormalReviewWithoutSyntheticSignatureTimes() throws Exception {
        var configuration = new Configuration();
        var path = Path.of("src/main/resources/mapper/pro/processpool/MesProProcessPoolTimelineReadMapper.xml");
        try (var input = Files.newInputStream(path)) {
            new XMLMapperBuilder(input, configuration, path.toString(), configuration.getSqlFragments()).parse();
        }
        var sql = configuration.getMappedStatement(MesProProcessPoolTimelineReadMapper.class.getName()
                        + ".selectSignaturesByEventIds").getBoundSql(Map.of("eventIds", List.of(101L, 102L)))
                .getSql().replaceAll("\\s+", " ");
        assertFalse(sql.contains("${"));
        assertTrue(sql.contains("resub.revision_signature_user_id = pool_event.actual_employee_id"));
        assertTrue(sql.contains("resub.modified_by_user_id = pool_event.actual_employee_id"));
        assertTrue(sql.contains("signature.id = review.review_signature_id"));
        assertTrue(sql.contains("ORDER BY latest.reviewed_at DESC, latest.id DESC LIMIT 1"));
        assertTrue(sql.contains("signature.signed_at AS signedAt"));
        assertTrue(sql.contains("COALESCE(signature.business_occurred_at, signature.signed_at) AS completedAt"));
        assertFalse(sql.contains("server_submit_time"));
        var tenantSql = new com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor(
                new com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler() {
                    public net.sf.jsqlparser.expression.Expression getTenantId() {
                        return new net.sf.jsqlparser.expression.LongValue(1);
                    }
                }).parserSingle(sql, null);
        assertEquals(2, tenantSql.split("pool_event.tenant_id = 1", -1).length - 1);
    }

    private static ProcessPoolTimelineSignatureReadDO signature(Long eventId, String type, Long signatureId) {
        return new ProcessPoolTimelineSignatureReadDO().setEventId(eventId).setSignatureType(type)
                .setSignatureId(signatureId).setSignerName("原签名人")
                .setSignedAt(LocalDateTime.parse("2026-07-30T08:25:00"))
                .setCompletedAt(LocalDateTime.parse("2026-07-30T08:20:00"));
    }
}
