package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;

import java.util.Collection;
import java.util.List;

public interface MesOrderReleaseCompletenessService {
    MesPqcQaRuleData loadPqcQaRuleData(Collection<MesProcessPoolActiveOrderDO> activeOrders);

    List<String> missingExpectedPqcTaskIdentities(
            MesProcessPoolActiveOrderDO activeOrder, List<MesPqcInspectionTaskDO> tasks);

    List<String> missingExpectedPqcTaskIdentities(
            MesProcessPoolActiveOrderDO activeOrder, List<MesPqcInspectionTaskDO> tasks,
            MesPqcQaRuleData ruleData);


    MesOrderReleaseCompletenessCheck evaluateInspectionResult(MesProEdhrBatchExecutionDO batch);

    MesOrderReleaseCompletenessCheck evaluateDeviationClosed(MesProEdhrBatchExecutionDO batch);

    MesOrderReleaseCompletenessCheck evaluateReworkClosed(MesProEdhrBatchExecutionDO batch);

    MesOrderReleaseCompletenessCheck evaluateScrapRecorded(MesProEdhrBatchExecutionDO batch);

    MesOrderReleaseCompletenessCheck evaluateInventoryConsistency(MesProEdhrBatchExecutionDO batch);
}
