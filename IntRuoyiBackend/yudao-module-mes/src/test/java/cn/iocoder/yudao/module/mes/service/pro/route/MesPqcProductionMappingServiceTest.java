package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesPqcProductionMappingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService.*;
import static org.junit.jupiter.api.Assertions.*;

class MesPqcProductionMappingServiceTest {
    private final Group group = new Group("21", "规程", 3, List.of(new Step("31", "检查")), List.of());
    private final Config config = new Config("11", "V1", List.of(new Step("41", "甲"), new Step("42", "乙")), List.of(group));
    private final Binding valid = new Binding("31", List.of("41", "42"), "42");
    private final MesRouteDccProjectBindingMapper projects = mock(MesRouteDccProjectBindingMapper.class);
    private final MesPqcProductionMappingMapper mappings = mock(MesPqcProductionMappingMapper.class);
    private final MesPqcProductionMappingService service = new MesPqcProductionMappingService(
            null, null, projects, null, null, null, null, mappings, null, null, null);
    private final MesProRouteVersionDO candidate = MesProRouteVersionDO.builder()
            .id(12L).routeId(1L).sourceRouteVersionId(11L).build();

    private MesPqcProductionMappingDO mapping(long regulation, int revision, Binding binding) {
        var row = new MesPqcProductionMappingDO();
        row.setRouteVersionId(11L);
        row.setRegulationVersionId(regulation);
        row.setRevision(revision);
        row.setBindingsJson(JsonUtils.toJsonString(List.of(binding)));
        return row;
    }

    @Test void publishRemapsLatestMainAndCommonBindingsWithoutChangingOldVersion() {
        when(projects.selectCurrentByRouteIdForUpdate(1L)).thenReturn(new MesRouteDccProjectBindingDO());
        var main = mapping(21, 3, valid);
        when(mappings.revisionsForPublish(11L)).thenReturn(List.of(main,
                mapping(21, 2, new Binding("31", List.of("99"), "99")),
                mapping(22, 1, new Binding("32", List.of("41"), "41"))));
        when(mappings.insert(any(MesPqcProductionMappingDO.class))).thenReturn(1);
        service.inheritOnPublish(candidate, Map.of(
                41L, MesProRouteProcessDO.builder().id(2121453182219806628L).build(),
                42L, MesProRouteProcessDO.builder().id(52L).build()));
        var rows = ArgumentCaptor.forClass(MesPqcProductionMappingDO.class);
        verify(mappings, times(2)).insert(rows.capture());
        var copies = rows.getAllValues();
        assertEquals(List.of(21L, 22L), copies.stream().map(MesPqcProductionMappingDO::getRegulationVersionId).toList());
        assertTrue(copies.stream().allMatch(row -> row.getRouteVersionId() == 12L && row.getRevision() == 1));
        assertEquals(List.of(new Binding("31", List.of("2121453182219806628", "52"), "52")), decode(copies.get(0)));
        assertEquals(List.of(new Binding("32", List.of("2121453182219806628"), "2121453182219806628")), decode(copies.get(1)));
        assertEquals(List.of(valid), decode(main));
        assertEquals(11L, main.getRouteVersionId());
    }

    @Test void removedProductionStepCannotSilentlyLoseItsSource() {
        when(projects.selectCurrentByRouteIdForUpdate(1L)).thenReturn(new MesRouteDccProjectBindingDO());
        when(mappings.revisionsForPublish(11L)).thenReturn(List.of(mapping(21, 1, valid)));
        assertThrows(ServiceException.class, () -> service.inheritOnPublish(candidate,
                Map.of(41L, MesProRouteProcessDO.builder().id(51L).build())));
        verify(mappings, never()).insert(any(MesPqcProductionMappingDO.class));
    }

    @Test void multipleStepsHaveOneExplicitSource() {
        validate(config, group, new Edit("11", "21", 3, List.of(valid)));
        for (Binding row : List.of(new Binding("31", List.of("41"), "42"),
                new Binding("31", List.of("41", "43"), "41"), new Binding("32", List.of("42"), "42"),
                new Binding("31", List.of("41", "41"), "41"))) {
            assertThrows(ServiceException.class, () -> validate(config, group, new Edit("11", "21", 3, List.of(row))));
        }
    }
    @Test void noOverwriteOrPartialMapping() {
        assertThrows(ServiceException.class, () -> validate(config, group, new Edit("11", "21", 2, List.of(valid))));
        assertThrows(ServiceException.class, () -> validate(config, group, new Edit("12", "21", 3, List.of(valid))));
        assertThrows(ServiceException.class, () -> validate(config, group, new Edit("11", "21", 3, List.of())));
        assertThrows(ServiceException.class, () -> validate(config, group, new Edit("11", "21", 3, List.of(valid, valid))));
    }
}
