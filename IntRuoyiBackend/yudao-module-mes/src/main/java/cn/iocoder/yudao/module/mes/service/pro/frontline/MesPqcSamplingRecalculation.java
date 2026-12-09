package cn.iocoder.yudao.module.mes.service.pro.frontline;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import java.util.*;
import java.util.stream.Collectors;
import java.math.BigDecimal;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

@org.springframework.stereotype.Component
public class MesPqcSamplingRecalculation {
 @jakarta.annotation.Resource private MesQaInspectionRegulationItemMapper regulationItemMapper;
    public Map<String, MesQcSamplingPlan.Evidence> calculate(MesPqcInspectionTaskDO task, long total) {
        Map<String, String> levels = new LinkedHashMap<>();
        if ("PATROL".equals(task.getInspectionType())) {
            MesPqcInspectionItemPlan.requireSampling(task).forEach((code, rule) -> levels.put(code, rule.inspectionLevel()));
        } else {
            // Published QA stores the shared item level on its PATROL row, not the fixed FIRST/FINAL row.
            var rows = regulationItemMapper.selectListByVersionId(task.getRegulationVersionId());
            var taskItems = rows.stream().filter(item -> Objects.equals(task.getQaProcessId(), item.getQaProcessId()) && Objects.equals(task.getInspectionType(), item.getInspectionType()))
                    .map(MesQaInspectionRegulationItemDO::getItemCode).collect(Collectors.toSet());
            if (!taskItems.equals(MesPqcInspectionItemPlan.require(task).keySet())) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验任务与已发布规程的项目不一致");
            }
            for (var item : rows) {
                if (!Objects.equals(task.getQaProcessId(), item.getQaProcessId())
                        || !"PATROL".equals(item.getInspectionType()) || !taskItems.contains(item.getItemCode())) continue;
                if (levels.containsKey(item.getItemCode())) throw new IllegalStateException("检验规程包含重复抽样项目");
                levels.put(item.getItemCode(), item.getInspectionLevel());
            }
        }
        return samplingForLevels(task, total, levels);
    }

    public static Map<String, MesQcSamplingPlan.Evidence> samplingForLevels(
            MesPqcInspectionTaskDO task, long total, Map<String, String> levels) {
        if (total <= 0) throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验总数必须是正整数");
        var itemCodes = MesPqcInspectionItemPlan.require(task).keySet();
        if (!itemCodes.containsAll(levels.keySet())
                || ("PATROL".equals(task.getInspectionType()) && !levels.keySet().equals(itemCodes))) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验项目缺少已发布的抽样水平，不能调整检验总数");
        }
        Map<String, MesQcSamplingPlan.Evidence> result = new LinkedHashMap<>();
        levels.forEach((code, level) -> result.put(code, MesQcSamplingPlan.calculate(BigDecimal.valueOf(total), level)));
        return result;
    }

}
