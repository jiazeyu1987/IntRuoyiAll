package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID;

/** 每个应检项目只计一次。重复仍阻止放行；身份或规程错误不能折算成缺项。 */
public record MesPqcTaskCoverage(List<List<MesPqcInspectionTaskDO>> coveredItems, List<String> missingItems,
                                 List<String> duplicates, List<String> errors) {
    public MesPqcTaskCoverage {
        coveredItems = coveredItems.stream().map(List::copyOf).toList();
        missingItems = List.copyOf(missingItems);
        duplicates = List.copyOf(duplicates);
        errors = List.copyOf(errors);
    }

    public int missingExpectedItemCount() {
        return missingItems.size();
    }

    public List<String> issues() {
        List<String> issues = new ArrayList<>(errors);
        issues.addAll(duplicates);
        issues.addAll(missingItems);
        return issues;
    }

    public void requireMeasurable() {
        if (!errors.isEmpty()) {
            throw new ServiceException(PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID)
                    .setMessage("无法核实PQC检验进度：" + errors.get(0));
        }
    }
}
