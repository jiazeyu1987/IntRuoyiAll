package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;

import java.util.List;
import java.util.Map;

/** Request-scoped, preloaded QA rule data used to check multiple PQC orders. */
public record MesPqcQaRuleData(
        Map<Long, MesQaInspectionRegulationVersionDO> versionsById,
        Map<Long, List<MesQaInspectionRegulationProcessDO>> processesByVersionId,
        Map<Long, List<MesQaInspectionRegulationItemDO>> itemsByVersionId) {
}
