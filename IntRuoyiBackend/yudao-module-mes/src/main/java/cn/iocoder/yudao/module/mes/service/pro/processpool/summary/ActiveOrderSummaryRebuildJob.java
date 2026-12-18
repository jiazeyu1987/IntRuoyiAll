package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** On-demand only. No scheduled scan and no bypass of the tenant job scope. */
@Component("mesActiveOrderSummaryRebuildJob")
@RequiredArgsConstructor
public class ActiveOrderSummaryRebuildJob implements JobHandler {
    private final ActiveOrderSummaryWriter writer;

    @Override
    @TenantJob(failOnError = true)
    public String execute(String param) {
        if (param == null || !param.matches("[1-9][0-9]*")) throw new IllegalArgumentException("请指定活跃订单ID");
        long id = Long.parseLong(param);
        writer.rebuild(TenantContextHolder.getRequiredTenantId(), id);
        return "已重建活跃订单汇总：" + id;
    }
}
