package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseCompletionSources;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceFormalSourceResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPendingLossFacts;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/** 审核和历史追溯只读本批次绑定的完工回执，不读取当前订单的最新一轮。 */
@Service
@RequiredArgsConstructor
public class MesReleaseOrderExceptionReader {
    public static final class MissingBatchOrigin extends IllegalStateException {
        private MissingBatchOrigin() {
            super("放行详情缺少活跃订单批次来源");
        }
    }

    private final MesProEdhrBatchExecutionOriginMapper origins;
    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort receipts;

    public List<MesOrderException> read(Long batchId, Long activeOrderId, Long workOrderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var rows = origins.selectListByBatchExecutionId(batchId);
        if (rows.isEmpty()) throw new MissingBatchOrigin();
        if (rows.size() != 1 || activeOrderId == null || workOrderId == null) {
            throw new IllegalStateException("放行详情缺少唯一活跃订单批次来源");
        }
        var origin = rows.get(0);
        if (!MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(origin.getEntryType())
                || !tenantId.equals(origin.getTenantId()) || !Objects.equals(batchId, origin.getBatchExecutionId())
                || !activeOrderId.equals(origin.getActiveOrderId()) || !workOrderId.equals(origin.getWorkOrderId())
                || origin.getCompletionBackfillReceiptId() == null || origin.getCompletionBackfillReceiptHash() == null) {
            throw new IllegalStateException("放行详情与批次完工来源不一致");
        }
        var receipt = receipts.getByReceiptId(origin.getCompletionBackfillReceiptId(), tenantId);
        if (receipt == null || !tenantId.equals(receipt.getTenantId())
                || !activeOrderId.equals(receipt.getActiveOrderId()) || !workOrderId.equals(receipt.getWorkOrderId())
                || !origin.getCompletionBackfillReceiptId().equals(receipt.getReceiptId())
                || !origin.getCompletionBackfillReceiptHash().equals(receipt.getReceiptHash())) {
            throw new IllegalStateException("放行详情与已核验完工回执不一致");
        }
        var issues = MesOrderException.fromSnapshot(receipt.getFormalSourceSnapshotJson());
        if (MesPendingLossFacts.PENDING.equals(receipt.getLossReportStatus())
                || issues.stream().anyMatch(issue -> MesPendingLossFacts.NOT_FORMED.equals(issue.code()))) {
            if (origin.getHasActualLoss() != null || !MesReleaseCompletionSources.read(receipt).pendingLoss()) {
                throw new IllegalStateException("批次来源与待核实损耗回执不一致");
            }
        }
        return issues;
    }
}
