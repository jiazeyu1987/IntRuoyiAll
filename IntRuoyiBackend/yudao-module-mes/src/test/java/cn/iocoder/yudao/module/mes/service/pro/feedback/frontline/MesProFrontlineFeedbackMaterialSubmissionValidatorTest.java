package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackMaterialReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackPayloadReqVO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProFrontlineFeedbackMaterialSubmissionValidatorTest {

    @Mock
    private MesFrontlineLossReasonValidator lossReasonValidator;

    private MesProFrontlineFeedbackMaterialSubmissionValidator validator;

    @BeforeEach
    void setUp() {
        validator = new MesProFrontlineFeedbackMaterialSubmissionValidator(lossReasonValidator);
    }

    @Test
    void validate_preservesIndependentProductionAndEveryMaterialQuantity() {
        List<MesFrontlineProcessMaterial> frozenMaterials = frozenMaterials();
        List<MesFrontlineDefectReasonOption> reasons = List.of(
                new MesFrontlineDefectReasonOption(8301L, "LOSS", "LOSS-001", "正常损耗"));
        MesProFrontlineFeedbackMaterialReqVO spring = material(501L, "5", "1");
        spring.setLossDetails(List.of(new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                .setReasonId(8301L).setReasonCode("CLIENT-CODE").setReasonName("客户端名称")
                .setQuantity(BigDecimal.ONE)));
        when(lossReasonValidator.requireSnapshotLossReasons(eq(reasons), any(), eq(BigDecimal.ONE)))
                .thenReturn(List.of(new MesFrontlineLossReasonSnapshot(8301L, "LOSS-001", "正常损耗")));

        MesProFrontlineFeedbackMaterialSubmission result = validator.validate(
                frozenMaterials, reasons, List.of(spring, material(502L, "3", "0")));

        assertEquals(new BigDecimal("3"), result.productionQuantity());
        assertEquals(BigDecimal.ONE, result.totalLossQuantity());
        assertEquals(List.of(501L, 502L), result.materials().stream()
                .map(MesProFrontlineFeedbackMaterialSubmission.Material::materialId).toList());
        assertEquals(new BigDecimal("5"), result.materials().get(0).outputQuantity());
        assertEquals(new BigDecimal("3"), result.materials().get(1).outputQuantity());
        assertEquals("LOSS-001", result.materials().get(0).lossDetails().get(0).getReasonCode());
        assertEquals("正常损耗", result.materials().get(0).lossDetails().get(0).getReasonName());
    }

    @Test
    void validate_rejectsMissingFrozenOutputMaterial() {
        ServiceException error = assertThrows(ServiceException.class, () -> validator.validate(
                frozenMaterials(), List.of(), List.of(material(501L, "5", "0"))));

        assertTrue(error.getMessage().contains("必须填写全部冻结输出物料"));
    }

    @Test
    void validate_rejectsUnknownFrozenMaterial() {
        ServiceException error = assertThrows(ServiceException.class, () -> validator.validate(
                frozenMaterials(), List.of(), List.of(material(9999L, "5", "0"), material(502L, "0", "0"))));

        assertTrue(error.getMessage().contains("必须填写全部冻结输出物料"));
    }

    @Test
    void validate_allowsExplicitZeroAndComputesZeroProgress() {
        MesProFrontlineFeedbackMaterialSubmission result = validator.validate(
                frozenMaterials(), List.of(), List.of(material(501L, "0", "0"), material(502L, "0", "0")));

        assertEquals(BigDecimal.ZERO, result.productionQuantity());
        assertEquals(List.of(BigDecimal.ZERO, BigDecimal.ZERO), result.materials().stream()
                .map(MesProFrontlineFeedbackMaterialSubmission.Material::outputQuantity).toList());
    }

    @Test
    void validateProcessPayload_acceptsProcessQuantityWhenFrozenMaterialsAreEmpty() {
        MesProFrontlineFeedbackPayloadReqVO payload = new MesProFrontlineFeedbackPayloadReqVO()
                .setOutputQuantity(new BigDecimal("10"))
                .setLossQuantity(new BigDecimal("1"))
                .setLossDetails(List.of(new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                        .setReasonId(8301L).setQuantity(BigDecimal.ONE)));
        when(lossReasonValidator.requireSnapshotLossReasons(any(), any(), eq(BigDecimal.ONE)))
                .thenReturn(List.of(new MesFrontlineLossReasonSnapshot(8301L, "LOSS-001", "正常损耗")));

        MesFrontlineLossReasonSnapshot result = validator.validateProcessPayload(payload, List.of());

        assertEquals("LOSS-001", result.reasonCode());
        assertEquals("正常损耗", result.reasonName());
        assertEquals("正常损耗", payload.getLossDetails().get(0).getReasonName());
    }

    @Test
    void independentLossGreaterThanQualifiedOutputIsValidWithAndWithoutMaterials() {
        var detail = new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                .setReasonId(8301L).setQuantity(new BigDecimal("12"));
        when(lossReasonValidator.requireSnapshotLossReasons(any(), any(), eq(new BigDecimal("12"))))
                .thenReturn(List.of(new MesFrontlineLossReasonSnapshot(8301L, "LOSS-001", "正常损耗")));
        var requested = material(501L, "10", "12").setLossDetails(List.of(detail));
        var result = validator.validate(frozenMaterials(), List.of(),
                List.of(requested, material(502L, "0", "0")));
        assertEquals(new BigDecimal("5"), result.productionQuantity());
        assertEquals(new BigDecimal("12"), result.totalLossQuantity());
        var payload = new MesProFrontlineFeedbackPayloadReqVO().setOutputQuantity(new BigDecimal("10"))
                .setLossQuantity(new BigDecimal("12")).setLossDetails(List.of(detail));
        assertEquals("LOSS-001", validator.validateProcessPayload(payload, List.of()).reasonCode());
    }

    @Test
    void independentLossStillRequiresNonNegativeQuantityAndMatchingReasonTotal() {
        var negative = new MesProFrontlineFeedbackPayloadReqVO().setOutputQuantity(BigDecimal.TEN)
                .setLossQuantity(BigDecimal.ONE.negate()).setLossDetails(List.of());
        assertThrows(ServiceException.class, () -> validator.validateProcessPayload(negative, List.of()));
        assertThrows(ServiceException.class, () -> validator.validate(frozenMaterials(), List.of(),
                List.of(material(501L, "10", "-1"), material(502L, "0", "0"))));
        var mismatch = new MesProFrontlineFeedbackPayloadReqVO().setOutputQuantity(BigDecimal.TEN)
                .setLossQuantity(new BigDecimal("12")).setLossDetails(List.of());
        assertThrows(ServiceException.class, () -> validator.validateProcessPayload(mismatch, List.of()));
        assertThrows(ServiceException.class, () -> validator.validate(frozenMaterials(), List.of(),
                List.of(material(501L, "10", "12"), material(502L, "0", "0"))));
    }

    @Test
    void processLossRejectsNegativeOffsetAndDuplicateReasonBeforeSnapshotResolution() {
        var positive = new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                .setReasonId(8301L).setQuantity(new BigDecimal("3"));
        var negative = new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO()
                .setReasonId(8302L).setQuantity(new BigDecimal("-1"));
        var payload = new MesProFrontlineFeedbackPayloadReqVO().setOutputQuantity(BigDecimal.TEN)
                .setLossQuantity(new BigDecimal("2")).setLossDetails(List.of(positive, negative));
        assertThrows(ServiceException.class, () -> validator.validateProcessPayload(payload, List.of()));
        payload.setLossQuantity(new BigDecimal("6")).setLossDetails(List.of(positive, positive));
        assertThrows(ServiceException.class, () -> validator.validateProcessPayload(payload, List.of()));
        org.mockito.Mockito.verifyNoInteractions(lossReasonValidator);
    }

    @Test
    void processLossFreezesAllServerDescriptionsAndAllowsZeroLossWithoutReasons() {
        var reasons = List.of(
                new MesFrontlineDefectReasonOption(8301L, "LOSS", "SHYY-001", "裁切"),
                new MesFrontlineDefectReasonOption(8302L, "LOSS", "SHYY-002", "调机"));
        var realValidator = new MesProFrontlineFeedbackMaterialSubmissionValidator(
                new MesFrontlineLossReasonValidatorImpl(null));
        var payload = new MesProFrontlineFeedbackPayloadReqVO().setOutputQuantity(BigDecimal.TEN)
                .setLossQuantity(new BigDecimal("3")).setLossDetails(List.of(
                        new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO().setReasonId(8301L)
                                .setReasonName("错误描述").setQuantity(BigDecimal.ONE),
                        new MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO().setReasonId(8302L)
                                .setReasonCode("错误编码").setQuantity(new BigDecimal("2"))));
        realValidator.validateProcessPayload(payload, reasons);
        assertEquals(List.of("裁切", "调机"), payload.getLossDetails().stream()
                .map(MesProFrontlineFeedbackPayloadReqVO.LossDetailReqVO::getReasonName).toList());
        assertEquals("SHYY-002", payload.getLossDetails().get(1).getReasonCode());
        payload.setLossQuantity(BigDecimal.ZERO).setLossDetails(List.of());
        org.junit.jupiter.api.Assertions.assertNull(realValidator.validateProcessPayload(payload, List.of()));
    }

    private static List<MesFrontlineProcessMaterial> frozenMaterials() {
        return List.of(
                outputMaterial(501L, "A001", "弹簧", new BigDecimal("2")),
                outputMaterial(502L, "A002", "杠杆", BigDecimal.ONE));
    }

    private static MesFrontlineProcessMaterial outputMaterial(Long id, String code, String name, BigDecimal factor) {
        return new MesFrontlineProcessMaterial(id, code, name, null, MesFrontlineProcessMaterial.ROLE_OUTPUT,
                BigDecimal.ONE, List.of(), null, null, null, List.of(), List.of(), List.of(), null,
                factor, BigDecimal.valueOf(1000).multiply(factor));
    }

    private static MesProFrontlineFeedbackMaterialReqVO material(
            Long materialId, String outputQuantity, String lossQuantity) {
        return new MesProFrontlineFeedbackMaterialReqVO()
                .setMaterialId(materialId)
                .setOutputQuantity(new BigDecimal(outputQuantity))
                .setLossQuantity(new BigDecimal(lossQuantity))
                .setLossDetails(List.of())
                .setDeviceParameterReadings(List.of());
    }
}
