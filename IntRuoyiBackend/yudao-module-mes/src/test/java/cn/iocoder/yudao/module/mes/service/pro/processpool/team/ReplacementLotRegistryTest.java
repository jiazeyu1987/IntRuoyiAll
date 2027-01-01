package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementLotNumberMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementLotNumberMapper.Source;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReplacementLotRegistryTest {
    private final ReplacementLotNumberMapper mapper = mock(ReplacementLotNumberMapper.class);
    private final ReplacementLotRegistry registry = new ReplacementLotRegistry(mapper);

    @BeforeEach void tenant() { TenantContextHolder.setTenantId(81L); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void draftPreservesLayoutRespectsSourceLotsAndDoesNotReserveNumbers() {
        for (String lot : List.of("25072F0", "25133C0-gM13", "240815", "00001", "补料批", "----", "1", "0".repeat(128))) {
            var source = new Source(21L, 11L, "B", lot);
            String mapped = registry.preview(source, Set.of());
            assertNotEquals(lot, mapped);
            assertEquals(lot.length(), mapped.length());
            if (lot.matches("[a-zA-Z0-9-]*") && !lot.equals("----")) {
                assertEquals(layout(lot), layout(mapped));
            }
            assertNotEquals(mapped, registry.preview(source, Set.of(mapped)));
        }
        verify(mapper, never()).reserve(anyLong(), any(), anyString());
        var numbers = new MappedLotNumbers(registry::issue);
        assertNull(numbers.get(21L, 11L, "B", "  "));
        assertNull(numbers.get(21L, 11L, "B", null));
        assertTrue(numbers.snapshot().isEmpty());
    }

    private String layout(String value) {
        return value.replaceAll("[0-9]", "0").replaceAll("[A-Z]", "A").replaceAll("[a-z]", "a");
    }

    @Test void competingSourcesMoveToNextCandidateAndConcurrentSameSourceUsesWinningNumber() {
        var source = new Source(21L, 11L, "B", "25072F0");
        var first = registry.preview(source, Set.of());
        var second = registry.preview(source, Set.of(first));
        when(mapper.find(81L, source)).thenReturn(null, null, second);
        assertEquals(second, registry.issue(source, Set.of()));
        verify(mapper).reserve(81L, source, first);
        verify(mapper).reserve(81L, source, second);
        assertEquals(second, registry.issue(source, Set.of()));
        assertEquals(second, registry.preview(source, Set.of()));
        verify(mapper, times(2)).reserve(anyLong(), any(), anyString());
        TenantContextHolder.setTenantId(82L);
        assertEquals(first, registry.preview(source, Set.of()));
        verify(mapper).find(82L, source);
    }

    @Test void lastFreeNumberReservedByTheSameSourceIsStillReturned() {
        var source = new Source(21L, 11L, "B", "1");
        when(mapper.find(81L, source)).thenReturn(null, "2");
        when(mapper.occupied(anyLong(), anyString())).thenReturn(true);
        assertEquals("2", registry.issue(source, Set.of()));
        verify(mapper, never()).reserve(anyLong(), any(), anyString());
    }

    @Test void oneDigitExhaustionNeverReusesTheOriginalOrAnOccupiedNumber() {
        when(mapper.occupied(anyLong(), anyString())).thenReturn(true);
        assertThrows(ServiceException.class, () -> registry.issue(new Source(21L, 11L, "B", "1"), Set.of()));
        verify(mapper, times(9)).occupied(anyLong(), anyString());
        verify(mapper, never()).reserve(anyLong(), any(), anyString());
    }

    @Test void differentNodesCodesAndInputsUsingTheSameLotHaveDistinctNumbers() {
        var numbers = new MappedLotNumbers(registry::preview);
        Set<String> results = new HashSet<>();
        for (long node : List.of(21L, 22L)) for (long input : List.of(11L, 12L)) for (String code : List.of("B", "C")) {
            assertTrue(results.add(numbers.get(node, input, code, "5")));
        }
        assertFalse(results.contains("5"));
        assertEquals(8, numbers.snapshot().size());
    }
}
