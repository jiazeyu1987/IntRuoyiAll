package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolProductionReportCorrectionReqVO;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertThrows;

class MesProcessPoolProductionReportCorrectionContractTest {

    @Test
    void requestAcceptsBusinessDataButNotClientOwnedAuditIdentity() throws Exception {
        assertField("eventId");
        assertField("outputQuantity");
        assertField("materialDetails");
        assertField("lossDetails");
        assertField("deviceParameterReadings");
        assertField("changeReason");
        assertField("signaturePassword");

        assertThrows(NoSuchFieldException.class, () -> assertField("modifiedByUserId"));
        assertThrows(NoSuchFieldException.class, () -> assertField("revisionSignatureId"));
        assertThrows(NoSuchFieldException.class, () -> assertField("revisionSignatureUserId"));
        assertThrows(NoSuchFieldException.class, () -> assertField("revisionSignatureSnapshot"));
        assertThrows(NoSuchFieldException.class, () -> assertField("changedFields"));
        assertThrows(NoSuchFieldException.class, () -> assertField("afterPayload"));
    }

    @Test
    void correctionSignatureSettingsAcceptsOnlyEventAndUsesExistingCorrectionPermission() throws Exception {
        var method = MesProProcessPoolEventRevisionController.class.getDeclaredMethod(
                "getProductionReportCorrectionSignatureSettings", Long.class);
        org.junit.jupiter.api.Assertions.assertEquals(
                "@ss.hasPermission('mes:pro-process-pool:event-revision:update')",
                method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value());
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                new String[]{"/production-report-correction-signature-settings"},
                method.getAnnotation(org.springframework.web.bind.annotation.GetMapping.class).value());
        org.junit.jupiter.api.Assertions.assertEquals("eventId", method.getParameters()[0]
                .getAnnotation(org.springframework.web.bind.annotation.RequestParam.class).value());
    }

    private static Field assertField(String name) throws NoSuchFieldException {
        return ProcessPoolProductionReportCorrectionReqVO.class.getDeclaredField(name);
    }
}
