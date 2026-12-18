package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public final class MesActiveOrderUpdate {
    private MesActiveOrderUpdate() {}

    public record Request(@NotNull @Positive Long activeOrderId, @NotNull Integer expectedVersion,
                          boolean route, boolean qa, @NotNull Map<String, @Positive Long> materialSelections,
                          @Size(max = 64) String previewHash, @Size(max = 300) String reason,
                          boolean confirmed) {}

    public record Change(String subject, String action, String impact) {}

    public record Preview(String routeFrom, String routeTo, String qaFrom, String qaTo,
                          List<MesRouteMaterialGroups.Choice> materialChoices,
                          List<Change> changes, String previewHash) {}
}
