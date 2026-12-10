package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.Category.FIELD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProEdhrFormalReverseTraceAdapterProxyTest {

    @Test
    void springClassProxyCanWrapTheFormalSourceBean() {
        var adapter = new MesProEdhrFormalReverseTraceAdapter(FIELD,
                null, null, null, null, null, null, null, null, null, null, null, null);
        var factory = new ProxyFactory(adapter);
        factory.setProxyTargetClass(true);
        factory.addAdvice((MethodInterceptor) invocation -> invocation.proceed());

        var proxy = (MesProEdhrReverseTraceSourceAdapter) factory.getProxy();

        assertTrue(AopUtils.isCglibProxy(proxy));
        assertEquals(FIELD, proxy.category());
    }
}
