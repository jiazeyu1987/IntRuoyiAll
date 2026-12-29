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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ElectronicSignatureBusinessTimeTest {
    private static final LocalDateTime SIGNED = LocalDateTime.of(2026, 12, 24, 8, 30);

    private ElectronicSignatureCommand command(String value, String zone) {
        return new ElectronicSignatureCommand("MES", "APPROVE", "TYPE", "1", "1", null,
                "reason", "key", value, zone);
    }

    @Test
    void completionUsesOnlySelectedTimeOrTheSameSignatureTime() {
        var signedAt = SIGNED.withNano(123456000);
        var selected = SIGNED.minusDays(1);
        assertEquals(selected, SignatureBusinessTime.completedAt(selected, signedAt));
        assertEquals(signedAt, SignatureBusinessTime.completedAt(null, signedAt));
        assertNull(SignatureBusinessTime.completedAt(null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-02-29T13:01:00", "2026-12-23", "2026-12-23T24:00:00"})
    void invalidTimeFails(String time) {
        assertThrows(ServiceException.class, () -> SignatureBusinessTime.validate(command(time, "Asia/Shanghai")));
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
            var selected = "2999-01-23T16:40:00";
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
    void replayAndReceiptUseOneRuleForMissingChangedAndClearedTime() {
        var previous = RequestContextHolder.getRequestAttributes();
        var request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            var stored = LocalDateTime.of(2025, 1, 23, 16, 40);
            String original = "2025-01-23T16:40:00";
            var receipt = Map.of("businessOccurredAt", original, "businessTimeZone", "Asia/Shanghai");
            assertTrue(SignatureBusinessTime.matchesStored(null));
            assertFalse(SignatureBusinessTime.matchesStored(stored));
            assertTrue(SignatureBusinessTime.matchesReceipt(Map.of()));
            assertFalse(SignatureBusinessTime.matchesReceipt(receipt));
            request.addHeader(SignatureBusinessTime.HEADER, original);
            assertFalse(SignatureBusinessTime.matchesStored(null));
            assertTrue(SignatureBusinessTime.matchesStored(stored));
            assertFalse(SignatureBusinessTime.matchesStored(stored.plusSeconds(1)));
            assertFalse(SignatureBusinessTime.matchesReceipt(Map.of()));
            assertTrue(SignatureBusinessTime.matchesReceipt(receipt));
            assertTrue(SignatureBusinessTime.matchesReceipt(Map.of("businessOccurredAt", original)));
            assertFalse(SignatureBusinessTime.matchesReceipt(Map.of("businessTimeZone", "Asia/Shanghai")));
            assertTrue(SignatureBusinessTime.matchesReceipt(Map.of("businessOccurredAt", original, "businessTimeZone", "UTC")));
            assertThrows(ServiceException.class, () -> SignatureBusinessTime.matchesStored(stored.plusNanos(1)));
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    @Test
    void receiptReconstructionIgnoresCurrentRequestAndPreservesSecondsAndZone() {
        var previous = RequestContextHolder.getRequestAttributes();
        var request = new MockHttpServletRequest();
        request.addHeader(SignatureBusinessTime.HEADER, "2025-02-01T01:02:03");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            var original = command(null, null);
            assertEquals(original, SignatureBusinessTime.withRecordedTime(original, null));
            assertEquals(command("2026-12-24T08:30:00", "Asia/Shanghai"),
                    SignatureBusinessTime.withRecordedTime(original, SIGNED));
            assertThrows(ServiceException.class, () ->
                    SignatureBusinessTime.withRecordedTime(SignatureBusinessTime.bind(original), SIGNED));
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    @Test
    void timeMustHaveExactlyOneSourceAndBeijingZone() {
        assertNull(SignatureBusinessTime.validate(command(null, null)));
        assertEquals(SIGNED.plusSeconds(1), SignatureBusinessTime.validate(command("2026-12-24T08:30:01", "UTC")));
        assertEquals(SIGNED.plusSeconds(1), SignatureBusinessTime.validate(command("2026-12-24T08:30:01", null)));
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
