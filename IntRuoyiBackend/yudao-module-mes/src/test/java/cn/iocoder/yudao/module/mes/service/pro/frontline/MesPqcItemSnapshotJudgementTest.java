package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolPqcInspectionCorrectionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MesPqcItemSnapshotJudgementTest {
    @Test
    void bothSubmissionAndCorrectionAggregateAllSamplesWithoutChangingOtherItems() {
        for (List<String> judgements : List.of(List.of("SUCCESS", "FAILURE", "SUCCESS"),
                List.of("FAILURE", "SUCCESS", "SUCCESS"), List.of("SUCCESS", "SUCCESS"))) {
            var details = new java.util.ArrayList<MesPqcInspectionPieceDetailDO>();
            for (String judgement : judgements) {
                details.add(detail("A", judgement));
            }
            details.add(detail("B", "SUCCESS"));
            Object submitted = ReflectionTestUtils.invokeMethod(MesFrontlinePqcContextServiceImpl.class,
                    "buildPqcItemDetailsSnapshot", details);
            Object corrected = ReflectionTestUtils.invokeMethod(new MesProcessPoolPqcInspectionCorrectionService(null, null, null, null, null, null, null, null, null, null),
                    "buildPqcItemDetailsSnapshot", details);
            var normal = JsonUtils.parseTree(JsonUtils.toJsonString(submitted));
            var correction = JsonUtils.parseTree(JsonUtils.toJsonString(corrected));
            String expected = judgements.contains("FAILURE") ? "FAILURE" : "SUCCESS";
            for (var snapshot : List.of(normal, correction)) {
                assertEquals(expected, snapshot.get(0).get("judgement").asText());
                assertEquals(judgements.size(), snapshot.get(0).get("sampleValues").size());
                assertEquals("SUCCESS", snapshot.get(1).get("judgement").asText());
            }
        }
    }

    private MesPqcInspectionPieceDetailDO detail(String code, String judgement) {
        var detail = new MesPqcInspectionPieceDetailDO();
        detail.setItemCode(code);
        detail.setJudgement(judgement);
        detail.setMeasuredValue("1");
        return detail;
    }
}
