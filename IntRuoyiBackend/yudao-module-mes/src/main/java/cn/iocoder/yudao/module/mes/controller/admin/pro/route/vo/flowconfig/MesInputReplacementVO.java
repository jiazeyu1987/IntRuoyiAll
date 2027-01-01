package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 一条明确的替换边。共用组合件由同一行的多个输入表示。 */
@Data
public class MesInputReplacementVO {
    /** 同一产品、同一方案中共用输入的配套行一起启停。历史配置未设置时启用。 */
    private Boolean enabled;
    private String productCode;
    private List<String> inputIds;
    /** 工序原输入 ID 对应的注册要求原文，不作为 ERP 编码或实物材质。 */
    private Map<String, String> registrationRequirements;
    private String materialCode;
    private String plan;
    private BigDecimal quantity;
    private String unit;
}
