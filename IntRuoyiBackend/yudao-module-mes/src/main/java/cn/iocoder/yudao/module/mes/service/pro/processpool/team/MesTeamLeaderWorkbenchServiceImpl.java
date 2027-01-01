package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO.View;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO.Summary;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper.InternalSubmissionRow;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineService;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderRespVO;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED;

@Service
@Validated
public class MesTeamLeaderWorkbenchServiceImpl implements MesTeamLeaderWorkbenchService {
    @jakarta.annotation.Resource private MesInternalReportingSettingService internalReporting;

    @Resource
    private MesTeamLeaderActiveOrderDetailService orderDetailService;

    private final MesTeamLeaderScopeService scopeService;
    private final MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService;
    private final ProcessPoolTimelineService timelineService;

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper eventMapper;

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public void deleteOrphanSubmission(Long leaderUserId, Long eventId) {
        validateLeaderContext(leaderUserId, "PRODUCTION");
        MesProProcessPoolEventDO event = eventMapper.selectByIdForUpdate(eventId);
        if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("生产报工记录不存在");
        }
        if (!listAuthorizedProcessIds(leaderUserId).contains(event.getProcessId())) {
            throw exception(PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED, "工序报工");
        }
        scopeService.assertCanAccessEmployee(leaderUserId, "PRODUCTION", timelineService.getTimelineDetail(eventId).getActualEmployeeUserId());
        if (eventMapper.deleteOrphanSubmission(eventId, event.getTenantId(), leaderUserId) != 1) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "活跃订单中存在对应生产工单，不能删除报工记录");
        }
    }

    @Resource
    private MesActiveOrderHandoffService handoffService;

    @Resource
    private MesPqcReviewBatchRanges reviewBatchRanges;

    @Resource
    private MesProProcessPoolTimelineReadMapper timelineReadMapper;

    @Resource
    private MesSubmissionSignatureIdentityReader submissionSignatureIdentityReader;

    public MesTeamLeaderWorkbenchServiceImpl(MesTeamLeaderScopeService scopeService,
                                             MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService,
                                             ProcessPoolTimelineService timelineService) {
        this.scopeService = scopeService;
        this.routeStartAuthorizationService = routeStartAuthorizationService;
        this.timelineService = timelineService;
    }

    @Override
    public PageResult<ProcessPoolTimelineEventRespVO> getSubmissionPage(Long leaderUserId, String leaderType,
                                                                        MesTeamLeaderSubmissionPageReqVO reqVO) {
        validateLeaderContext(leaderUserId, leaderType);
        if (reqVO == null) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED, "submissionPage");
        }
        if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(leaderType)) {
            boolean history = "HISTORY".equals(reqVO.getPqcFormView());
            Set<Long> reviewEventIds = handoffService.listOwnPqcReviewEventIds(
                    leaderUserId, null, reqVO.getWorkOrderId(), reqVO.getWorkOrderCode(), history);
            if (reviewEventIds.isEmpty()) {
                return PageResult.empty();
            }
            reqVO.setEventIds(reviewEventIds);
            reqVO.setEmployeeUserIds(null);
            reqVO.setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION);
            // 只有明确请求历史时才走只读历史查询，不能省略视图绕过当前复核范围。
            if (!history) {
                reqVO.setPqcFormView("CURRENT");
            }
        } else if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(leaderType)) {
            reqVO.setEventIds(null);
            if (!"HISTORY".equals(reqVO.getAllocationView())) {
                Set<Long> employees = scopeService.listResponsibleEmployeeIds(leaderUserId, leaderType);
                if (employees.isEmpty()) return PageResult.empty();
                reqVO.setEmployeeUserIds(employees);
            }
            Set<Long> processIds = listAuthorizedProcessIds(leaderUserId);
            if (processIds.isEmpty()) {
                return PageResult.empty();
            }
            // Shared report pools use the process identity, as allocation commands do.
            // Publishing a route replaces its routeProcessIds, but not existing report facts.
            reqVO.setProcessIds(processIds);
            reqVO.setRouteProcessIds(null);
            reqVO.setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT);
            reqVO.setRequirePositiveOutputQuantity(Boolean.TRUE);
        }
        var page = timelineService.getTimelinePage(reqVO);
        if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(leaderType)
                && "CURRENT".equals(reqVO.getPqcFormView()) && !page.getList().isEmpty()) {
            reviewBatchRanges.annotate(page.getList());
        }
        return page;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<MesPqcReviewOrderRespVO> getPqcReviewOrderPage(Long leaderUserId, MesPqcReviewOrderPageReqVO reqVO) {
        validateLeaderContext(leaderUserId, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC);
        if (reqVO == null) throw invalidParamException("缺少待审查订单分页参数");
        String code = reqVO.getWorkOrderCode() == null ? null : reqVO.getWorkOrderCode().trim();
        var allowed = handoffService.listOwnPqcReviewEventIds(leaderUserId, null, null, code, false);
        if (allowed.isEmpty()) return PageResult.empty();
        var query = new MesTeamLeaderSubmissionPageReqVO();
        query.setPageNo(reqVO.getPageNo());
        query.setPageSize(reqVO.getPageSize());
        query.setEventIds(allowed);
        query.setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION);
        query.setPqcFormView("CURRENT");
        query.setSubmissionReviewStatus("PENDING");
        query.setWorkOrderCode(code);
        Long total = timelineReadMapper.selectPqcReviewOrderCount(query, null);
        if (total == 0) return PageResult.empty();
        return new PageResult<>(timelineReadMapper.selectPqcReviewOrderPage(query, null), total);
    }

    @Override
    @Transactional(readOnly = true)
    public MesTeamLeaderInternalSubmissionPageRespVO getInternalSubmissionPage(
            Long leaderUserId, MesTeamLeaderInternalSubmissionPageReqVO page) {
        validateLeaderContext(leaderUserId, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION);
        if (!internalReporting.isEnabled()) throw invalidParamException("内部工序报工已关闭");
        if (page.getStartDate() != null && page.getEndDate() != null && page.getStartDate().isAfter(page.getEndDate())) {
            throw invalidParamException("开始日期不能晚于结束日期");
        }
        // 沿用生产报工历史的工序权限，不以当前班组人员名单过滤历史报工人。
        var processIds = listAuthorizedProcessIds(leaderUserId);
        if (processIds.isEmpty()) {
            return new MesTeamLeaderInternalSubmissionPageRespVO(List.of(), List.of(), 0, emptySummary(), List.of());
        }
        var options = page.isIncludeOptions() ? timelineReadMapper.selectInternalSubmissionOptions(processIds) : null;
        if (options != null && options.stream().anyMatch(item -> isBlank(item.getSignerName())
                || isBlank(item.getEmployeeKey()) || isBlank(item.getStepName()))) {
            throw new IllegalStateException("内部报工的签名人或工序信息不完整");
        }
        // 总计和分页使用同一筛选范围，总计不随翻页变化。
        var summary = timelineReadMapper.selectInternalSubmissionStats(null, processIds, page, View.DETAIL).get(0);
        if (summary.getReportCount() == 0) {
            return new MesTeamLeaderInternalSubmissionPageRespVO(List.of(), List.of(), 0, emptySummary(), options);
        }
        if (summary.getOutputQuantity() == null || summary.getLossQuantity() == null) {
            throw new IllegalStateException("内部报工数量不完整");
        }
        if (page.getView() != View.DETAIL) {
            var groupPage = new Page<Summary>(page.getPageNo(), page.getPageSize());
            var groups = timelineReadMapper.selectInternalSubmissionStats(groupPage, processIds, page, page.getView());
            return new MesTeamLeaderInternalSubmissionPageRespVO(List.of(), groups, groupPage.getTotal(), summary, options);
        }
        var result = timelineReadMapper.selectInternalSubmissionPage(
                new Page<InternalSubmissionRow>(page.getPageNo(), page.getPageSize(), false), processIds, page);
        var list = result.getRecords().stream().map(event -> {
            if (event.getActiveOrderId() == null || isBlank(event.getWorkOrderCode()) || isBlank(event.getProcessName())) {
                throw new IllegalStateException("内部报工缺少原订单或工序信息，事件 " + event.getId());
            }
            var signature = submissionSignatureIdentityReader.readInternalSource(event, event.getActiveOrderId());
            return new MesTeamLeaderInternalSubmissionRespVO(event.getWorkOrderCode(), event.getBatchCode(),
                    event.getProcessName(), MesTeamLeaderActiveOrderDetail.InternalSubmission.from(event, signature));
        }).toList();
        return new MesTeamLeaderInternalSubmissionPageRespVO(list, List.of(), summary.getReportCount(), summary, options);
    }

    private static Summary emptySummary() {
        var summary = new Summary();
        summary.setOutputQuantity(BigDecimal.ZERO);
        summary.setLossQuantity(BigDecimal.ZERO);
        return summary;
    }

    private Set<Long> listAuthorizedProcessIds(Long leaderUserId) {
        return routeStartAuthorizationService.listAuthorizedRouteProcesses(leaderUserId)
                    .stream()
                    .map(MesProRouteProcessDO::getProcessId)
                    .filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet());
    }

    @Override
    public ProcessPoolTimelineDetailRespVO getSubmissionDetail(Long leaderUserId, String leaderType, Long eventId) {
        validateLeaderContext(leaderUserId, leaderType);
        if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(leaderType)
                && !handoffService.listOwnPqcReviewEventIds(leaderUserId, eventId, null).contains(eventId)) {
            throw exception(PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED, "PQC复核事件");
        }
        ProcessPoolTimelineDetailRespVO detail = timelineService.getTimelineDetail(eventId);
        if (MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(leaderType)) {
            if (!listAuthorizedProcessIds(leaderUserId).contains(detail.getProcessId())) {
                throw exception(PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED, "工序报工");
            }
        } else if (!MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC.equals(leaderType)) {
            scopeService.assertCanAccessEmployee(leaderUserId, leaderType, detail.getActualEmployeeUserId());
        }
        return detail;
    }

    @Override
    @Transactional(readOnly = true)
    public ProcessPoolTimelineDetailRespVO getPqcProcessDetail(Long leaderUserId, Long eventId, boolean history) {
        var detail = getSubmissionDetail(leaderUserId, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, eventId);
        if (detail.getWorkOrderId() == null || detail.getActiveOrderId() == null) {
            throw invalidParamException("检验提交缺少生产订单或活跃订单，无法查看工序详情");
        }
        var allowed = handoffService.listOwnPqcReviewEventIds(leaderUserId, null, detail.getWorkOrderId(), null, history);
        if (!allowed.contains(eventId)) {
            throw exception(PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED, "PQC工序详情");
        }
        var submissions = timelineReadMapper.selectPqcProcessSubmissions(
                eventId, detail.getActiveOrderId(), allowed, history);
        if (submissions.stream().noneMatch(row -> eventId.equals(row.getId()))) {
            throw invalidParamException("检验工序或复核状态已变化，请刷新列表后重试");
        }
        if (!history && !isBlank(detail.getPqcSubmissionGroupId())) {
            // One signature may cover several inspection processes. Match every signed snapshot
            // against the rows the reviewer can actually read in this order and cycle.
            var members = timelineReadMapper.selectPqcSubmissionGroupPayloadsByGroupIds(
                    java.util.List.of(detail.getPqcSubmissionGroupId().trim()), true);
            var visible = submissions.stream().collect(java.util.stream.Collectors.toMap(
                    ProcessPoolTimelineDetailRespVO.PqcProcessSubmission::getId, row -> row));
            if (members.stream().noneMatch(member -> eventId.equals(member.getId()))
                    || members.stream().anyMatch(member -> !visible.containsKey(member.getId())
                        || !java.util.Objects.equals(member.getOriginalPayloadJson(),
                                visible.get(member.getId()).getOriginalPayloadJson()))) {
                throw invalidParamException("签名组内存在未展示或已变更的检验记录，请刷新后复核");
            }
            detail.setExpectedReviews(members.stream().map(MesSubmissionReviewExpectedContext::fromDisplayedEvent).toList());
            detail.setGroupedEventIds(members.stream().map(member -> member.getId()).toList());
        }
        return detail.setPqcProcessSubmissions(submissions)
                .setPqcOrderContext(orderDetailService.getPqcOrderContext(detail.getActiveOrderId(), detail.getWorkOrderId()));
    }

    private static void validateLeaderContext(Long leaderUserId, String leaderType) {
        if (leaderUserId == null || isBlank(leaderType)) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED, "leaderUserId/leaderType");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
