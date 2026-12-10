package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateReminderConfig;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateConfigService;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class DccRegistrationCertificateReminderConfigRespVO {

    private Long id;
    private Boolean enabled;
    private String dailyRunTime;
    private String timezone;
    private String thresholdDaysJson;
    private Map<String, List<Long>> thresholdRecipientUserIds;
    private Integer rowVersion;

    public static DccRegistrationCertificateReminderConfigRespVO of(
            DccRegistrationCertificateReminderConfig config) {
        Map<String, List<Long>> recipients = DccRegistrationCertificateConfigService.parseThresholdRecipientUserIds(
                config.thresholdRecipientUserIdsJson());
        // Company expiry routing is returned only by the company configuration endpoint.
        Map<String, List<Long>> globalRecipients = new java.util.LinkedHashMap<>();
        recipients.forEach((key, users) -> {
            if (!key.startsWith("COMPANY_")) globalRecipients.put(key, users);
        });
        if (globalRecipients.isEmpty() || globalRecipients.keySet().stream()
                .noneMatch(key -> !"CHANGE_CONFIRMATION".equals(key))) {
            for (String key : List.of("T_30", "T_8", "T_2", "T_1")) {
                globalRecipients.put(key, List.of());
            }
        }
        return DccRegistrationCertificateReminderConfigRespVO.builder()
                .id(config.id())
                .enabled(config.enabled())
                .dailyRunTime(config.dailyRunTime())
                .timezone(config.timezone())
                .thresholdDaysJson(config.thresholdDaysJson())
                .thresholdRecipientUserIds(globalRecipients)
                .rowVersion(config.rowVersion())
                .build();
    }
}
