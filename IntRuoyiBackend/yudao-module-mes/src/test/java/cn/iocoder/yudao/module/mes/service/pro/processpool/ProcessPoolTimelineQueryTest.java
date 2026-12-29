package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.event;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.mapper;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.pageReq;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineTestSupport.service;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProcessPoolTimelineQueryTest {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PENDING", "APPROVED", "REJECTED"})
    void pqcFormalIdentityExposesTheAuthoritativeReviewStatusBeforeAndAfterReview(String status) {
        var source = event(324175L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setEventType("PQC_INSPECTION").setSubmissionReviewStatus(null)
                .setDisplayedReviewStatus(status);
        var response = service(mapper(source)).getTimelinePage(pageReq()).getList().get(0);
        assertEquals(status, response.getExpectedReviews().get(0).getReviewStatus());
        assertEquals(source.getDisplayedReviewId(), response.getExpectedReviews().get(0).getReviewId());
        source.setDisplayedReviewStatus(null);
        assertThrows(IllegalStateException.class, () -> service(mapper(source)).getTimelinePage(pageReq()));
    }

    @Test
    void frozenPqcPageRequiresTheWholeRealGroupBeforeExposingPayloads() {
        var read = org.mockito.Mockito.mock(MesProProcessPoolTimelineReadMapper.class);
        var first = event(101L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setPqcSubmissionGroupId("g").setEventType("PQC_INSPECTION");
        var second = event(102L, "2026-07-30T08:31:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setPqcSubmissionGroupId("g").setEventType("PQC_INSPECTION");
        var req = pageReq().setEventType("PQC_INSPECTION").setEventIds(java.util.Set.of(101L));
        org.mockito.Mockito.when(read.selectTimelineCount(org.mockito.ArgumentMatchers.eq(req), org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        org.mockito.Mockito.when(read.selectTimelinePage(org.mockito.ArgumentMatchers.eq(req), org.mockito.ArgumentMatchers.any())).thenReturn(java.util.List.of(first));
        org.mockito.Mockito.when(read.selectPqcSubmissionGroupPayloadsByGroupIds(java.util.List.of("g"), false))
                .thenReturn(java.util.List.of(first, second));
        var actual = service(read);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> actual.getTimelinePage(req));
        req.setEventIds(java.util.Set.of(101L, 102L));
        var authorized = actual.getTimelinePage(req).getList().get(0);
        assertEquals(java.util.List.of(101L, 102L), authorized.getGroupedEventIds());
        assertEquals(2, authorized.getExpectedReviews().size());
        assertEquals(java.util.List.of("REJECTED", "REJECTED"),
                authorized.getExpectedReviews().stream().map(value -> value.getReviewStatus()).toList());
        org.mockito.Mockito.when(read.selectPqcSubmissionGroupPayloadsByGroupIds(java.util.List.of("g"), false))
                .thenReturn(java.util.List.of(second));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> actual.getTimelinePage(req));
    }

    @Test
    void shouldReturnDailyEventsOrderedByServerSubmittedAtDesc() {
        ProcessPoolTimelineTestSupport.InMemoryTimelineReadMapper mapper = mapper(
                event(1002L, "2026-07-30T09:10:00", 2001L, 6001L, 9001L, "PRODUCTION_SIMPLIFIED", 30001L),
                event(1001L, "2026-07-30T08:30:00", 2002L, 6002L, 9002L, "PQC_SIMPLIFIED", 30002L));
        ProcessPoolTimelinePageReqVO reqVO = pageReq();

        PageResult<ProcessPoolTimelineEventRespVO> page = service(mapper).getTimelinePage(reqVO);

        assertEquals(2L, page.getTotal());
        assertEquals(1002L, page.getList().get(0).getId());
        assertEquals(LocalDateTime.parse("2026-07-30T09:10:00"), page.getList().get(0).getSubmittedAt());
        assertEquals("张可莹", page.getList().get(0).getActualEmployeeUserName());
        assertEquals("张可莹", page.getList().get(0).getSignatureEmployeeUserName());
        assertEquals("device-account-A", page.getList().get(0).getLoginUserName());
        assertEquals("PRODUCTION_SIMPLIFIED", page.getList().get(0).getTemplateType());
        assertEquals("WO-30001", page.getList().get(0).getWorkOrderCode());
        assertEquals("{\"outputQuantity\":10,\"lossQuantity\":1}", page.getList().get(0).getOriginalPayloadJson());
        assertEquals("REJECTED", page.getList().get(0).getSubmissionReviewStatus());
        assertEquals("压力填写不正确，已要求修正", page.getList().get(0).getSubmissionReviewRemark());
        assertEquals(3001L, page.getList().get(0).getSubmissionReviewLeaderUserId());
        assertEquals("生产组长", page.getList().get(0).getSubmissionReviewLeaderUserName());
        assertEquals(LocalDateTime.parse("2026-07-30T09:30:00"),
                page.getList().get(0).getSubmissionReviewedAt());
    }

    @Test
    void shouldExposePqcProcessInspectionAggregationStatus() {
        ProcessPoolTimelineTestSupport.InMemoryTimelineReadMapper mapper = mapper(
                event(2001L, "2026-07-30T08:30:00", 2001L, 6001L, 9001L, "PQC_SIMPLIFIED", 30001L)
                        .setProcessInspectionAggregationStatus("AGGREGATED")
                        .setProcessInspectionReviewId(7003L)
                        .setProcessInspectionAggregatedAt(LocalDateTime.parse("2026-07-30T09:45:00")));

        PageResult<ProcessPoolTimelineEventRespVO> page = service(mapper).getTimelinePage(pageReq());

        assertEquals("AGGREGATED", page.getList().get(0).getProcessInspectionAggregationStatus());
        assertEquals(7003L, page.getList().get(0).getProcessInspectionReviewId());
        assertEquals(LocalDateTime.parse("2026-07-30T09:45:00"),
                page.getList().get(0).getProcessInspectionAggregatedAt());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "MES_QA_COMMON, 初包装过程检验规程, 小包装",
            "MES_QA_COMMON, 美联初包装过程检验规程, 小包装",
            "MES_QA_COMMON, 美联初包装, 小包装",
            "MES_QA_COMMON, 美联初包装过程检验规程复查, 美联初包装过程检验规程复查",
            "MES_QA, 美联初包装过程检验规程, 美联初包装过程检验规程",
            "MES_QA_COMMON, 大中包装过程检验规程, 中大包装",
            "MES_QA_COMMON, 初包装, 小包装",
            "MES_QA_COMMON, 大中包装, 中大包装",
            "MES_QA_COMMON, 光固Ⅱ, 光固Ⅱ",
            "MES_QA, 初包装, 初包装",
            "MES_QA, 大中包装过程检验规程, 大中包装过程检验规程"
    })
    void pqcPageAndDetailShowTheSameProcessName(String owner, String original, String displayed) {
        var source = event(3001L, "2026-07-30T10:30:00", 2001L, null, 9001L, "PQC_SIMPLIFIED", 30001L)
                .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .setProcessName(null).setQaRegulationOwnerModule(owner).setQaProcessName(original);
        var timeline = service(mapper(source));
        assertEquals(displayed, timeline.getTimelinePage(pageReq()).getList().get(0).getProcessName());
        assertEquals(displayed, timeline.getTimelineDetail(source.getId()).getProcessName());
        assertEquals(original, source.getQaProcessName());
    }

    @Test
    void shouldDisplayPqcQaProcessWhenRouteProcessIsMissing() {
        ProcessPoolTimelineTestSupport.InMemoryTimelineReadMapper mapper = mapper(
                event(3001L, "2026-07-30T10:30:00", 2001L, null, 9001L, "PQC_SIMPLIFIED", 30001L)
                        .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .setProcessCode(null)
                        .setProcessName(null)
                        .setQaProcessId(6101L)
                        .setQaProcessCode("QA-P01")
                        .setQaProcessName("清洗"));

        PageResult<ProcessPoolTimelineEventRespVO> page = service(mapper).getTimelinePage(pageReq());

        assertEquals("QA-P01", page.getList().get(0).getProcessCode());
        assertEquals("清洗", page.getList().get(0).getProcessName());
    }

    @Test
    void shouldEnrichProductionMaterialNamesFromFormalFeedbackMaterials() {
        ProcessPoolTimelineTestSupport.InMemoryTimelineReadMapper mapper = mapper(
                event(4001L, "2026-07-30T10:30:00", 2001L, 6001L, 9001L,
                        "PRODUCTION_SIMPLIFIED", 30001L)
                        .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                        .setSourceFeedbackId(74001L)
                        .setOriginalPayloadJson("""
                                {"outputQuantity":10,"lossQuantity":0,
                                 "materialDetails":[{"materialId":501,"outputQuantity":10,"lossQuantity":0}]}
                                """))
                .addFeedbackMaterial(new MesProFeedbackMaterialDO()
                        .setFeedbackId(74001L)
                        .setMaterialId(501L)
                        .setMaterialCode("A001")
                        .setMaterialName("弹簧")
                        .setOutputQuantity(new java.math.BigDecimal("10"))
                        .setLossQuantity(java.math.BigDecimal.ZERO));

        PageResult<ProcessPoolTimelineEventRespVO> page = service(mapper).getTimelinePage(pageReq());

        assertEquals("弹簧", page.getList().get(0).getMaterialDetails().get(0).getMaterialName());
        assertEquals("A001", page.getList().get(0).getMaterialDetails().get(0).getMaterialCode());
    }
}
