package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import java.util.List;
import static cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService.*;
import static org.junit.jupiter.api.Assertions.*;

class MesPqcProductionMappingServiceTest {
    private final Group group = new Group("21", "规程", 3, List.of(new Step("31", "检查")), List.of());
    private final Config config = new Config("11", "V1", List.of(new Step("41", "甲"), new Step("42", "乙")), List.of(group));
    private final Binding valid = new Binding("31", List.of("41", "42"), "42");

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
