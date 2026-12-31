package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 报工提交后独立投递，不让通知故障改变已提交报工的响应。 */
@Service
@Slf4j
public class MesPqcProjectNotificationAfterCommit {
    private final MesPqcProjectNotificationService notifications;
    private final TransactionTemplate deliveryTransaction;

    public MesPqcProjectNotificationAfterCommit(MesPqcProjectNotificationService notifications,
                                                 PlatformTransactionManager transactionManager) {
        this.notifications = notifications;
        deliveryTransaction = new TransactionTemplate(transactionManager);
        deliveryTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void schedule(Long activeOrderId, Long eventId) {
        Long tenantId = TenantContextHolder.getTenantId();
        try {
            if (tenantId == null || !TransactionSynchronizationManager.isActualTransactionActive()
                    || !TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalStateException("PQC 报工通知必须登记到带租户的正式报工事务");
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        // 必须开启新事务。afterCommit 时旧事务资源仍可能绑定在当前线程。
                        // 按提交后的订单和待检状态重新核对，租户不依赖回调时的线程值。
                        TenantUtils.execute(tenantId, () -> deliveryTransaction.executeWithoutResult(status ->
                                notifications.notifyFirstReport(activeOrderId, eventId)));
                    } catch (RuntimeException failure) {
                        log.error("PQC 项目通知投递失败，报工已提交，tenantId={}, activeOrderId={}, eventId={}",
                                tenantId, activeOrderId, eventId, failure);
                    }
                }
            });
        } catch (RuntimeException failure) {
            log.error("PQC 项目通知登记失败，未发送通知，tenantId={}, activeOrderId={}, eventId={}",
                    tenantId, activeOrderId, eventId, failure);
        }
    }
}
