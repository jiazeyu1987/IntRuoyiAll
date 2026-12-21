package cn.iocoder.yudao.module.mes.framework.web.config;

import cn.iocoder.yudao.framework.swagger.config.YudaoSwaggerAutoConfiguration;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProductionLeaderEntryController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.MesReleaseRehearsalController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.MesProWorkOrderController;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * mes 模块的 web 组件的 Configuration
 *
 * @author 瑛泰源码
 */
@Configuration(proxyBeanMethods = false)
public class MesWebConfiguration {

    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<cn.iocoder.yudao.module.mes.framework.web.core.filter.EdhrDecisionRequestLogMetadataFilter> businessTenantCopyLogMetadataFilter(
            cn.iocoder.yudao.framework.web.config.WebProperties properties,
            org.springframework.beans.factory.ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.tenantclone.BusinessTenantCopyController> controller) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
                cn.iocoder.yudao.module.mes.framework.web.core.filter.EdhrDecisionRequestLogMetadataFilter.businessTenantCopy(properties, controller));
        registration.setOrder(cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum.API_ACCESS_LOG_FILTER - 2);
        return registration;
    }

    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<cn.iocoder.yudao.module.mes.framework.web.core.filter.MesWorkflowFailureLogFilter> mesWorkflowFailureLogFilter(
            cn.iocoder.yudao.framework.web.config.WebProperties properties,
            cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesWorkflowInteractionLog log) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
                new cn.iocoder.yudao.module.mes.framework.web.core.filter.MesWorkflowFailureLogFilter(properties, log));
        registration.setOrder(cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum.API_ACCESS_LOG_FILTER + 1);
        return registration;
    }

    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<cn.iocoder.yudao.module.mes.framework.web.core.filter.EdhrDecisionRequestLogMetadataFilter> edhrDecisionRequestLogMetadataFilter(
            cn.iocoder.yudao.framework.web.config.WebProperties properties,
            org.springframework.beans.factory.ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrReleaseController> releases,
            org.springframework.beans.factory.ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrNonconformanceReviewController> reviews,
            org.springframework.beans.factory.ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.MesFrontlineDeviceAccountController> frontline,
            org.springframework.beans.factory.ObjectProvider<MesProductionLeaderEntryController> productionEntry,
            org.springframework.beans.factory.ObjectProvider<MesReleaseRehearsalController> rehearsal,
            org.springframework.beans.factory.ObjectProvider<MesProWorkOrderController> workOrders) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
                new cn.iocoder.yudao.module.mes.framework.web.core.filter.EdhrDecisionRequestLogMetadataFilter(
                        properties, releases, reviews, frontline, productionEntry, rehearsal, workOrders));
        registration.setOrder(cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum.API_ACCESS_LOG_FILTER - 2);
        return registration;
    }


    /**
     * mes 模块的 API 分组
     */
    @Bean
    public GroupedOpenApi mesGroupedOpenApi() {
        return YudaoSwaggerAutoConfiguration.buildGroupedOpenApi("mes");
    }

}
