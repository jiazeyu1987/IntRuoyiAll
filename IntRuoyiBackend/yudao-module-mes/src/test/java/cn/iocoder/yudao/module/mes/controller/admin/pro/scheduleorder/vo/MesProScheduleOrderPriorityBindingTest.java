package cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo;

import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class MesProScheduleOrderPriorityBindingTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                    YudaoJacksonAutoConfiguration.class));

    private static final Class<?>[] REQUESTS = {
            MesProScheduleOrderCreateFromWorkOrderReqVO.class,
            MesProScheduleOrderUpdateReqVO.class,
            MesProScheduleOrderUpdatePriorityReqVO.class
    };

    private static String request(String priority) {
        return "{\"id\":900,\"workOrderId\":900,\"reason\":\"调整优先级\",\"priorityNo\":" + priority + "}";
    }

    @Test
    void rejectsFractionalOverflowAndNonNumericTokensBeforeValidation() {
        context.run(application -> {
            assertNull(application.getStartupFailure());
            ObjectMapper mapper = application.getBean(ObjectMapper.class);
            for (Class<?> type : REQUESTS) {
                for (String value : new String[]{"0.9", "1.9", "1.0", "1e0", "2147483648",
                        "-2147483649", "\"1\"", "true"}) {
                    assertThrows(JsonProcessingException.class, () -> mapper.readValue(request(value), type),
                            type.getSimpleName() + " must reject " + value);
                }
            }
            // Scope stays local: unrelated Integer binding retains Spring Jackson behavior.
            assertEquals(1, mapper.readValue("1.9", Integer.class));
        });
    }

    @Test
    void validatesPositiveIntegerRangeAndPreservesPerRequestNullRules() {
        context.run(application -> {
            ObjectMapper mapper = application.getBean(ObjectMapper.class);
            try (var factory = Validation.buildDefaultValidatorFactory()) {
                var validator = factory.getValidator();
                for (Class<?> type : REQUESTS) {
                    for (String value : new String[]{"1", "2147483646", "2147483647"}) {
                        Object bound = mapper.readValue(request(value), type);
                        assertTrue(validator.validate(bound).isEmpty(), type.getSimpleName() + ": " + value);
                        assertEquals(Integer.valueOf(value), type.getMethod("getPriorityNo").invoke(bound));
                    }
                    for (String value : new String[]{"0", "-1"}) {
                        Object bound = mapper.readValue(request(value), type);
                        assertTrue(validator.validate(bound).stream()
                                .anyMatch(v -> v.getPropertyPath().toString().equals("priorityNo")));
                    }
                    for (String json : new String[]{request("null"),
                            "{\"id\":900,\"workOrderId\":900,\"reason\":\"调整优先级\"}"}) {
                        Object bound = mapper.readValue(json, type);
                        assertNull(type.getMethod("getPriorityNo").invoke(bound));
                        boolean priorityViolation = validator.validate(bound).stream()
                                .anyMatch(v -> v.getPropertyPath().toString().equals("priorityNo"));
                        assertEquals(type != MesProScheduleOrderCreateFromWorkOrderReqVO.class, priorityViolation);
                    }
                }
            }
        });
    }
}
