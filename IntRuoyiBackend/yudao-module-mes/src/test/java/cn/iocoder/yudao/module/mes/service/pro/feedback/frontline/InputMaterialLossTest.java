package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.mes.service.pro.route.InputBalanceClasses;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class InputMaterialLossTest {
    @Test void versionChanges() {
        var original = Map.of("1", "C", "2", "B");
        assertEquals(Map.of("2", "B", "3", "A"), InputBalanceClasses.resolve(List.of(2L, 3L), original));
        assertThrows(IllegalArgumentException.class, () -> InputBalanceClasses.resolve(List.of(2L), Map.of("2","D")));
    }

    @Test void missingInputUnitUsesPiecesWithoutChangingOriginalSnapshot() {
        var row = Map.of("materialId", "3", "quantity", 2);
        for (String unit : Arrays.asList(null, "", "  ")) {
            var input = new MesFrontlineProcessMaterial(3L, "A", "螺杆", "", "INPUT", null,
                    List.of(), null, null, null, List.of(), List.of(), List.of(), null, null, null, "A", unit);
            var loss = InputMaterialLoss.validate(List.of(row), List.of(input)).get(0);
            assertEquals("支", loss.unitName());
            assertEquals(unit, input.unitName());
        }
    }

    @Test void reasonsBelongToOneSubmissionAndComeFromItsProcess() {
        var reasons = List.of(MesFrontlineDefectReasonOption.OTHER_LOSS,
                new MesFrontlineDefectReasonOption(1L, "LOSS", "A", "划伤"),
                new MesFrontlineDefectReasonOption(2L, "LOSS", "B", "脱管"));
        assertEquals(List.of("划伤", "脱管"), InputMaterialLoss.validateReasons(List.of("1", 2), true, reasons)
                .stream().map(InputMaterialLoss.Reason::reasonName).toList());
        assertEquals("其他损耗", InputMaterialLoss.validateReasons(List.of("-1"), true, reasons).get(0).reasonName());
        assertTrue(InputMaterialLoss.validateReasons(List.of(), false, reasons).isEmpty());
        assertEquals(List.of("其他损耗", "划伤", "脱管"),
                InputMaterialLoss.validateReasons(List.of("-1", 1, 2), true, reasons)
                        .stream().map(InputMaterialLoss.Reason::reasonName).toList());
        for (var invalid : List.of(List.of(), List.of(-1, "-1"), List.of(1, "1"), List.of(99))) {
            assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validateReasons(invalid, true, reasons));
        }
        assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validateReasons(List.of(1), false, reasons));
    }

    @Test void lossIsRecordedOncePerComponentWithoutOperatorLotOrRowReason() {
        var inputs = List.of(new MesFrontlineProcessMaterial(3L, "A", "配件", "", "INPUT", BigDecimal.ONE,
                List.of("L1", "L2"), null, null, null, List.of(), List.of(), List.of(), "hash", null, null, "B", "个"));
        var row = Map.of("materialId", "3", "quantity", 10);
        var loss = InputMaterialLoss.validate(List.of(row), inputs).get(0);
        assertEquals(BigDecimal.TEN, loss.quantity());
        assertEquals("个", loss.unitName());
        assertEquals("B", loss.balanceClass());
        var withLot = new HashMap<String, Object>(row);
        withLot.put("lot", "L2");
        assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validate(List.of(withLot), inputs));
        assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validate(List.of(row), List.of()));
        assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validate(List.of(row, row), inputs));
        var withReason = new HashMap<String, Object>(row);
        withReason.put("reasonId", -1);
        assertThrows(IllegalArgumentException.class, () -> InputMaterialLoss.validate(List.of(withReason), inputs));
    }
}
