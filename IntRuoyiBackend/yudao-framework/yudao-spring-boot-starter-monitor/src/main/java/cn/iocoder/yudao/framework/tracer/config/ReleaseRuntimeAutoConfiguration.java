package cn.iocoder.yudao.framework.tracer.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import cn.iocoder.yudao.framework.common.release.ReleaseGate;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;

/** Read-only evidence for the release executor; no startup dependency on release metadata. */
@AutoConfiguration
public class ReleaseRuntimeAutoConfiguration {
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
