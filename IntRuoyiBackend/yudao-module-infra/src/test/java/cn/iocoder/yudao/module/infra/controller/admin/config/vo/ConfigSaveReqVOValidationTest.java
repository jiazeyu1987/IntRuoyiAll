package cn.iocoder.yudao.module.infra.controller.admin.config.vo;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConfigSaveReqVOValidationTest {
    @Test
    void valueAcceptsStorageBoundaryAndRejectsOverflowAndBlank() {
        ConfigSaveReqVO request = new ConfigSaveReqVO();
        request.setCategory("mes");
        request.setName("排产策略");
        request.setKey("mes.scheduler-workbench.policy-settings");
        request.setVisible(false);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            request.setValue("x".repeat(2000));
            assertTrue(validator.validate(request).isEmpty());
            request.setValue("x".repeat(2001));
            assertTrue(validator.validate(request).stream().anyMatch(violation ->
                    violation.getPropertyPath().toString().equals("value")
                            && violation.getMessage().contains("2000")));
            request.setValue(" ");
            assertFalse(validator.validate(request).isEmpty());
        }
    }
}
