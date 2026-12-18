package cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo;

import java.math.BigDecimal;
import java.util.List;

/** Read-only fields shared by the submitted document and the frozen rows used for inspection. */
public interface MesQaInspectionRegulationContent {
    Boolean getFinalInspectionApplicable();
    String getFinalInspectionNotApplicableReason();
    List<? extends ProcessContent> getProcesses();

    interface ProcessContent {
        String getProcessCode();
        List<? extends ItemContent> getItems();
    }

    interface ItemContent {
        String getItemCode();
        String getStandardText();
        String getSamplingPlanText();
        String getInspectionMethod();
        String getInspectionTool();
        String getResultType();
        Boolean getCritical();
        BigDecimal getStandardLowerLimit();
        BigDecimal getStandardUpperLimit();
        List<String> getApplicableInspectionTypes();
        Integer getFirstInspectionQuantity();
        String getInspectionLevel();
        BigDecimal getAql();
        Integer getFinalInspectionQuantity();
    }
}
