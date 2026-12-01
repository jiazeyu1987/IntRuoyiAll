package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class MesReleasedProductionFieldsTest {
    @Test void recalculatesBatchViewWithoutChangingSignedOriginal() {
        var submission = new MesTeamLeaderActiveOrderDetailRespVO.SubmissionDetail()
                .setOriginalOutputQuantity(new BigDecimal("10")).setSubmittedQuantity(new BigDecimal("12"));
        var process = new MesTeamLeaderActiveOrderDetailRespVO.ProcessDetail()
                .setRequiredQuantity(new BigDecimal("11")).setSubmissions(List.of(submission));
        MesReleasedProductionFields.recalculate(process);
        assertEquals(new BigDecimal("12"), process.getSubmittedQuantity());
        assertEquals(BigDecimal.ONE, process.getOverageQuantity());
        assertTrue(process.getQuantityConflict());
        assertEquals(new BigDecimal("10"), submission.getOriginalOutputQuantity());
        submission.setSubmittedQuantity(new BigDecimal("9"));
        MesReleasedProductionFields.recalculate(process);
        assertFalse(process.getQuantityConflict());
        assertEquals(BigDecimal.ZERO, process.getOverageQuantity());
    }
    @Test void atomicallyValidatesMaterialProgressAndLossBalance() {
        var materials = List.of(Map.of("materialId", 1L, "outputQuantity", 8, "lossQuantity", 1), Map.of("materialId", 2L, "outputQuantity", 10, "lossQuantity", 2));
        Map<String,Object> original = Map.of("materials", materials);
        var options = List.of(new MesReleasedCorrectionField.Option(-1L, "其他损耗"));
        Map<String,Object> valid = Map.of("outputQuantity", 8, "materials", materials, "lossDetails", List.of(Map.of("reasonId", -1, "quantity", 3)));
        assertDoesNotThrow(() -> MesReleasedProductionFields.validateQuantities(valid, original, options));
        Map<String,Object> inconsistent = Map.of("outputQuantity", 10, "materials", materials, "lossDetails", List.of(Map.of("reasonId", -1, "quantity", 3)));
        assertThrows(RuntimeException.class, () -> MesReleasedProductionFields.validateQuantities(inconsistent, original, options));
        Map<String,Object> wrongLoss = Map.of("outputQuantity", 8, "materials", materials, "lossDetails", List.of(Map.of("reasonId", -1, "quantity", 2)));
        assertThrows(RuntimeException.class, () -> MesReleasedProductionFields.validateQuantities(wrongLoss, original, options));
    }
    @Test void deviceSnapshotKeepsSignedNameWithoutConsultingCurrentConfiguration() {
        String signed = MesReleasedProductionFields.deviceSnapshot(17L, "DEV-17", "原设备名称");
        var saved = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(signed, Map.class);
        assertEquals("原设备名称", saved.get("name"));
        assertEquals("DEV-17", saved.get("code"));
        assertFalse(MesReleasedProductionFields.enabled(false));
        assertFalse(MesReleasedProductionFields.enabled(0));
        assertTrue(MesReleasedProductionFields.enabled(1));
    }
    @Test void rejectsTextAndNonFiniteNumbers() {
        assertThrows(RuntimeException.class, () -> MesReleasedProductionFields.decimal("12"));
        assertThrows(RuntimeException.class, () -> MesReleasedProductionFields.decimal(Double.NaN));
        assertEquals(new BigDecimal("1.25"), MesReleasedProductionFields.decimal(new BigDecimal("1.25")));
    }
}
