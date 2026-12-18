package cn.iocoder.yudao.module.erp.framework.web.config;

import cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum;
import cn.iocoder.yudao.framework.swagger.config.YudaoSwaggerAutoConfiguration;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.erp.controller.admin.tenantcopy.TenantCloneController;
import cn.iocoder.yudao.module.erp.framework.web.TenantCloneRequestLogMetadataFilter;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * erp 模块的 web 组件的 Configuration
 *
 * @author 瑛泰源码
 */
@Configuration(proxyBeanMethods = false)
public class ErpWebConfiguration {

    @Bean
    public FilterRegistrationBean<TenantCloneRequestLogMetadataFilter> tenantCloneRequestLogMetadataFilter(
            WebProperties properties, ObjectProvider<TenantCloneController> controller) {
        var registration = new FilterRegistrationBean<>(new TenantCloneRequestLogMetadataFilter(properties, controller));
        registration.setOrder(WebFilterOrderEnum.API_ACCESS_LOG_FILTER - 2);
        return registration;
    }

    /**
     * erp 模块的 API 分组
     */
    @Bean
    public GroupedOpenApi erpGroupedOpenApi() {
        return YudaoSwaggerAutoConfiguration.buildGroupedOpenApi("erp");
    }

}
