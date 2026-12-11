package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderConfigUpdateReqVO;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DccRegistrationCertificateReminderConfigUpdateReqVOTest {

    @Test
    void acceptsDomesticAndCeThresholdsAndChangeConfirmationRecipients() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request()).isEmpty());
        }
    }

    @Test
    void rejectsMissingRecipientGroupAtControllerBoundary() {
        var request = request();
        var recipients = new LinkedHashMap<>(request.getThresholdRecipientUserIds());
        recipients.remove("CHANGE_CONFIRMATION");
        request.setThresholdRecipientUserIds(recipients);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var violations = factory.getValidator().validate(request);
            assertEquals(1, violations.size());
            assertEquals("thresholdRecipientUserIds", violations.iterator().next().getPropertyPath().toString());
        }
    }

    @Test
    void scheduleRequestRequiresOnlyValidRuntimeFields() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderScheduleUpdateReqVO(
                    false, "23:59", 1)).isEmpty());
            for (String time : new String[] {null, "9:00", "24:00", "09:60", " 09:00"}) {
                assertEquals(1, validator.validate(new cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderScheduleUpdateReqVO(
                        true, time, 1)).size());
            }
            assertEquals(2, validator.validate(new cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderScheduleUpdateReqVO(
                    null, "09:00", 0)).size());
        }
    }

    private static DccRegistrationCertificateReminderConfigUpdateReqVO request() {
        var request = new DccRegistrationCertificateReminderConfigUpdateReqVO();
        request.setOwnerCompanyId(10L);
        request.setEnabled(true);
        request.setDailyRunTime("09:00");
        request.setExpectedRowVersion(1);
        request.setThresholdRecipientUserIds(Map.of(
                "T_30", List.of(1L), "T_8", List.of(1L),
                "T_2", List.of(1L), "T_1", List.of(1L),
                "CE_T_18", List.of(1L), "CE_T_12", List.of(1L), "CE_T_3", List.of(1L),
                "CHANGE_CONFIRMATION", List.of(910522L, 910524L)));
        return request;
    }
}
