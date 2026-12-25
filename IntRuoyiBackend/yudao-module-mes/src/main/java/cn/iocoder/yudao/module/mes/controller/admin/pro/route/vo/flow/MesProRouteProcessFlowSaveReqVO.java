package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.process.MesProRouteProcessSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.version.MesProRouteProductionProcessConfigSaveReqVO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class MesProRouteProcessFlowSaveReqVO {

    @NotNull(message = "工艺路线不能为空")
    private Long routeId;

    private Long routeVersionId;

    private MesVersionFile productionRecord;


    @NotNull(message = "关系图版本不能为空")
    private Long graphVersion;

    @Valid
    private List<MesProRouteProcessFlowEdgeReqVO> edges = new ArrayList<>();

    @Valid
    private List<MesProRouteProcessFlowBoundaryEdgeReqVO> boundaryEdges = new ArrayList<>();

    @Valid
    private List<MesProRouteProcessFlowLayoutReqVO> layouts = new ArrayList<>();

    @Valid
    private List<MesProRouteProcessSaveReqVO> routeProcessCreates = new ArrayList<>();

    @Valid
    private List<MesProRouteProcessSaveReqVO> routeProcessUpdates = new ArrayList<>();

    private List<Long> routeProcessDeletes = new ArrayList<>();

    @Schema(description = "当前候选版本的工序 SOP 绑定变更；未列出的工序保留原绑定")
    @Valid
    private List<@NotNull MesProRouteProcessSopBindingReqVO> sopBindings = new ArrayList<>();

    @Schema(description = "候选图增删工序时必传：同一候选版本、当前快照哈希、schemaVersion及保存后全部工序的完整生产配置；未修改项原值传回，按routeProcessId关联")
    @Valid
    private MesProRouteProductionProcessConfigSaveReqVO productionProcessConfig;

}
