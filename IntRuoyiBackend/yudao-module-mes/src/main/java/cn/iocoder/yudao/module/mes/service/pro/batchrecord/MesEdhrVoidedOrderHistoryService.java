package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MesEdhrVoidedOrderHistoryService {
    private final MesEdhrVoidedOrderHistoryMapper mapper;
    private final MesProEdhrBatchExecutionVisibilityService visibility;
    private final MesProEdhrTraceSearchScopeService traceScope;

    public PageResult<EdhrBatchHistoryRowRespVO> getPage(EdhrBatchExecutionPageReqVO request) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        var query = buildQuery(request, actor, visibility.hasOverviewPermission(actor));
        MesProEdhrTraceSearchSql.applyActiveOrder(query, request, traceScope.prepare(request));
        long total = mapper.count(tenant, query);
        if (total == 0) return new PageResult<>(List.of(), 0L);
        int limit = PageParam.PAGE_SIZE_NONE.equals(request.getPageSize()) ? Math.toIntExact(total) : request.getPageSize();
        long offset = PageParam.PAGE_SIZE_NONE.equals(request.getPageSize()) ? 0 : (long) (request.getPageNo() - 1) * limit;
        var rows = mapper.page(tenant, query, offset, limit);
        for (var row : rows) {
            if (row.getActiveOrderId() == null || row.getStartedAt() == null || StrUtil.isBlank(row.getRecordCode()))
                throw new IllegalStateException("已作废订单的正式来源或加入时间缺失：" + row.getId());
        }
        return new PageResult<>(rows, total);
    }

    static LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> buildQuery(
            EdhrBatchExecutionPageReqVO request, Long actor, boolean overview) {
        var query = new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>();
        if (!overview) {
            if (actor == null) throw new IllegalStateException("历史追溯登录身份缺失");
            query.apply("(ao.leader_user_id={0} OR r.qa_reviewer_user_id={0} OR r.qa_user_id={0})", actor);
        }
        if (StrUtil.isNotBlank(request.getWorkOrderCode())) query.apply("r.work_order_code LIKE {0}", "%" + request.getWorkOrderCode().trim() + "%");
        if (StrUtil.isNotBlank(request.getBatchCode())) query.apply("r.batch_code LIKE {0}", "%" + request.getBatchCode().trim() + "%");
        if (StrUtil.isNotBlank(request.getProductName())) query.apply("i.name LIKE {0}", "%" + request.getProductName().trim() + "%");
        if (StrUtil.isNotBlank(request.getMaterialSpecification())) query.apply("LOCATE({0},w.material_specification)>0", request.getMaterialSpecification().trim());
        if (request.getOrderQuantity() != null) query.apply("w.quantity={0}", request.getOrderQuantity());
        if (StrUtil.isNotBlank(request.getExactBatchCode())) query.apply("r.batch_code={0}", request.getExactBatchCode().trim());
        var joined = request.getJoinedDateRange();
        if (joined != null) {
            query.apply("ao.joined_at >= {0} AND ao.joined_at < {1}",
                    joined[0].atStartOfDay(), joined[1].plusDays(1).atStartOfDay());
        }
        // These orders were voided before release; a release-time condition cannot match them.
        if (Boolean.TRUE.equals(request.getReleasedOnly()) || request.getReleaseApprovedTime() != null && request.getReleaseApprovedTime().length > 0)
            query.apply("1=0");
        return query;
    }
}
