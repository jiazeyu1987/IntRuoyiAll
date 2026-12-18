package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProcessPoolTimelinePqcPayloadSizeTest {
    private ProcessPoolTimelineEventReadDO member(long id, String itemCode) {
        return ProcessPoolTimelineTestSupport.event(id, "2026-07-30T08:30:00", 2001L, 6001L,
                        9001L, "PQC_SIMPLIFIED", 30001L)
                .setEventType("PQC_INSPECTION").setSourceFeedbackId(null)
                .setPqcSubmissionGroupId("g").setDisplayedReviewStatus("APPROVED")
                .setOriginalPayloadJson(JsonUtils.toJsonString(Map.of(
                        "actualInspectionQuantity", "20", "scrapQuantity", "1",
                        "pqcItemDetails", List.of(Map.of("itemCode", itemCode, "itemName", "检验项目")),
                        "formSnapshot", "原始表单数据".repeat(2000))));
    }

    @Test
    void singleMemberSendsSnapshotOnceAndSkipsProductionAllocationRead() {
        var event = member(101L, "A");
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        when(mapper.selectTimelineCount(any(), any())).thenReturn(1L);
        when(mapper.selectTimelinePage(any(), any())).thenReturn(List.of(event));
        when(mapper.selectPqcSubmissionGroupPayloadsByGroupIds(List.of("g"), false)).thenReturn(List.of(event));
        var req = ProcessPoolTimelineTestSupport.pageReq().setEventType("PQC_INSPECTION").setEventIds(Set.of(101L));
        var row = ProcessPoolTimelineTestSupport.service(mapper).getTimelinePage(req).getList().get(0);
        assertEquals(event.getOriginalPayloadJson(), row.getOriginalPayloadJson());
        assertNull(row.getGroupedOriginalPayloadJsons());
        assertEquals(List.of(101L), row.getGroupedEventIds());
        assertEquals(List.of(), row.getReportAllocations());
        assertEquals(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher
                        .sha256(event.getOriginalPayloadJson()),
                row.getExpectedReviews().get(0).getPayloadHash());
        verify(mapper, never()).selectReportAllocationsByEventIds(anyList());
        int compactBytes = JsonUtils.toJsonString(row).getBytes(StandardCharsets.UTF_8).length;
        row.setGroupedOriginalPayloadJsons(List.of(event.getOriginalPayloadJson()));
        int previousBytes = JsonUtils.toJsonString(row).getBytes(StandardCharsets.UTF_8).length;
        assertTrue(compactBytes < previousBytes * 0.55, "Large single snapshots should be sent only once");
        System.out.printf("PQC single snapshot bytes: %d -> %d%n", previousBytes, compactBytes);
    }

    @Test
    void groupKeepsEveryExactMemberAndAggregateWithoutEmbeddingSnapshotsAgain() {
        var first = member(101L, "A");
        var second = member(102L, "B");
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        when(mapper.selectTimelineCount(any(), any())).thenReturn(1L);
        when(mapper.selectTimelinePage(any(), any())).thenReturn(List.of(second));
        when(mapper.selectPqcSubmissionGroupPayloadsByGroupIds(List.of("g"), false)).thenReturn(List.of(first, second));
        var req = ProcessPoolTimelineTestSupport.pageReq().setEventType("PQC_INSPECTION").setEventIds(Set.of(101L, 102L));
        var row = ProcessPoolTimelineTestSupport.service(mapper).getTimelinePage(req).getList().get(0);
        assertEquals(List.of(first.getOriginalPayloadJson(), second.getOriginalPayloadJson()), row.getGroupedOriginalPayloadJsons());
        assertEquals(List.of(101L, 102L), row.getGroupedEventIds());
        assertEquals(2, row.getExpectedReviews().size());
        var aggregate = JsonUtils.parseTree(row.getOriginalPayloadJson());
        assertFalse(aggregate.has("groupedOriginalPayloadJsons"));
        assertEquals(2, aggregate.path("pqcItemDetails").size());
        assertEquals("20", aggregate.path("actualInspectionQuantity").asText());
        assertEquals("1", aggregate.path("scrapQuantity").asText());
        assertEquals(first.getOriginalPayloadJson(), row.getGroupedOriginalPayloadJsons().get(0));
        assertEquals(second.getOriginalPayloadJson(), row.getGroupedOriginalPayloadJsons().get(1));
    }
}
