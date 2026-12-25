package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCatalogSelectionService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCatalogSelectionServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DccRegistrationCertificateCatalogSelectionService service = new DccRegistrationCertificateCatalogSelectionService(jdbc);
    @Test void rejectsMissingSelectionBeforeDatabaseWrite() {
        assertThrows(RuntimeException.class, () -> service.validate(1L, null, true));
        assertThrows(RuntimeException.class, () -> service.validate(1L, List.of(), true));
        verifyNoInteractions(jdbc);
    }
    @Test void deduplicatesStableIdsWithoutMergingSameProductNames() {
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(1L), eq(11L))).thenReturn(List.of(11L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(1L), eq(12L))).thenReturn(List.of(12L));
        assertEquals(List.of(11L, 12L), service.validate(1L, List.of(12L, 11L, 11L), true));
    }
    @Test void rejectsUnavailableOrOtherTenantDetail() {
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(1L), eq(12L))).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> service.validate(1L, List.of(12L), true));
    }
    @Test void rejectsSubmitterWithoutDirectoryPermission() {
        var permissions = mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "permissions", permissions);
        when(permissions.hasAnyPermissions(77L, "dcc:project-code:query")).thenReturn(false);
        assertThrows(RuntimeException.class, () -> service.validateForActor(1L, 77L, List.of(11L), true));
        verifyNoInteractions(jdbc);
    }
}
