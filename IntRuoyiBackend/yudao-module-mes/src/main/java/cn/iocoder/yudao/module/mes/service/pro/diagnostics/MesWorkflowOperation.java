package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Explicit business boundary; never applies to unrelated queries or services. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface MesWorkflowOperation {
    String value();
}
