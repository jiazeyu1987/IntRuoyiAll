package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ElectronicSignatureBusinessTimeTest {
    private static final LocalDateTime SIGNED = LocalDateTime.of(2026, 12, 24, 8, 30);

    private ElectronicSignatureCommand command(String value, String zone) {
        return new ElectronicSignatureCommand("MES", "APPROVE", "TYPE", "1", "1", null,
                "reason", "key", value, zone);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-02-29T13:01:00", "2026-12-24T08:30:01", "2026-12-23", "2026-12-23T24:00:00"})
    void invalidOrFutureTimeFails(String time) {
        assertThrows(ServiceException.class, () -> SignatureBusinessTime.validate(command(time, "Asia/Shanghai"), SIGNED));
    }

    @Test
    void retryMustMatchTheSameOptionalCompletionTime() {
        var previous = RequestContextHolder.getRequestAttributes();
        var request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            var fields = new java.util.LinkedHashMap<String, Object>();
            SignatureBusinessTime.bindRequest(fields);
            assertTrue(fields.isEmpty());
            assertTrue(SignatureBusinessTime.matchesRequest(null));
            var selected = "2025-01-23T16:40:00";
            request.addHeader(SignatureBusinessTime.HEADER, selected);
            SignatureBusinessTime.bindRequest(fields);
            assertEquals(java.util.Map.of("businessOccurredAt", selected, "businessTimeZone", "Asia/Shanghai"), fields);
            assertTrue(SignatureBusinessTime.matchesRequest(selected));
            assertFalse(SignatureBusinessTime.matchesRequest(null));
            assertFalse(SignatureBusinessTime.matchesRequest("2025-01-23T16:41:00"));
            request.addHeader(SignatureBusinessTime.HEADER, selected);
            assertThrows(ServiceException.class, () -> SignatureBusinessTime.bindRequest(fields));
            assertThrows(ServiceException.class, () -> SignatureBusinessTime.matchesRequest(selected));
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    @Test
    void timeMustHaveExactlyOneSourceAndBeijingZone() {
        assertNull(SignatureBusinessTime.validate(command(null, null), SIGNED));
        assertThrows(ServiceException.class, () -> SignatureBusinessTime.validate(command("2026-12-23T16:40:00", "UTC"), SIGNED));
        var previous = RequestContextHolder.getRequestAttributes();
        var request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            request.addHeader(SignatureBusinessTime.HEADER, "2026-12-23T16:40:00");
            assertEquals(LocalDateTime.of(2026, 12, 23, 16, 40), SignatureBusinessTime.fromRequest(SIGNED));
            assertThrows(ServiceException.class, () -> SignatureBusinessTime.bind(command("2026-12-23T16:40:00", "Asia/Shanghai")));
            request.addHeader(SignatureBusinessTime.HEADER, "2026-12-23T15:40:00");
            assertThrows(ServiceException.class, () -> SignatureBusinessTime.fromRequest(SIGNED));
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }
}
