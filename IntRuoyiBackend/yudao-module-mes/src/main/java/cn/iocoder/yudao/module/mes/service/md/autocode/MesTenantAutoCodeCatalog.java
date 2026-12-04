package cn.iocoder.yudao.module.mes.service.md.autocode;

import java.util.List;

/** 租户级业务编号模板；项目工序与工艺路线编号由 MesProjectAutoCodeService 管理。 */
public final class MesTenantAutoCodeCatalog {
    private MesTenantAutoCodeCatalog() { }

    public record Rule(String code, String name, String prefix, int serialWidth) { }

    public static final List<Rule> RULES = List.of(
            new Rule("CAL_PLAN_CODE", "排班计划编码", "CAL-", 6),
            new Rule("CAL_TEAM_CODE", "班组编码", "TEAM-", 6),
            new Rule("DV_CHECK_PLAN_CODE", "点检保养方案编码", "DCP-", 6),
            new Rule("DV_MACHINERY_CODE", "设备编码", "DEV-", 6),
            new Rule("DV_MACHINERY_TYPE_CODE", "设备类型编码", "DT-", 6),
            new Rule("DV_REPAIR_CODE", "维修单编码", "DR-", 6),
            new Rule("DV_SUBJECT_CODE", "点检保养项目编码", "DS-", 6),
            new Rule("MD_CLIENT_CODE", "客户编码", "CLI-", 6),
            new Rule("MD_ITEM_CODE", "物料编码", "ITEM-", 6),
            new Rule("MD_ITEM_TYPE_CODE", "物料分类编码", "IT-", 6),
            new Rule("MD_VENDOR_CODE", "供应商编码", "VEN-", 6),
            new Rule("MD_WORKSHOP_CODE", "车间编码", "SHOP-", 6),
            new Rule("MD_WORKSTATION_CODE", "工作站编码", "WS-", 6),
            new Rule("PRODUCTRECPT_CODE", "产品入库单编码", "PR-", 6),
            new Rule("PRO_CARD_CODE", "流转卡编码", "CARD-", 6),
            new Rule("PRO_FEEDBACK_CODE", "生产报工单编码", "FB-", 6),
            new Rule("PRO_TASK_CODE", "生产任务编码", "PT-", 4),
            new Rule("QC_DEFECT_CODE", "缺陷类型编码", "DEF-", 6),
            new Rule("QC_INDICATOR_CODE", "检测项编码", "QI-", 6),
            new Rule("QC_INDICATOR_RESULT_CODE", "样品检验结果编码", "QIR-", 6),
            new Rule("QC_IPQC_CODE", "过程检验单编码", "IPQC-", 6),
            new Rule("QC_IQC_CODE", "来料检验单编码", "IQC-", 6),
            new Rule("QC_OQC_CODE", "出货检验单编码", "OQC-", 6),
            new Rule("QC_RQC_CODE", "退货检验单编码", "RQC-", 6),
            new Rule("QC_TEMPLATE_CODE", "质检方案编码", "QT-", 6),
            new Rule("TM_TOOL_CODE", "工具编码", "TOOL-", 6),
            new Rule("TM_TOOL_TYPE_CODE", "工具类型编码", "TT-", 6),
            new Rule("WM_AREA_CODE", "库位编码", "AREA-", 6),
            new Rule("WM_ARRIVAL_NOTICE_CODE", "到货通知单编码", "AN-", 6),
            new Rule("WM_BATCH_CODE", "批次编码", "BATCH-", 6),
            new Rule("WM_ITEM_RECEIPT_CODE", "采购入库单编码", "IR-", 6),
            new Rule("WM_LOCATION_CODE", "库区编码", "LOC-", 6),
            new Rule("WM_MISC_ISSUE_CODE", "杂项出库单编码", "MI-", 6),
            new Rule("WM_MISC_RECEIPT_CODE", "杂项入库单编码", "MR-", 6),
            new Rule("WM_OUTSOURCE_ISSUE_CODE", "外协发料单编码", "OI-", 6),
            new Rule("WM_OUTSOURCE_RECEIPT_CODE", "外协入库单编码", "OR-", 6),
            new Rule("WM_PACKAGE_CODE", "装箱单编码", "PKG-", 6),
            new Rule("WM_PRODUCT_ISSUE_CODE", "生产领料出库单编码", "PI-", 6),
            new Rule("WM_PRODUCT_SALES_CODE", "销售出库单编码", "PS-", 6),
            new Rule("WM_RETURN_ISSUE_CODE", "生产退料单编码", "RI-", 6),
            new Rule("WM_RETURN_SALES_CODE", "销售退货单编码", "RS-", 6),
            new Rule("WM_RETURN_VENDOR_CODE", "采购退货单编码", "RV-", 6),
            new Rule("WM_SALES_NOTICE_CODE", "发货通知单编码", "SNTO-", 6),
            new Rule("WM_SN_CODE", "SN 码", "SN-", 6),
            new Rule("WM_STOCK_TAKING_CODE", "盘点任务编码", "ST-", 6),
            new Rule("WM_STOCK_TAKING_PLAN_CODE", "盘点方案编码", "STP-", 6),
            new Rule("WM_WAREHOUSE_CODE", "仓库编码", "WH-", 6)
    );
}
