package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCrossPeriodProjectionTest {
    private Object rebase(String oldName, String currentName, String requestedName) throws Exception {
        var service = mock(DccRegistrationCertificateChangeService.class, CALLS_REAL_METHODS);
        var jdbc = mock(JdbcTemplate.class);
        ReflectionTestUtils.setField(service, "jdbcTemplate", jdbc);
        when(jdbc.queryForMap(anyString(), eq(1L), eq(10L)))
                .thenReturn(new HashMap<>(Map.of("product_name", oldName)));
        when(jdbc.queryForMap(anyString(), eq(1L), eq(20L)))
                .thenReturn(new HashMap<>(Map.of("product_name", currentName)));
        var projectionType = Class.forName(DccRegistrationCertificateChangeService.class.getName() + "$ApprovedProjection");
        var constructor = projectionType.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object projection = constructor.newInstance(Map.of("PRODUCT_NAME", requestedName), false, true, "[]");
        return ReflectionTestUtils.invokeMethod(service, "rebaseCrossPeriodProjection", 1L, 10L, 20L, projection);
    }

    @Test
    void unchangedCurrentFieldAcceptsLateApprovedChange() throws Exception {
        assertNotNull(rebase("before", "before", "approved"));
    }

    @Test
    void administratorChangedSameFieldRejectsLateOverwrite() {
        assertThrows(RuntimeException.class, () -> rebase("before", "admin", "approved"));
    }

    @Test
    void alreadyAppliedValueDoesNotCreateFalseConflict() throws Exception {
        assertNotNull(rebase("before", "approved", "approved"));
    }
}
