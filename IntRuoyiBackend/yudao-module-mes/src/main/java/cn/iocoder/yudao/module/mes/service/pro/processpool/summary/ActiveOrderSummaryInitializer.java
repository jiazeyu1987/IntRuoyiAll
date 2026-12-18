package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** The migration queues historical keys once. Ordinary restarts do not recalculate healthy orders. */
@Component
@RequiredArgsConstructor
@Slf4j
public class ActiveOrderSummaryInitializer implements ApplicationRunner {
    private final ActiveOrderSummaryWriter writer;

    @Override
    public void run(ApplicationArguments args) {
        int count;
        while ((count = writer.initializeBatch()) > 0) {
            log.info("已同步活跃订单汇总，处理订单数：{}", count);
        }
    }
}
