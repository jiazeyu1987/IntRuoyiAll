package cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "产品 QA 规程待补字段；规程级缺项没有工序和项目编码")
public record MesQaInspectionRegulationMissingFieldVO(
        String processCode, String itemCode, String field, String label) {
}
