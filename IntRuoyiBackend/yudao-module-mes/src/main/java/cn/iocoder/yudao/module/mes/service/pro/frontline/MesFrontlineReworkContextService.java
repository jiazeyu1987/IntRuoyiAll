package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Enrich only the orders already authorized by the frontline candidate query. */
@Service
public class MesFrontlineReworkContextService {
    @Resource private MesProcessPoolActiveOrderMapper orders;
    @Resource private MesProEdhrNonconformanceReviewMapper reviews;

    public void enrich(List<MesFrontlineActiveOrderRespVO> candidates) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (candidates.isEmpty()) return;

        Set<Long> activeOrderIds = new HashSet<>();
        for (var candidate : candidates) activeOrderIds.add(candidate.getActiveOrderId());
        Map<Long, cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO>
                activeOrdersById = new HashMap<>();
        for (var order : orders.selectByIds(activeOrderIds)) activeOrdersById.put(order.getId(), order);

        Set<Long> reviewIds = new HashSet<>();
        for (var candidate : candidates) {
            var order = activeOrdersById.get(candidate.getActiveOrderId());
            if (order != null && order.getReworkReviewId() != null) reviewIds.add(order.getReworkReviewId());
        }
        Map<Long, cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO>
                reviewsById = new HashMap<>();
        if (!reviewIds.isEmpty()) {
            for (var review : reviews.selectBatchIds(reviewIds)) reviewsById.put(review.getId(), review);
        }

        for (var candidate : candidates) {
            var order = activeOrdersById.get(candidate.getActiveOrderId());
            if (order == null || !Objects.equals(tenant, order.getTenantId())
                    || !Objects.equals(order.getWorkOrderId(), candidate.getWorkOrderId())) {
                throw new IllegalStateException("活跃订单上下文已变化，请刷新");
            }
            if (order.getReworkReviewId() == null) continue;
            var review = reviewsById.get(order.getReworkReviewId());
            if (review == null || !Objects.equals(tenant, review.getTenantId())
                    || !Objects.equals(review.getActiveOrderId(), order.getReworkSourceActiveOrderId())
                    || !Objects.equals(review.getWorkOrderId(), order.getWorkOrderId())
                    || !"closed".equals(review.getReviewStatus()) || !"rework".equals(review.getDisposition())) {
                throw new IllegalStateException("返工周期缺少一致的正式NCR处置记录");
            }
            candidate.setReworkReviewId(review.getId());
            candidate.setReworkReviewCode(review.getReviewCode());
            candidate.setReworkSourceActiveOrderId(order.getReworkSourceActiveOrderId());
        }
    }
}
