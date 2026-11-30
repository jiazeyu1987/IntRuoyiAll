package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 生产、检验订单选择列表共用的正式项目绑定读取。 */
@Service
public class MesFrontlineOrderProjectCodeService {

    @Resource
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private DccProjectCodeMapper projectCodeMapper;

    public Map<Long, String> resolve(Collection<Long> activeOrderIds) {
        if (activeOrderIds.isEmpty()) return Map.of();
        var orders = activeOrderMapper.selectByIds(activeOrderIds).stream()
                .collect(Collectors.toMap(MesProcessPoolActiveOrderDO::getId, Function.identity()));
        var projectIds = orders.values().stream().map(MesProcessPoolActiveOrderDO::getDccProjectCodeId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DccProjectCodeDO> projects = projectIds.isEmpty() ? Map.of()
                : projectCodeMapper.selectByIds(projectIds).stream()
                        .collect(Collectors.toMap(DccProjectCodeDO::getId, Function.identity()));
        Map<Long, String> result = new HashMap<>();
        for (Long orderId : activeOrderIds) {
            var order = orders.get(orderId);
            if (order == null) throw new IllegalStateException("活跃订单不存在：" + orderId);
            Long projectId = order.getDccProjectCodeId();
            if (projectId == null) continue;
            var project = projects.get(projectId);
            if (project == null || project.getProjectCode() == null || project.getProjectCode().isBlank()) {
                throw new IllegalStateException("活跃订单绑定的 DCC 项目代码缺失：activeOrderId="
                        + orderId + "，dccProjectCodeId=" + projectId);
            }
            result.put(orderId, project.getProjectCode());
        }
        return result;
    }
}
