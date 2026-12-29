package cn.iocoder.yudao.framework.tracer.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import cn.iocoder.yudao.framework.common.release.ReleaseGate;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;

/** Read-only evidence for the release executor; no startup dependency on release metadata. */
@AutoConfiguration
public class ReleaseRuntimeAutoConfiguration {
    @Bean
    @ConditionalOnProperty(name = "intruoyi.release.checkpoint-target", havingValue = "test58")
    public static CheckpointGate checkpointGate(Environment environment) {
        if (!environment.getProperty("intruoyi.release.maintenance", Boolean.class, false)) {
            throw new IllegalStateException("TEST checkpoint requires controlled startup");
        }
        return new CheckpointGate();
    }

    @Bean
    @ConditionalOnProperty(name = "intruoyi.release.checkpoint-target", havingValue = "test58")
    public FilterRegistrationBean<Filter> checkpointRequests(CheckpointGate gate) {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>();
        registration.setName("testCheckpointRequests");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setFilter((req, resp, chain) -> {
            String method = ((HttpServletRequest) req).getMethod();
            if (method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS")) {
                chain.doFilter(req, resp);
            } else {
                try (var scope = gate.enter()) {
                    chain.doFilter(req, resp);
                }
            }
        });
        return registration;
    }

    @Bean
    public static ReleaseGate releaseGate(Environment environment) {
        return new ReleaseGate(environment.getProperty("intruoyi.release.maintenance", Boolean.class, false));
    }

    @Bean
    public static BeanPostProcessor releaseConsumerStartupFence(ReleaseGate gate, Environment environment) {
        boolean maintenance = environment.getProperty("intruoyi.release.maintenance", Boolean.class, false);
        return new BeanPostProcessor() {
            @Override public Object postProcessBeforeInitialization(Object bean, String name) {
                if (!maintenance) return bean;
                boolean consumer = ReleaseActivationController.CONSUMER_TYPES.stream().anyMatch(type ->
                        ClassUtils.isPresent(type, bean.getClass().getClassLoader())
                                && ClassUtils.isAssignableValue(ClassUtils.resolveClassName(type, bean.getClass().getClassLoader()), bean));
                if (!consumer) return bean;
                ProxyFactory proxy = new ProxyFactory(bean);
                proxy.setProxyTargetClass(true);
                proxy.addAdvice((org.aopalliance.intercept.MethodInterceptor) call -> {
                    if ("isAutoStartup".equals(call.getMethod().getName())) return false;
                    if ("start".equals(call.getMethod().getName()) && call.getArguments().length == 0 && !gate.allowsWriters()) return null;
                    return call.proceed();
                });
                return proxy.getProxy();
            }
        };
    }

    @Bean
    public ReleaseActivationController releaseActivationController(ConfigurableApplicationContext context, ReleaseGate gate) {
        return new ReleaseActivationController(context, gate);
    }

    @Bean
    public ReleaseRuntimeEndpoint releaseRuntimeEndpoint(ConfigurableApplicationContext context, ReleaseActivationController controller) {
        return new ReleaseRuntimeEndpoint(context, controller);
    }
}
