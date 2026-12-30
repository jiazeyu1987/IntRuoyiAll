package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MesReportAllocationReleaseStateService {

    private static final String RELEASED = "RELEASED";

    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProEdhrReleaseTransactionMapper transactionMapper;

    public MesReportAllocationReleaseStateService(
            MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper,
            MesProEdhrReleaseTransactionMapper transactionMapper) {
        this.applicationMapper = applicationMapper;
        this.transactionMapper = transactionMapper;
    }

    public Set<Long> findReleasedActiveOrderIds(Collection<Long> activeOrderIds) {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                applicationMapper.selectListByActiveOrderIds(activeOrderIds);
        return resolveReleasedActiveOrderIds(applications, false);
    }

    public Set<Long> findReleasedActiveOrderIdsForUpdate(Collection<Long> activeOrderIds) {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                applicationMapper.selectListByActiveOrderIdsForUpdate(activeOrderIds);
        return resolveReleasedActiveOrderIds(applications, true);
    }

    public boolean isReleaseApplicationLockedForUpdate(Long activeOrderId) {
        if (activeOrderId == null) {
            return false;
        }
        return !findReleaseApplicationLockedActiveOrderIdsForUpdate(List.of(activeOrderId)).isEmpty();
    }

    public Set<Long> findReleaseApplicationLockedActiveOrderIdsForUpdate(Collection<Long> activeOrderIds) {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                applicationMapper.selectListByActiveOrderIdsForUpdate(activeOrderIds);
        return resolveReleaseApplicationLockedActiveOrderIds(applications);
    }

    public Set<Long> findReleaseApplicationLockedActiveOrderIds(Collection<Long> activeOrderIds) {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                applicationMapper.selectListByActiveOrderIds(activeOrderIds);
        return resolveReleaseApplicationLockedActiveOrderIds(applications);
    }

    private Set<Long> resolveReleasedActiveOrderIds(
            List<MesProcessPoolActiveOrderReleaseApplicationDO> applications, boolean forUpdate) {
        if (applications == null || applications.isEmpty()) {
            return Set.of();
        }
        List<Long> transactionIds = applications.stream()
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getReleaseTransactionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (transactionIds.isEmpty()) {
            return Set.of();
        }
        List<MesProEdhrReleaseTransactionDO> transactions = forUpdate
                ? transactionMapper.selectListByIdsForUpdate(transactionIds)
                : transactionMapper.selectListByIds(transactionIds);
        Map<Long, MesProEdhrReleaseTransactionDO> byId = transactions.stream()
                .collect(Collectors.toMap(MesProEdhrReleaseTransactionDO::getId, Function.identity(), (a, b) -> a,
                        HashMap::new));
        Set<Long> released = new HashSet<>();
        for (MesProcessPoolActiveOrderReleaseApplicationDO application : applications) {
            MesProEdhrReleaseTransactionDO transaction = byId.get(application.getReleaseTransactionId());
            if (transaction != null && RELEASED.equals(transaction.getReleaseStatus())) {
                released.add(application.getActiveOrderId());
            }
        }
        return Set.copyOf(released);
    }

    private Set<Long> resolveReleaseApplicationLockedActiveOrderIds(
            List<MesProcessPoolActiveOrderReleaseApplicationDO> applications) {
        if (applications == null || applications.isEmpty()) {
            return Set.of();
        }
        // 撤销生产放行会重开同一批次。只有重开链最后已撤销完工，历史签批才不再锁住补检。
        Map<String, MesProcessPoolActiveOrderReleaseApplicationDO> revoked = new HashMap<>();
        for (var app : applications) {
            if (MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(app.getApplicationStatus()) && app.getId() != null) {
                revoked.put("PQC_REOPEN:" + app.getId(), app);
            }
        }
        Set<Long> retired = new HashSet<>();
        for (var app : applications) {
            if (!MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN.equals(app.getApplicationStatus())
                    || app.getBatchExecutionId() == null || app.getSourceSnapshotHash() == null) {
                continue;
            }
            var previous = revoked.get(app.getRequestIdempotencyKey());
            while (previous != null && Objects.equals(app.getTenantId(), previous.getTenantId())
                    && Objects.equals(app.getActiveOrderId(), previous.getActiveOrderId())
                    && app.getBatchExecutionId().equals(previous.getBatchExecutionId())
                    && app.getSourceSnapshotHash().equals(previous.getSourceSnapshotHash())
                    && retired.add(previous.getId())) {
                previous = revoked.get(previous.getRequestIdempotencyKey());
            }
        }
        return applications.stream()
                .filter(app -> !MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN.equals(app.getApplicationStatus())
                        && !retired.contains(app.getId()))
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getActiveOrderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
    }
}
