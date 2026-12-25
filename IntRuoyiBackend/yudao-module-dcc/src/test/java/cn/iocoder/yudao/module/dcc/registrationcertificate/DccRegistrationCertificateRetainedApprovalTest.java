package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateRetainedApproval;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateRetainedApprovalTest {
    private boolean retained(LocalDate approvalDate, LocalDate renewalDate, boolean included) {
        Map<String, Object> row = new HashMap<>();
        row.put("ownerId", 7L);
        row.put("changeApprovalDate", approvalDate);
        row.put("renewalApprovalDate", renewalDate);
        row.put("latestFacts", "{\"certificateType\":\"DOMESTIC\",\"classification\":\"第二类\",\"domesticChangeIds\":" + (included ? "[7]" : "[]") + "}");
        return Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(DccRegistrationCertificateRetainedApproval.class, "retained", row));
    }
    @Test
    void cutoffIsStrictAndLateApprovalDoesNotRequireActivationSnapshotMembership() {
        LocalDate cutoff = LocalDate.of(2026, 4, 10);
        assertFalse(retained(cutoff.minusDays(1), cutoff, true));
        assertTrue(retained(cutoff, cutoff, true));
        assertTrue(retained(cutoff.plusDays(1), cutoff, true));
    }
    @Test
    void missingDateOrRemovedAssociationDoesNotGrantAccess() {
        LocalDate cutoff = LocalDate.of(2026, 4, 10);
        assertFalse(retained(null, cutoff, true));
        assertFalse(retained(cutoff, null, true));
        assertFalse(retained(cutoff, cutoff, false));
    }
}
