package cn.iocoder.yudao.module.dcc.service.file;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class DccSignatureQueryStartupTest {
    @Test
    void signatureDetailLookupResolvesTheFinishedQueryProxyAfterRefresh() throws Exception {
        // Query -> training -> lifecycle -> signatures are real services. Only their side dependencies are doubles.
        var services = List.of(DccControlledFileQueryServiceImpl.class, DccOfflineTrainingRecordService.class,
                DccControlledFileLifecycleService.class, DccElectronicSignatureManagementServiceImpl.class);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getDefaultListableBeanFactory().setAllowCircularReferences(false);
            context.registerBean(MethodValidationPostProcessor.class);
            for (var service : services) {
                context.register(service);
                for (var field : service.getDeclaredFields()) {
                    var type = field.getType();
                    if (field.isAnnotationPresent(Resource.class) && type != ApplicationEventPublisher.class
                            && services.stream().noneMatch(type::isAssignableFrom)
                            && !context.getBeanFactory().containsSingleton(type.getName())) {
                        context.getBeanFactory().registerSingleton(type.getName(), mock(type));
                    }
                }
            }
            context.refresh();
            var query = context.getBean(DccControlledFileQueryService.class);
            var signatures = context.getBean(DccElectronicSignatureManagementService.class);
            assertTrue(AopUtils.isAopProxy(query));
            assertTrue(AopUtils.isAopProxy(signatures));
            DccElectronicSignatureManagementServiceImpl target = AopTestUtils.getUltimateTargetObject(signatures);
            var lookup = (Advised) ReflectionTestUtils.getField(target, "controlledFileQueryService");
            assertSame(query, lookup.getTargetSource().getTarget());
        }
    }
}
