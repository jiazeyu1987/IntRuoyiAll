package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Scheduler reconciles original Spug request/job identities; it never resubmits unknown writes. */
@Component
public class SpugTestReleaseRecoveryScheduler {
    private final SpugTestReleaseCoordinator coordinator;

    public SpugTestReleaseRecoveryScheduler(SpugTestReleaseCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    @Scheduled(initialDelay = 60_000L, fixedDelay = 30_000L)
    public void reconcile() {
        coordinator.reconcileActive();
    }
}
