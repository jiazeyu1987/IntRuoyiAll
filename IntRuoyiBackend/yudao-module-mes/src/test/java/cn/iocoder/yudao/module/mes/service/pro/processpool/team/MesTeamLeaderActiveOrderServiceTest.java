package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationProductBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionMemberDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionDiffMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolQuantityFragmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProcessPoolReviewCopyFieldMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProcessPoolReviewCopyMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderVoidedActiveOrderPageReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationAdjustmentAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationStateMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productissue.MesWmProductIssueMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationProductBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMemberMapper;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED;

@ExtendWith(MockitoExtension.class)
public class MesTeamLeaderActiveOrderServiceTest {

    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesKingdeeProductionMaterialListMapper simulationMaterialListMapper;
    @Mock
    private MesMdItemMapper itemMapper;
    @Mock
    private MesProcessPoolTeamMaintenanceAuditMapper auditMapper;
    @Mock
    private MesProScheduleOrderMapper scheduleOrderMapper;
    @Mock
    private MesProScheduleOrderProcessMapper scheduleOrderProcessMapper;
    @Mock
    private MesProRouteProductMapper routeProductMapper;
    @Mock
    private MesProRouteMapper routeMapper;
    @Mock
    private MesProRouteVersionMapper routeVersionMapper;
    @Mock
    private MesRouteDccProjectBindingMapper routeDccProjectBindingMapper;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper;
    @Mock
    private MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    @Mock
    private MesProcessPoolReportAllocationMapper reportAllocationMapper;
    @Mock
    private MesProcessPoolReportAllocationStateMapper reportAllocationStateMapper;
    @Mock
    private MesProcessPoolReportAllocationAdjustmentAuditMapper reportAllocationAdjustmentAuditMapper;
    @Mock
    private MesProcessPoolOrderProcessCompletionMapper orderProcessCompletionMapper;
    @Mock
    private MesProcessPoolActiveOrderCompletionReceiptMapper completionReceiptMapper;
    @Mock
    private MesProcessPoolActiveOrderCompletionBackfillMapper completionBackfillMapper;
    @Mock
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @Mock
    private MesProFeedbackMapper feedbackMapper;
    @Mock
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock
    private MesProcessPoolSubmissionReviewMapper submissionReviewMapper;
    @Mock
    private MesProcessPoolReviewCopyFieldMapper reviewCopyFieldMapper;
    @Mock
    private MesProcessPoolReviewCopyMapper reviewCopyMapper;
    @Mock
    private MesProProcessPoolEventRevisionDiffMapper eventRevisionDiffMapper;
    @Mock
    private MesProProcessPoolEventRevisionMapper eventRevisionMapper;
    @Mock
    private MesProProcessPoolQuantityFragmentMapper quantityFragmentMapper;
    @Mock
    private MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper;
    @Mock
    private MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    @Mock
    private MesQaInspectionRegulationMapper inspectionRegulationMapper;
    @Mock
    private MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper;
    @Mock
    private MesQaInspectionRegulationProcessMapper inspectionRegulationProcessMapper;
    @Mock
    private MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper;
    @Mock
    private MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper;
    @Mock
    private MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock
    private MesWorkOrderAbnormalStateService abnormalStateService;
    @Mock
    private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Mock
    private DccProjectCodeMapper dccProjectCodeMapper;
    @Mock
    private MesReportAllocationOrderChangeService reportAllocationOrderChangeService;
    @Mock
    private ErpKingdeeProductionPickListMapper pickListMapper;
    @Mock
    private ErpKingdeeProductionPickListItemMapper pickListItemMapper;
    @Mock
    private MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock
    private MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper;
    @Mock
    private MesProWorkOrderBomMapper workOrderBomMapper;
    @Mock
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Mock
    private MesWmProductIssueMapper productIssueMapper;
    @Mock
    private MesProcessPoolWorkOrderAbnormalMapper workOrderAbnormalMapper;
    @Mock
    private MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService;
    @Mock
    private GxpAuditService gxpAuditService;
    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;
    @Mock
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderDataCleanupMapper dataCleanupMapper;
    private MesTeamLeaderActiveOrderService service;
    @Mock private MesLocalTestRunSourceGuard localTestRunSourceGuard;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @BeforeEach
    void setUp() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
            new org.apache.ibatis.builder.MapperBuilderAssistant(new org.apache.ibatis.session.Configuration(), "packaging-active-order-test"),
            MesProcessPoolActiveOrderDO.class);
        lenient().when(activeOrderMapper.update(org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.conditions.Wrapper<MesProcessPoolActiveOrderDO>>any())).thenReturn(1);
        lenient().when(routeProductMapper.lockAdmissionVersion(any(), any(), any(), any())).thenAnswer(call -> call.getArgument(3));
        lenient().when(routeProductMapper.selectPendingMigrationReplanIds(any(), anyBoolean())).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(routeMapper.selectByIdForUpdate(org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(call -> routeMapper.selectById((Long) call.getArgument(0)));
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        service = new MesTeamLeaderActiveOrderServiceImpl(activeOrderMapper, workOrderService, workOrderMapper,
                itemMapper, auditMapper, scheduleOrderMapper, scheduleOrderProcessMapper, routeProductMapper, routeMapper,
                routeVersionMapper, routeDccProjectBindingMapper, processSnapshotMapper, parameterRuleMapper,
                processDeviceMapper,
                reportAllocationMapper, reportAllocationStateMapper, reportAllocationAdjustmentAuditMapper,
                orderProcessCompletionMapper, processPoolEventMapper, feedbackMapper, pqcRecordMapper,
                submissionReviewMapper,
                reviewCopyFieldMapper, reviewCopyMapper, eventRevisionDiffMapper, eventRevisionMapper,
                quantityFragmentMapper, pqcAggregateDetailMapper, pqcPieceDetailMapper,
                inspectionRegulationMapper, inspectionRegulationVersionMapper, inspectionRegulationProcessMapper,
                inspectionRegulationItemMapper, commonRegulationProductBindingMapper,
                commonRegulationSetVersionMemberMapper,
                pqcInspectionTaskMapper, abnormalStateService,
                releaseApplicationMapper, dccProjectCodeMapper, reportAllocationOrderChangeService,
                pickListBindingMapper, pickListBindingItemMapper,
                workOrderBomMapper, batchExecutionMapper, productIssueMapper, workOrderAbnormalMapper,
                routeStartAuthorizationService, nonconformanceReviewService);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(service, "ncrResponsibilityReader",
                org.mockito.Mockito.mock(MesActiveOrderNcrResponsibilityReader.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pqcCoverageService", pqcCoverageService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "concessionProgressResolver",
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver(
                        org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper.class)));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "dataCleanupMapper", dataCleanupMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "localTestRunSourceGuard", localTestRunSourceGuard);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "simulationMaterialListMapper", simulationMaterialListMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "completionReceiptMapper", completionReceiptMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "completionBackfillMapper", completionBackfillMapper);
        lenient().when(completionReceiptMapper.selectByActiveOrderIdForUpdate(anyLong())).thenReturn(null);
        lenient().when(completionBackfillMapper.selectListByActiveOrderIdForUpdate(anyLong()))
                .thenReturn(List.of());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", handoffService);
        lenient().when(routeStartAuthorizationService.listResponsibleRoutes(3001L)).thenReturn(List.of(
                MesProRouteDO.builder().id(448L).build()));
        lenient().when(routeProductMapper.selectListByRouteIds(List.of(448L))).thenReturn(List.of(
                MesProRouteProductDO.builder().routeId(448L).itemId(1001L).build()));
        lenient().when(itemMapper.selectListByCodeOrNameInIds(any(), eq(List.of(1001L)))).thenReturn(List.of());
        lenient().when(itemMapper.selectById(anyLong())).thenAnswer(invocation -> MesMdItemDO.builder()
                .id(invocation.getArgument(0, Long.class))
                .productMasterId(11L)
                .build());
        lenient().when(pickListMapper.selectById(9001L)).thenReturn(ErpKingdeeProductionPickListDO.builder()
                .id(9001L).sourceFormId("PRD_PickMtrl").sourceFid("9001").sourceBillNo("PICK-9001")
                .documentStatus("C").build());
        lenient().when(pickListItemMapper.selectListByPickListIds(List.of(9001L))).thenReturn(List.of(
                ErpKingdeeProductionPickListItemDO.builder().id(9101L).productionPickListId(9001L)
                        .sourceEntryId("10").sourceLineKey("9001:10").materialNumber("MAT-001")
                        .materialName("手柄").unitName("个").actualQuantity(new BigDecimal("5"))
                        .requestedQuantity(new BigDecimal("6")).productionOrderNo("WO-9001")
                        .build()));
        lenient().when(pickListBindingMapper.selectByIdempotencyKey(anyString())).thenReturn(null);
        lenient().when(pickListBindingMapper.selectByActiveOrderId(anyLong())).thenAnswer(invocation ->
                MesProcessPoolActiveOrderPickListBindingDO.builder().id(8801L)
                        .activeOrderId(invocation.getArgument(0, Long.class)).workOrderId(9001L)
                        .pickListId(9001L).sourceSnapshotHash(defaultPickListSnapshotHash())
                        .bindingStatus("BOUND").bindingVersion(1).build());
        lenient().when(pickListBindingMapper.insert(any(MesProcessPoolActiveOrderPickListBindingDO.class)))
                .thenAnswer(invocation -> {
                    invocation.getArgument(0, MesProcessPoolActiveOrderPickListBindingDO.class).setId(8801L);
                    return 1;
                });
        lenient().when(pickListBindingItemMapper.insert(any(MesProcessPoolActiveOrderPickListBindingItemDO.class)))
                .thenReturn(1);
        lenient().when(inspectionRegulationMapper.selectListByDccProjectCodeIds(any()))
                .thenReturn(List.of(publishedRegulation(9902L)));
        lenient().when(inspectionRegulationMapper.selectById(9901L))
                .thenReturn(publishedRegulation(9902L));
        lenient().when(inspectionRegulationVersionMapper.selectById(9902L))
                .thenReturn(publishedRegulationVersion(true, null));
        lenient().when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(9902L, true, null));
        lenient().when(routeMapper.selectById(922119L)).thenReturn(MesProRouteDO.builder()
                .id(922119L).code("ROUTE-001").name("冻结工艺路线").build());
        lenient().when(routeVersionMapper.selectById(448L)).thenReturn(MesProRouteVersionDO.builder()
                .id(448L).routeId(922119L).versionNo("V1").lifecycleStatus("SUPERSEDED")
                .routeSnapshotJson(activeRouteSnapshotJson(1)).build());
        lenient().when(processSnapshotMapper.selectListByActiveOrderId(8101L))
                .thenReturn(List.of(frozenProcessSnapshot()));
        lenient().when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L)))
                .thenReturn(List.of(qaProcess(9902L)));
        lenient().when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(defaultPqcItems());
        lenient().when(pqcInspectionTaskMapper.selectInitialListByActiveOrderId(8101L))
                .thenReturn(frozenPqcTasks());
        lenient().when(pqcInspectionTaskMapper.selectByQaIdentity(any(), any(), any(), any(), any(), any(), any(), any(),
                        any(), any(), any()))
                .thenReturn(null);
        lenient().when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class))).thenReturn(1);
        lenient().when(abnormalStateService.findLatestOpenByWorkOrderIds(any())).thenReturn(Map.of());
        lenient().when(releaseApplicationMapper.selectLatestByActiveOrderIds(any())).thenReturn(List.of());
        lenient().when(reportAllocationMapper.selectListByActiveOrderIds(any())).thenReturn(List.of());
    }

    @Test
    void packagingLeaderListsAllTenantOrdersThroughExplicitScope() {
        var access=(MesPackagingLeaderAccess)org.springframework.test.util.ReflectionTestUtils.getField(service,"packagingAccess");
        when(access.isPackagingLeader(3001L)).thenReturn(true);
        when(activeOrderMapper.selectActiveListByLeader(3001L,true)).thenReturn(java.util.List.of());
        org.junit.jupiter.api.Assertions.assertTrue(service.listActiveOrders(3001L).isEmpty());
        verify(activeOrderMapper).selectActiveListByLeader(3001L,true);
        verify(activeOrderMapper,org.mockito.Mockito.never()).selectActiveListByLeader(3001L);
    }

    @Test
    void voidedActiveOrderWithoutProcessSnapshotIsReadBlocked() {
        MesProcessPoolActiveOrderDO activeOrder = MesProcessPoolActiveOrderDO.builder()
                .id(45L)
                .leaderUserId(1L)
                .workOrderId(980032L)
                .routeId(980091L)
                .routeVersionId(633L)
                .activeStatus("REMOVED")
                .businessStatus("VERSION_UPGRADED")
                .build();
        MesProcessPoolActiveOrderDO readableActiveOrder = MesProcessPoolActiveOrderDO.builder()
                .id(46L)
                .leaderUserId(1L)
                .workOrderId(980032L)
                .routeId(980091L)
                .routeVersionId(633L)
                .activeStatus("REMOVED")
                .businessStatus("VERSION_UPGRADED")
                .build();
        MesProWorkOrderDO workOrder = MesProWorkOrderDO.builder()
                .id(980032L)
                .productId(7001L)
                .code("CODX-PQC-20260807-SP-WO-05")
                .build();
        when(activeOrderMapper.selectVoidedVersionUpgradedListByLeader(1L))
                .thenReturn(List.of(activeOrder, readableActiveOrder));
        when(workOrderMapper.selectBatchIds(List.of(980032L))).thenReturn(List.of(workOrder));
        when(itemMapper.selectBatchIds(List.of(7001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(7001L).name("按压式球囊扩充压力泵").build()));
        when(routeMapper.selectBatchIds(List.of(980091L))).thenReturn(List.of());
        when(routeVersionMapper.selectBatchIds(List.of(633L))).thenReturn(List.of());
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(45L, 46L))).thenReturn(List.of(
                MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .id(4601L)
                        .activeOrderId(46L)
                        .workOrderId(980032L)
                        .routeId(980091L)
                        .routeVersionId(633L)
                        .routeProcessId(46001L)
                        .processId(46002L)
                        .processNameSnapshot("工序")
                        .productionQuantityFactorSnapshot(BigDecimal.ONE)
                        .plannedQuantitySnapshot(BigDecimal.TEN)
                        .build()));

        MesTeamLeaderVoidedActiveOrderPageReqVO request = new MesTeamLeaderVoidedActiveOrderPageReqVO();
        request.setPageNo(1);
        request.setPageSize(10);
        var result = service.pageVoidedActiveOrders(1L, request);

        assertEquals(2L, result.getTotal());
        assertEquals(2, result.getList().size());
        assertTrue(Boolean.TRUE.equals(result.getList().get(0).getReadBlocked()));
        assertTrue(result.getList().get(0).getReadBlockReason()
                .contains("活跃订单缺少当前工序生产系数和目标数量快照"));
        assertFalse(Boolean.TRUE.equals(result.getList().get(1).getReadBlocked()));
    }

    @Test
    void shouldAllowRemovingActiveOrderWithoutProductionReports() {
        MesProcessPoolActiveOrderDO activeOrder = existingActiveOrder(8101L, "ACTIVE", 7);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L))).thenReturn(List.of());
        when(activeOrderMapper.removeActiveOrder(eq(8101L), eq(7), any(LocalDateTime.class))).thenReturn(1);

        service.removeActiveOrder(MesTeamLeaderActiveOrderRemoveReqBO.builder()
                .leaderUserId(3001L).activeOrderId(8101L).build());

        verify(processPoolEventMapper).existsProductionReportByActiveOrder(1L, 8101L);

        InOrder order = inOrder(reportAllocationOrderChangeService, activeOrderMapper);
        order.verify(reportAllocationOrderChangeService)
                .invalidateActiveOrder(8101L, 3001L, "活跃订单移除");
        order.verify(activeOrderMapper).removeActiveOrder(eq(8101L), eq(7), any(LocalDateTime.class));
        verify(nonconformanceReviewService).ensureWorkOrderNotFrozen(9001L, "活跃订单移除");
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
        ArgumentCaptor<GxpAuditCommand> audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertEquals("mes.active-order.remove", audit.getValue().getOperationId());
        assertEquals("SYSTEM", audit.getValue().getReasonSource());
        assertEquals("7", audit.getValue().getBeforeState().getObjectVersion());
        assertEquals("8", audit.getValue().getAfterState().getObjectVersion());
        assertTrue(audit.getValue().getBeforeState().getCanonicalJson().contains("\"activeStatus\":\"ACTIVE\""));
        assertTrue(audit.getValue().getAfterState().getCanonicalJson().contains("\"activeStatus\":\"REMOVED\""));
        assertTrue(audit.getValue().getAfterState().getCanonicalJson().contains("\"workOrderId\":9001"));
        inOrder(gxpAuditService, activeOrderMapper).verify(gxpAuditService).acquireLedgerLock();
    }

    @Test
    void removeActiveOrderShouldRejectExistingReportsBeforeChangingAllocationsOrRetiringCycle() {
        when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        when(processPoolEventMapper.existsProductionReportByActiveOrder(1L, 8101L)).thenReturn(true);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.removeActiveOrder(
                MesTeamLeaderActiveOrderRemoveReqBO.builder()
                        .leaderUserId(3001L).activeOrderId(8101L).build()));

        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                .PRO_PROCESS_POOL_ACTIVE_ORDER_REPORT_REMOVAL_BLOCKED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("已有报工记录，不能移除"));
        verify(reportAllocationOrderChangeService, never()).invalidateActiveOrder(any(), any(), any());
        verify(activeOrderMapper, never()).removeActiveOrder(any(), any(), any());
        verify(handoffService, never()).retireCycle(any(), any(), any());
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "sourcePending,true", "sourceApproved,true", "sourceRejected,true",
            "allocated,true", "historicalAllocation,true", "otherCycle,false",
            "otherTenant,false", "deletedEvent,false", "deletedAllocation,false", "pqc,false"
    })
    void reportRemovalQueryRecognizesReportingEvidenceAndKeepsTenantAndCycleScope(String scenario,
                                                                                  boolean expected) throws Exception {
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:report_remove_" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.execute("CREATE ALIAS JSON_EXTRACT FOR '" + ReportRemovalJsonFunctions.class.getName() + ".extract'");
        jdbc.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + ReportRemovalJsonFunctions.class.getName() + ".unquote'");
        jdbc.execute("CREATE TABLE mes_pro_process_pool_event (id BIGINT, tenant_id BIGINT, deleted INT,"
                + " event_type VARCHAR(32), raw_payload VARCHAR(256))");
        jdbc.execute("CREATE TABLE mes_pro_process_pool_report_allocation (event_id BIGINT, tenant_id BIGINT,"
                + " deleted INT, active_order_id BIGINT, allocation_version INT)");
        jdbc.execute("CREATE TABLE mes_pro_process_pool_submission_review (event_id BIGINT, review_status VARCHAR(32))");
        boolean allocated = scenario.contains("Allocation") || scenario.equals("allocated");
        long sourceCycle = allocated || scenario.equals("otherCycle") ? 8102L : 8101L;
        jdbc.update("INSERT INTO mes_pro_process_pool_event VALUES (1001, ?, ?, ?, ?)",
                scenario.equals("otherTenant") ? 2L : 1L, scenario.equals("deletedEvent") ? 1 : 0,
                scenario.equals("pqc") ? "PQC_INSPECTION" : "PRODUCTION_SUBMIT",
                "{\"activeOrderId\":" + sourceCycle + "}");
        if (scenario.equals("sourceApproved") || scenario.equals("sourceRejected")) {
            jdbc.update("INSERT INTO mes_pro_process_pool_submission_review VALUES (1001, ?)",
                    scenario.equals("sourceApproved") ? "APPROVED" : "REJECTED");
        }
        if (allocated) {
            jdbc.update("INSERT INTO mes_pro_process_pool_report_allocation VALUES (1001, 1, ?, 8101, 1)",
                    scenario.equals("deletedAllocation") ? 1 : 0);
            if (scenario.equals("historicalAllocation")) {
                jdbc.update("INSERT INTO mes_pro_process_pool_report_allocation VALUES (1001, 1, 0, 8102, 2)");
            }
        }
        String sql = String.join(" ", MesProProcessPoolEventMapper.class
                .getMethod("existsProductionReportByActiveOrder", Long.class, Long.class)
                .getAnnotation(org.apache.ibatis.annotations.Select.class).value())
                .replace("#{tenantId}", ":tenantId").replace("#{activeOrderId}", ":activeOrderId");
        var query = new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc);
        assertEquals(expected, query.queryForObject(sql, java.util.Map.of("tenantId", 1L, "activeOrderId", 8101L), Boolean.class));
    }

    public static class ReportRemovalJsonFunctions {
        public static String extract(String json, String path) {
            return com.alibaba.fastjson.JSON.toJSONString(com.alibaba.fastjson.JSONPath.eval(
                    com.alibaba.fastjson.JSON.parse(json), path));
        }
        public static String unquote(String value) {
            return value == null ? null : String.valueOf(com.alibaba.fastjson.JSON.parse(value));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void removalAuditFailureRollsBackBusinessAndMaintenanceRows(boolean missingPolicy) {
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:m9_remove_" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE m9_order (id BIGINT PRIMARY KEY, status VARCHAR(32), version INT)");
        jdbc.execute("CREATE TABLE m9_audit (id INT)");
        jdbc.execute("CREATE TABLE m9_allocation (id INT PRIMARY KEY, valid BOOLEAN)");
        jdbc.update("INSERT INTO m9_order VALUES (8101, 'ACTIVE', 7)");
        jdbc.update("INSERT INTO m9_allocation VALUES (1, TRUE)");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        when(activeOrderMapper.removeActiveOrder(eq(8101L), eq(7), any())).thenAnswer(call ->
                jdbc.update("UPDATE m9_order SET status = 'REMOVED', version = 8 WHERE id = 8101"));
        org.mockito.Mockito.doAnswer(call -> {
            jdbc.update("UPDATE m9_allocation SET valid = FALSE WHERE id = 1");
            return null;
        }).when(reportAllocationOrderChangeService).invalidateActiveOrder(8101L, 3001L, "活跃订单移除");
        when(auditMapper.insert(any(MesProcessPoolTeamMaintenanceAuditDO.class)))
                .thenAnswer(call -> jdbc.update("INSERT INTO m9_audit VALUES (1)"));
        org.mockito.Mockito.doAnswer(call -> {
            assertEquals("REMOVED", jdbc.queryForObject("SELECT status FROM m9_order", String.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM m9_audit", Integer.class));
            assertEquals(false, jdbc.queryForObject("SELECT valid FROM m9_allocation", Boolean.class));
            if (missingPolicy) return appendWithMissingMaintenancePolicy(call.getArgument(0));
            throw new IllegalStateException("M9 audit unavailable");
        }).when(gxpAuditService).append(any(GxpAuditCommand.class));
        var proxy = new org.springframework.aop.framework.ProxyFactory(service);
        proxy.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource),
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        try {
            var transactionalService = (MesTeamLeaderActiveOrderService) proxy.getProxy();
            RuntimeException error = assertThrows(RuntimeException.class, () ->
                    transactionalService.removeActiveOrder(MesTeamLeaderActiveOrderRemoveReqBO.builder()
                            .leaderUserId(3001L).activeOrderId(8101L).build()));
            assertMaintenanceAuditFailure(error, missingPolicy, "M9 audit unavailable");
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM m9_order", String.class));
            assertEquals(7, jdbc.queryForObject("SELECT version FROM m9_order", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM m9_audit", Integer.class));
            assertEquals(true, jdbc.queryForObject("SELECT valid FROM m9_allocation", Boolean.class));
        } finally {
            shutdownTestDatabase(jdbc);
        }
    }

    @Test
    void shouldRejectRemovingActiveOrderWithPendingNonconformance() {
        MesProcessPoolActiveOrderDO activeOrder = existingActiveOrder(8101L, "ACTIVE", 7);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        doThrow(new ServiceException(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED))
                .when(nonconformanceReviewService)
                .ensureWorkOrderNotFrozen(9001L, "活跃订单移除");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.removeActiveOrder(
                MesTeamLeaderActiveOrderRemoveReqBO.builder()
                        .leaderUserId(3001L).activeOrderId(8101L).build()));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(), ex.getCode());
        verify(reportAllocationOrderChangeService, never())
                .invalidateActiveOrder(any(), any(), any());
        verify(activeOrderMapper, never()).removeActiveOrder(any(), any(), any());
    }

    @Test
    void removeActiveOrderShouldRejectWhenCompletionReceiptExists() {
        MesProcessPoolActiveOrderDO activeOrder = existingActiveOrder(8101L, "ACTIVE", 7);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        lenient().when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L))).thenReturn(List.of());
        lenient().when(completionReceiptMapper.selectByActiveOrderIdForUpdate(8101L))
                .thenReturn(MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                        .id(8703L).activeOrderId(8101L).workOrderId(9001L).build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.removeActiveOrder(
                MesTeamLeaderActiveOrderRemoveReqBO.builder()
                        .leaderUserId(3001L).activeOrderId(8101L).build()));

        assertNotNull(ex);
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(reportAllocationOrderChangeService, never())
                .invalidateActiveOrder(any(), any(), any());
        verify(activeOrderMapper, never()).removeActiveOrder(any(), any(), any());
    }

    @Test
    void activeOrderListProgressIncludesAllocatedSourceFromAnotherOrder() {
        var order = MesProcessPoolActiveOrderDO.builder().id(8101L).workOrderId(9001L)
                .routeId(7001L).routeVersionId(7002L).erpFixedQuantitySnapshot(new BigDecimal("60")).build();
        var snapshot = MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(8101L)
                .workOrderId(9001L).routeId(7001L).routeVersionId(7002L).routeProcessId(5001L).processId(6001L)
                .erpFixedQuantitySnapshot(new BigDecimal("60")).productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(new BigDecimal("60")).overagePercentSnapshot(BigDecimal.ZERO)
                .productionConfigSnapshotJson("{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}").build();
        var allocation = MesProcessPoolReportAllocationDO.builder().id(7101L).activeOrderId(8101L)
                .workOrderId(9001L).routeProcessId(5001L).processId(6001L).eventId(1001L).reviewId(8001L)
                .allocatedQuantity(new BigDecimal("60")).build();
        var source = MesProProcessPoolEventDO.builder().id(1001L).workOrderId(9000L).routeId(7001L)
                .routeProcessId(5001L).processId(6001L).eventType("PRODUCTION_SUBMIT")
                .reportOutputQuantity(new BigDecimal("100"))
                .rawPayload("{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":100}]}").build();
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(List.of(snapshot));
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(List.of(allocation));
        when(submissionReviewMapper.selectBatchIds(List.of(8001L))).thenReturn(List.of(
                MesProcessPoolSubmissionReviewDO.builder().id(8001L).eventId(1001L)
                        .leaderType("PRODUCTION").reviewedAt(java.time.LocalDateTime.now())
                        .reviewSignatureId(51L).reviewSignatureUserId(20L).reviewSignatureSnapshotJson("{}")
                        .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).build()));
        lenient().when(processPoolEventMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(source));
        java.util.Map<Long, ?> result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "loadActiveOrderProgress", List.of(order), java.util.Map.of());
        Object progress = result.get(8101L);
        org.junit.jupiter.api.Assertions.assertNotNull(progress);
        BigDecimal percent = org.springframework.test.util.ReflectionTestUtils.invokeMethod(progress, "productionProgressPercent");
        assertEquals(0, new BigDecimal("100").compareTo(percent));
    }

    @Test
    void removeActiveOrderShouldRejectOrdersAlreadyInReleaseFlow() {
        MesProcessPoolActiveOrderDO activeOrder = existingActiveOrder(8101L, "ACTIVE", 7);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L))).thenReturn(List.of(
                MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                        .id(8601L)
                        .activeOrderId(8101L)
                        .applicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                        .build()));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.removeActiveOrder(
                MesTeamLeaderActiveOrderRemoveReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .build()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED.getCode(),
                ex.getCode());
        verify(reportAllocationOrderChangeService, never()).invalidateActiveOrder(any(), any(), any());
        verify(activeOrderMapper, never()).removeActiveOrder(any(), any(), any());
    }

    @Test
    void shouldResolveLeaderScopeBeforeSearchingKeywordAndLoadingHistory() {
        when(workOrderMapper.selectCandidatesByKeyword("881", List.of(), List.of(1001L)))
                .thenReturn(List.of());
        assertTrue(service.searchActiveOrderCandidates(3001L, "881").isEmpty());
        var order = org.mockito.Mockito.inOrder(routeStartAuthorizationService, routeProductMapper,
                itemMapper, workOrderMapper);
        order.verify(routeStartAuthorizationService).listResponsibleRoutes(3001L);
        order.verify(routeProductMapper).selectListByRouteIds(List.of(448L));
        order.verify(itemMapper).selectListByCodeOrNameInIds("881", List.of(1001L));
        order.verify(workOrderMapper).selectCandidatesByKeyword("881", List.of(), List.of(1001L));
        verify(activeOrderMapper, never()).selectHistoryByWorkOrderIds(any());
        verify(itemMapper, never()).selectListByCodeOrNameLike(any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void shouldReturnNoCandidatesWithoutResponsibleRoutesOrProducts() {
        when(routeStartAuthorizationService.listResponsibleRoutes(3002L)).thenReturn(List.of());
        assertTrue(service.searchActiveOrderCandidates(3002L, "881").isEmpty());
        verify(workOrderMapper, never()).selectCandidatesByKeyword(any(), any(), any());
        verify(routeProductMapper, never()).selectListByRouteIds(any());
        when(routeProductMapper.selectListByRouteIds(List.of(448L))).thenReturn(List.of());
        assertTrue(service.searchActiveOrderCandidates(3001L, "881").isEmpty());
        verify(workOrderMapper, never()).selectCandidatesByKeyword(any(), any(), any());
        verify(activeOrderMapper, never()).selectHistoryByWorkOrderIds(any());
    }

    @Test
    void missingOutputFactorsAllowJoiningAndFreezeOnePerMaterialForTheWholeOrder() {
        var order = confirmedWorkOrder(new BigDecimal("100"));
        stubWorkOrderExists(order);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any())).thenReturn(List.of(order));
        var route = JSON.parseObject(activeRouteSnapshotJson(2));
        var batch = route.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
        batch.put("outputMaterialIds", List.of(2120064532963730869L, 2120064532963729506L));
        batch.remove("outputMaterialQuantityFactors");
        stubFormalRouteQaContext(1001L, 448L,
                JSON.toJSONString(route, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        var candidate = service.searchActiveOrderCandidates(3001L, "WO-9").get(0);
        assertTrue(candidate.isEligible(), candidate.getIneligibleReason());
        service.addActiveOrder(activeOrderReq());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(captor.capture());
        var frozen = List.copyOf(captor.getValue()).get(0);
        assertAmount("100", frozen.getErpFixedQuantitySnapshot());
        var factors = JSON.parseObject(frozen.getProductionConfigSnapshotJson()).getJSONObject("outputMaterialQuantityFactors");
        assertEquals(2, factors.size());
        assertAmount("1", factors.getBigDecimal("2120064532963730869"));
        assertAmount("1", factors.getBigDecimal("2120064532963729506"));
    }

    @Test
    void invalidOutputFactorsBlockCandidateAndDirectJoinBeforeWrites() {
        var order = confirmedWorkOrder();
        stubWorkOrderExists(order);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any())).thenReturn(List.of(order));
        String invalid = activeRouteSnapshotJson(2).replace("\"1002\":1", "\"1002\":0");
        stubFormalRouteQaContext(1001L, 448L, invalid, publishedRegulation(9902L));

        var candidate = service.searchActiveOrderCandidates(3001L, "WO-9").get(0);
        assertFalse(candidate.isEligible());
        assertTrue(candidate.getIneligibleReason().contains(processName(6001L) + "：输出物料系数必须大于 0"));
        var error = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));
        assertTrue(error.getMessage().contains(candidate.getIneligibleReason()));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any(Collection.class));
    }

    @Test
    void oldAndNewOrdersOfSameProductStayWithTheirOwnLeaders() {
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        var old = confirmedWorkOrder();
        var fresh = confirmedWorkOrder();
        fresh.setId(9002L);
        var pin = new MesWorkOrderRoutePin();
        pin.setItemId(1001L);
        pin.setWorkOrderId(9001L);
        pin.setRouteId(922119L);
        pin.setRouteVersionId(420L);
        var original = activeRouteVersion(activeRouteSnapshotJson(1));
        original.setId(420L);
        original.setActive(false);
        original.setLifecycleStatus("SUPERSEDED");
        when(routeVersionMapper.selectBatchIds(List.of(420L))).thenReturn(List.of(original));
        when(routeStartAuthorizationService.listResponsibleRoutes(3001L)).thenReturn(List.of(MesProRouteDO.builder().id(922119L).build()));
        when(routeProductMapper.selectListByRouteIds(List.of(922119L))).thenReturn(List.of());
        when(routeProductMapper.selectPinnedItemIds(List.of(922119L))).thenReturn(List.of(1001L));
        when(routeProductMapper.selectOrderPins(List.of(9001L, 9002L))).thenReturn(List.of(pin));
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any())).thenReturn(List.of(old, fresh));
        var candidates = service.searchActiveOrderCandidates(3001L, "WO-9");
        assertEquals(List.of(9001L), candidates.stream().map(MesTeamLeaderActiveOrderCandidateBO::getWorkOrderId).toList());
        assertTrue(candidates.get(0).isEligible(), candidates.get(0).getIneligibleReason());
        when(routeStartAuthorizationService.listResponsibleRoutes(3002L)).thenReturn(List.of(MesProRouteDO.builder().id(888L).build()));
        when(routeProductMapper.selectListByRouteIds(List.of(888L))).thenReturn(List.of(
                MesProRouteProductDO.builder().routeId(888L).itemId(1001L).build()));
        var newCandidates = service.searchActiveOrderCandidates(3002L, "WO-9");
        assertEquals(List.of(9002L), newCandidates.stream().map(MesTeamLeaderActiveOrderCandidateBO::getWorkOrderId).toList());
    }

    @Test
    void shouldSearchWorkOrderCandidatesByCodeWhenProductionRouteExists() {
        var processMapper = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "processMapper", processMapper);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(itemMapper.selectById(1001L)).thenReturn(MesMdItemDO.builder()
                .id(1001L).name("球囊扩张压力泵").build());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertEquals(9001L, candidates.get(0).getWorkOrderId());
        assertEquals("WO-9001", candidates.get(0).getWorkOrderCode());
        assertEquals("ID", candidates.get(0).getProjectCode());
        assertEquals("球囊扩张压力泵", candidates.get(0).getProductName());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("ADDABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(workOrderMapper).selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any());
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());
        verify(routeProductMapper).selectListByItemIds(List.of(1001L));
        verify(routeVersionMapper).selectListByRouteIds(List.of(922119L));
        verify(processMapper, never()).selectByIdIgnoreDeleted(any());
    }

    @Test
    void shouldSearchWorkOrderCandidatesByProductKeywordWhenProductionRouteExists() {
        when(itemMapper.selectListByCodeOrNameInIds(eq("球囊"), any())).thenReturn(List.of(
                MesMdItemDO.builder().id(1001L).code("AW.107.02.01.2010").name("球囊扩张压力泵").build()));
        when(workOrderMapper.selectCandidatesByKeyword(eq("球囊"), eq(List.of(1001L)), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "球囊");

        assertEquals(1, candidates.size());
        assertEquals(9001L, candidates.get(0).getWorkOrderId());
        assertEquals("WO-9001", candidates.get(0).getWorkOrderCode());
        assertTrue(candidates.get(0).isEligible());
        verify(itemMapper).selectListByCodeOrNameInIds("球囊", List.of(1001L, 924005L));
        verify(workOrderMapper).selectCandidatesByKeyword(eq("球囊"), eq(List.of(1001L)), any());
    }

    @Test
    void shouldReturnReusableCandidateFromUniqueActiveHistoryWithoutResolvingCurrentRoute() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "ACTIVE", 7).setDccProjectCodeId(148L)));
        when(dccProjectCodeMapper.selectById(148L)).thenReturn(DccProjectCodeDO.builder()
                .id(148L).projectCode("FROZEN-PROJECT").build());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("REUSABLE", candidates.get(0).getCandidateState());
        assertEquals("FROZEN-PROJECT", candidates.get(0).getProjectCode());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(routeProductMapper, never()).selectListByItemIds(any());
        verify(routeVersionMapper, never()).selectListByRouteIds(any());
        verify(inspectionRegulationMapper, never()).selectListByDccProjectCodeIds(any());
        verify(routeDccProjectBindingMapper, never()).selectCurrentByRouteId(any());
    }

    @Test
    void shouldBlockRecoverableCandidateWhenCurrentRouteIsUnavailable() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        when(routeProductMapper.selectListByItemIds(List.of(1001L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertEquals("BLOCKED", candidates.get(0).getCandidateState());
        assertTrue(candidates.get(0).getIneligibleReason().contains("缺少产品工艺路线绑定"));
        verify(routeProductMapper).selectListByItemIds(List.of(1001L));
        verify(routeVersionMapper, never()).selectListByRouteIds(any());
    }

    @Test
    void shouldBlockCandidateWithExactAmbiguousHistoryReasonBeforeResolvingCurrentRoute() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of(
                existingActiveOrder(8101L, "REMOVED", 7),
                existingActiveOrder(8102L, "REMOVED", 3)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertEquals("BLOCKED", candidates.get(0).getCandidateState());
        assertEquals("生产工单存在多条历史记录，无法确定应复用的冻结订单：workOrderId=9001，activeOrderIds=[8101, 8102]",
                candidates.get(0).getIneligibleReason());
        verify(routeProductMapper, never()).selectListByItemIds(any());
        verify(routeVersionMapper, never()).selectListByRouteIds(any());
    }

    @Test
    void shouldBlockCandidateWithExactInvalidFrozenIdentityReasonBeforeResolvingCurrentRoute() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        MesProcessPoolActiveOrderDO removed = existingActiveOrder(8101L, "REMOVED", 7);
        removed.setQaRegulationVersionId(null);
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of(removed));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
    }

    @Test
    void shouldBlockRemovedCandidateWhenFrozenRouteVersionDoesNotBelongToFrozenRoute() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
    }

    @Test
    void shouldBlockRemovedCandidateWhenFrozenProcessSnapshotsAreMissing() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
    }

    @Test
    void shouldBlockRemovedCandidateWhenFrozenProcessSnapshotsDoNotCoverFrozenRouteVersion() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
    }

    @Test
    void shouldBlockRemovedCandidateWhenFrozenPqcTaskIdentityIsMismatched() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
    }

    @Test
    void shouldResolveProductionRouteWhenWorkOrderProductDiffers() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder(9001L, "WO-9001", new BigDecimal("200"), 1002L)));
        MesQaInspectionRegulationDO routeRegulation = publishedRegulation(
                9902L, 1001L, 922119L, 448L, 928609L, 6001L);
        stubFormalRouteQaContext(1002L, 448L, routeRegulation);

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        verify(routeProductMapper).selectListByItemIds(List.of(1002L));
        verify(routeVersionMapper).selectListByRouteIds(List.of(922119L));
        // Eligibility and candidate display both read the formal route project binding.
        verify(routeDccProjectBindingMapper, times(2)).selectCurrentByRouteId(922119L);
        verify(dccProjectCodeMapper, times(2)).selectById(147L);
        verify(inspectionRegulationMapper).selectListByDccProjectCodeIds(List.of(147L));
    }

    @Test
    void shouldIgnoreQaRouteVersionFieldsWhenResolvingProductionRoute() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        MesQaInspectionRegulationDO legacyRouteFields = publishedRegulation(
                9902L, 1001L, 922119L, 448L, 928608L, 6000L);
        stubFormalRouteQaContext(1001L, 627L, legacyRouteFields);

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals(null, candidates.get(0).getIneligibleReason());
    }

    @Test
    void shouldKeepCandidateVisibleButIneligibleWhenRouteHasNoDccProjectBinding() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        lenient().when(routeDccProjectBindingMapper.selectCurrentByRouteId(922119L)).thenReturn(null);

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertTrue(candidates.get(0).getIneligibleReason().contains("DCC"));
    }

    @Test
    void shouldKeepCandidateVisibleButIneligibleWhenRouteDccProjectIsDisabled() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        lenient().when(dccProjectCodeMapper.selectById(147L)).thenReturn(DccProjectCodeDO.builder()
                .id(147L).productMasterId(11L).projectCode("ID").status("DISABLE").build());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertTrue(candidates.get(0).getIneligibleReason().contains("DCC"));
    }

    @Test
    void shouldAllowCandidateWhenRouteItemHasNoShowroomMaster() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        doReturn(List.of(
                MesMdItemDO.builder().id(1001L).productMasterId(null).build(),
                MesMdItemDO.builder().id(924005L).productMasterId(11L).build()))
                .when(itemMapper).selectListByIds(any());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldAllowCandidateWithDifferentShowroomMastersWithinOneProject() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        doReturn(List.of(
                MesMdItemDO.builder().id(1001L).productMasterId(11L).build(),
                MesMdItemDO.builder().id(924005L).productMasterId(12L).build()))
                .when(itemMapper).selectListByIds(any());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldAllowCandidateWhenProjectShowroomMasterChanges() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        lenient().when(dccProjectCodeMapper.selectById(147L)).thenReturn(DccProjectCodeDO.builder()
                .id(147L).productMasterId(12L).projectCode("ID").status("ENABLE").build());

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldIgnoreDeletedRouteBindingWhenOneFormalRouteStillExists() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9902L));
        doReturn(List.of(
                MesProRouteProductDO.builder().id(7001L).routeId(922119L).itemId(1001L).build(),
                MesProRouteProductDO.builder().id(7002L).routeId(999999L).itemId(1001L).build()))
                .when(routeProductMapper).selectListByItemIds(any());
        when(routeMapper.selectBatchIds(any())).thenReturn(List.of(
                MesProRouteDO.builder().id(922119L).code("ROUTE-922119").build()));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
    }

    @Test
    void shouldBlockCancelledWorkOrderBeforeProductionRouteResolution() {
        MesProWorkOrderDO cancelled = confirmedWorkOrder();
        cancelled.setStatus(MesProWorkOrderStatusEnum.CANCELED.getStatus());
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any())).thenReturn(List.of(cancelled));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertEquals("生产工单已取消", candidates.get(0).getIneligibleReason());
        verify(inspectionRegulationMapper, never()).selectListByDccProjectCodeIds(any());
    }

    @Test
    void shouldRequireFormalProductRouteBindingForCandidate() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrderWithPlannedStart()));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertEquals("缺少产品工艺路线绑定", candidates.get(0).getIneligibleReason());
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());
        verify(routeProductMapper).selectListByItemIds(List.of(1001L));
    }

    @Test
    void shouldKeepCandidateVisibleButIneligibleWhenPublishedQaIsMissing() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrderWithPlannedStart()));
        stubFormalRouteQaContext(1001L, 448L);

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertTrue(candidates.get(0).getIneligibleReason().contains("QA"));
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldSortEligibleActiveOrderCandidatesBeforeBlockedCandidates() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO"), eq(List.of()), any())).thenReturn(List.of(
                confirmedWorkOrder(9002L, "WO-9002", new BigDecimal("200"), 1002L),
                confirmedWorkOrder(9001L, "WO-9001", new BigDecimal("200"), 1001L)));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L, 928609L, 6001L));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO");

        assertEquals(List.of(9001L, 9002L), candidates.stream()
                .map(MesTeamLeaderActiveOrderCandidateBO::getWorkOrderId)
                .toList());
        assertTrue(candidates.get(0).isEligible());
        assertEquals(null, candidates.get(0).getIneligibleReason());
        assertFalse(candidates.get(1).isEligible());
        assertEquals("缺少产品工艺路线绑定", candidates.get(1).getIneligibleReason());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void shouldLoadQaIdentityWithoutLoadingQaItemsForRemoteDropdown() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("88"), eq(List.of()), any())).thenReturn(List.of(
                confirmedWorkOrder(9001L, "881MO093613", new BigDecimal("200"), 1001L),
                confirmedWorkOrder(9002L, "881MO093615", new BigDecimal("200"), 1001L)));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L, 928609L, 6001L));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "88");

        assertEquals(List.of(9001L, 9002L), candidates.stream()
                .map(MesTeamLeaderActiveOrderCandidateBO::getWorkOrderId)
                .toList());
        assertTrue(candidates.stream().allMatch(MesTeamLeaderActiveOrderCandidateBO::isEligible));
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());
        verify(scheduleOrderProcessMapper, never()).selectListByScheduleOrderIds(any());
        verify(scheduleOrderProcessMapper, never()).selectListByScheduleOrderId(any());
        verify(inspectionRegulationMapper).selectListByDccProjectCodeIds(List.of(147L));
        verify(inspectionRegulationVersionMapper).selectLatestPublishedByRegulationId(9901L);
        verify(inspectionRegulationVersionMapper, never()).selectById(any());
        verify(inspectionRegulationItemMapper, never()).selectListByVersionIds(any());
        verify(inspectionRegulationItemMapper, never()).selectListByVersionId(any());
    }

    @Test
    void shouldApplyCandidateLimitAfterEligibilityEvaluationForBroadKeyword() {
        List<MesProWorkOrderDO> matches = new ArrayList<>();
        for (int index = 1; index <= 20; index++) {
            MesProWorkOrderDO cancelled = confirmedWorkOrder(9100L + index,
                    "883MO-CANCELLED-" + index, new BigDecimal("200"), 2000L + index);
            cancelled.setStatus(MesProWorkOrderStatusEnum.CANCELED.getStatus());
            matches.add(cancelled);
        }
        matches.add(confirmedWorkOrder(9001L, "881MO090935", new BigDecimal("517"), 1001L));
        matches.add(confirmedWorkOrder(9002L, "881MO090972", new BigDecimal("5223"), 1001L));
        matches.add(confirmedWorkOrder(9003L, "881MO090973", new BigDecimal("4223"), 1001L));
        matches.add(confirmedWorkOrder(9004L, "881MO090974", new BigDecimal("8543"), 1001L));
        when(workOrderMapper.selectCandidatesByKeyword(eq("88"), eq(List.of()), any())).thenReturn(matches);
        stubCandidatePqcPrerequisites(publishedRegulation(9902L, 928609L, 6001L));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "88");

        assertEquals(20, candidates.size());
        assertEquals(List.of("881MO090935", "881MO090972", "881MO090973", "881MO090974"),
                candidates.subList(0, 4).stream()
                        .map(MesTeamLeaderActiveOrderCandidateBO::getWorkOrderCode)
                        .toList());
        assertTrue(candidates.subList(0, 4).stream().allMatch(MesTeamLeaderActiveOrderCandidateBO::isEligible));
        assertTrue(candidates.subList(4, candidates.size()).stream()
                .allMatch(candidate -> !candidate.isEligible()
                        && "生产工单已取消".equals(candidate.getIneligibleReason())));
    }

    @Test
    void migrationWonRouteLockSoStaleAdmissionCannotWriteSnapshots() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(routeProductMapper.lockAdmissionVersion(any(), any(), any(), any())).thenReturn(null);
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("绑定或版本已变化"));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
    }

    @Test
    void shouldAddWorkOrderToLeaderActivePoolWithServerResolvedProductionRoute() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.selectFirstByLeaderForUpdate(3001L))
                .thenReturn(MesProcessPoolActiveOrderDO.builder().id(8000L).sortOrder(40L).build());
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        verify(workOrderService).validateWorkOrderExistsForUpdate(9001L);
        verify(workOrderService, never()).validateWorkOrderConfirmed(any());
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());
        verify(routeProductMapper).selectListByItemIds(List.of(1001L));
        verify(routeVersionMapper).selectListByRouteIds(List.of(922119L));
        ArgumentCaptor<MesProcessPoolActiveOrderDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(captor.capture());
        MesProcessPoolActiveOrderDO activeOrder = captor.getValue();
        assertEquals(3001L, activeOrder.getLeaderUserId());
        assertEquals(9001L, activeOrder.getWorkOrderId());
        assertEquals(922119L, activeOrder.getRouteId());
        assertEquals(448L, activeOrder.getRouteVersionId());
        assertEquals(147L, activeOrder.getDccProjectCodeId());
        assertEquals(9901L, activeOrder.getQaRegulationId());
        assertEquals(9902L, activeOrder.getQaRegulationVersionId());
        assertEquals(new BigDecimal("200"), activeOrder.getErpFixedQuantitySnapshot());
        assertEquals("ACTIVE", activeOrder.getActiveStatus());
        assertEquals("ACTIVE", activeOrder.getBusinessStatus());
        assertEquals(39L, activeOrder.getSortOrder());
        assertEquals(0, activeOrder.getVersion());
        assertNotNull(activeOrder.getJoinedAt());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(snapshotCaptor.capture());
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = List.copyOf(snapshotCaptor.getValue());
        assertEquals(2, snapshots.size());
        assertSnapshot(snapshots.get(0), 8101L, 9001L, 922119L, 448L, 928601L, 6001L,
                "200", "1.000000", "200.000000");
        assertSnapshot(snapshots.get(1), 8101L, 9001L, 922119L, 448L, 928602L, 6002L,
                "200", "1.000000", "200.000000");
        assertTrue(snapshots.get(0).getProductionConfigSnapshotJson().contains("\"outputMaterialIds\":[1002]"));
        ArgumentCaptor<MesPqcInspectionTaskDO> pqcTaskCaptor = ArgumentCaptor.forClass(MesPqcInspectionTaskDO.class);
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(pqcTaskCaptor.capture());
        List<MesPqcInspectionTaskDO> initialPqcTasks = pqcTaskCaptor.getAllValues();
        assertTrue(initialPqcTasks.stream().anyMatch(task -> "FIRST".equals(task.getInspectionType())));
        assertTrue(initialPqcTasks.stream().anyMatch(task -> "PATROL".equals(task.getInspectionType())));
        assertTrue(initialPqcTasks.stream().allMatch(task -> Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                && Objects.equals(activeOrder.getJoinedAt().toLocalDate(), task.getBusinessDate())
                && "PENDING".equals(task.getTaskStatus())
                && Objects.equals(task.getQaItemCode(),
                        cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task)
                                .keySet().stream().findFirst().orElse(null))));
        verify(pqcInspectionTaskMapper, never()).selectByQaIdentity(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(auditMapper).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void actualOrderJoinAndHandoffAcceptMixedProfilesAndRejectBrokenFormalBinding(boolean brokenFormal) {
        var work=confirmedWorkOrder();work.setTenantId(1L);stubWorkOrderExists(work);
        stubFormalRouteQaContext(1001L,448L,activeRouteSnapshotJson(2),publishedRegulation(9902L,928609L,6001L));
        var inserted=new java.util.concurrent.atomic.AtomicReference<MesProcessPoolActiveOrderDO>();
        when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(call->{MesProcessPoolActiveOrderDO row=call.getArgument(0);row.setId(8101L);row.setTenantId(1L);inserted.set(row);return 1;});
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenAnswer(call->inserted.get());
        var owners=new cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffOwnerResolver();
        var profiles=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper.class);
        var scopes=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamLeaderScopeMapper.class);
        var users=org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper.class);var permissions=org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        for(var entry:Map.of("profiles",profiles,"scopes",scopes,"users",users,"permissions",permissions).entrySet())org.springframework.test.util.ReflectionTestUtils.setField(owners,entry.getKey(),entry.getValue());
        var formal=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO.builder().id(70L).leaderUserId(3001L).employeeType("FORMAL").systemUserId(brokenFormal?4002L:4001L).enabled(true).build();formal.setTenantId(1L);
        var temp=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO.builder().id(71L).leaderUserId(3001L).employeeType("TEMPORARY").enabled(true).build();temp.setTenantId(1L);
        when(profiles.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(formal,temp));
        var f=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO.builder().leaderUserId(3001L).leaderType("PRODUCTION").scopeType("EMPLOYEE").employeeUserId(4001L).enabled(true).build();f.setTenantId(1L);
        var t=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO.builder().leaderUserId(3001L).leaderType("PRODUCTION").scopeType("EMPLOYEE").employeeUserId(71L).enabled(true).build();t.setTenantId(1L);
        when(scopes.selectActiveScopesByLeader(3001L,"PRODUCTION")).thenReturn(List.of(f,t));
        var handoff=new cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService();var tasks=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper.class);
        for(var entry:Map.of("tasks",tasks,"orders",activeOrderMapper,"owners",owners,"workOrders",workOrderMapper,"audit",org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffAudit.class),"delivery",org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffDeliveryService.class)).entrySet())org.springframework.test.util.ReflectionTestUtils.setField(handoff,entry.getKey(),entry.getValue());
        org.springframework.test.util.ReflectionTestUtils.setField(handoff,"pqcTasks",pqcInspectionTaskMapper);
        // The initial joined-date tasks are generated inside the active-order transaction.
        org.springframework.test.util.ReflectionTestUtils.setField(service,"handoffService",handoff);
        if(brokenFormal) {var failure=assertThrows(ServiceException.class,()->service.addActiveOrder(activeOrderReq()));assertTrue(failure.getMessage().contains("身份绑定"));verify(tasks,never()).insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO.class));}
        else {
            when(workOrderMapper.selectById(9001L)).thenReturn(work);
            var inspections = new java.util.LinkedHashMap<Long, MesPqcInspectionTaskDO>();
            when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
                MesPqcInspectionTaskDO row = call.getArgument(0);
                row.setId(10000L + inspections.size());
                row.setTenantId(1L);
                inspections.put(row.getId(), row);
                return 1;
            });
            when(pqcInspectionTaskMapper.selectInitialListByActiveOrderId(8101L)).thenAnswer(call -> List.copyOf(inspections.values()));
            when(pqcInspectionTaskMapper.selectById(anyLong())).thenAnswer(call -> inspections.get(call.getArgument(0)));
            var inspector = cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO.builder()
                    .id(4003L).status(0).nickname("质检员").build();
            inspector.setTenantId(1L);
            when(users.selectById(4003L)).thenReturn(inspector);
            var scope = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO.builder()
                    .leaderUserId(3001L).leaderType("PQC").scopeType("EMPLOYEE").employeeUserId(4003L).enabled(true).build();
            scope.setTenantId(1L);
            when(scopes.selectActiveScopesByLeaderType("PQC")).thenReturn(List.of(scope));
            when(permissions.hasAnyRoles(4003L, "pqc_permission", "pqc_leader_permission", "pqc_packaging_leader_permission")).thenReturn(true);
            when(permissions.hasAnyPermissions(3001L, "mes:pro-process-pool-team-leader:review")).thenReturn(true);
            var leader=cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO.builder().id(3001L).status(0).nickname("原生产组长").build();leader.setTenantId(1L);when(users.selectById(3001L)).thenReturn(leader);
            var employee=cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO.builder().id(4001L).status(0).nickname("正式员工").build();employee.setTenantId(1L);when(users.selectById(4001L)).thenReturn(employee);
            when(tasks.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO.class))).thenReturn(1);
            assertEquals(8101L,service.addActiveOrder(activeOrderReq()).getActiveOrderId());
            verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
            var task=ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO.class);
            verify(tasks,times(1 + inspections.size())).insert(task.capture());
            var productionTask=task.getAllValues().stream().filter(row -> "PRODUCTION_HANDOFF".equals(row.getTaskType())).findFirst().orElseThrow();
            assertEquals("4001",productionTask.getCandidateUserSnapshot());
            var pqc = task.getAllValues().stream().filter(row -> "PQC_HANDOFF".equals(row.getTaskType())).toList();
            assertEquals(inspections.keySet(), pqc.stream().map(row -> row.getSourceId()).collect(java.util.stream.Collectors.toSet()));
            assertTrue(pqc.stream().allMatch(row -> "4003".equals(row.getCandidateUserSnapshot())));
            verify(users,never()).selectById(71L);
        }
    }

    @Test
    void shouldAppendUnifiedGxpAuditAfterSuccessfulActiveOrderAdd() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand command = auditCaptor.getValue();
        assertEquals("mes.active-order.add", command.getOperationId());
        assertEquals("MES_ACTIVE_ORDER:8101", command.getSubjectId());
        assertEquals("0", command.getSubjectVersion());
        assertEquals("ACTIVE_ORDER:8101:JOIN:0", command.getIdempotencyKey());
        assertEquals("cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#addActiveOrder",
                command.getSourceLocator());
        assertEquals("ABSENT", command.getBeforeState().getState());
        assertEquals("null", command.getBeforeState().getCanonicalJson());
        assertEquals("PRESENT", command.getAfterState().getState());
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"activeStatus\":\"ACTIVE\""));
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"workOrderId\":9001"));
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"routeVersionId\":448"));
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"version\":0"));
        var order = inOrder(gxpAuditService, handoffService);
        order.verify(gxpAuditService).append(any(GxpAuditCommand.class));
        order.verify(handoffService).productionReady(8101L, 3001L);
    }

    @Test
    void shouldFailActiveOrderJoinWhenFormalProductionHandoffCannotBeCreated() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();
        doThrow(new IllegalStateException("missing formal production responsibility"))
                .when(handoffService).productionReady(8101L, 3001L);

        var failure = assertThrows(IllegalStateException.class, () -> service.addActiveOrder(activeOrderReq()));

        assertEquals("missing formal production responsibility", failure.getMessage());
        verify(handoffService).productionReady(8101L, 3001L);
    }

    @Test
    void addOrderFreezesInternalProcessesOnlyOnTheirOwnNodeInConfiguredOrder() {
        stubWorkOrderExists(confirmedWorkOrder());
        var route = JSON.parseObject(activeRouteSnapshotJson(3));
        var configs = route.getJSONObject("configSnapshots").getJSONArray("productionProcessConfigs");
        var names = List.of("压活塞", "套外套", "目测二代异物", "点胶二代压力泵");
        configs.getJSONObject(1).put("internalProcessMapping", Map.of("mode", "PIECE", "names", names));
        configs.getJSONObject(2).put("internalProcessMapping", Map.of("mode", "TIME"));
        java.util.Collections.swap(configs, 0, 1);
        stubFormalRouteQaContext(1001L, 448L,
                JSON.toJSONString(route, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(captor.capture());
        var snapshots = List.copyOf(captor.getValue());
        assertEquals(3, snapshots.size());
        var key = "internalProcessMapping";
        assertFalse(JSON.parseObject(snapshots.get(0).getProductionConfigSnapshotJson()).containsKey(key));
        var frozen = snapshots.get(1);
        assertEquals(928602L, frozen.getRouteProcessId());
        var mapping = JSON.parseObject(frozen.getProductionConfigSnapshotJson()).getJSONObject(key);
        assertEquals("PIECE", mapping.getString("mode"));
        assertEquals(names, mapping.getJSONArray("names").toJavaList(String.class));
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex(frozen.getProductionConfigSnapshotJson()),
                frozen.getProductionConfigSnapshotSha256());
        assertEquals("TIME", JSON.parseObject(snapshots.get(2).getProductionConfigSnapshotJson())
                .getJSONObject(key).getString("mode"));
    }

    @Test
    void shouldAddWorkOrderToLeaderActivePoolWithoutPickList() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.selectFirstByLeaderForUpdate(3001L))
                .thenReturn(MesProcessPoolActiveOrderDO.builder().id(8000L).sortOrder(40L).build());
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .idempotencyKey("IDEMP-9001-DIRECT")
                .build());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        assertNull(result.getPickListBindingId());
        assertNull(result.getPickListId());
        assertNull(result.getSourceSnapshotHash());
        assertNull(result.getBindingVersion());
        verify(processSnapshotMapper).insertBatch(argThat(snapshots -> snapshots.size() == 2
                && snapshots.stream().allMatch(snapshot -> {
                    JSONObject production = JSON.parseObject(snapshot.getProductionConfigSnapshotJson());
                    return production.getJSONArray("inputMaterialIds").isEmpty()
                            && production.getJSONArray("outputMaterialIds").toJavaList(Long.class).equals(List.of(1002L));
                })));
        verify(pickListMapper, never()).selectById(any());
        verify(pickListItemMapper, never()).selectListByPickListIds(any());
        verify(pickListBindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void shouldReuseExistingActiveOrderWithoutBindingPickListDuringAdd() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(9001L, 922119L, 448L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .idempotencyKey("IDEMP-9002")
                .build());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_REUSE, result.getAction());
        assertNull(result.getPickListId());
        assertNull(result.getPickListBindingId());
        verify(activeOrderMapper, never()).insert(argThat((MesProcessPoolActiveOrderDO ignored) -> true));
        verify(pickListMapper, never()).selectById(any());
        verify(pickListItemMapper, never()).selectListByPickListIds(any());
        verify(pickListBindingMapper, never()).selectByActiveOrderIdAndPickListId(any(), any());
        verify(pickListBindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void shouldOfferCurrentRemovedCandidateAfterMultipleSupersededCycles() {
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of(
                existingActiveOrder(8001L, "REMOVED", 1).setBusinessStatus("VERSION_UPGRADED"),
                existingActiveOrder(8002L, "REMOVED", 2).setBusinessStatus("VERSION_UPGRADED"),
                existingActiveOrder(8003L, "REMOVED", 3).setBusinessStatus("REWORKED"),
                existingActiveOrder(8101L, "REMOVED", 7)));

        List<MesTeamLeaderActiveOrderCandidateBO> candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("RECOVERABLE", candidates.get(0).getCandidateState());
        assertEquals(null, candidates.get(0).getIneligibleReason());
    }

    @Test
    void shouldReturnExistingActiveOrderWithoutResolvingPickListConcurrencyDuringAdd() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(9001L, 922119L, 448L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(3001L).workOrderId(9001L).idempotencyKey("IDEMP-9002").build());

        assertEquals(8101L, result.getActiveOrderId());
        assertNull(result.getPickListBindingId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_REUSE, result.getAction());
        verify(pickListMapper, never()).selectById(any());
        verify(pickListItemMapper, never()).selectListByPickListIds(any());
        verify(pickListBindingMapper, never()).selectByActiveOrderIdAndPickListId(any(), any());
        verify(pickListBindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void shouldFreezeCanonicalDeviceParametersForExactRouteProcess() {
        stubWorkOrderExists(confirmedWorkOrder());
        String routeSnapshot = withProductionDeviceConfiguration(activeRouteSnapshotJson(2), 928601L,
                """
                [{"deviceGroupKey":"DEFAULT","selectionMode":"SINGLE","deviceIds":[501]}]
                """,
                """
                [
                  {"routeProcessId":928601,"processId":6001,"deviceId":501,"parameterCode":"temperature",
                   "parameterName":"温度","valueType":"DECIMAL","standardText":"0-80","upperLimit":80},
                  {"routeProcessId":928601,"processId":6001,"deviceId":501,"parameterCode":"Pressure",
                   "parameterName":"压力","valueType":"DECIMAL","standardText":"0-10","upperLimit":10}
                ]
                """);
        JSONObject lossConfig = JSON.parseObject(routeSnapshot);
        lossConfig.getJSONObject("configSnapshots").put("lossCoefficient", new BigDecimal("1.23"));
        routeSnapshot = JSON.toJSONString(lossConfig, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue);
        stubFormalRouteQaContext(1001L, 448L, routeSnapshot,
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(snapshotCaptor.capture());
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = List.copyOf(snapshotCaptor.getValue());
        List<MesDeviceParameterSnapshotRule> firstRules = MesDeviceParameterSnapshotCodec.parse(
                snapshots.get(0).getParameterSnapshotJson());
        assertEquals(List.of("pressure", "temperature"), firstRules.stream()
                .map(MesDeviceParameterSnapshotRule::getParameterCode).toList());
        assertEquals(new BigDecimal("10"), firstRules.get(0).getUpperLimit());
        assertEquals(MesDeviceParameterSnapshotCodec.sha256(snapshots.get(0).getParameterSnapshotJson()),
                snapshots.get(0).getParameterSnapshotSha256());
        assertEquals("[]", snapshots.get(1).getParameterSnapshotJson());
        for (var frozen : snapshots) {
            assertEquals(new BigDecimal("1.23"), JSON.parseObject(frozen.getProductionConfigSnapshotJson()).getBigDecimal("lossCoefficient"));
        }
    }

    @Test
    void shouldPreflightFirstInspectionQuantityAtOrderQuantity() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("3")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(1),
                publishedRegulation(9902L, null, null));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        ArgumentCaptor<MesProcessPoolActiveOrderDO> orderCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(orderCaptor.capture());
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        List<MesPqcInspectionTaskDO> tasks = insertedInspectionTasks();
        assertEquals(3, pqcTaskByIdentity(tasks, null, "FIRST").getPlannedInspectionQuantity());
    }

    @Test
    void shouldPreflightConfiguredFirstInspectionQuantityWhenOrderQuantityEqualsIt() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("5")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(1),
                publishedRegulation(9902L, null, null));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        ArgumentCaptor<MesProcessPoolActiveOrderDO> orderCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(orderCaptor.capture());
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        assertEquals(5, pqcTaskByIdentity(insertedInspectionTasks(), null, "FIRST")
                .getPlannedInspectionQuantity());
    }

    @Test
    void shouldRejectDuplicateParameterCanonicalKeyBeforeSnapshotInsert() {
        stubWorkOrderExists(confirmedWorkOrder());
        String routeSnapshot = withProductionDeviceConfiguration(activeRouteSnapshotJson(2), 928601L,
                """
                [{"deviceGroupKey":"DEFAULT","selectionMode":"SINGLE","deviceIds":[501]}]
                """,
                """
                [
                  {"routeProcessId":928601,"processId":6001,"deviceId":501,"parameterCode":"pressure",
                   "parameterName":"压力","valueType":"DECIMAL","standardText":"0-10","upperLimit":10},
                  {"routeProcessId":928601,"processId":6001,"deviceId":501,"parameterCode":" PRESSURE ",
                   "parameterName":"压力","valueType":"DECIMAL","standardText":"0-12","upperLimit":12}
                ]
                """);
        stubFormalRouteQaContext(1001L, 448L, routeSnapshot,
                publishedRegulation(9902L, 928609L, 6001L));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertEquals(ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE.getCode(), ex.getCode());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void shouldSnapshotAllRouteProcessesFreezeQaSourcesAndCreateInitialPqcTasks() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("10")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(10),
                publishedRegulation(9902L, null, null));
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(snapshotCaptor.capture());
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = List.copyOf(snapshotCaptor.getValue());
        assertEquals(10, snapshots.size());
        assertSnapshot(snapshots.get(0), 8101L, 9001L, 922119L, 448L, 928601L, 6001L,
                "10", "1.000000", "10.000000");
        assertSnapshot(snapshots.get(9), 8101L, 9001L, 922119L, 448L, 928610L, 6010L,
                "10", "1.000000", "10.000000");
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        verify(pqcInspectionTaskMapper, never()).selectByQaIdentity(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    private void stubCommonPackagingSetWithRetiredMember() {
        when(commonRegulationProductBindingMapper.selectEnabledByProjectId(147L)).thenReturn(
                MesQaCommonRegulationProductBindingDO.builder()
                        .productDccProjectCodeId(147L)
                        .commonRegulationSetId(8800L)
                        .commonRegulationSetVersionId(8801L)
                        .regulationId(9911L)
                        .regulationVersionId(9912L)
                        .scopeCode(MesQaCommonRegulationProductBindingDO.SCOPE_COMMON_PACKAGING)
                        .bindingStatus(MesQaCommonRegulationProductBindingDO.STATUS_ENABLED)
                        .build());
        when(commonRegulationSetVersionMemberMapper.selectListBySetVersionId(8801L)).thenReturn(List.of(
                MesQaCommonRegulationSetVersionMemberDO.builder()
                        .setVersionId(8801L).regulationId(9911L).regulationVersionId(9912L).sort(10).build(),
                MesQaCommonRegulationSetVersionMemberDO.builder()
                        .setVersionId(8801L).regulationId(9921L).regulationVersionId(9922L).sort(20).build()));
        when(inspectionRegulationMapper.selectById(9911L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(9911L)
                .dccProjectCodeId(900L)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .lifecycleStatus("PUBLISHED")
                .currentVersionId(9912L)
                .build());
        when(inspectionRegulationVersionMapper.selectById(9912L)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder()
                        .id(9912L)
                        .regulationId(9911L)
                        .versionNo("A/1")
                        .lifecycleStatus("PUBLISHED")
                        .finalInspectionApplicable(Boolean.FALSE)
                        .finalInspectionNotApplicableReason("通用包装套不适用末检")
                        .inspectionTypeRulesJson(publishedRegulationVersion(false, "通用包装套不适用末检")
                                .getInspectionTypeRulesJson())
                        .snapshotJson("{}")
                        .build());
        when(inspectionRegulationMapper.selectById(9921L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(9921L)
                .dccProjectCodeId(901L)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .lifecycleStatus("PUBLISHED")
                .currentVersionId(9923L)
                .build());
        when(inspectionRegulationVersionMapper.selectById(9922L)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder()
                        .id(9922L)
                        .regulationId(9921L)
                        .versionNo("A/1")
                        .lifecycleStatus("RETIRED")
                        .finalInspectionApplicable(Boolean.FALSE)
                        .finalInspectionNotApplicableReason("通用包装套不适用末检")
                        .inspectionTypeRulesJson(publishedRegulationVersion(false, "通用包装套不适用末检")
                                .getInspectionTypeRulesJson())
                        .snapshotJson("{}")
                        .build());
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9912L)))
                .thenReturn(List.of(qaProcess(9912L, 19912L, "COMMON-PACK-001", "初包装", 1)));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9922L)))
                .thenReturn(List.of(qaProcess(9922L, 19922L, "COMMON-PACK-002", "大中包装", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9912L)).thenReturn(List.of(
                pqcItem(9912L, 19912L, "FIRST", 5, null)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9922L)).thenReturn(List.of(
                pqcItem(9922L, 19922L, "PATROL", null, new BigDecimal("0.4"))));
    }

    @Test
    void shouldResolveCommonRegulationBindingByProjectWithoutShowroomMaster() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("10")));
        JSONObject routeSnapshot = JSON.parseObject(activeRouteSnapshotJson(1));
        routeSnapshot.getJSONObject("configSnapshots").put("productionProcessConfigSchemaVersion", 1);
        stubFormalRouteQaContext(1001L, 448L, JSON.toJSONString(routeSnapshot, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, null, null));
        stubCommonPackagingSetWithRetiredMember();
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        verify(commonRegulationProductBindingMapper).selectEnabledByProjectId(147L);
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        ArgumentCaptor<MesProcessPoolActiveOrderDO> frozenOrder = ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(frozenOrder.capture());
        assertTrue(frozenOrder.getValue().getPqcQaSourceVersionIdsJson().contains("9912"));
        assertTrue(frozenOrder.getValue().getPqcQaSourceVersionIdsJson().contains("9922"));

        when(inspectionRegulationItemMapper.selectListByVersionId(9922L)).thenReturn(List.of(
                pqcItem(9922L, 19922L, "FIRST", 5, null)));
        ServiceException missingType = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));
        assertTrue(missingType.getMessage().contains("通用检验规程套缺少必需检验类型对应项目"));
    }

    @Test
    void missingPatrolLevelReportsRegulationAndItemBeforeInsertingTasks() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("3000")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, null, null));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "项目不适用末检"));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "装配", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 5, null),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PATROL-MISSING").setInspectionLevel(null)));
        ServiceException failure = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));
        assertTrue(failure.getMessage().contains("9902"));
        assertTrue(failure.getMessage().contains("PATROL-MISSING"));
        assertTrue(failure.getMessage().contains("巡检检验水平不能为空"));
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void matrixSamplingPreflightKeepsMixedLevels() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("3000")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, null, null));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "项目不适用末检"));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "装配", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 13, null).setItemCode("FIRST-A"),
                pqcItem(9902L, 19902L, "FIRST", 5, null).setItemCode("FIRST-B"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PATROL-I").setInspectionLevel("I"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PATROL-S3").setInspectionLevel("S3")));
        stubSuccessfulActiveOrderInsert();
        service.addActiveOrder(activeOrderReq());
        List<MesPqcInspectionTaskDO> tasks = insertedInspectionTasks();
        Map<String, Integer> firstQuantities = tasks.stream()
                .filter(task -> "FIRST".equals(task.getInspectionType()))
                .collect(java.util.stream.Collectors.toMap(MesPqcInspectionTaskDO::getQaItemCode,
                        MesPqcInspectionTaskDO::getPlannedInspectionQuantity));
        assertEquals(Map.of("FIRST-A", 13, "FIRST-B", 5), firstQuantities);
        Map<String, String> patrolSampleCodes = new java.util.LinkedHashMap<>();
        for (var task : tasks.stream().filter(row -> "PATROL".equals(row.getInspectionType())).toList()) {
            var plan = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task);
            assertEquals(Set.of(task.getQaItemCode()), plan.keySet());
            var evidence = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.requireSampling(task);
            patrolSampleCodes.put(task.getQaItemCode(), evidence.get(task.getQaItemCode()).sampleCode());
            assertEquals(3000L, evidence.get(task.getQaItemCode()).totalQuantity());
            assertEquals(32, task.getPlannedInspectionQuantity());
        }
        assertEquals(Map.of("PATROL-I", "H", "PATROL-S3", "E"), patrolSampleCodes);
    }

    private List<MesPqcInspectionTaskDO> insertedInspectionTasks() {
        var captor = ArgumentCaptor.forClass(MesPqcInspectionTaskDO.class);
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void shouldPreflightMatrixForDynamicPatrolTasks() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("301")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, null, null));

        stubSuccessfulActiveOrderInsert();
        service.addActiveOrder(activeOrderReq());
        List<MesPqcInspectionTaskDO> tasks = insertedInspectionTasks();
        LocalDate expectedBusinessDate = LocalDate.now();
        List<MesPqcInspectionTaskDO> patrolTasks = tasks.stream()
                .filter(task -> "PATROL".equals(task.getInspectionType())).toList();
        assertEquals(1, patrolTasks.size());
        assertEquals(Set.of("PATROL"), patrolTasks.stream()
                .map(MesPqcInspectionTaskDO::getInspectionRuleKey).collect(java.util.stream.Collectors.toSet()));
        for (var task : patrolTasks) {
            assertNull(task.getRouteProcessId());
            assertNull(task.getProcessId());
            assertEquals(expectedBusinessDate, task.getBusinessDate());
            assertEquals(32, task.getPlannedInspectionQuantity());
            assertEquals(Map.of("PATROL-001", 32),
                    cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task));
        }
    }

    @Test
    void sevenQaProcessesCreateItemTasksIndependentlyOfFifteenProductionProcesses() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(15),
                publishedRegulation(9902L, null, null));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "不适用末检"));
        List<MesQaInspectionRegulationProcessDO> qaProcesses = new ArrayList<>();
        List<MesQaInspectionRegulationItemDO> items = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            long qaId = 19902L + i;
            qaProcesses.add(qaProcess(9902L, qaId, "QA-" + i, "检验工序" + i, i + 1));
            items.add(pqcItem(9902L, qaId, "FIRST", 2, null).setItemCode("FIRST-A"));
            items.add(pqcItem(9902L, qaId, "FIRST", 5, null).setItemCode("FIRST-B"));
            items.add(pqcItem(9902L, qaId, "PATROL", null, new BigDecimal("0.4")));
        }
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(qaProcesses);
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(items);
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        ArgumentCaptor<MesProcessPoolActiveOrderDO> orderCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(orderCaptor.capture());
        ArgumentCaptor<MesPqcInspectionTaskDO> pqcTasks = ArgumentCaptor.forClass(MesPqcInspectionTaskDO.class);
        verify(pqcInspectionTaskMapper, times(21)).insert(pqcTasks.capture());
        assertEquals(14, pqcTasks.getAllValues().stream().filter(task -> "FIRST".equals(task.getInspectionType())).count());
        assertEquals(7, pqcTasks.getAllValues().stream().filter(task -> "PATROL".equals(task.getInspectionType())).count());
        List<MesPqcInspectionTaskDO> plannedTasks = pqcTasks.getAllValues();
        assertEquals(7, plannedTasks.stream().map(MesPqcInspectionTaskDO::getQaProcessId).distinct().count());
        assertEquals(21, plannedTasks.size());
        assertEquals(14, plannedTasks.stream().filter(task -> "FIRST".equals(task.getInspectionType())).count());
        assertEquals(7, plannedTasks.stream().filter(task -> "PATROL".equals(task.getInspectionType())).count());
        assertTrue(plannedTasks.stream().allMatch(task -> Integer.valueOf(1).equals(task.getRoundNo())));
        for (var task : plannedTasks) {
            assertNull(task.getRouteProcessId());
            assertNull(task.getProcessId());
            var plan = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task);
            assertEquals(Set.of(task.getQaItemCode()), plan.keySet());
            if ("FIRST".equals(task.getInspectionRuleKey())) {
                assertEquals(1, plan.size());
                assertEquals("FIRST-A".equals(task.getQaItemCode()) ? 2 : 5, task.getPlannedInspectionQuantity());
                assertEquals(task.getPlannedInspectionQuantity(), plan.get(task.getQaItemCode()));
            } else {
                assertEquals(Map.of("PATROL-001", 32), plan);
            }
        }
    }

    @Test
    void shouldPreflightFirstAndPatrolQuantitiesPerQaProcessWhenProjectFinalInspectionIsDisabled() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "项目不适用末检"));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "清洗", 1),
                qaProcess(9902L, 19903L, "QA-P2", "装配", 2)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 2, null),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4")),
                pqcItem(9902L, 19903L, "FIRST", 7, null),
                pqcItem(9902L, 19903L, "PATROL", null, new BigDecimal("0.65"))));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        ArgumentCaptor<MesProcessPoolActiveOrderDO> orderCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(orderCaptor.capture());
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        List<MesPqcInspectionTaskDO> plannedTasks = insertedInspectionTasks();
        Map<Long, Map<String, Integer>> quantitiesByProcess = plannedTasks.stream()
                .collect(java.util.stream.Collectors.groupingBy(MesPqcInspectionTaskDO::getQaProcessId,
                        java.util.stream.Collectors.toMap(MesPqcInspectionTaskDO::getInspectionRuleKey,
                                MesPqcInspectionTaskDO::getPlannedInspectionQuantity)));
        assertEquals(Map.of("FIRST", 2, "PATROL", 32),
                quantitiesByProcess.get(19902L));
        assertEquals(Map.of("FIRST", 7, "PATROL", 20),
                quantitiesByProcess.get(19903L));
        assertTrue(plannedTasks.stream()
                .noneMatch(task -> "FINAL".equals(task.getInspectionRuleKey())));
    }

    @Test
    void shouldPreflightProcessScopedPqcPlansForSameQaProcessRuleWhenItemsDiffer() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "项目不适用末检"));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "清洗", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 5, null)
                        .setItemCode("FIRST-A").setItemName("外观"),
                pqcItem(9902L, 19902L, "FIRST", 5, null)
                        .setItemCode("FIRST-B").setItemName("尺寸"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PATROL-C").setItemName("巡检压力")));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        ArgumentCaptor<MesProcessPoolActiveOrderDO> orderCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(orderCaptor.capture());
        ArgumentCaptor<MesPqcInspectionTaskDO> insertedTasks = ArgumentCaptor.forClass(MesPqcInspectionTaskDO.class);
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(insertedTasks.capture());
        var firstTasks = insertedTasks.getAllValues().stream()
                .filter(task -> "FIRST".equals(task.getInspectionType())).toList();
        assertEquals(2, firstTasks.size());
        assertEquals(Set.of("FIRST-A", "FIRST-B"), firstTasks.stream()
                .map(MesPqcInspectionTaskDO::getQaItemCode).collect(java.util.stream.Collectors.toSet()));
        assertTrue(firstTasks.stream().allMatch(task -> "FIRST".equals(task.getInspectionRuleKey())
                && task.getPlannedInspectionQuantity() == 5
                && cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task)
                        .keySet().equals(Set.of(task.getQaItemCode()))));
    }

    @Test
    void shouldRejectRepeatedQaItemCodesBeforeWritingActiveOrder() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(1),
                publishedRegulation(9902L, 928609L, 6001L));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(false, "项目不适用末检"));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "清洗", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 3, null)
                        .setItemCode("FIRST-001").setItemName("首检外观"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PQC-IDI-001-I001").setItemName("外观"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PQC-IDI-001-I001").setItemName("外观")));
        var error = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));
        assertEquals(ErrorCodeConstants.PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("重复检验项目编码"));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void joiningOrderCreatesFirstPatrolAndAllApplicableFinalItemsOnce() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(true, null));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9902L))).thenReturn(List.of(
                qaProcess(9902L, 19902L, "QA-P1", "清洗", 1)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9902L)).thenReturn(List.of(
                pqcItem(9902L, 19902L, "FIRST", 2, null)
                        .setItemCode("FIRST-A").setItemName("外观"),
                pqcItem(9902L, 19902L, "PATROL", null, new BigDecimal("0.4"))
                        .setItemCode("PATROL-C").setItemName("巡检压力"),
                pqcItem(9902L, 19902L, "FINAL", 3, null)
                        .setItemCode("FINAL-D").setItemName("末检尺寸"),
                pqcItem(9902L, 19902L, "FINAL", 3, null)
                        .setItemCode("FINAL-E").setItemName("末检外观")));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(activeOrderReq());

        var tasks = insertedInspectionTasks();
        assertEquals(4, tasks.size());
        var joined = ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(joined.capture());
        assertTrue(tasks.stream().allMatch(task -> task.getRoundNo() == 1 && "PENDING".equals(task.getTaskStatus())
                && task.getBusinessDate().equals(joined.getValue().getJoinedAt().toLocalDate())));
        assertEquals(Map.of("FINAL-D", 3, "FINAL-E", 3), tasks.stream()
                .filter(task -> "FINAL".equals(task.getInspectionRuleKey()))
                .collect(java.util.stream.Collectors.toMap(MesPqcInspectionTaskDO::getQaItemCode,
                        MesPqcInspectionTaskDO::getPlannedInspectionQuantity)));
        var firstTask = tasks.stream().filter(task -> "FIRST".equals(task.getInspectionType())).findFirst().orElseThrow();
        assertEquals("FIRST", firstTask.getInspectionRuleKey());
        assertEquals(Map.of("FIRST-A", 2), cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(firstTask));
        assertEquals(Set.of("FIRST-A", "PATROL-C", "FINAL-D", "FINAL-E"), tasks.stream()
                .map(MesPqcInspectionTaskDO::getQaItemCode).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void rebuildPreviewShouldExposeExistingSnapshotsWithoutTreatingPendingPqcTasksAsResults() {
        stubRebuildPreviewSources();

        MesTeamLeaderActiveOrderRebuildPreview preview = service.previewRebuildActiveOrder(3001L, 8101L);

        assertFalse(preview.isHasHistoricalRuntimeData());
        assertEquals(0, preview.getProductionReportCount());
        assertEquals(0, preview.getProductionProgressCount());
        assertEquals(0, preview.getPqcInspectionResultCount());
        assertEquals(1, preview.getProcessSnapshotCount());
        assertEquals(4, preview.getPqcTaskCount());
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
    }

    @Test
    void rebuildPreviewShouldRejectWhenCompletionReceiptExists() {
        stubRebuildPreviewSources();
        lenient().when(completionReceiptMapper.selectByActiveOrderIdForUpdate(8101L))
                .thenReturn(MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                        .id(8701L).activeOrderId(8101L).workOrderId(9001L).build());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.previewRebuildActiveOrder(3001L, 8101L));

        assertNotNull(ex);
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(reportAllocationMapper, never()).selectAllListByActiveOrderIdForUpdate(8101L);
        verify(processSnapshotMapper, never()).selectListByActiveOrderIdForUpdate(8101L);
    }

    @Test
    void rebuildPreviewShouldRejectWhenPendingNonconformanceExists() {
        stubRebuildPreviewSources();
        doThrow(new ServiceException(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED))
                .when(nonconformanceReviewService)
                .ensureWorkOrderNotFrozen(eq(9001L), anyString());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.previewRebuildActiveOrder(3001L, 8101L));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(), ex.getCode());
        verify(nonconformanceReviewService).ensureWorkOrderNotFrozen(eq(9001L), anyString());
        verify(reportAllocationMapper, never()).selectAllListByActiveOrderIdForUpdate(8101L);
        verify(processSnapshotMapper, never()).selectListByActiveOrderIdForUpdate(8101L);
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rebuildActiveOrderRejectsEvidenceEvenWhenDeletionConfirmed(boolean confirmed) {
        stubRebuildHistoricalRuntimePreview(false);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .confirmDeleteHistoricalRuntimeData(confirmed)
                        .build()));

        assertEquals(1_040_760_401, ex.getCode());
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(any());
        verify(pqcInspectionTaskMapper, never()).deleteByActiveOrderId(any());
        verify(reportAllocationMapper, never()).deleteAllByActiveOrderId(any());
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void rebuildCommitShouldRejectWhenCompletionBackfillExists() {
        stubRebuildHistoricalRuntimePreview(false);
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        lenient().when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        lenient().when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);
        lenient().when(completionReceiptMapper.selectByActiveOrderIdForUpdate(8101L)).thenReturn(null);
        lenient().when(completionBackfillMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                        .id(8702L).activeOrderId(8101L).workOrderId(9001L)
                        .backfillType(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD)
                        .status(MesProcessPoolActiveOrderCompletionReceiptDO.STATUS_SUCCESS)
                        .build()));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .confirmDeleteHistoricalRuntimeData(true)
                        .build()));

        assertNotNull(ex);
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
        verify(pqcAggregateDetailMapper, never()).deleteByActiveOrderId(8101L);
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(8101L);
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void rebuildCommitShouldRejectWhenPendingNonconformanceExists() {
        stubRebuildHistoricalRuntimePreview(false);
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        doThrow(new ServiceException(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED))
                .when(nonconformanceReviewService)
                .ensureWorkOrderNotFrozen(eq(9001L), anyString());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .confirmDeleteHistoricalRuntimeData(true)
                        .build()));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(), ex.getCode());
        verify(nonconformanceReviewService).ensureWorkOrderNotFrozen(eq(9001L), anyString());
        verify(pqcAggregateDetailMapper, never()).deleteByActiveOrderId(8101L);
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(8101L);
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    private void stubGaugeMaterialList() {
        when(simulationMaterialListMapper.selectListByWorkOrderId(9001L)).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().workOrderId(9001L).sourceBillNo("BOM-1")
                        .childMaterialId(501L).childMaterialCode("30").requiredQuantity(new BigDecimal("200")).build()));
        when(itemMapper.selectListByIds(List.of(501L,502L))).thenReturn(List.of(
                MesMdItemDO.builder().id(501L).code("30").build(), MesMdItemDO.builder().id(502L).code("40").build()));
    }

    @Test
    void joiningOrderFreezesOnlyItsOwnProductAndProcessWithTheOriginalInput() {
        var work = confirmedWorkOrder();
        stubWorkOrderExists(work);
        when(workOrderMapper.selectById(9001L)).thenReturn(work);
        when(itemMapper.selectById(1001L)).thenReturn(MesMdItemDO.builder().id(1001L).code("P").build());
        var route = JSON.parseObject(activeRouteSnapshotJson(2));
        var process = route.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
        process.put("inputMaterialIds", List.of(11L));
        process.put("inputReplacements", JSON.parseArray("""
                [{"productCode":"P","inputIds":["11"],"materialCode":"B"},
                 {"productCode":"Q","inputIds":["11"],"materialCode":"C"}]
                """));
        stubFormalRouteQaContext(1001L, 448L,
                JSON.toJSONString(route, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();
        when(itemMapper.selectListByIds(List.of(11L))).thenReturn(List.of(
                MesMdItemDO.builder().id(11L).code("A").build()));
        when(simulationMaterialListMapper.selectListByWorkOrderId(9001L)).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().workOrderId(9001L).sourceBillNo("BOM-1")
                        .childMaterialCode("B").requiredQuantity(BigDecimal.TEN).build()));
        service.addActiveOrder(activeOrderReq());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(captor.capture());
        var processes = List.copyOf(captor.getValue());
        assertEquals(2, processes.size());
        var frozen = processes.get(0);
        var config = JSON.parseObject(frozen.getProductionConfigSnapshotJson());
        assertEquals(List.of(11L), config.getJSONArray("inputMaterialIds").toJavaList(Long.class));
        assertEquals("A", config.getJSONObject("replacementInputCodes").getString("11"));
        assertEquals(List.of("B"), config.getJSONArray("plannedReplacementCodes").toJavaList(String.class));
        var rules = config.getJSONArray("inputReplacements");
        assertEquals(1, rules.size());
        assertEquals("P", rules.getJSONObject(0).getString("productCode"));
        assertEquals("B", rules.getJSONObject(0).getString("materialCode"));
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex(frozen.getProductionConfigSnapshotJson()),
                frozen.getProductionConfigSnapshotSha256());
        assertFalse(JSON.parseObject(processes.get(1).getProductionConfigSnapshotJson()).containsKey("inputReplacements"));
    }

    @Test
    void joiningOrderUsesTheDisplayedManualChoiceAndLocksOnlyThisOrdersMaterials() {
        var workOrder = confirmedWorkOrder().setMaterialSpecification("规格B");
        stubWorkOrderExists(workOrder);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), eq(List.of()), any())).thenReturn(List.of(workOrder));
        var route = JSON.parseObject(activeRouteSnapshotJson(2));
        route.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").set(0, JSON.parseObject("""
                {"routeProcessId":928601,"inputMaterialIds":[11,12,13,501,502],"outputMaterialIds":[21,22,23],
                 "inputMaterialGroups":[{"mode":"ALL","materialIds":[11]},{"mode":"ANY","materialIds":[12,13]},
                 {"mode":"ORDER_LIST","materialIds":[501,502]}],
                 "outputMaterialGroups":[{"mode":"ALL","materialIds":[21]},
                 {"mode":"MODEL","materialIds":[22,23],"modelByMaterialId":{"22":"规格A","23":"规格B"}}],
                 "outputMaterialQuantityFactors":{"21":1,"22":2,"23":3}}
                """));
        stubFormalRouteQaContext(1001L, 448L,
                JSON.toJSONString(route, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();
        when(simulationMaterialListMapper.selectListByWorkOrderId(9001L)).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().workOrderId(9001L).sourceBillNo("BOM-1")
                        .childMaterialId(501L).childMaterialCode("M501").requiredQuantity(BigDecimal.TEN).build()));
        for (var ids : List.of(List.of(11L, 12L, 13L, 501L, 502L), List.of(21L, 22L, 23L))) {
            when(itemMapper.selectListByIds(ids)).thenReturn(ids.stream()
                    .map(id -> MesMdItemDO.builder().id(id).code("M" + id).build()).toList());
        }
        when(itemMapper.selectListByIds(List.of(12L, 13L))).thenReturn(List.of(
                MesMdItemDO.builder().id(12L).code("M12").name("原料甲").build(),
                MesMdItemDO.builder().id(13L).code("M13").name("原料乙").build()));
        var choice = service.searchActiveOrderCandidates(3001L, "WO-9").get(0).getMaterialChoices().get(0);
        assertEquals("M13 原料乙", choice.options().get("13"));
        assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));
        assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()
                .setMaterialSelections(Map.of(choice.key(), 13L, "old:choice", 12L))));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        service.addActiveOrder(activeOrderReq().setMaterialSelections(Map.of(choice.key(), 13L)));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(captor.capture());
        var frozen = List.copyOf(captor.getValue()).get(0);
        var config = JSON.parseObject(frozen.getProductionConfigSnapshotJson());
        cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups.validateSnapshot(config, frozen);
        assertEquals(List.of(11L, 13L, 501L), config.getJSONArray("inputMaterialIds").toJavaList(Long.class));
        assertEquals(List.of(21L, 23L), config.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(3, config.getJSONObject("outputMaterialQuantityFactors").getIntValue("23"));
        assertFalse(config.getJSONObject("outputMaterialQuantityFactors").containsKey("22"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ANY", "REPORT_ANY"})
    void addOrderFreezesGaugeRuleWhileOtherProcessesKeepAllOutputs(String mode) {
        stubWorkOrderExists(confirmedWorkOrder());
        var route = JSON.parseObject(activeRouteSnapshotJson(2));
        var rule = route.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
        rule.put("outputMaterialIds", List.of(501L, 502L));
        rule.put("outputMaterialQuantityFactors", Map.of("501", 2, "502", 1));
        rule.put("outputCompletionMode", mode);
        stubFormalRouteQaContext(1001L, 448L,
                JSON.toJSONString(route, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();
        if ("ANY".equals(mode)) stubGaugeMaterialList();
        service.addActiveOrder(activeOrderReq());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolActiveOrderProcessSnapshotDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(processSnapshotMapper).insertBatch(captor.capture());
        var snapshots = List.copyOf(captor.getValue());
        var config = JSON.parseObject(snapshots.get(0).getProductionConfigSnapshotJson());
        assertEquals("ANY".equals(mode) ? List.of(501L) : List.of(501L, 502L),
                config.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(2, config.getJSONObject("outputMaterialQuantityFactors").getIntValue("501"));
        assertEquals(mode, config.getString("outputCompletionMode"));
        assertEquals(448L, config.getLong("outputRuleSourceVersionId"));
        if ("ANY".equals(mode)) {
            assertEquals("30", config.getString("outputRuleMaterialCode"));
            assertEquals(List.of("BOM-1"), config.getJSONArray("outputRuleMaterialBills").toJavaList(String.class));
        } else {
            assertFalse(config.containsKey("outputRuleMaterialCode"));
            assertEquals(1, config.getJSONObject("outputMaterialQuantityFactors").getIntValue("502"));
        }
        assertEquals(List.of(1002L), JSON.parseObject(snapshots.get(1).getProductionConfigSnapshotJson())
                .getJSONArray("outputMaterialIds").toJavaList(Long.class));
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO stubOutputRuleChange(MesProcessPoolActiveOrderDO order,
                                                                             int otherQuantity) {
        return stubOutputRuleChange(order, otherQuantity, "ANY");
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO stubOutputRuleChange(MesProcessPoolActiveOrderDO order,
                                                                            int otherQuantity, String mode) {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "orderProcessCompletionService",
                new MesTeamLeaderOrderProcessCompletionService(reportAllocationMapper, workOrderMapper,
                        orderProcessCompletionMapper, new MesTeamLeaderOrderProcessTargetService(processSnapshotMapper),
                        processSnapshotMapper, processPoolEventMapper, activeOrderMapper));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        stubWorkOrderExists(confirmedWorkOrder());
        var newRoute = JSON.parseObject(activeRouteSnapshotJson(1));
        var rule = newRoute.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
        rule.put("outputMaterialIds", List.of(501L, 502L));
        rule.put("outputMaterialQuantityFactors", Map.of("501", 1, "502", 1));
        rule.put("optionalSetting", null);
        var oldConfig = (JSONObject) rule.clone();
        oldConfig.put("routeProcessId", 1001L);
        oldConfig.put("processId", 6001L);
        String original = JSON.toJSONString(oldConfig, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue);
        rule.put("outputCompletionMode", mode);
        when(routeVersionMapper.selectActiveByRouteIdForUpdate(922119L)).thenReturn(
                activeRouteVersion(JSON.toJSONString(newRoute, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue)).setId(449L));
        var frozen = processSnapshot(8101L, 9001L, 1001L, 6001L, "200").setId(111L)
                .setProductionConfigSnapshotJson(original).setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(original));
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(frozen));
        if ("ANY".equals(mode)) stubGaugeMaterialList();
        when(reportAllocationMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(
                allocation(8101L, 9001L, 1001L, 6001L, "200").setId(403L).setEventId(401L).setReviewId(402L)));
        when(processPoolEventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L))).thenReturn(List.of(
                MesProProcessPoolEventDO.builder().id(401L).eventType("PRODUCTION_SUBMIT").workOrderId(9001L)
                        .routeId(922119L).routeProcessId(1001L).processId(6001L).reportOutputQuantity(new BigDecimal("200"))
                        .rawPayload("""
                                {"materialDetails":[{"materialId":501,"outputQuantity":200},{"materialId":502,"outputQuantity":%d}]}
                                """.formatted(otherQuantity)).build()));
        return frozen;
    }

    @Test
    void recalculateOutputRulesRejectsWrongSpecificationBeforeWriting() {
        stubOutputRuleChange(existingActiveOrder(8101L, "ACTIVE", 7), 1);
        var ex = assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3001L, 8101L, 7));
        assertTrue(ex.getMessage().contains("非本单规格"));
        verify(processSnapshotMapper, never()).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(activeOrderMapper, never()).advanceOutputRuleVersion(8101L, 7);
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ANY", "REPORT_ANY"})
    void recalculateOutputRulesAppliesPublishedSelectionWithoutDeletingReportsOrChangingRoute(String mode) {
        var order = existingActiveOrder(8101L, "ACTIVE", 7);
        var frozen = stubOutputRuleChange(order, 0, mode);
        when(submissionReviewMapper.selectListByIdsForUpdate(List.of(402L))).thenReturn(List.of(
                MesProcessPoolSubmissionReviewDO.builder().id(402L).eventId(401L).leaderType("PRODUCTION")
                        .reviewStatus("APPROVED").reviewedAt(LocalDateTime.now()).reviewSignatureId(410L)
                        .reviewSignatureUserId(3001L).reviewSignatureSnapshotJson("{}").build()));
        var completion = MesProcessPoolOrderProcessCompletionDO.builder().id(450L).confirmedQuantity(BigDecimal.ZERO)
                .completionStatus("IN_PROGRESS").build();
        when(orderProcessCompletionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 1001L, 6001L)).thenReturn(completion);
        when(orderProcessCompletionMapper.updateById(completion)).thenReturn(1);
        when(processSnapshotMapper.updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenReturn(1);
        when(activeOrderMapper.advanceOutputRuleVersion(8101L, 7)).thenReturn(1);
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        var config = com.alibaba.fastjson.JSON.parseObject(frozen.getProductionConfigSnapshotJson());
        assertEquals(mode, config.getString("outputCompletionMode"));
        assertEquals("ANY".equals(mode) ? List.of(501L) : List.of(501L, 502L),
                config.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(449L, config.getLong("outputRuleSourceVersionId"));
        assertEquals(448L, order.getRouteVersionId());
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex(frozen.getProductionConfigSnapshotJson()), frozen.getProductionConfigSnapshotSha256());
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(8101L);
        assertTrue(config.containsKey("optionalSetting"));
        verify(orderProcessCompletionMapper).updateById(completion);
        assertEquals(0, new BigDecimal("200").compareTo(completion.getConfirmedQuantity()));
        assertEquals("COMPLETED", completion.getCompletionStatus());
        assertEquals(402L, completion.getLastReviewId());
        assertEquals("[401]", completion.getSourceEventIdsJson());
        verify(submissionReviewMapper).selectListByIdsForUpdate(List.of(402L));
        org.mockito.Mockito.verifyNoMoreInteractions(submissionReviewMapper);
        verify(processPoolEventMapper).selectProductionSubmitsByIdsForUpdate(List.of(401L));
        org.mockito.Mockito.verifyNoMoreInteractions(processPoolEventMapper);
        var audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertEquals("mes.active-order.output-rules", audit.getValue().getOperationId());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ANY", "REPORT_ANY"})
    void recalculateOutputRulesDoesNotTurnPendingReportsIntoConfirmedProduction(String mode) {
        stubOutputRuleChange(existingActiveOrder(8101L, "ACTIVE", 7), 0, mode);
        when(submissionReviewMapper.selectListByIdsForUpdate(List.of(402L))).thenReturn(List.of(
                MesProcessPoolSubmissionReviewDO.builder().id(402L).eventId(401L).leaderType("PRODUCTION")
                        .reviewStatus("PENDING").build()));
        when(processSnapshotMapper.updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenReturn(1);
        when(activeOrderMapper.advanceOutputRuleVersion(8101L, 7)).thenReturn(1);
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        verify(orderProcessCompletionMapper, never()).insert(any(MesProcessPoolOrderProcessCompletionDO.class));
        verify(orderProcessCompletionMapper, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    private record GroupedOutputRuleFixture(MesProcessPoolActiveOrderProcessSnapshotDO frozen,
                                             MesProRouteVersionDO published, JSONObject route, JSONObject rule) {}

    private GroupedOutputRuleFixture stubOrderListOutputRule(boolean single, int otherQuantity) {
        var frozen = stubOutputRuleChange(existingActiveOrder(8101L, "ACTIVE", 7), otherQuantity, "ALL");
        var ids = single ? List.of(501L) : List.of(501L, 502L);
        var factors = single ? Map.of("501", 1) : Map.of("501", 1, "502", 1);
        if (single) {
            var original = JSON.parseObject(frozen.getProductionConfigSnapshotJson());
            original.put("outputMaterialIds", ids);
            original.put("outputMaterialQuantityFactors", factors);
            String json = original.toJSONString();
            frozen.setProductionConfigSnapshotJson(json).setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(json));
            when(processPoolEventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L))).thenReturn(List.of(
                    MesProProcessPoolEventDO.builder().id(401L).eventType("PRODUCTION_SUBMIT").workOrderId(9001L)
                            .routeId(922119L).routeProcessId(1001L).processId(6001L).reportOutputQuantity(new BigDecimal("200"))
                            .rawPayload("{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":200}]}").build()));
        }
        var route = JSON.parseObject(activeRouteSnapshotJson(1));
        var rule = route.getJSONObject("configSnapshots").getJSONArray("batchUseConfigs").getJSONObject(0);
        rule.put("outputMaterialIds", ids);
        rule.put("outputMaterialQuantityFactors", factors);
        rule.put("outputMaterialGroups", JSON.parseArray("[{\"mode\":\"ORDER_LIST\",\"materialIds\":" + JSON.toJSONString(ids) + "}]"));
        var published = activeRouteVersion(JSON.toJSONString(route,
                com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue)).setId(449L);
        when(routeVersionMapper.selectActiveByRouteIdForUpdate(922119L)).thenReturn(published);
        lenient().when(simulationMaterialListMapper.selectListByWorkOrderId(9001L)).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().workOrderId(9001L).sourceBillNo("BOM-1")
                        .childMaterialId(501L).childMaterialCode("30").requiredQuantity(new BigDecimal("200")).build()));
        lenient().when(itemMapper.selectListByIds(ids)).thenReturn(ids.stream().map(id ->
                MesMdItemDO.builder().id(id).code(id.equals(501L) ? "30" : "40").build()).toList());
        return new GroupedOutputRuleFixture(frozen, published, route, rule);
    }

    private MesProcessPoolOrderProcessCompletionDO stubApprovedOutputRuleRecalculation() {
        when(submissionReviewMapper.selectListByIdsForUpdate(List.of(402L))).thenReturn(List.of(
                MesProcessPoolSubmissionReviewDO.builder().id(402L).eventId(401L).leaderType("PRODUCTION")
                        .reviewStatus("APPROVED").reviewedAt(LocalDateTime.now()).reviewSignatureId(410L)
                        .reviewSignatureUserId(3001L).reviewSignatureSnapshotJson("{}").build()));
        var completion = MesProcessPoolOrderProcessCompletionDO.builder().id(450L).confirmedQuantity(BigDecimal.ZERO)
                .completionStatus("IN_PROGRESS").build();
        when(orderProcessCompletionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 1001L, 6001L)).thenReturn(completion);
        when(orderProcessCompletionMapper.updateById(completion)).thenReturn(1);
        when(processSnapshotMapper.updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenReturn(1);
        when(activeOrderMapper.advanceOutputRuleVersion(8101L, 7)).thenReturn(1);
        return completion;
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void recalculateOrderListGroupsPreservesSignedReportsAndRepairsApprovedCompletion(boolean single) {
        var fixture = stubOrderListOutputRule(single, 0);
        var before = JSON.parseObject(fixture.frozen().getProductionConfigSnapshotJson());
        var completion = stubApprovedOutputRuleRecalculation();
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        var config = JSON.parseObject(fixture.frozen().getProductionConfigSnapshotJson());
        assertEquals(List.of(501L), config.getJSONArray("outputMaterialIds").toJavaList(Long.class));
        assertEquals(448L, config.getLong("materialGroupVersionId"));
        assertEquals(449L, config.getLong("outputRuleSourceVersionId"));
        assertEquals(448L, fixture.frozen().getRouteVersionId());
        assertEquals(1001L, config.getLong("routeProcessId"));
        assertEquals(before.get("inputMaterialIds"), config.get("inputMaterialIds"));
        assertEquals(before.get("optionalSetting"), config.get("optionalSetting"));
        var decision = config.getJSONObject("materialGroupSelections").getJSONObject("448:1001:outputMaterialGroups:0");
        assertEquals("30", decision.getString("code"));
        assertEquals(List.of("BOM-1"), decision.getJSONArray("bills").toJavaList(String.class));
        cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups.validateSnapshot(config, fixture.frozen());
        assertEquals(0, new BigDecimal("200").compareTo(completion.getConfirmedQuantity()));
        assertEquals("COMPLETED", completion.getCompletionStatus());
        assertEquals("[401]", completion.getSourceEventIdsJson());
        assertEquals("[403]", completion.getSourceAllocationIdsJson());
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(anyLong());
        verify(processPoolEventMapper, never()).updateById(any(MesProProcessPoolEventDO.class));
        verify(reportAllocationMapper, never()).updateById(any(MesProcessPoolReportAllocationDO.class));
    }

    @Test
    void recalculateOrderListGroupsRejectsNonzeroUnselectedHistoryBeforeWriting() {
        stubOrderListOutputRule(false, 1);
        var ex = assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3001L, 8101L, 7));
        assertTrue(ex.getMessage().contains("非本单规格"));
        verify(processSnapshotMapper, never()).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(orderProcessCompletionMapper, never()).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
    }

    @Test
    void recalculateOrderListOutputsRetainsExistingInputSelectionAndProductionSettings() {
        var fixture = stubOrderListOutputRule(false, 0);
        var original = JSON.parseObject(fixture.frozen().getProductionConfigSnapshotJson());
        original.put("inputMaterialIds", List.of(901L));
        original.put("inputMaterialGroups", JSON.parseArray("[{\"mode\":\"ANY\",\"materialIds\":[901,902]}]"));
        original.put("inputGroupMaterialCodes", Map.of("901", "M901", "902", "M902"));
        original.put("materialGroupVersionId", 448L);
        original.put("materialGroupWorkOrderId", 9001L);
        original.put("materialGroupSelections", JSON.parseObject("{\"448:1001:inputMaterialGroups:0\":{\"materialId\":901}}"));
        original.put("deviceSelectionGroups", JSON.parseArray("[{\"groupKey\":\"signed-device\"}]"));
        original.put("parameterRules", JSON.parseArray("[{\"parameterCode\":\"signed-parameter\"}]"));
        String before = original.toJSONString();
        fixture.frozen().setProductionConfigSnapshotJson(before)
                .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(before));
        stubApprovedOutputRuleRecalculation();
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        var after = JSON.parseObject(fixture.frozen().getProductionConfigSnapshotJson());
        for (String key : List.of("inputMaterialIds", "inputMaterialGroups", "inputGroupMaterialCodes", "deviceSelectionGroups", "parameterRules")) {
            assertEquals(JSON.parseObject(before).get(key), after.get(key));
        }
        assertEquals(901L, after.getJSONObject("materialGroupSelections").getJSONObject("448:1001:inputMaterialGroups:0").getLong("materialId"));
        cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups.validateSnapshot(after, fixture.frozen());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CANDIDATES", "FACTORS", "MANUAL", "HASH", "VERSION", "FROZEN_GROUP"})
    void recalculateOrderListGroupsRejectsChangesBeyondOrderListSelection(String change) {
        var fixture = stubOrderListOutputRule(false, 0);
        switch (change) {
            case "CANDIDATES" -> {
                fixture.rule().put("outputMaterialIds", List.of(501L));
                fixture.rule().put("outputMaterialQuantityFactors", Map.of("501", 1));
                fixture.rule().getJSONArray("outputMaterialGroups").getJSONObject(0).put("materialIds", List.of(501L));
            }
            case "FACTORS" -> fixture.rule().put("outputMaterialQuantityFactors", Map.of("501", 2, "502", 1));
            case "MANUAL" -> fixture.rule().getJSONArray("outputMaterialGroups").getJSONObject(0).put("mode", "ANY");
            case "HASH" -> fixture.frozen().setProductionConfigSnapshotSha256("invalid");
            case "VERSION" -> fixture.frozen().setRouteVersionId(449L);
            case "FROZEN_GROUP" -> {
                var original = JSON.parseObject(fixture.frozen().getProductionConfigSnapshotJson());
                original.put("outputMaterialGroups", JSON.parseArray("[{\"mode\":\"ALL\",\"materialIds\":[501,502]}]"));
                original.put("outputGroupMaterialCodes", Map.of("501", "30", "502", "40"));
                original.put("materialGroupVersionId", 448L);
                original.put("materialGroupWorkOrderId", 9001L);
                original.put("materialGroupSelections", new JSONObject());
                String json = original.toJSONString();
                fixture.frozen().setProductionConfigSnapshotJson(json)
                        .setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(json));
            }
        }
        fixture.published().setRouteSnapshotJson(JSON.toJSONString(fixture.route(),
                com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue));
        assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3001L, 8101L, 7));
        verify(processSnapshotMapper, never()).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(activeOrderMapper, never()).advanceOutputRuleVersion(anyLong(), org.mockito.ArgumentMatchers.anyInt());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ANY", "REPORT_ANY"})
    void repeatedOutputModeRecalculationKeepsApprovedProgressAndVersion(String mode) {
        var frozen = stubOutputRuleChange(existingActiveOrder(8101L, "ACTIVE", 7), 0, mode);
        stubApprovedOutputRuleRecalculation();
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(existingActiveOrder(8101L, "ACTIVE", 8));
        String snapshot = frozen.getProductionConfigSnapshotJson();
        assertEquals(0, service.recalculateOutputRules(3001L, 8101L, 8));
        assertEquals(snapshot, frozen.getProductionConfigSnapshotJson());
        verify(processSnapshotMapper).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(orderProcessCompletionMapper).updateById(any(MesProcessPoolOrderProcessCompletionDO.class));
        verify(activeOrderMapper, never()).advanceOutputRuleVersion(8101L, 8);
        verify(gxpAuditService).append(any(GxpAuditCommand.class));
    }

    @Test
    void repeatedOrderListRecalculationKeepsTheFrozenSelectionWithoutReadingNewErpRows() {
        var fixture = stubOrderListOutputRule(false, 0);
        stubApprovedOutputRuleRecalculation();
        assertEquals(1, service.recalculateOutputRules(3001L, 8101L, 7));
        var order = existingActiveOrder(8101L, "ACTIVE", 8);
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        String frozen = fixture.frozen().getProductionConfigSnapshotJson();
        assertEquals(0, service.recalculateOutputRules(3001L, 8101L, 8));
        assertEquals(frozen, fixture.frozen().getProductionConfigSnapshotJson());
        verify(simulationMaterialListMapper).selectListByWorkOrderId(9001L);
        verify(processSnapshotMapper).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(activeOrderMapper, never()).advanceOutputRuleVersion(8101L, 8);
    }

    @Test
    void recalculateOutputRulesRejectsForeignOrderAndStaleVersion() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3002L, 8101L, 7));
        assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3001L, 8101L, 6));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(existingActiveOrder(8101L, "ACTIVE", 7).setBusinessStatus("COMPLETED"));
        assertThrows(ServiceException.class, () -> service.recalculateOutputRules(3001L, 8101L, 7));
        verify(processSnapshotMapper, never()).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
    }

    @Test
    void updateRetainsZeroQuantityCandidatesOnlyForSameRecalculatedRule() {
        var old = JSON.parseObject("{\"outputCompletionMode\":\"ANY\",\"outputMaterialIds\":[10],"
                + "\"outputCandidateMaterialIds\":[10,20],\"outputRuleRecalculated\":true}");
        var next = JSON.parseObject("{\"outputCompletionMode\":\"ANY\",\"outputMaterialIds\":[10],"
                + "\"outputCandidateMaterialIds\":[20,10]}");
        MesTeamLeaderActiveOrderServiceImpl.retainRecalculatedOutputScope(old, next, "清洁");
        assertTrue(next.getBooleanValue("outputRuleRecalculated"));
        next.put("outputCandidateMaterialIds", List.of(10, 30));
        assertThrows(ServiceException.class, () ->
                MesTeamLeaderActiveOrderServiceImpl.retainRecalculatedOutputScope(old, next, "清洁"));
        next.put("outputCandidateMaterialIds", List.of(10, 20));
        next.put("outputMaterialIds", List.of(20));
        assertThrows(ServiceException.class, () ->
                MesTeamLeaderActiveOrderServiceImpl.retainRecalculatedOutputScope(old, next, "清洁"));
    }

    @Test
    void updateRetainsOrderAndRechecksPreview() {
        var order = existingActiveOrder(8101L, "ACTIVE", 7).setPqcQaSourceVersionIdsJson("[9902]");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 449L, activeRouteSnapshotJsonWithRouteIdentity(2).replace("928601", "938601"),
                publishedRegulation(9902L, 928609L, 6001L));
        when(routeVersionMapper.selectById(448L)).thenReturn(activeRouteVersion(activeRouteSnapshotJson(1)).setVersionNo("V1"));
        when(routeVersionMapper.selectActiveByRouteIdForUpdate(922119L)).thenReturn(
                activeRouteVersion(activeRouteSnapshotJsonWithRouteIdentity(2).replace("928601", "938601")).setId(449L).setVersionNo("V2"));
        when(inspectionRegulationVersionMapper.selectById(9902L)).thenReturn(publishedRegulationVersion(true, null));
        var old = frozenProcessSnapshot();
        String config = "{\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}";
        old.setProductionConfigSnapshotJson(config).setProductionConfigSnapshotSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(config));
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(old));
        var pending = updateTask(9902L).setId(8301L);
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(pending));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(any())).thenReturn(List.of(qaProcess(9902L)));
        when(inspectionRegulationItemMapper.selectListByVersionIds(any())).thenReturn(List.of(pqcItem("FIRST", 5, null)));
        var allocation = allocation(8101L, 9001L, 928601L, 6001L, "100").setId(403L).setEventId(401L).setReviewId(402L);
        when(reportAllocationMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(allocation));
        when(processPoolEventMapper.selectProductionSubmitsByIdsForUpdate(List.of(401L))).thenReturn(List.of(
                MesProProcessPoolEventDO.builder().id(401L).eventType("PRODUCTION_SUBMIT").workOrderId(9001L)
                        .routeId(922119L).routeProcessId(928601L).processId(6001L).reportOutputQuantity(new BigDecimal("100"))
                        .rawPayload("{\"materialDetails\":[{\"materialId\":1002,\"outputQuantity\":100}]}").build()));
        when(submissionReviewMapper.selectListByIdsForUpdate(List.of(402L))).thenReturn(List.of(
                MesProcessPoolSubmissionReviewDO.builder().id(402L).eventId(401L).leaderType("PRODUCTION")
                        .reviewStatus("APPROVED").reviewedAt(LocalDateTime.now()).reviewSignatureId(410L)
                        .reviewSignatureUserId(3001L).reviewSignatureSnapshotJson("{}").build()));
        var preview = service.previewUpdate(3001L, updateRequest(null));
        assertEquals("V2", preview.routeTo());
        assertTrue(preview.changes().stream().anyMatch(change -> change.impact().equals("50% → 25%")));
        assertTrue(preview.changes().stream().anyMatch(change -> change.action().equals("新增工序")));
        assertTrue(preview.changes().stream().anyMatch(change -> change.impact().contains("100 → 100")));
        pending.setDraftInspectionItemQuantityJson("{}");
        assertThrows(ServiceException.class, () -> service.updateActiveOrder(3001L, updateRequest(preview.previewHash())));
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any());
        pending.setDraftInspectionItemQuantityJson(null);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any())).thenReturn(1);
        when(processSnapshotMapper.updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenReturn(1);
        when(processSnapshotMapper.insert(any(MesProcessPoolActiveOrderProcessSnapshotDO.class))).thenReturn(1);
        when(pqcInspectionTaskMapper.updateById(any(MesPqcInspectionTaskDO.class))).thenReturn(1);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(updateTask(9902L).setRouteVersionId(449L)));
        service.updateActiveOrder(3001L, updateRequest(preview.previewHash()));
        var saved = ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).refreshActiveOrderSnapshot(saved.capture());
        assertEquals(8101L, saved.getValue().getId());
        assertEquals(449L, saved.getValue().getRouteVersionId());
        assertEquals(order.getJoinedAt(), saved.getValue().getJoinedAt());
        assertEquals(8, saved.getValue().getVersion());
        var process = ArgumentCaptor.forClass(MesProcessPoolActiveOrderProcessSnapshotDO.class);
        verify(processSnapshotMapper).updateById(process.capture());
        assertEquals(928601L, process.getValue().getRouteProcessId());
        assertEquals(938601L, process.getValue().publishedNodeId());
        verify(reportAllocationMapper, never()).deleteAllByActiveOrderId(any());
        verify(pqcInspectionTaskMapper, never()).deleteByActiveOrderId(any());
        var audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertEquals("mes.active-order.update", audit.getValue().getOperationId());
        assertEquals("新增工序", audit.getValue().getReason());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void updateOnlyQaReplacesPendingTasksAndTheirHandoffsInOriginalOrder(boolean withPackagingSet) {
        var order = existingActiveOrder(8101L, "ACTIVE", 7).setPqcQaSourceVersionIdsJson("[9902]");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(order);
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, publishedRegulation(9903L));
        var version = publishedRegulationVersion(9903L, true, null).setVersionNo("QA-2");
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L)).thenReturn(version);
        when(inspectionRegulationVersionMapper.selectByIdForUpdate(9903L)).thenReturn(version);
        when(inspectionRegulationProcessMapper.selectListByVersionIds(any())).thenReturn(List.of(qaProcess(9902L), qaProcess(9903L)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9903L)).thenReturn(defaultPqcItems(9903L));
        var items = new java.util.ArrayList<>(defaultPqcItems(9902L));
        items.addAll(defaultPqcItems(9903L));
        if (withPackagingSet) {
            stubCommonPackagingSetWithRetiredMember();
            var packaging = inspectionRegulationVersionMapper.selectById(9912L);
            var retiredMember = inspectionRegulationVersionMapper.selectById(9922L);
            when(inspectionRegulationVersionMapper.selectByIdForUpdate(9912L)).thenReturn(packaging);
            var invalidMember = MesQaInspectionRegulationVersionDO.builder()
                    .id(9922L).regulationId(9921L).lifecycleStatus("DRAFT").build();
            when(inspectionRegulationVersionMapper.selectByIdForUpdate(9922L)).thenReturn(invalidMember, retiredMember);
            var processes = new java.util.ArrayList<>(List.of(qaProcess(9902L), qaProcess(9903L)));
            for (long id : List.of(9912L, 9922L)) {
                processes.addAll(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(id)));
                items.addAll(inspectionRegulationItemMapper.selectListByVersionId(id));
            }
            when(inspectionRegulationProcessMapper.selectListByVersionIds(new LinkedHashSet<>(
                    List.of(9902L, 9903L, 9912L, 9922L)))).thenReturn(processes);
        }
        when(inspectionRegulationItemMapper.selectListByVersionIds(any())).thenReturn(items);
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(frozenProcessSnapshot()));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(updateTask(9902L)));
        var preview = service.previewUpdate(3001L, new MesActiveOrderUpdate.Request(8101L, 7, false, true,
                Map.of(), null, null, false));
        assertEquals("QA-2", preview.qaTo());
        assertEquals(withPackagingSet ? 4 : 2, preview.changes().stream().filter(change -> "新增检验".equals(change.action())).count());
        var confirm = new MesActiveOrderUpdate.Request(8101L, 7, false, true,
                Map.of(), preview.previewHash(), "修订抽样", true);
        if (withPackagingSet) {
            var changed = assertThrows(ServiceException.class, () -> service.updateActiveOrder(3001L, confirm));
            assertTrue(changed.getMessage().contains("检验规程已变化"));
            verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any());
            verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        }
        when(activeOrderMapper.refreshActiveOrderSnapshot(any())).thenReturn(1);
        when(pqcInspectionTaskMapper.updateById(any(MesPqcInspectionTaskDO.class))).thenReturn(1);
        var inserted = new java.util.ArrayList<MesPqcInspectionTaskDO>();
        when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            inserted.add(call.getArgument(0, MesPqcInspectionTaskDO.class).setId(9000L + inserted.size()));
            return 1;
        });
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(inserted);
        service.updateActiveOrder(3001L, confirm);
        assertEquals(withPackagingSet ? List.of(9903L, 9903L, 9903L, 9912L, 9922L) : List.of(9903L, 9903L, 9903L),
                inserted.stream().map(MesPqcInspectionTaskDO::getRegulationVersionId).sorted().toList());
        for (var task : inserted) {
            assertEquals(8101L, task.getActiveOrderId());
            assertEquals(448L, task.getRouteVersionId());
            assertEquals(order.getJoinedAt().toLocalDate(), task.getBusinessDate());
            verify(handoffService).pqcReady(task.getId(), 3001L);
        }
        var retired = ArgumentCaptor.forClass(MesPqcInspectionTaskDO.class);
        verify(pqcInspectionTaskMapper).updateById(retired.capture());
        assertEquals(true, retired.getValue().getSuperseded());
        assertEquals("CANCELLED", retired.getValue().getTaskStatus());
        assertEquals("修订抽样", retired.getValue().getCancelReason());
        verify(handoffService).cancelPqcHandoff(8301L, 3001L);
        verify(processSnapshotMapper, never()).updateById(any(MesProcessPoolActiveOrderProcessSnapshotDO.class));
    }

    private static MesActiveOrderUpdate.Request updateRequest(String hash) {
        return new MesActiveOrderUpdate.Request(8101L, 7, true, false, Map.of(), hash, "新增工序", hash != null);
    }

    private static MesPqcInspectionTaskDO updateTask(Long version) {
        return frozenPqcTask(8301L, "FIRST", "FIRST", 5).setRouteProcessId(null).setProcessId(null)
                .setQaRegulationId(9901L).setRegulationVersionId(version).setQaProcessId(version + 10000L)
                .setQaItemCode("FIRST-001").setInspectionItemPlanJson("{\"FIRST-001\":5}");
    }

    @Test
    void updateKeepsSignedIdentityAndAddsOnlyMissingItemsAcrossVersions() {
        var order = existingActiveOrder(8101L, "ACTIVE", 7);
        var old = updateTask(9902L).setTaskStatus("CONFIRMED").setSubmittedEventId(817L).setActualInspectionQuantity(5);
        var next = updateTask(9903L).setId(null);
        var extra = updateTask(9903L).setId(null).setQaItemCode("B").setInspectionItemPlanJson("{\"B\":5}");
        var planner = new MesActiveOrderInspectionUpdate(List.of(qaProcess(9902L), qaProcess(9903L)), List.of(
                pqcItem(9902L, "FIRST", 5, null), pqcItem(9903L, "FIRST", 5, null),
                pqcItem(9903L, "FIRST", 5, null).setItemCode("B")));
        planner.compare(order, 449L, Set.of(9902L), List.of(old), List.of(next, extra));
        assertEquals(List.of(extra), planner.additions);
        var mapping = planner.patches.get(0);
        assertNull(mapping.getSubmittedEventId());
        assertNull(mapping.getRegulationVersionId());
        assertEquals(9903L, mapping.currentRegulationVersionId());
        assertEquals(449L, mapping.currentRouteVersionId());
        assertEquals(9902L, old.getRegulationVersionId());
        assertEquals(817L, old.getSubmittedEventId());
        old.setPlanRegulationVersionId(9903L).setPlanQaProcessId(19903L).setPlanRouteVersionId(449L);
        var repeat = new MesActiveOrderInspectionUpdate(List.of(qaProcess(9902L)), List.of(pqcItem(9902L, "FIRST", 5, null)));
        repeat.compare(order.setRouteVersionId(449L), 450L, Set.of(9903L), List.of(old), List.of(old));
        assertEquals(9903L, repeat.patches.get(0).currentRegulationVersionId());
        assertEquals(450L, repeat.patches.get(0).currentRouteVersionId());
    }

    @Test
    void updateRequiresReinspectionForChangedStandardAndRejectsRemovingSignedResults() {
        var order = existingActiveOrder(8101L, "ACTIVE", 7);
        var old = updateTask(9902L).setTaskStatus("CONFIRMED").setSubmittedEventId(817L).setActualInspectionQuantity(5);
        var next = updateTask(9903L).setId(null);
        var planner = new MesActiveOrderInspectionUpdate(List.of(qaProcess(9902L), qaProcess(9903L)), List.of(
                pqcItem(9902L, "FIRST", 5, null), pqcItem(9903L, "FIRST", 5, null).setStandardText("新标准")));
        planner.compare(order, 448L, Set.of(9902L), List.of(old), List.of(next));
        assertEquals(List.of(next), planner.additions);
        assertTrue(planner.patches.get(0).getSuperseded());
        assertEquals("CONFIRMED", old.getTaskStatus());
        assertThrows(ServiceException.class, () -> planner.compare(order, 448L, Set.of(9902L), List.of(old), List.of()));
        old.setTaskStatus("SUBMITTED");
        assertThrows(ServiceException.class, () -> planner.compare(order, 448L, Set.of(9902L), List.of(old), List.of(next)));
    }

    @Test
    void updateRejectsForeignOwnerStaleVersionAndMissingConfirmation() {
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(existingActiveOrder(8101L, "ACTIVE", 8));
        assertThrows(ServiceException.class, () -> service.previewUpdate(3002L, updateRequest(null)));
        assertThrows(ServiceException.class, () -> service.previewUpdate(3001L, updateRequest(null)));
        assertThrows(ServiceException.class, () -> service.updateActiveOrder(3001L, updateRequest(null)));
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any());
    }


    @Test
    void rebuildActiveOrderWithoutEvidenceRebuildsSnapshotsFromCurrentSources() {
        stubRebuildWithoutEvidence();
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderRebuildResult result = service.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .confirmDeleteHistoricalRuntimeData(true)
                        .build());

        assertFalse(result.isHistoricalRuntimeDataDeleted());
        assertEquals(0, result.getDeletedProductionReportCount());
        assertEquals(0, result.getDeletedProductionProgressCount());
        assertEquals(0, result.getDeletedPqcInspectionResultCount());
        assertEquals(1, result.getDeletedProcessSnapshotCount());
        assertEquals(1, result.getDeletedPqcTaskCount());
        assertEquals(2, result.getRebuiltProcessSnapshotCount());
        assertEquals(0, result.getRebuiltPqcTaskCount());
        verify(pqcAggregateDetailMapper).deleteByActiveOrderId(8101L);
        verify(pqcPieceDetailMapper).deleteByTaskIds(List.of(8305L));
        verify(pqcRecordMapper).deleteByEventIds(Set.of());
        verify(submissionReviewMapper).deleteByEventIds(Set.of());
        verify(reviewCopyFieldMapper).deleteByEventIds(Set.of());
        verify(reviewCopyMapper).deleteByEventIds(Set.of());
        verify(eventRevisionDiffMapper).deleteByEventIds(Set.of());
        verify(eventRevisionMapper).deleteByEventIds(Set.of());
        verify(quantityFragmentMapper).deleteByEventIds(Set.of());
        verify(reportAllocationStateMapper).deleteByEventIds(Set.of());
        verify(reportAllocationAdjustmentAuditMapper).deleteByActiveOrderId(8101L);
        verify(reportAllocationMapper).deleteAllByActiveOrderId(8101L);
        verify(orderProcessCompletionMapper).deleteByWorkOrderId(9001L);
        verify(pqcInspectionTaskMapper).deleteByActiveOrderId(8101L);
        verify(processSnapshotMapper).deleteByActiveOrderId(8101L);
        verify(releaseApplicationMapper, never()).deleteByActiveOrderId(8101L);
        verify(processPoolEventMapper, never()).deleteActiveOrderRuntimeEventsByIds(any());
        verify(feedbackMapper, never()).deleteByIds(any());
        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(8101L, update.getId())
                        && Objects.equals(3001L, update.getLeaderUserId())
                        && Objects.equals(922119L, update.getRouteId())
                        && Objects.equals(448L, update.getRouteVersionId())
                        && Objects.equals(9902L, update.getQaRegulationVersionId())
                        && Objects.equals(7, update.getVersion())
                        && Objects.equals("ACTIVE", update.getActiveStatus())));
        verify(processSnapshotMapper).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        verify(auditMapper).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
        ArgumentCaptor<GxpAuditCommand> audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertEquals("mes.active-order.rebuild", audit.getValue().getOperationId());
        assertEquals("SYSTEM", audit.getValue().getReasonSource());
        assertEquals("7", audit.getValue().getBeforeState().getObjectVersion());
        assertEquals("8", audit.getValue().getAfterState().getObjectVersion());
        assertFalse(audit.getValue().getBeforeState().getCanonicalJson()
                .equals(audit.getValue().getAfterState().getCanonicalJson()));
        assertTrue(audit.getValue().getBeforeState().getCanonicalJson().contains("processSnapshots"));
        assertTrue(audit.getValue().getAfterState().getCanonicalJson().contains("pqcTasks"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rebuildAuditFailureRollsBackDeletedRowsAndNewSnapshots(boolean missingPolicy) {
        stubRebuildWithoutEvidence();
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:m9_rebuild_" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE m9_snapshot (id INT PRIMARY KEY)");
        jdbc.execute("CREATE TABLE m9_order (version INT)");
        jdbc.execute("CREATE TABLE m9_audit (id INT)");
        jdbc.update("INSERT INTO m9_snapshot VALUES (1)");
        jdbc.update("INSERT INTO m9_order VALUES (7)");
        when(processSnapshotMapper.deleteByActiveOrderId(8101L))
                .thenAnswer(call -> jdbc.update("DELETE FROM m9_snapshot"));
        when(processSnapshotMapper.insertBatch(any())).thenAnswer(call -> {
            jdbc.update("INSERT INTO m9_snapshot VALUES (2)");
            return true;
        });
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class)))
                .thenAnswer(call -> jdbc.update("UPDATE m9_order SET version = 8"));
        when(auditMapper.insert(any(MesProcessPoolTeamMaintenanceAuditDO.class)))
                .thenAnswer(call -> jdbc.update("INSERT INTO m9_audit VALUES (1)"));
        org.mockito.Mockito.doAnswer(call -> {
            assertEquals(2, jdbc.queryForObject("SELECT id FROM m9_snapshot", Integer.class));
            assertEquals(8, jdbc.queryForObject("SELECT version FROM m9_order", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM m9_audit", Integer.class));
            if (missingPolicy) return appendWithMissingMaintenancePolicy(call.getArgument(0));
            throw new IllegalStateException("M9 rebuild audit unavailable");
        }).when(gxpAuditService).append(any(GxpAuditCommand.class));
        var proxy = new org.springframework.aop.framework.ProxyFactory(service);
        proxy.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource),
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        try {
            var transactionalService = (MesTeamLeaderActiveOrderService) proxy.getProxy();
            RuntimeException error = assertThrows(RuntimeException.class, () ->
                    transactionalService.rebuildActiveOrder(MesTeamLeaderActiveOrderRebuildReqBO.builder()
                            .leaderUserId(3001L).activeOrderId(8101L).confirmDeleteHistoricalRuntimeData(true).build()));
            assertMaintenanceAuditFailure(error, missingPolicy, "M9 rebuild audit unavailable");
            assertEquals(1, jdbc.queryForObject("SELECT id FROM m9_snapshot", Integer.class));
            assertEquals(7, jdbc.queryForObject("SELECT version FROM m9_order", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM m9_audit", Integer.class));
        } finally {
            shutdownTestDatabase(jdbc);
        }
    }

    private void shutdownTestDatabase(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        // SHUTDOWN closes the connection; do not inspect statement warnings afterwards.
        jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<Void>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("SHUTDOWN");
            }
            return null;
        });
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenant() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
    }

    private Object appendWithMissingMaintenancePolicy(GxpAuditCommand command) {
        var writer = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditServiceImpl();
        var policies = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyOperationMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyOperationMapper", policies);
        var ledgerMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditLedgerSequenceMapper.class);
        var watermark = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditLedgerSequenceDO();
        watermark.setTenantId(1L);
        watermark.setNextLedgerSequence(1L);
        when(ledgerMapper.selectByTenantIdForUpdate(1L)).thenReturn(watermark);
        var activationMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyActivationMapper.class);
        var activation = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyActivationDO();
        activation.setPolicyVersion("M9-MISSING-OPERATION");
        when(activationMapper.selectLatestForUpdate(1L)).thenReturn(activation);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "ledgerSequenceMapper", ledgerMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyActivationMapper", activationMapper);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            return writer.append(command);
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    private void assertMaintenanceAuditFailure(RuntimeException error, boolean missingPolicy, String message) {
        if (missingPolicy) {
            assertTrue(error instanceof ServiceException);
            assertEquals(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.GXP_AUDIT_POLICY_NOT_FOUND.getCode(),
                    ((ServiceException) error).getCode());
        } else {
            assertTrue(error instanceof IllegalStateException);
            assertEquals(message, error.getMessage());
        }
    }

    @Test
    void maintenanceDraftRemainsRejectedWhileUnapprovedOperationsArePackaged() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory());
        String yaml = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/test/resources/gxp/gxp-audit-order-maintenance-policy.draft.yaml"));
        var proposal = mapper.readTree(yaml);
        assertEquals("DRAFT", proposal.path("status").asText());
        assertTrue(proposal.path("approvalReference").isNull());
        assertFalse(proposal.path("runtimeLoad").asBoolean());
        assertEquals(2, proposal.path("operations").size());
        var loader = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditPolicyBundleLoader();
        var bundle = loader.load();
        assertEquals("DRAFT", bundle.policyNode().path("status").asText());
        assertFalse(bundle.policyNode().path("policyVersion").asText().isBlank());
        assertFalse(bundle.policyNode().path("approvalReference").asText().isBlank());
        for (var operation : proposal.path("operations")) {
            assertTrue(java.util.stream.StreamSupport.stream(bundle.policyNode().path("operations").spliterator(), false)
                    .anyMatch(registered -> registered.path("operationId").asText()
                            .equals(operation.path("operationId").asText())));
        }
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                loader, "load", yaml, bundle.rawSchema()));
    }

    @Test
    void rebuildActiveOrderShouldRejectOrdersAlreadyInReleaseFlow() {
        stubRebuildHistoricalRuntimePreview(true);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(3001L)
                        .activeOrderId(8101L)
                        .confirmDeleteHistoricalRuntimeData(true)
                        .build()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED.getCode(),
                ex.getCode());
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(any());
        verify(pqcInspectionTaskMapper, never()).deleteByActiveOrderId(any());
        verify(releaseApplicationMapper, never()).deleteByActiveOrderId(any());
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
    }

    @Test
    void rebuildActiveOrderShouldResolveLatestPublishedQaVersionInsteadOfRegulationPointer() {
        stubRebuildWithoutEvidence();
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(9903L, true, null));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9903L)))
                .thenReturn(List.of(qaProcess(9903L)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9903L))
                .thenReturn(defaultPqcItems(9903L));
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        service.rebuildActiveOrder(MesTeamLeaderActiveOrderRebuildReqBO.builder()
                .leaderUserId(3001L)
                .activeOrderId(8101L)
                .confirmDeleteHistoricalRuntimeData(true)
                .build());

        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(9903L, update.getQaRegulationVersionId())));
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void simulationCopyAddShouldFreezeLatestSourcesAndPersistSimulationMetadata() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        service.addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .idempotencyKey("SIM-COPY-unit")
                .simulated(Boolean.TRUE)
                .simulationStage("LATEST_VERSION_COPY")
                .simulationRunId("SIMCOPY-unit")
                .build());

        verify(activeOrderMapper).insert(argThat((MesProcessPoolActiveOrderDO activeOrder) ->
                Boolean.TRUE.equals(activeOrder.getSimulated())
                        && Objects.equals("LATEST_VERSION_COPY", activeOrder.getSimulationStage())
                        && Objects.equals("SIMCOPY-unit", activeOrder.getSimulationRunId())
                        && Objects.equals(448L, activeOrder.getRouteVersionId())
                        && Objects.equals(9902L, activeOrder.getQaRegulationVersionId())));
        verify(processSnapshotMapper).insertBatch(argThat(snapshots -> snapshots != null
                && !snapshots.isEmpty()
                && snapshots.stream().allMatch(snapshot -> Boolean.TRUE.equals(snapshot.getSimulated())
                && Objects.equals("LATEST_VERSION_COPY", snapshot.getSimulationStage())
                && Objects.equals("SIMCOPY-unit", snapshot.getSimulationRunId())
                && Objects.equals(448L, snapshot.getRouteVersionId()))));
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        verify(pickListBindingMapper, never()).insert(any(MesProcessPoolActiveOrderPickListBindingDO.class));
    }

    @Test
    void copyLatestSimulationActiveOrderUsesFormalCurrentConfigurationWithoutCopyingLegacyPqcTasks() {
        var source = existingActiveOrder(8101L, "ACTIVE", 7)
                .setRouteVersionId(7702L).setQaRegulationId(7101L).setQaRegulationVersionId(7102L);
        var sourceWork = confirmedWorkOrder(new BigDecimal("200"))
                .setName("来源生产工单").setType(1).setOrderSourceType(1).setOrderSourceCode("ERP-9001")
                .setRequestDate(LocalDateTime.of(2026,9,1,8,0));
        var copiedWork = confirmedWorkOrder(9101L,"SIM-COPY-WO-9001-SIMCOPYunit",new BigDecimal("200"),1001L)
                .setName("来源生产工单-测试复制-SIMCOPYunit").setRequestDate(sourceWork.getRequestDate());
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(source);
        when(workOrderService.validateWorkOrderExists(9001L)).thenReturn(sourceWork);
        when(workOrderService.createWorkOrder(any())).thenReturn(9101L);
        when(workOrderService.validateWorkOrderExists(9101L)).thenReturn(copiedWork);
        when(workOrderService.validateWorkOrderExistsForUpdate(9101L)).thenReturn(copiedWork);
        stubFormalRouteQaContext(1001L,448L,publishedRegulation(9902L));
        when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(invocation -> {
            MesProcessPoolActiveOrderDO created=invocation.getArgument(0);
            created.setId(8201L);
            when(activeOrderMapper.selectById(8201L)).thenReturn(created);
            return 1;
        });
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);
        var result=service.copyLatestSimulationActiveOrder(3001L,8101L,"SIMCOPY-unit");
        assertEquals(8201L,result.getActiveOrderId());
        assertEquals(9101L,result.getWorkOrderId());
        assertEquals(448L,result.getRouteVersionId());
        assertEquals(9902L,result.getQaRegulationVersionId());
        verify(workOrderService).confirmWorkOrder(9101L);
        verify(handoffService,never()).productionReady(anyLong(),anyLong());
        verify(pqcInspectionTaskMapper,never()).selectListByActiveOrderIdForUpdate(8101L);
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        verify(processSnapshotMapper,never()).selectListByActiveOrderIdForUpdate(8101L);
        verify(simulationMaterialListMapper).selectListByProductionOrderNo("WO-9001");
    }

    @Test
    void simulationCopyKeepsPlannedMaterialsWithNewIdentityAndExplicitTestProvenance() {
        var source = confirmedWorkOrder();
        var target = confirmedWorkOrder(9101L, "SIM-COPY-WO-9001", new BigDecimal("200"), 1001L);
        var original = MesKingdeeProductionMaterialListDO.builder().id(71L).workOrderId(source.getId())
                .sourceFormId("PRD_PPBOM").sourceBillNo("ERP-BOM-1").sourceEntryId("ERP-ENTRY-1")
                .workOrderBomId(99L).productionOrderNo(source.getCode()).productionOrderLineNo(1)
                .productCode("PRODUCT-1").childMaterialId(81L).childMaterialCode("M-1")
                .childMaterialName("测试物料").childUnitName("件").requiredQuantity(new BigDecimal("10"))
                .rawPayload("ERP source evidence").build();
        when(simulationMaterialListMapper.selectListByProductionOrderNo(source.getCode())).thenReturn(List.of(original));
        when(simulationMaterialListMapper.insert(any(MesKingdeeProductionMaterialListDO.class))).thenReturn(1);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "copySimulationMaterialLists",
                source, target, "SIMCOPY-unit");
        var captor = org.mockito.ArgumentCaptor.forClass(MesKingdeeProductionMaterialListDO.class);
        verify(simulationMaterialListMapper).insert(captor.capture());
        var copied = captor.getValue();
        assertNotEquals(original.getId(), copied.getId());
        assertEquals("SIMULATION_COPY", copied.getSourceFormId());
        assertEquals("SIM-MATERIAL-9101", copied.getSourceBillNo());
        assertEquals(target.getCode(), copied.getProductionOrderNo());
        assertEquals(target.getId(), copied.getWorkOrderId());
        assertEquals(original.getChildMaterialCode(), copied.getChildMaterialCode());
        assertEquals(original.getRequiredQuantity(), copied.getRequiredQuantity());
        assertNull(copied.getWorkOrderBomId());
        assertNull(copied.getSourceModifyTime());
        assertTrue(copied.getRawPayload().contains("sourceMaterialListId"));
        assertEquals("ERP source evidence", original.getRawPayload());
        assertEquals("ERP-BOM-1", original.getSourceBillNo());
    }

    @Test
    void simulationCopyRejectsMaterialsLinkedToAnotherWorkOrder() {
        var source = confirmedWorkOrder();
        when(simulationMaterialListMapper.selectListByProductionOrderNo(source.getCode()))
                .thenReturn(List.of(MesKingdeeProductionMaterialListDO.builder().id(71L).workOrderId(999L).build()));
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "copySimulationMaterialLists", source, source, "SIMCOPY-unit"));
        verify(simulationMaterialListMapper, never()).insert(any(MesKingdeeProductionMaterialListDO.class));
    }

    @Test
    void cleanupLatestSimulationActiveOrderShouldDeleteOnlyOwnedSimulationCopyData() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), "simulation-material-test"),
                MesKingdeeProductionMaterialListDO.class);
        MesProcessPoolActiveOrderDO simulation = existingActiveOrder(8201L, "ACTIVE", 0)
                .setWorkOrderId(9101L)
                .setSimulated(Boolean.TRUE)
                .setSimulationStage("LATEST_VERSION_COPY")
                .setSimulationRunId("SIMCOPY-unit");
        when(activeOrderMapper.selectByIdForUpdate(8201L)).thenReturn(simulation);
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8201L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(List.of());
        when(orderProcessCompletionMapper.selectListByWorkOrderIdsForUpdate(List.of(9101L))).thenReturn(List.of());
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8201L)).thenReturn(List.of(
                frozenProcessSnapshot().setActiveOrderId(8201L).setWorkOrderId(9101L)));
        when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8201L))).thenReturn(List.of());
        when(pqcAggregateDetailMapper.selectListByActiveOrderId(8201L)).thenReturn(List.of());
        when(batchExecutionMapper.selectList(
                org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.conditions.Wrapper<
                        cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO>>any()))
                .thenReturn(List.of());
        when(productIssueMapper.selectCountByWorkOrderId(9101L)).thenReturn(0L);
        when(pickListBindingMapper.selectListByActiveOrderId(8201L)).thenReturn(List.of());

        service.cleanupLatestSimulationActiveOrder(3001L, 8201L);

        verify(processSnapshotMapper).deleteByActiveOrderId(8201L);
        verify(pqcInspectionTaskMapper).deleteByActiveOrderId(8201L);
        verify(workOrderBomMapper).deleteByWorkOrderId(9101L);
        verify(simulationMaterialListMapper).delete(argThat(
                (com.baomidou.mybatisplus.core.conditions.Wrapper<MesKingdeeProductionMaterialListDO> query) ->
                        query.getSqlSegment().contains("work_order_id")
                                && query.getSqlSegment().contains("source_form_id")));
        verify(workOrderMapper).deleteById(9101L);
        verify(activeOrderMapper).deleteById(8201L);
    }

    @Test
    void shouldRejectUnassignedLeaderBeforeCreatingActiveOrderOrDownstreamData() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        ServiceException denied = new ServiceException(
                ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED.getCode(),
                "当前工艺路线的生产组长是[张三]，你没有权限。");
        doThrow(denied).when(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);

        assertSame(denied, assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq())));

        verifyNoActiveOrderWrites();
        verifyNoInteractions(handoffService);
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
    }

    @Test
    void shouldRejectUnassignedLeaderBeforeReusingActiveOrderHistory() {
        assertUnassignedLeaderCannotJoinHistoricalOrder("ACTIVE");
    }

    @Test
    void shouldRejectUnassignedLeaderBeforeReactivatingRemovedOrderHistory() {
        assertUnassignedLeaderCannotJoinHistoricalOrder("REMOVED");
    }

    private void assertUnassignedLeaderCannotJoinHistoricalOrder(String status) {
        stubWorkOrderExists(confirmedWorkOrder());
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, status, 7)));
        ServiceException denied = new ServiceException(
                ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED.getCode(),
                "当前工艺路线未配置生产组长，无法加入活跃订单。");
        doThrow(denied).when(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);

        assertSame(denied, assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq())));

        verifyNoActiveOrderWrites();
        verifyNoInteractions(handoffService);
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
    }

    @Test
    void shouldAddUsingProductionRouteWhenWorkOrderProductDiffers() {
        stubWorkOrderExists(confirmedWorkOrder(9001L, "WO-9001", new BigDecimal("200"), 1002L));
        stubFormalRouteQaContext(1002L, 448L,
                publishedRegulation(9902L, 1001L, 922119L, 448L, 928609L, 6001L));
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        verify(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);
        verify(handoffService).productionReady(8101L, activeOrderReq().getLeaderUserId());
        verify(routeProductMapper).selectListByItemIds(List.of(1002L));
        verify(inspectionRegulationMapper).selectListByDccProjectCodeIds(List.of(147L));
        ArgumentCaptor<MesProcessPoolActiveOrderDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderDO.class);
        verify(activeOrderMapper).insert(captor.capture());
        assertEquals(922119L, captor.getValue().getRouteId());
        assertEquals(448L, captor.getValue().getRouteVersionId());
    }

    @Test
    void shouldRejectAddWithoutFormalProductRouteBinding() {
        stubWorkOrderExists(confirmedWorkOrderWithPlannedStart());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("缺少产品工艺路线绑定"));
        verify(workOrderService).validateWorkOrderExistsForUpdate(9001L);
        verify(workOrderService, never()).validateWorkOrderConfirmed(any());
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldAllowUnconfirmedWorkOrderWhenProductionRouteExists() {
        MesProWorkOrderDO draftWorkOrder = confirmedWorkOrderWithPlannedStart();
        draftWorkOrder.setStatus(0);
        stubWorkOrderExists(draftWorkOrder);
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        stubSuccessfulActiveOrderInsert();

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD, result.getAction());
        verify(workOrderService, never()).validateWorkOrderConfirmed(any());
    }

    @Test
    void shouldRejectNewActiveOrderWhenPublishedQaIsMissingWithoutAnyWrite() {
        stubWorkOrderExists(confirmedWorkOrderWithPlannedStart());
        stubFormalRouteQaContext(1001L, 448L);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));

        assertEquals(ErrorCodeConstants.PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED.getCode(), ex.getCode());
        verifyNoActiveOrderWrites();
    }

    @Test
    void failedSecondInspectionInsertAbortsJoinBeforeAuditAndHandoff() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("10")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        var dataSource = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:pqc_join_" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE join_writes (kind VARCHAR(16))");
        when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(call -> {
            call.getArgument(0, MesProcessPoolActiveOrderDO.class).setId(8101L);
            return jdbc.update("INSERT INTO join_writes VALUES ('ORDER')");
        });
        when(processSnapshotMapper.insertBatch(any())).thenAnswer(call ->
                jdbc.update("INSERT INTO join_writes VALUES ('SNAPSHOT')") == 1);
        when(pqcInspectionTaskMapper.insert(any(MesPqcInspectionTaskDO.class)))
                .thenAnswer(call -> jdbc.update("INSERT INTO join_writes VALUES ('TASK')"))
                .thenAnswer(call -> {
                    assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM join_writes", Integer.class));
                    return 0;
                });
        var proxy = new org.springframework.aop.framework.ProxyFactory(service);
        proxy.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource),
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        try {
            var transactional = (MesTeamLeaderActiveOrderService) proxy.getProxy();
            var failure = assertThrows(IllegalStateException.class, () -> transactional.addActiveOrder(activeOrderReq()));
            assertTrue(failure.getMessage().contains("创建PQC检验任务失败"));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM join_writes", Integer.class));
        } finally {
            shutdownTestDatabase(jdbc);
        }
        verify(pqcInspectionTaskMapper, times(2)).insert(any(MesPqcInspectionTaskDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
        verifyNoInteractions(handoffService);
    }

    @Test
    void shouldReturnExistingActiveOrderWhenSameWorkOrderRouteVersionAlreadyActive() {
        stubWorkOrderExists(confirmedWorkOrder());
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "ACTIVE", 0)));

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_REUSE, result.getAction());
        verify(routeProductMapper, never()).selectListByItemIds(any());
        verify(routeVersionMapper, never()).selectListByRouteIds(any());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void releasedHistoryCannotBeOfferedOrInsertedAsANewActiveOrder() {
        var order = confirmedWorkOrder();
        var released = existingActiveOrder(8101L, "CLOSED", 2);
        released.setBusinessStatus("RELEASED");
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any())).thenReturn(List.of(order));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of(released));
        var candidates = service.searchActiveOrderCandidates(3001L, "WO-9");
        assertEquals(1, candidates.size());
        assertFalse(candidates.get(0).isEligible());
        assertTrue(candidates.get(0).getIneligibleReason().contains("已关闭或已放行"));

        stubWorkOrderExists(order);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(released));
        var failure = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_CLOSED_ADMISSION_FORBIDDEN.getCode(), failure.getCode());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verifyNoInteractions(handoffService);
    }

    @Test
    void releasedWorkOrderWithoutClosedHistoryCannotBeOfferedOrInserted() {
        MesProWorkOrderDO released = confirmedWorkOrder().setReleaseDecisionId(8801L);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any())).thenReturn(List.of(released));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));

        MesTeamLeaderActiveOrderCandidateBO candidate = service.searchActiveOrderCandidates(3001L, "WO-9").get(0);

        assertFalse(candidate.isEligible());
        assertEquals("生产工单已放行，不能重新加入活跃订单", candidate.getIneligibleReason());

        MesProWorkOrderDO locked = confirmedWorkOrder().setReleaseDecisionId(8801L);
        when(workOrderService.validateWorkOrderExistsForUpdate(9001L)).thenReturn(locked);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(exception.getMessage().contains("已放行"));
        InOrder locks = inOrder(localTestRunSourceGuard, nonconformanceReviewService, workOrderService,
                activeOrderMapper);
        locks.verify(workOrderService).validateWorkOrderExistsForUpdate(9001L);
        locks.verify(localTestRunSourceGuard).requireProductionAdmission(locked);
        locks.verify(nonconformanceReviewService).ensureWorkOrderNotFrozen(9001L, "加入活跃订单");
        locks.verify(activeOrderMapper).selectHistoryByWorkOrderIdForUpdate(9001L);
        verifyNoActiveOrderWrites();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"NONE", "REMOVED"})
    void releasedAtAloneBlocksAdmissionAndRecoveryWithoutClosedHistory(String historyStatus) {
        MesProWorkOrderDO released = confirmedWorkOrder().setReleasedAt(LocalDateTime.of(2026, 12, 18, 9, 0));
        List<MesProcessPoolActiveOrderDO> history = "NONE".equals(historyStatus) ? List.of()
                : List.of(existingActiveOrder(8101L, "REMOVED", 7));
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any())).thenReturn(List.of(released));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(history);
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));

        assertTrue(service.searchActiveOrderCandidates(3001L, "WO-9").get(0)
                .getIneligibleReason().contains("已放行"));

        when(workOrderService.validateWorkOrderExistsForUpdate(9001L)).thenReturn(released);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(history);

        assertTrue(assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()))
                .getMessage().contains("已放行"));
        verifyNoActiveOrderWrites();
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
    }

    @Test
    void pendingMigrationReplanBlocksCandidateAndSubmissionBeforeNewAdmission() {
        MesProWorkOrderDO order = confirmedWorkOrder();
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any())).thenReturn(List.of(order));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(routeProductMapper.selectPendingMigrationReplanIds(List.of(9001L), false))
                .thenReturn(List.of(9001L));

        MesTeamLeaderActiveOrderCandidateBO candidate = service.searchActiveOrderCandidates(3001L, "WO-9").get(0);

        assertFalse(candidate.isEligible());
        assertTrue(candidate.getIneligibleReason().contains("先重排"));

        stubWorkOrderExists(order);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of());
        when(routeProductMapper.selectPendingMigrationReplanIds(List.of(9001L), true))
                .thenReturn(List.of(9001L));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(exception.getMessage().contains("先重排"));
        verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), false);
        verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), true);
        verifyNoActiveOrderWrites();
        InOrder locks = inOrder(workOrderService, routeMapper, routeStartAuthorizationService, routeProductMapper);
        locks.verify(workOrderService).validateWorkOrderExistsForUpdate(9001L);
        locks.verify(routeMapper).selectByIdForUpdate(922119L);
        locks.verify(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);
        locks.verify(routeProductMapper).lockAdmissionVersion(9001L, 1001L, 922119L, 448L);
        locks.verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), true);
    }

    @Test
    void migrationReplanCandidateCheckUsesOneBatchAndKeepsReusableOrders() {
        var first = confirmedWorkOrder();
        var second = confirmedWorkOrder(9002L, "WO-9002", BigDecimal.TEN, 1001L);
        var reusable = confirmedWorkOrder(9003L, "WO-9003", BigDecimal.TEN, 1001L);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any()))
                .thenReturn(List.of(first, second, reusable));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L, 9002L, 9003L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "ACTIVE", 1).setWorkOrderId(9003L)));
        when(routeProductMapper.selectPendingMigrationReplanIds(List.of(9001L, 9002L), false))
                .thenReturn(List.of(9001L, 9002L));

        var candidates = service.searchActiveOrderCandidates(3001L, "WO-9");

        assertEquals(3, candidates.size());
        assertEquals(9003L, candidates.get(0).getWorkOrderId());
        assertTrue(candidates.get(0).isEligible());
        assertEquals("REUSABLE", candidates.get(0).getCandidateState());
        assertTrue(candidates.subList(1, 3).stream().allMatch(candidate -> !candidate.isEligible()
                && candidate.getIneligibleReason().contains("先重排")));
        verify(routeProductMapper, times(1)).selectPendingMigrationReplanIds(any(), eq(false));
        verify(routeProductMapper, never()).selectPendingMigrationReplanIds(any(), eq(true));
    }

    @Test
    void pendingMigrationDoesNotBypassAuthorizationOrBlockExistingActiveReuse() {
        stubWorkOrderExists(confirmedWorkOrder());
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "ACTIVE", 0)));
        var denied = new ServiceException(104000001, "无权加入工艺路线");
        doThrow(denied).when(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);

        assertSame(denied, assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq())));
        org.mockito.Mockito.doNothing().when(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);

        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_REUSE,
                service.addActiveOrder(activeOrderReq()).getAction());
        verify(routeStartAuthorizationService, times(2)).assertCanJoinRoute(3001L, 922119L);
        verify(routeProductMapper, never()).selectPendingMigrationReplanIds(any(), eq(true));
        verifyNoActiveOrderWrites();
    }

    @Test
    void replannedFinishedErpWorkOrderCanJoinWithoutConfirmedStatus() {
        stubWorkOrderExists(confirmedWorkOrder().setStatus(MesProWorkOrderStatusEnum.FINISHED.getStatus()));
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        stubSuccessfulActiveOrderInsert();

        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD,
                service.addActiveOrder(activeOrderReq()).getAction());

        verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), true);
        verify(workOrderService, never()).validateWorkOrderConfirmed(any());
        verify(activeOrderMapper).insert(any(MesProcessPoolActiveOrderDO.class));
    }

    @Test
    void versionUpgradeAdmissionKeepsItsSeparateHistoryAndReplanRules() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        stubSuccessfulActiveOrderInsert();

        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_ADD,
                service.addActiveOrder(activeOrderReq().setForceNewVersionUpgradeOrder(true)).getAction());

        verify(activeOrderMapper, never()).selectHistoryByWorkOrderIdForUpdate(anyLong());
        verify(routeProductMapper, never()).selectPendingMigrationReplanIds(any(), eq(true));
        verify(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);
    }

    @Test
    void pendingMigrationReplanBlocksRemovedCandidateAndRecoveryBeforeWrites() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        var removed = existingActiveOrder(8101L, "REMOVED", 7);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any()))
                .thenReturn(List.of(confirmedWorkOrder()));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L))).thenReturn(List.of(removed));
        when(routeProductMapper.selectPendingMigrationReplanIds(List.of(9001L), false))
                .thenReturn(List.of(9001L));

        var candidate = service.searchActiveOrderCandidates(3001L, "WO-9").get(0);
        assertFalse(candidate.isEligible());
        assertTrue(candidate.getIneligibleReason().contains("先重排"));

        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(removed));
        when(routeProductMapper.selectPendingMigrationReplanIds(List.of(9001L), true))
                .thenReturn(List.of(9001L));

        assertTrue(assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()))
                .getMessage().contains("先重排"));
        verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), true);
        verifyNoActiveOrderWrites();
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(any());
        verifyNoInteractions(handoffService);
    }

    @Test
    void frozenOrVoidedWorkOrderCannotReuseAnExistingActiveOrder() {
        var order = confirmedWorkOrder();
        order.setTemporaryFrozen(true);
        when(workOrderMapper.selectCandidatesByKeyword(eq("WO-9"), any(), any())).thenReturn(List.of(order));
        when(activeOrderMapper.selectHistoryByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(existingActiveOrder(8101L, "ACTIVE", 0)));
        var candidates = service.searchActiveOrderCandidates(3001L, "WO-9");
        assertFalse(candidates.get(0).isEligible());
        assertTrue(candidates.get(0).getIneligibleReason().contains("冻结或作废"));
        stubWorkOrderExists(order);
        var blocked = new ServiceException(1040760393, "作废处置禁止加入");
        doThrow(blocked).when(nonconformanceReviewService).ensureWorkOrderNotFrozen(9001L, "加入活跃订单");
        assertSame(blocked, assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq())));
        verify(activeOrderMapper, never()).selectHistoryByWorkOrderIdForUpdate(anyLong());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verifyNoInteractions(handoffService);
    }

    @Test
    void shouldReturnExistingActiveOrderWhenConcurrentInsertHitsUniqueKey() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(9001L, 922119L, 448L))
                .thenReturn(null, existingActiveOrder(8102L, "ACTIVE", 0));
        when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class)))
                .thenThrow(new DuplicateKeyException("uk_mes_pp_active_order"));

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8102L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_REUSE, result.getAction());
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void recoveryChecksTargetPermissionAndCurrentBindingBeforeRestoringSnapshots() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        var removed = existingActiveOrder(8101L, "REMOVED", 7).setRouteId(922118L);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(removed));
        when(routeProductMapper.lockAdmissionVersion(9001L, 1001L, 922119L, 448L)).thenReturn(null);

        var failure = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(failure.getMessage().contains("产品工艺绑定或版本已变化"));
        verify(routeStartAuthorizationService).assertCanJoinRoute(3001L, 922119L);
        verifyNoActiveOrderWrites();
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
    }

    @Test
    void shouldReactivateRemovedActiveOrderWhenSameWorkOrderRouteVersionIsJoinedAgain() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());
        verify(activeOrderMapper).reactivateRemovedActiveOrder(
                eq(8101L), eq(3001L), eq(7), any(LocalDateTime.class), eq(1L));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(8101L, update.getId())
                        && Objects.equals(9902L, update.getQaRegulationVersionId())));
        verify(routeProductMapper).selectPendingMigrationReplanIds(List.of(9001L), true);
        verify(processSnapshotMapper).insertBatch(any());
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
        verify(inspectionRegulationMapper, never()).selectByDccProjectCodeId(any());
        verify(auditMapper).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
    }

    @Test
    void shouldRejectReactivatingRemovedOrderWhenCompletionBackfillExists() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        lenient().when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        lenient().when(completionReceiptMapper.selectByActiveOrderIdForUpdate(8101L)).thenReturn(null);
        lenient().when(completionBackfillMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(MesProcessPoolActiveOrderCompletionBackfillDO.builder()
                        .id(8704L).activeOrderId(8101L).workOrderId(9001L)
                        .backfillType(MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_PROCESS_INSPECTION)
                        .status(MesProcessPoolActiveOrderCompletionReceiptDO.STATUS_SUCCESS)
                        .build()));
        lenient().when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        lenient().when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        lenient().when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertNotNull(ex);
        verify(completionReceiptMapper).selectByActiveOrderIdForUpdate(8101L);
        verify(completionBackfillMapper).selectListByActiveOrderIdForUpdate(8101L);
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void shouldAppendUnifiedGxpAuditAfterActualActiveOrderRecovery() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        MesProcessPoolActiveOrderDO removed = existingActiveOrder(8101L, "REMOVED", 7);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(removed));
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand command = auditCaptor.getValue();
        assertEquals("mes.active-order.restore", command.getOperationId());
        assertEquals("MES_ACTIVE_ORDER:8101", command.getSubjectId());
        assertEquals("9", command.getSubjectVersion());
        assertEquals("ACTIVE_ORDER:8101:RESTORE:9", command.getIdempotencyKey());
        assertEquals("cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#addActiveOrder",
                command.getSourceLocator());
        assertEquals("PRESENT", command.getBeforeState().getState());
        assertTrue(command.getBeforeState().getCanonicalJson().contains("\"activeStatus\":\"REMOVED\""));
        assertTrue(command.getBeforeState().getCanonicalJson().contains("\"workOrderId\":9001"));
        assertTrue(command.getBeforeState().getCanonicalJson().contains("\"version\":7"));
        assertEquals("PRESENT", command.getAfterState().getState());
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"activeStatus\":\"ACTIVE\""));
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"workOrderId\":9001"));
        assertTrue(command.getAfterState().getCanonicalJson().contains("\"version\":9"));
    }

    @Test
    void shouldReactivateFrozenRemovedOrderBeforeResolvingRepublishedRoute() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubFormalRouteQaContext(1001L, 627L, publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());
        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());

        verify(activeOrderMapper).reactivateRemovedActiveOrder(
                eq(8101L), eq(3001L), eq(7), any(LocalDateTime.class), eq(1L));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(627L, update.getRouteVersionId())
                        && Objects.equals(9902L, update.getQaRegulationVersionId())));
        verify(processSnapshotMapper).insertBatch(any());
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void shouldReactivateFrozenRemovedOrderWhenCurrentRouteSourceIsUnavailable() {
        stubWorkOrderExists(confirmedWorkOrder());
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(exception.getMessage().contains("缺少产品工艺路线绑定"));
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void shouldReactivateRemovedOrderByRebuildingLatestPublishedQaVersion() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(9903L, true, null));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9903L)))
                .thenReturn(List.of(qaProcess(9903L)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9903L))
                .thenReturn(defaultPqcItems(9903L));
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(frozenPqcTasks());
        when(processPoolEventMapper.selectListPqcByTaskId(any(), any())).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());
        verify(pqcInspectionTaskMapper).deleteByActiveOrderId(8101L);
        verify(processSnapshotMapper).deleteByActiveOrderId(8101L);
        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(8101L, update.getId())
                        && Objects.equals(9903L, update.getQaRegulationVersionId())));
        verify(pqcInspectionTaskMapper, atLeastOnce()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void shouldRecoverRemovedOrderWithBrokenHistoricalQaLockByRebuildingLatestPublishedQaVersion() {
        stubWorkOrderExists(confirmedWorkOrder(new BigDecimal("200")));
        stubFormalRouteQaContext(1001L, 448L, activeRouteSnapshotJson(2),
                publishedRegulation(9902L, 928609L, 6001L));
        MesProcessPoolActiveOrderDO removed = existingActiveOrder(8101L, "REMOVED", 7);
        removed.setQaRegulationVersionId(null);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(removed));
        when(inspectionRegulationVersionMapper.selectLatestPublishedByRegulationId(9901L))
                .thenReturn(publishedRegulationVersion(9903L, true, null));
        when(inspectionRegulationProcessMapper.selectListByVersionIds(List.of(9903L)))
                .thenReturn(List.of(qaProcess(9903L)));
        when(inspectionRegulationItemMapper.selectListByVersionId(9903L))
                .thenReturn(defaultPqcItems(9903L));
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());
        verify(inspectionRegulationVersionMapper, never()).selectById(null);
        verify(activeOrderMapper).refreshActiveOrderSnapshot(argThat((MesProcessPoolActiveOrderDO update) ->
                Objects.equals(8101L, update.getId())
                        && Objects.equals(9903L, update.getQaRegulationVersionId())));
        assertTrue(insertedInspectionTasks().stream().allMatch(task -> task.getRegulationVersionId().equals(9903L)));
    }

    @Test
    void shouldRejectAmbiguousActiveOrderHistoryBeforeResolvingCurrentRoute() {
        stubWorkOrderExists(confirmedWorkOrder());
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(
                existingActiveOrder(8101L, "REMOVED", 7),
                existingActiveOrder(8102L, "REMOVED", 3)));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(exception.getMessage().contains("多条历史记录"));
        verify(routeProductMapper, never()).selectListByItemIds(any());
        verify(routeVersionMapper, never()).selectListByRouteIds(any());
        verifyNoActiveOrderWrites();
    }

    @Test
    void shouldRejectRemovedOrderWhenCurrentDccProjectIsDisabled() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L))
                .thenReturn(List.of(existingActiveOrder(8101L, "REMOVED", 7)));
        when(dccProjectCodeMapper.selectById(147L)).thenReturn(DccProjectCodeDO.builder()
                .id(147L).productMasterId(11L).projectCode("ID").status("DISABLE").build());

        ServiceException exception = assertThrows(ServiceException.class, () -> service.addActiveOrder(activeOrderReq()));

        assertTrue(exception.getMessage().contains("DCC 项目代码不存在或已停用"));
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
        verify(inspectionRegulationMapper, never()).selectListByDccProjectCodeIds(any());
    }

    @Test
    void shouldAddActiveOrderUsingProjectDespiteDifferentShowroomMaster() {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        when(routeProductMapper.selectListByRouteId(922119L)).thenReturn(List.of(
                MesProRouteProductDO.builder().id(7001L).routeId(922119L).itemId(1001L).build()));
        when(itemMapper.selectListByIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L).productMasterId(11L).build()));
        when(dccProjectCodeMapper.selectById(147L)).thenReturn(DccProjectCodeDO.builder()
                .id(147L).productMasterId(12L).projectCode("ID").status("ENABLE").build());

        stubSuccessfulActiveOrderInsert();
        var result = service.addActiveOrder(activeOrderReq());
        assertEquals(8101L, result.getActiveOrderId());
        verify(activeOrderMapper).insert(argThat((MesProcessPoolActiveOrderDO order) ->
                Objects.equals(147L, order.getDccProjectCodeId())));
    }

    @Test
    void shouldListActiveOrdersWithFormalRouteDisplayFieldsUsingBatchQueries() {
        List<MesProcessPoolActiveOrderDO> activeOrderRows = List.of(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                .build());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(activeOrderRows);
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder()));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(abnormalStateService.findLatestOpenByWorkOrderIds(List.of(9001L))).thenReturn(Map.of(9001L,
                MesProcessPoolWorkOrderAbnormalDO.builder()
                        .id(8801L)
                        .workOrderId(9001L)
                        .abnormalDescription("设备停机")
                        .reportStatus(MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_REPORTED)
                        .reportedAt(LocalDateTime.of(2026, 8, 7, 11, 0))
                        .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(processSnapshots(8101L, 9001L, 10));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals(8101L, activeOrders.get(0).getId());
        assertEquals("WO-9001", activeOrders.get(0).getWorkOrderCode());
        assertEquals("BATCH-9001", activeOrders.get(0).getBatchCode());
        assertEquals("球囊扩张压力泵", activeOrders.get(0).getProductName());
        assertEquals("AW.107.02.01.2010", activeOrders.get(0).getProductCode());
        assertEquals(new BigDecimal("200"), activeOrders.get(0).getQuantity());
        assertEquals("按压式球囊扩充压力泵工艺路线", activeOrders.get(0).getRouteName());
        assertEquals("V1", activeOrders.get(0).getRouteVersionNo());
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(0).getProductionProgressPercent());
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(0).getInspectionProgressPercent());
        assertFalse(activeOrders.get(0).getFormalProductionReviewComplete());
        assertNull(activeOrders.get(0).getReleaseApplyBlockReason());
        assertTrue(activeOrders.get(0).getAbnormal());
        assertEquals("设备停机", activeOrders.get(0).getAbnormalReason());
        assertEquals(LocalDateTime.of(2026, 8, 7, 11, 0), activeOrders.get(0).getAbnormalReportedAt());
        verify(activeOrderMapper).selectActiveListByLeader(3001L);
        verify(routeMapper).selectBatchIds(List.of(922119L));
        verify(routeVersionMapper).selectBatchIds(List.of(448L));
        verify(workOrderMapper).selectBatchIds(List.of(9001L));
        verify(itemMapper).selectBatchIds(List.of(1001L));
        verify(activeOrderMapper, never()).selectActiveList();
        verify(scheduleOrderProcessMapper, never()).selectListByScheduleOrderId(any());
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(scheduleOrderMapper, never()).selectEffectiveListByWorkOrderIds(any());

        var completions = processSnapshots(8101L, 9001L, 10).stream().map(snapshot ->
                MesProcessPoolOrderProcessCompletionDO.builder().id(snapshot.getRouteProcessId())
                        .workOrderId(9001L).routeProcessId(snapshot.getRouteProcessId()).processId(snapshot.getProcessId())
                        .targetQuantity(new BigDecimal("200")).confirmedQuantity(new BigDecimal("200"))
                        .completionStatus("COMPLETED").lastEventId(1L).lastReviewId(2L)
                        .sourceEventIdsJson("[1]").sourceAllocationIdsJson("[3]").aggregateHash("hash").build()).toList();
        when(orderProcessCompletionMapper.selectListByWorkOrderIds(List.of(9001L))).thenReturn(completions);
        var reviewed = service.listActiveOrders(3001L).get(0);
        assertTrue(reviewed.getFormalProductionReviewComplete());
        assertNull(reviewed.getReleaseApplyBlockReason());

        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder().setBatchCode(null)));
        var withoutBatch = service.listActiveOrders(3001L).get(0);
        assertTrue(withoutBatch.getFormalProductionReviewComplete());
        assertTrue(withoutBatch.getReleaseApplyBlockReason().contains("缺少正式生产批号"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "50,0,true,true,5.000000", "100,0,true,true,10.000000", "50,50,true,true,10.000000",
            "200,0,true,true,10.000000", "50,0,false,true,0.000000",
            // 有输出物料时按系数折算并向下取整；无输出物料时使用原始报工数量。
            "99.999999,0,true,true,9.900000", "99.999999,0,true,false,9.999999"
    })
    void productionProgressAveragesApprovedQuantityAcrossTenProcesses(
            String firstQuantity, String secondQuantity, boolean approved, boolean hasOutputMaterial, String expected) {
        var order = MesProcessPoolActiveOrderDO.builder().id(8101L).workOrderId(9001L)
                .routeId(922119L).routeVersionId(448L).erpFixedQuantitySnapshot(new BigDecimal("100")).build();
        var snapshots = processSnapshots(8101L, 9001L, 10);
        snapshots.forEach(snapshot -> snapshot.setErpFixedQuantitySnapshot(new BigDecimal("100"))
                .setPlannedQuantitySnapshot(new BigDecimal("100")));
        if (!hasOutputMaterial) {
            snapshots.forEach(snapshot -> snapshot.setProductionConfigSnapshotJson("{\"outputMaterialIds\":[]}"));
        }
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(snapshots);
        var allocations = new java.util.ArrayList<MesProcessPoolReportAllocationDO>();
        allocations.add(allocation(8101L, 9001L, 5001L, 6001L, firstQuantity));
        if (new BigDecimal(secondQuantity).signum() > 0) {
            allocations.add(allocation(8101L, 9001L, 5002L, 6002L, secondQuantity));
        }
        stubProductionAllocations(allocations);
        if (!approved) when(submissionReviewMapper.selectBatchIds(List.of(72001L))).thenReturn(List.of());
        java.util.Map<Long, ?> result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "loadActiveOrderProgress", List.of(order), java.util.Map.of());
        BigDecimal percent = org.springframework.test.util.ReflectionTestUtils.invokeMethod(result.get(8101L),
                "productionProgressPercent");
        assertEquals(new BigDecimal(expected), percent);
    }

    @Test
    void fullyReportedOrderDoesNotCountPendingReportsAsApproved() {
        var order = MesProcessPoolActiveOrderDO.builder().id(8101L).workOrderId(9001L)
                .routeId(922119L).routeVersionId(448L).erpFixedQuantitySnapshot(new BigDecimal("200")).build();
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(processSnapshots(8101L, 9001L, 2));
        stubProductionAllocations(List.of(allocation(8101L, 9001L, 5001L, 6001L, "230"),
                allocation(8101L, 9001L, 5002L, 6002L, "200")));
        when(submissionReviewMapper.selectBatchIds(List.of(72001L, 72002L))).thenReturn(List.of());

        Map<Long, ?> result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "loadActiveOrderProgress", List.of(order), Map.of());
        assertEquals(new BigDecimal("100.000000"), org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(result.get(8101L), "reportedProductionProgressPercent"));
        assertEquals(new BigDecimal("0.000000"), org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(result.get(8101L), "productionProgressPercent"));
    }

    @Test
    void shouldListActiveOrdersWithProductionProgressByFormalProcessAndInspectionProgressByFixedPqcTasks() {
        List<MesProcessPoolActiveOrderDO> activeOrderRows = List.of(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                .build());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(activeOrderRows);
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder()));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(processSnapshots(8101L, 9001L, 10));
        stubProductionAllocations(List.of(
                allocation(8101L, 9001L, 5001L, 6001L, "200"),
                allocation(8101L, 9001L, 5002L, 6002L, "199"),
                allocation(8101L, 9001L, 5099L, 6099L, "200")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of(
                pqcTask(8101L, 5003L, 6003L, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED),
                pqcTask(8101L, 5004L, 6004L, MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED),
                pqcTask(8101L, 5005L, 6005L, MesPqcInspectionTaskDO.TASK_STATUS_PENDING)));

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals(new BigDecimal("19.950000"), activeOrders.get(0).getProductionProgressPercent());
        assertEquals(new BigDecimal("33.333333"), activeOrders.get(0).getInspectionProgressPercent());
        verify(processSnapshotMapper).selectListByActiveOrderIds(List.of(8101L));
        verify(reportAllocationMapper).selectListByActiveOrderIds(List.of(8101L));
        verify(pqcInspectionTaskMapper).selectInitialListByActiveOrderIds(List.of(8101L));

        // Submitted quantities still reserve capacity, but only approved quantities advance completion.
        var review = MesProcessPoolSubmissionReviewDO.builder().id(72001L).eventId(71001L)
                .leaderType("PRODUCTION").reviewedAt(java.time.LocalDateTime.now())
                .reviewSignatureId(51L).reviewSignatureUserId(20L).reviewSignatureSnapshotJson("{}")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED).build();
        when(submissionReviewMapper.selectBatchIds(List.of(72001L, 72002L, 72003L)))
                .thenReturn(List.of(), List.of(review));
        var pending = service.listActiveOrders(3001L).get(0);
        assertEquals(new BigDecimal("19.950000"), pending.getReportedProductionProgressPercent());
        assertEquals(new BigDecimal("0.000000"), pending.getProductionProgressPercent());
        assertEquals(activeOrders.get(0).getProcessRemainingQuantities(), pending.getProcessRemainingQuantities());
        assertEquals(new BigDecimal("0.000000"), service.listActiveOrders(3001L).get(0).getProductionProgressPercent());
        review.setReviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED);
        var partiallyApproved = service.listActiveOrders(3001L).get(0);
        assertEquals(new BigDecimal("19.950000"), partiallyApproved.getReportedProductionProgressPercent());
        assertEquals(new BigDecimal("10.000000"), partiallyApproved.getProductionProgressPercent());
    }

    @Test
    void shouldListActiveOrdersWithPerProcessRemainingAndQuantityConflictAfterOverage() {
        List<MesProcessPoolActiveOrderDO> activeOrderRows = List.of(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                .build());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(activeOrderRows);
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder(new BigDecimal("100"))));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(List.of(
                processSnapshot(8101L, 9001L, 5001L, 6001L, "100.000000")
                        .setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1},\"lossCoefficient\":1}"),
                processSnapshot(8101L, 9001L, 5002L, 6002L, "100.000000")
                        .setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1},\"lossCoefficient\":1}")));
        List<MesProProcessPoolEventDO> events = stubProductionAllocations(List.of(
                allocation(8101L, 9001L, 5001L, 6001L, "70"),
                allocation(8101L, 9001L, 5002L, 6002L, "130")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals(2, activeOrders.get(0).getProcessRemainingQuantities().size());
        assertEquals(5001L, activeOrders.get(0).getProcessRemainingQuantities().get(0).getRouteProcessId());
        assertEquals(6001L, activeOrders.get(0).getProcessRemainingQuantities().get(0).getProcessId());
        assertEquals(new BigDecimal("100.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(0).getPlannedQuantity());
        assertEquals(new BigDecimal("70.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(0).getAllocatedQuantity());
        assertEquals(new BigDecimal("30.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(0).getRemainingQuantity());
        assertEquals(new BigDecimal("0.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(1).getRemainingQuantity());
        assertFalse(activeOrders.get(0).getProcessRemainingQuantities().get(0).getQuantityConflict());
        assertEquals(new BigDecimal("100.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(1).getUpperQuantity());
        assertTrue(activeOrders.get(0).getProcessRemainingQuantities().get(1).getQuantityConflict());
        assertEquals(new BigDecimal("30.000000"),
                activeOrders.get(0).getProcessRemainingQuantities().get(1).getOverageQuantity());
        assertTrue(activeOrders.get(0).getHasQuantityConflict());
        assertTrue(activeOrders.get(0).getQuantityConflict());
        assertEquals(1, activeOrders.get(0).getQuantityConflictProcessCount());
        assertEquals(new BigDecimal("30.000000"), activeOrders.get(0).getOverageQuantity());
        assertFalse(activeOrders.get(0).getHasParameterAbnormal());

        JSONObject payload = JSONObject.parseObject(events.get(0).getRawPayload());
        payload.put("deviceParameterReadings", List.of(Map.of(
                "value", 0, "lowerLimit", 1, "upperLimit", 1000, "parameterStatus", "BELOW_LOWER")));
        events.get(0).setRawPayload(payload.toJSONString());
        MesTeamLeaderActiveOrderRow warned = service.listActiveOrders(3001L).get(0);
        assertTrue(warned.getHasParameterAbnormal());
        assertTrue(warned.getHasQuantityConflict());
        assertFalse(Boolean.TRUE.equals(warned.getAbnormal()), "参数警示不能变成人工异常或阻断放行");
        assertFalse(Boolean.TRUE.equals(warned.getReadBlocked()));
        assertEquals(activeOrders.get(0).getProductionProgressPercent(), warned.getProductionProgressPercent());

        // 读取修改后的正式原值，异常已消除时不保留旧警示。
        payload.put("deviceParameterReadings", List.of(Map.of(
                "value", 500, "lowerLimit", 1, "upperLimit", 1000, "parameterStatus", "NORMAL")));
        events.get(0).setRawPayload(payload.toJSONString());
        assertFalse(service.listActiveOrders(3001L).get(0).getHasParameterAbnormal());

        payload.put("deviceParameterReadings", List.of(Map.of(
                "value", "纯化水", "textValue", "纯化水", "parameterStatus", "NORMAL")));
        events.get(0).setRawPayload(payload.toJSONString());
        assertFalse(service.listActiveOrders(3001L).get(0).getHasParameterAbnormal());

        payload.put("deviceParameterReadings", List.of(Map.of("parameterStatus", "ABOVE_UPPER", "value", 1001)));
        events.get(0).setRawPayload(payload.toJSONString());
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());
        assertFalse(service.listActiveOrders(3001L).get(0).getHasParameterAbnormal(),
                "已移除分配的记录不能继续给原订单报参数异常");
    }

    @Test
    void shouldRecognizeProductionParameterWarningsInProcessAndMaterialReadingsWithoutChangingValues() {
        for (String reading : List.of(
                "{\"value\":0,\"lowerLimit\":1,\"upperLimit\":1000,\"parameterStatus\":\"BELOW_LOWER\"}",
                "{\"value\":1001,\"lowerLimit\":1,\"upperLimit\":1000,\"parameterStatus\":\"ABOVE_UPPER\"}",
                "{\"value\":0,\"lowerLimit\":1}",
                "{\"value\":1001,\"upperLimit\":1000,\"parameterStatus\":\"NORMAL\"}")) {
            for (String payload : List.of(
                    "{\"deviceParameterReadings\":[" + reading + "]}",
                    "{\"deviceParameterReadings\":[],\"materialDetails\":[{\"deviceParameterReadings\":[" + reading + "]}]}")) {
                MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().id(71L).rawPayload(payload).build();
                assertTrue((Boolean) org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                        service, "hasAbnormalProductionParameters", 8101L, event));
                assertEquals(payload, event.getRawPayload());
            }
        }
        for (String payload : List.of("{}", "{\"deviceParameterReadings\":[]}",
                "{\"deviceParameterReadings\":[{\"value\":0,\"lowerLimit\":0,\"upperLimit\":1000},{\"value\":1000,\"lowerLimit\":0,\"upperLimit\":1000},{\"textValue\":\"纯化水\",\"parameterStatus\":\"NORMAL\"}]}")) {
            assertFalse((Boolean) org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                    "hasAbnormalProductionParameters", 8101L, MesProProcessPoolEventDO.builder().rawPayload(payload).build()));
        }
        for (String payload : List.of("", "null", "{broken")) {
            assertThrows(RuntimeException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                    service, "hasAbnormalProductionParameters", 8101L, MesProProcessPoolEventDO.builder().rawPayload(payload).build()));
        }
    }

    @Test
    void shouldReadTextParametersWithoutNumericConversionAndKeepRangeValidation() {
        for (String wrapper : List.of(
                "{\"deviceParameterReadings\":[%s]}",
                "{\"materialDetails\":[{\"deviceParameterReadings\":[%s]}]}")) {
            for (String status : List.of("NORMAL", "ABNORMAL")) {
                String payload = wrapper.formatted("""
                        {"value":"纯化水","textValue":"纯化水","parameterStatus":"%s"}
                        """.formatted(status));
                MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().rawPayload(payload).build();
                boolean abnormal = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                        service, "hasAbnormalProductionParameters", 8101L, event);
                assertEquals(!"NORMAL".equals(status), abnormal);
                assertEquals(payload, event.getRawPayload());
            }
            String invalidNumericPayload = wrapper.formatted("""
                    {"value":"不是数字","lowerLimit":1,"parameterStatus":"NORMAL"}
                    """);
            assertThrows(NumberFormatException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                    service, "hasAbnormalProductionParameters", 8101L,
                    MesProProcessPoolEventDO.builder().rawPayload(invalidNumericPayload).build()));
        }
    }

    @Test
    void shouldRecalculateProductionProgressFromCurrentAllocationAfterQuantityReduction() {
        List<MesProcessPoolActiveOrderDO> activeOrderRows = List.of(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .erpFixedQuantitySnapshot(new BigDecimal("200"))
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                .build());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(activeOrderRows);
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .routeSnapshotJson(activeRouteSnapshotJson(10))
                .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder()));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(formalRouteProcessSnapshots(8101L, 9001L, 10));
        stubProductionAllocations(List.of(
                allocation(8101L, 9001L, 928601L, 6001L, "199"),
                allocation(8101L, 9001L, 928602L, 6002L, "200")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals(new BigDecimal("19.950000"), activeOrders.get(0).getProductionProgressPercent());
        verify(reportAllocationMapper).selectListByActiveOrderIds(List.of(8101L));
    }

    @Test
    void shouldCalculateProductionProgressFromFormalRouteWhenActiveOrderSnapshotIsIncomplete() {
        List<MesProcessPoolActiveOrderDO> activeOrderRows = List.of(MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .erpFixedQuantitySnapshot(new BigDecimal("200"))
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                .build());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(activeOrderRows);
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .versionNo("V1")
                .routeSnapshotJson(activeRouteSnapshotJson(10))
                .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder()));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(formalRouteProcessSnapshots(8101L, 9001L, 1));
        stubProductionAllocations(List.of(
                allocation(8101L, 9001L, 928601L, 6001L, "200")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals(new BigDecimal("10.000000"), activeOrders.get(0).getReportedProductionProgressPercent());
        assertEquals(new BigDecimal("10.000000"), activeOrders.get(0).getProductionProgressPercent());
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(0).getInspectionProgressPercent());
    }

    @Test
    void shouldExposeActiveOrderWhenFormalRouteIsMissing() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> rows = service.listActiveOrders(3001L);
        assertEquals(1, rows.size());
        assertEquals(8101L, rows.get(0).getId());
        assertTrue(rows.get(0).getAbnormal());
        assertNotNull(rows.get(0).getAbnormalReason());
        assertTrue(rows.get(0).getReadBlocked());
        assertEquals(rows.get(0).getAbnormalReason(), rows.get(0).getReadBlockReason());
        assertNull(rows.get(0).getProductionProgressPercent());
        verify(routeVersionMapper).selectBatchIds(List.of(448L));
    }

    @Test
    void shouldDisplayActiveOrderFromFrozenRouteSnapshotWhenRouteMasterWasDeleted() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .leaderUserId(3001L)
                        .workOrderId(9001L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of());
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(
                MesProRouteVersionDO.builder()
                        .id(448L)
                        .routeId(922119L)
                        .versionNo("V1")
                        .routeSnapshotJson(activeRouteSnapshotJsonWithRouteIdentity(1))
                        .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L))).thenReturn(List.of(confirmedWorkOrder()));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(frozenProcessSnapshot().setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(1, activeOrders.size());
        assertEquals("冻结工艺路线", activeOrders.get(0).getRouteName());
    }

    @Test
    void shouldExposeInvalidActiveOrderWithoutBlockingValidRows() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .leaderUserId(3001L)
                        .workOrderId(9001L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                        .build(),
                MesProcessPoolActiveOrderDO.builder()
                        .id(8102L)
                        .leaderUserId(3001L)
                        .workOrderId(9002L)
                        .routeId(9999L)
                        .routeVersionId(9998L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 31))
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L, 9999L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L, 9998L))).thenReturn(List.of(
                MesProRouteVersionDO.builder()
                        .id(448L)
                        .routeId(922119L)
                        .versionNo("V1")
                        .routeSnapshotJson(activeRouteSnapshotJson(1))
                        .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L, 9002L))).thenReturn(List.of(
                confirmedWorkOrder(), confirmedWorkOrder().setId(9002L)));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L)))
                .thenReturn(List.of(frozenProcessSnapshot().setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}")));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(List.of(8101L, 8102L), activeOrders.stream()
                .map(MesTeamLeaderActiveOrderRow::getId)
                .toList());
        assertFalse(Boolean.TRUE.equals(activeOrders.get(0).getAbnormal()));
        assertTrue(activeOrders.get(1).getAbnormal());
        assertNotNull(activeOrders.get(1).getAbnormalReason());
        assertNull(activeOrders.get(1).getProductionProgressPercent());
    }

    @Test
    void shouldRetainMissingOutputSnapshotAndHealthyOrder() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .leaderUserId(3001L)
                        .workOrderId(9001L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                        .build(),
                MesProcessPoolActiveOrderDO.builder()
                        .id(8102L)
                        .leaderUserId(3001L)
                        .workOrderId(9002L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 31))
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(
                MesProRouteVersionDO.builder()
                        .id(448L)
                        .routeId(922119L)
                        .versionNo("V1")
                        .routeSnapshotJson(activeRouteSnapshotJson(1))
                        .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L, 9002L))).thenReturn(List.of(confirmedWorkOrder(), confirmedWorkOrder().setId(9002L)));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L, 8102L)))
                .thenReturn(List.of(frozenProcessSnapshot().setProductionConfigSnapshotJson("{}"),
                        frozenProcessSnapshot().setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}").setId(8202L).setActiveOrderId(8102L).setWorkOrderId(9002L)));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L, 8102L))).thenReturn(List.of());

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(List.of(8101L, 8102L), activeOrders.stream()
                .map(MesTeamLeaderActiveOrderRow::getId)
                .toList());
        assertTrue(activeOrders.get(0).getAbnormal());
        assertTrue(activeOrders.get(0).getAbnormalReason().contains("PRODUCTION_OUTPUT_MATERIAL_IDS_REQUIRED"));
        assertTrue(activeOrders.get(0).getReadBlocked());
        assertEquals(activeOrders.get(0).getAbnormalReason(), activeOrders.get(0).getReadBlockReason());
        assertNull(activeOrders.get(0).getProductionProgressPercent());
        assertFalse(Boolean.TRUE.equals(activeOrders.get(1).getAbnormal()));
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(1).getProductionProgressPercent());
    }

    @Test
    void shouldRetainMissingSamplingEvidenceAndHealthyOrder() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .leaderUserId(3001L)
                        .workOrderId(9001L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 30))
                        .build(),
                MesProcessPoolActiveOrderDO.builder()
                        .id(8102L)
                        .leaderUserId(3001L)
                        .workOrderId(9002L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .erpFixedQuantitySnapshot(new BigDecimal("200"))
                        .activeStatus("ACTIVE")
                        .joinedAt(LocalDateTime.of(2026, 7, 31, 8, 31))
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(
                MesProRouteVersionDO.builder()
                        .id(448L)
                        .routeId(922119L)
                        .versionNo("V1")
                        .routeSnapshotJson(activeRouteSnapshotJson(1))
                        .build()));
        when(workOrderMapper.selectBatchIds(List.of(9001L, 9002L))).thenReturn(List.of(confirmedWorkOrder(), confirmedWorkOrder().setId(9002L)));
        when(itemMapper.selectBatchIds(List.of(1001L))).thenReturn(List.of(MesMdItemDO.builder()
                .id(1001L)
                .code("AW.107.02.01.2010")
                .name("球囊扩张压力泵")
                .build()));
        when(processSnapshotMapper.selectListByActiveOrderIds(List.of(8101L, 8102L)))
                .thenReturn(List.of(frozenProcessSnapshot().setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}"),
                        frozenProcessSnapshot().setProductionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}").setId(8202L).setActiveOrderId(8102L).setWorkOrderId(9002L)));
        when(pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(List.of(8101L, 8102L))).thenReturn(List.of());

        when(pqcCoverageService.missingExpectedPqcTaskIdentities(argThat(order -> order.getId().equals(8101L)), any()))
                .thenThrow(new ServiceException(ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED)
                        .setMessage("missing frozen sampling evidence; activeOrderId=8101, taskId=7001"));

        List<MesTeamLeaderActiveOrderRow> activeOrders = service.listActiveOrders(3001L);

        assertEquals(List.of(8101L, 8102L), activeOrders.stream()
                .map(MesTeamLeaderActiveOrderRow::getId)
                .toList());
        assertTrue(activeOrders.get(0).getAbnormal());
        assertTrue(activeOrders.get(0).getAbnormalReason().contains("missing frozen sampling evidence"));
        assertTrue(activeOrders.get(0).getReadBlocked());
        assertEquals(activeOrders.get(0).getAbnormalReason(), activeOrders.get(0).getReadBlockReason());
        assertNull(activeOrders.get(0).getInspectionProgressPercent());
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(0).getReportedProductionProgressPercent());
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(0).getProductionProgressPercent());
        assertFalse(Boolean.TRUE.equals(activeOrders.get(1).getAbnormal()));
        assertEquals(new BigDecimal("0.000000"), activeOrders.get(1).getProductionProgressPercent());
    }

    @Test
    void shouldPropagateUnknownActiveOrderListException() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .build()));
        doThrow(new ServiceException(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED))
                .when(routeMapper).selectBatchIds(any());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.listActiveOrders(3001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(), ex.getCode());
    }

    @Test
    void shouldExposeActiveOrderWhenVersionDoesNotBelongToRoute() {
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder()
                        .id(8101L)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .build()));
        when(routeMapper.selectBatchIds(List.of(922119L))).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .name("按压式球囊扩充压力泵工艺路线")
                .build()));
        when(routeVersionMapper.selectBatchIds(List.of(448L))).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922120L)
                .versionNo("V1")
                .build()));

        List<MesTeamLeaderActiveOrderRow> rows = service.listActiveOrders(3001L);
        assertEquals(1, rows.size());
        assertEquals(8101L, rows.get(0).getId());
        assertTrue(rows.get(0).getAbnormal());
        assertNotNull(rows.get(0).getAbnormalReason());
        assertTrue(rows.get(0).getReadBlocked());
        assertEquals(rows.get(0).getAbnormalReason(), rows.get(0).getReadBlockReason());
        assertNull(rows.get(0).getProductionProgressPercent());
    }

    private static MesTeamLeaderActiveOrderAddReqBO activeOrderReq() {
        return MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .idempotencyKey("IDEMP-9001")
                .build();
    }

    private static String defaultPickListSnapshotHash() {
        try {
            Method method = MesTeamLeaderActiveOrderServiceImpl.class.getDeclaredMethod("pickListSnapshotHash",
                    ErpKingdeeProductionPickListDO.class, List.class);
            method.setAccessible(true);
            ErpKingdeeProductionPickListDO header = ErpKingdeeProductionPickListDO.builder()
                    .id(9001L).sourceFid("9001").sourceBillNo("PICK-9001").documentStatus("C").build();
            ErpKingdeeProductionPickListItemDO item = ErpKingdeeProductionPickListItemDO.builder()
                    .id(9101L).sourceEntryId("10").sourceLineKey("9001:10").materialNumber("MAT-001")
                    .materialName("手柄").unitName("个").actualQuantity(new BigDecimal("5"))
                    .requestedQuantity(new BigDecimal("6")).productionOrderNo("WO-9001").build();
            return (String) method.invoke(null, header, List.of(item));
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void stubWorkOrderExists(MesProWorkOrderDO workOrder) {
        lenient().when(workOrderService.validateWorkOrderExists(9001L)).thenReturn(workOrder);
        lenient().when(workOrderService.validateWorkOrderExistsForUpdate(9001L)).thenReturn(workOrder);
    }

    private static MesProWorkOrderDO confirmedWorkOrder() {
        return confirmedWorkOrder(new BigDecimal("200"));
    }

    private static MesProWorkOrderDO confirmedWorkOrder(BigDecimal quantity) {
        return confirmedWorkOrder(9001L, "WO-9001", quantity, 1001L);
    }

    private static MesProWorkOrderDO confirmedWorkOrderWithPlannedStart() {
        return MesProWorkOrderDO.builder()
                .id(9001L)
                .code("WO-9001")
                .productId(1001L)
                .quantity(new BigDecimal("200"))
                .plannedStartTime(LocalDateTime.of(2026, 8, 5, 8, 0))
                .build();
    }

    private static MesProWorkOrderDO confirmedWorkOrder(Long id, String code, BigDecimal quantity, Long productId) {
        return MesProWorkOrderDO.builder()
                .id(id)
                .code(code)
                .batchCode("BATCH-" + id)
                .productId(productId)
                .quantity(quantity)
                .build();
    }

    private void stubEffectiveSchedules(MesProScheduleOrderDO... schedules) {
        stubEffectiveSchedulesFor(9001L, schedules);
    }

    private static List<MesProcessPoolActiveOrderProcessSnapshotDO> processSnapshots(Long activeOrderId,
                                                                                     Long workOrderId,
                                                                                     int processCount) {
        return java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .activeOrderId(activeOrderId)
                        .workOrderId(workOrderId)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .routeProcessId(5000L + index)
                        .processId(6000L + index)
                        .productionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}")
                        .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                        .productionQuantityFactorSnapshot(BigDecimal.ONE)
                        .plannedQuantitySnapshot(new BigDecimal("200.000000"))
                        .build())
                .toList();
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot(Long activeOrderId, Long workOrderId,
                                                                               Long routeProcessId, Long processId,
                                                                               String plannedQuantity) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeId(922119L)
                .routeVersionId(448L)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .erpFixedQuantitySnapshot(new BigDecimal(plannedQuantity))
                .productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(new BigDecimal(plannedQuantity))
                .productionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}")
                .build();
    }

    private static List<MesProcessPoolActiveOrderProcessSnapshotDO> formalRouteProcessSnapshots(Long activeOrderId,
                                                                                                 Long workOrderId,
                                                                                                 int processCount) {
        return java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .activeOrderId(activeOrderId)
                        .workOrderId(workOrderId)
                        .routeId(922119L)
                        .routeVersionId(448L)
                        .routeProcessId(928600L + index)
                        .processId(6000L + index)
                        .productionConfigSnapshotJson("{\"outputMaterialIds\":[1001],\"outputMaterialQuantityFactors\":{\"1001\":1}}")
                        .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                        .productionQuantityFactorSnapshot(BigDecimal.ONE)
                        .plannedQuantitySnapshot(new BigDecimal("200.000000"))
                        .build())
                .toList();
    }

    private static MesPqcInspectionTaskDO pqcTaskByIdentity(List<MesPqcInspectionTaskDO> tasks,
                                                          Long routeProcessId, String ruleKey) {
        List<MesPqcInspectionTaskDO> matches = tasks.stream()
                .filter(task -> Objects.equals(routeProcessId, task.getRouteProcessId())
                        && ruleKey.equals(task.getInspectionRuleKey()))
                .toList();
        assertEquals(1, matches.size(), "Expected exactly one configured process/rule task");
        return matches.get(0);
    }

    @Test
    void shouldRecoverCurrentRemovedOrderAfterOneVersionUpgrade() {
        assertRecoveryIgnoresSupersededOrders(List.of(
                existingActiveOrder(8001L, "REMOVED", 1).setBusinessStatus("VERSION_UPGRADED")));
    }

    @Test
    void shouldRecoverCurrentRemovedOrderAfterMultipleUpgradesAndRework() {
        assertRecoveryIgnoresSupersededOrders(List.of(
                existingActiveOrder(8001L, "REMOVED", 1).setBusinessStatus("VERSION_UPGRADED"),
                existingActiveOrder(8002L, "REMOVED", 2).setBusinessStatus("VERSION_UPGRADED"),
                existingActiveOrder(8003L, "REMOVED", 3).setBusinessStatus("REWORKED")));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PRODUCTION", "PQC", "COMPLETION", "AGGREGATE"})
    void recoveryRejectsFormalEvidenceBeforeAnyMutation(String evidenceType) {
        stubWorkOrderExists(confirmedWorkOrder());
        MesProcessPoolActiveOrderDO removed = existingActiveOrder(8101L, "REMOVED", 7);
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(List.of(
                existingActiveOrder(8001L, "REMOVED", 1).setBusinessStatus("VERSION_UPGRADED"),
                existingActiveOrder(8002L, "REMOVED", 2).setBusinessStatus("REWORKED"), removed));
        switch (evidenceType) {
            case "PRODUCTION" -> {
                when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(
                        MesProcessPoolReportAllocationDO.builder().id(8401L).activeOrderId(8101L)
                                .workOrderId(9001L).eventId(8801L).build()));
                when(processPoolEventMapper.selectByIdForUpdate(8801L)).thenReturn(
                        MesProProcessPoolEventDO.builder().id(8801L).workOrderId(9001L)
                                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT).build());
            }
            case "PQC" -> {
                when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(
                        frozenPqcTask(8305L, "FIRST", "FIRST", 5).setSubmittedEventId(8802L)));
                when(processPoolEventMapper.selectByIdForUpdate(8802L)).thenReturn(
                        MesProProcessPoolEventDO.builder().id(8802L).workOrderId(9001L)
                                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                                .feedbackSourceId(8305L).build());
            }
            case "COMPLETION" -> when(orderProcessCompletionMapper
                    .selectListByWorkOrderIdsForUpdate(List.of(9001L))).thenReturn(List.of(
                    MesProcessPoolOrderProcessCompletionDO.builder().id(8501L).workOrderId(9001L)
                            .routeProcessId(928601L).processId(6001L).build()));
            case "AGGREGATE" -> when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L))
                    .thenReturn(List.of(MesPqcProcessInspectionAggregateDetailDO.builder()
                            .id(8701L).activeOrderId(8101L).eventId(8803L).build()));
            default -> throw new IllegalArgumentException(evidenceType);
        }

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.addActiveOrder(activeOrderReq()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_EVIDENCE_BLOCKED.getCode(),
                error.getCode());
        verifyNoActiveOrderWrites();
        verify(activeOrderMapper, never()).refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class));
        verify(processSnapshotMapper, never()).deleteByActiveOrderId(any());
        verify(pqcInspectionTaskMapper, never()).deleteByActiveOrderId(any());
        verify(reportAllocationMapper, never()).deleteAllByActiveOrderId(any());
        verify(orderProcessCompletionMapper, never()).deleteByWorkOrderId(any());
        verify(processPoolEventMapper, never()).deleteActiveOrderRuntimeEventsByIds(any());
        verify(submissionReviewMapper, never()).deleteByEventIds(any());
        verify(eventRevisionMapper, never()).deleteByEventIds(any());
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
        assertEquals("REMOVED", removed.getActiveStatus());
        assertEquals(7, removed.getVersion());
    }
    private void assertRecoveryIgnoresSupersededOrders(List<MesProcessPoolActiveOrderDO> superseded) {
        stubWorkOrderExists(confirmedWorkOrder());
        stubCandidatePqcPrerequisites(publishedRegulation(9902L));
        List<MesProcessPoolActiveOrderDO> history = new java.util.ArrayList<>(superseded);
        history.add(existingActiveOrder(8101L, "REMOVED", 7));
        when(activeOrderMapper.selectHistoryByWorkOrderIdForUpdate(9001L)).thenReturn(history);
        when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        when(activeOrderMapper.reactivateRemovedActiveOrder(any(), any(), any(), any(), any())).thenReturn(1);
        when(activeOrderMapper.refreshActiveOrderSnapshot(any(MesProcessPoolActiveOrderDO.class))).thenReturn(1);
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);

        MesTeamLeaderActiveOrderAddResult result = service.addActiveOrder(activeOrderReq());

        assertEquals(8101L, result.getActiveOrderId());
        assertEquals(MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER, result.getAction());
        verify(activeOrderMapper).reactivateRemovedActiveOrder(
                eq(8101L), eq(3001L), eq(7), any(LocalDateTime.class), eq(1L));
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
    }

    private List<MesProProcessPoolEventDO> stubProductionAllocations(List<MesProcessPoolReportAllocationDO> allocations) {
        List<MesProProcessPoolEventDO> events = new java.util.ArrayList<>();
        for (int index = 0; index < allocations.size(); index++) {
            MesProcessPoolReportAllocationDO allocation = allocations.get(index);
            Long eventId = 71001L + index;
            allocation.setEventId(eventId).setReviewId(eventId + 1000);
            JSONObject detail = new JSONObject();
            detail.put("materialId", 1001L);
            detail.put("outputQuantity", allocation.getAllocatedQuantity());
            JSONObject payload = new JSONObject();
            payload.put("materialDetails", List.of(detail));
            events.add(MesProProcessPoolEventDO.builder().id(eventId)
                    .workOrderId(allocation.getWorkOrderId()).routeId(922119L)
                    .routeProcessId(allocation.getRouteProcessId()).processId(allocation.getProcessId())
                    .reportOutputQuantity(allocation.getAllocatedQuantity())
                    .eventType("PRODUCTION_SUBMIT").rawPayload(payload.toJSONString()).build());
        }
        when(submissionReviewMapper.selectBatchIds(allocations.stream()
                .map(MesProcessPoolReportAllocationDO::getReviewId).distinct().toList()))
                .thenReturn(allocations.stream().map(allocation -> MesProcessPoolSubmissionReviewDO.builder()
                        .id(allocation.getReviewId()).eventId(allocation.getEventId())
                        .leaderType("PRODUCTION").reviewedAt(java.time.LocalDateTime.now())
                        .reviewSignatureId(51L).reviewSignatureUserId(20L).reviewSignatureSnapshotJson("{}")
                        .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).build()).toList());
        when(reportAllocationMapper.selectListByActiveOrderIds(List.of(8101L))).thenReturn(allocations);
        when(processPoolEventMapper.selectBatchIds(events.stream().map(MesProProcessPoolEventDO::getId).toList()))
                .thenReturn(events);
        return events;
    }

    private static MesProcessPoolReportAllocationDO allocation(Long activeOrderId, Long workOrderId,
                                                               Long routeProcessId, Long processId,
                                                               String quantity) {
        return MesProcessPoolReportAllocationDO.builder()
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .allocatedQuantity(new BigDecimal(quantity))
                .lifecycleStatus(MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT)
                .build();
    }

    private static MesPqcInspectionTaskDO pqcTask(Long activeOrderId, Long routeProcessId, Long processId,
                                                   String status) {
        return MesPqcInspectionTaskDO.builder()
                .activeOrderId(activeOrderId)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .taskStatus(status)
                .build();
    }

    private void stubEffectiveSchedulesFor(Long workOrderId, MesProScheduleOrderDO... schedules) {
        when(scheduleOrderMapper.selectEffectiveListByWorkOrderIds(List.of(workOrderId))).thenReturn(List.of(schedules));
    }

    private void stubSuccessfulInsertAndProcesses(List<MesProScheduleOrderProcessDO> processes) {
        stubSuccessfulActiveOrderInsert();
        when(scheduleOrderProcessMapper.selectListByScheduleOrderId(7701L)).thenReturn(processes);
    }

    private void stubSuccessfulActiveOrderInsert() {
        when(activeOrderMapper.insert(any(MesProcessPoolActiveOrderDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolActiveOrderDO.class).setId(8101L);
            return 1;
        });
        when(processSnapshotMapper.insertBatch(any())).thenReturn(Boolean.TRUE);
    }

    private void stubUnscheduledActiveRoute() {
        stubUnscheduledActiveRoute(activeRouteSnapshotJson());
    }

    private void stubUnscheduledActiveRoute(String routeSnapshotJson) {
        when(routeProductMapper.selectListByItemIds(List.of(1001L))).thenReturn(List.of(
                MesProRouteProductDO.builder().id(7001L).itemId(1001L).routeId(922119L).build()));
        when(routeVersionMapper.selectListByRouteIds(List.of(922119L))).thenReturn(List.of(
                activeRouteVersion(routeSnapshotJson)));
    }

    private static MesProRouteVersionDO activeRouteVersion(String routeSnapshotJson) {
        return MesProRouteVersionDO.builder()
                .id(448L)
                .routeId(922119L)
                .active(Boolean.TRUE)
                .lifecycleStatus("ACTIVE")
                .routeSnapshotJson(routeSnapshotJson)
                .build();
    }

    private static String activeRouteSnapshotJson() {
        return """
                {
                  "configSnapshots": {
                    "flowGraph": {
                      "nodes": [
                        {"routeProcessId": 928609, "processId": 6001, "processCode": "PROC-6001",
                         "processName": "工序6001", "sort": 10}
                      ]
                    },
                    "scheduleUseConfigs": [
                      {
                        "routeId": 922119,
                        "routeProcessId": 928609,
                        "useType": "SCHEDULE",
                        "enabled": true,
                        "productionQuantityFactor": 1.000000
                      }
                    ],
                    "productionProcessConfigSchemaVersion": 1,
                    "productionProcessConfigs": [
                      {"routeProcessId":928609,"processId":6001,"overagePercent":10,
                       "lossReasons":[],"deviceSelectionGroups":[],"parameterRules":[]}
                    ],
                    "batchUseConfigs": [
                      {"routeProcessId":928609,"inputMaterialIds":[],"outputMaterialIds":[1002],"outputMaterialQuantityFactors":{"1002":1}}
                    ]
                  }
                }
                """;
    }

    private static String activeRouteSnapshotJsonWithoutProductionQuantityFactor() {
        return """
                {
                  "configSnapshots": {
                    "flowGraph": {
                      "nodes": [
                        {"routeProcessId": 928609, "processId": 6001, "processCode": "PROC-6001",
                         "processName": "工序6001", "sort": 10}
                      ]
                    },
                    "scheduleUseConfigs": [
                      {
                        "routeId": 922119,
                        "routeProcessId": 928609,
                        "useType": "SCHEDULE",
                        "enabled": true
                      }
                    ],
                    "productionProcessConfigSchemaVersion": 1,
                    "productionProcessConfigs": [
                      {"routeProcessId":928609,"processId":6001,"overagePercent":10,
                       "lossReasons":[],"deviceSelectionGroups":[],"parameterRules":[]}
                    ],
                    "batchUseConfigs": [
                      {"routeProcessId":928609,"inputMaterialIds":[],"outputMaterialIds":[1002],"outputMaterialQuantityFactors":{"1002":1}}
                    ]
                  }
                }
                """;
    }

    private static MesProScheduleOrderDO effectiveSchedule(Long id, Long routeId, Long routeVersionId) {
        return effectiveSchedule(id, 9001L, routeId, routeVersionId);
    }

    private static MesProScheduleOrderDO effectiveSchedule(Long id, Long workOrderId, Long routeId,
                                                           Long routeVersionId) {
        return MesProScheduleOrderDO.builder()
                .id(id)
                .workOrderId(workOrderId)
                .productId(1001L)
                .routeId(routeId)
                .routeVersionId(routeVersionId)
                .build();
    }

    private static MesProcessPoolActiveOrderDO existingActiveOrder(Long id, String status, Integer version) {
        return MesProcessPoolActiveOrderDO.builder()
                .id(id)
                .leaderUserId(3001L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .activeStatus(status)
                .businessStatus(status)
                .dccProjectCodeId(147L)
                .qaRegulationId(9901L)
                .qaRegulationVersionId(9902L)
                .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                .version(version)
                .joinedAt(LocalDateTime.of(2026, 8, 4, 8, 30))
                .removedAt("REMOVED".equals(status) ? LocalDateTime.of(2026, 8, 4, 10, 30) : null)
                .build();
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO frozenProcessSnapshot() {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(8201L)
                .activeOrderId(8101L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .routeProcessId(928601L)
                .processId(6001L)
                .erpFixedQuantitySnapshot(new BigDecimal("200.000000"))
                .productionQuantityFactorSnapshot(new BigDecimal("1.000000"))
                .plannedQuantitySnapshot(new BigDecimal("200.000000"))
                .build();
    }

    private static List<MesPqcInspectionTaskDO> frozenPqcTasks() {
        return List.of(
                frozenPqcTask(8301L, "FIRST", "FIRST", 5),
                frozenPqcTask(8302L, "PATROL", "PATROL_AM", 10),
                frozenPqcTask(8303L, "PATROL", "PATROL_PM", 10),
                frozenPqcTask(8304L, "FINAL", "FINAL", 3));
    }

    private static MesPqcInspectionTaskDO frozenPqcTask(Long id, String inspectionType,
                                                         String inspectionRuleKey, Integer plannedQuantity) {
        return MesPqcInspectionTaskDO.builder()
                .id(id)
                .activeOrderId(8101L)
                .workOrderId(9001L)
                .routeId(922119L)
                .routeVersionId(448L)
                .routeProcessId(928601L)
                .processId(6001L)
                .qaProcessId(19902L)
                .qaItemCode("")
                .regulationVersionId(9902L)
                .inspectionType(inspectionType)
                .inspectionRuleKey(inspectionRuleKey)
                .businessDate(LocalDate.of(2026, 8, 4))
                .shiftCode(switch (inspectionRuleKey) {
                    case "PATROL_AM" -> "AM";
                    case "PATROL_PM" -> "PM";
                    default -> inspectionRuleKey;
                })
                .roundNo(1)
                .plannedInspectionQuantity(plannedQuantity)
                .actualInspectionQuantity(0)
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .build();
    }

    private void stubRebuildWithoutEvidence() {
        when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(frozenPqcTask(8305L, "FIRST", "FIRST", 5)));
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(frozenProcessSnapshot()));
    }

    private void stubRebuildPreviewSources() {
        lenient().when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        lenient().when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of());
        lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(frozenPqcTasks());
        lenient().when(orderProcessCompletionMapper.selectListByWorkOrderIdsForUpdate(List.of(9001L)))
                .thenReturn(List.of());
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(frozenProcessSnapshot()));
        lenient().when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L)))
                .thenReturn(List.of());
        lenient().when(processPoolEventMapper.selectListPqcByTaskId(any(), any())).thenReturn(List.of());
        lenient().when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of());
    }

    private void stubRebuildHistoricalRuntimePreview(boolean withReleaseApplication) {
        MesPqcInspectionTaskDO submittedTask = frozenPqcTask(8305L, "FIRST", "FIRST", 5)
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .setSubmittedEventId(8802L);
        lenient().when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(existingActiveOrder(8101L, "ACTIVE", 7));
        lenient().when(reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder()
                        .id(8401L)
                        .activeOrderId(8101L)
                        .eventId(8801L)
                        .workOrderId(9001L)
                        .build()));
        lenient().when(pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(submittedTask));
        lenient().when(orderProcessCompletionMapper.selectListByWorkOrderIdsForUpdate(List.of(9001L))).thenReturn(List.of(
                MesProcessPoolOrderProcessCompletionDO.builder()
                        .id(8501L)
                        .workOrderId(9001L)
                        .routeProcessId(928601L)
                        .processId(6001L)
                        .build()));
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(frozenProcessSnapshot()));
        lenient().when(releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(8101L))).thenReturn(
                withReleaseApplication ? List.of(MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                        .id(8601L)
                        .activeOrderId(8101L)
                        .workOrderId(9001L)
                        .build()) : List.of());
        lenient().when(processPoolEventMapper.selectListPqcByTaskId(any(), eq(8305L))).thenReturn(List.of(
                MesProProcessPoolEventDO.builder()
                        .id(8803L)
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .feedbackSourceId(8305L)
                        .build()));
        lenient().when(processPoolEventMapper.selectByIdForUpdate(8801L)).thenReturn(
                MesProProcessPoolEventDO.builder()
                        .id(8801L)
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                        .feedbackSourceId(5501L)
                        .build());
        lenient().when(processPoolEventMapper.selectByIdForUpdate(8802L)).thenReturn(
                MesProProcessPoolEventDO.builder()
                        .id(8802L)
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .feedbackSourceId(8305L)
                        .build());
        lenient().when(processPoolEventMapper.selectByIdForUpdate(8803L)).thenReturn(
                MesProProcessPoolEventDO.builder()
                        .id(8803L)
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                        .feedbackSourceId(8305L)
                        .build());
        lenient().when(reportAllocationMapper.selectAllListByEventIdForUpdate(8801L)).thenReturn(List.of(
                MesProcessPoolReportAllocationDO.builder()
                        .id(8401L)
                        .activeOrderId(8101L)
                        .eventId(8801L)
                        .build()));
        lenient().when(pqcAggregateDetailMapper.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                MesPqcProcessInspectionAggregateDetailDO.builder()
                        .id(8701L)
                        .activeOrderId(8101L)
                        .pqcTaskId(8305L)
                        .eventId(8803L)
                        .build()));
    }

    private void verifyNoActiveOrderWrites() {
        verify(activeOrderMapper, never()).insert(any(MesProcessPoolActiveOrderDO.class));
        verify(activeOrderMapper, never()).reactivateRemovedActiveOrder(any(), any(), any(), any(), any());
        verify(processSnapshotMapper, never()).insertBatch(any());
        verify(pqcInspectionTaskMapper, never()).insert(any(MesPqcInspectionTaskDO.class));
        verify(auditMapper, never()).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    private static MesProScheduleOrderProcessDO scheduleProcess(Long routeProcessId, Long processId, String factor,
                                                                String plannedQuantity) {
        return scheduleProcess(7701L, routeProcessId, processId, factor, plannedQuantity);
    }

    private static MesProScheduleOrderProcessDO scheduleProcess(Long scheduleOrderId, Long routeProcessId,
                                                                Long processId, String factor,
                                                                String plannedQuantity) {
        return scheduleProcess(scheduleOrderId, routeProcessId, processId, factor, plannedQuantity,
                LocalDate.of(2026, 8, 5));
    }

    private static MesProScheduleOrderProcessDO scheduleProcessWithoutPlanDate(Long routeProcessId, Long processId,
                                                                               String factor,
                                                                               String plannedQuantity) {
        return scheduleProcess(7701L, routeProcessId, processId, factor, plannedQuantity, null);
    }

    private static MesProScheduleOrderProcessDO scheduleProcess(Long scheduleOrderId, Long routeProcessId,
                                                                Long processId, String factor,
                                                                String plannedQuantity, LocalDate planDate) {
        return MesProScheduleOrderProcessDO.builder()
                .scheduleOrderId(scheduleOrderId)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .enabled(Boolean.TRUE)
                .planDate(planDate)
                .productionQuantityFactor(new BigDecimal(factor))
                .plannedQuantity(new BigDecimal(plannedQuantity))
                .build();
    }

    private static MesQaInspectionRegulationDO publishedRegulation(Long versionId) {
        return publishedRegulation(versionId, 928609L, 6001L);
    }

    private static MesQaInspectionRegulationDO publishedRegulation(Long versionId, Long routeProcessId,
                                                                   Long processId) {
        return publishedRegulation(versionId, 1001L, 922119L, 448L, routeProcessId, processId);
    }

    private static MesQaInspectionRegulationDO publishedRegulation(Long versionId, Long productId, Long routeId,
                                                                   Long routeVersionId, Long routeProcessId,
                                                                   Long processId) {
        return MesQaInspectionRegulationDO.builder()
                .id(9901L)
                .dccProjectCodeId(147L)
                .productId(productId)
                .routeId(routeId)
                .routeVersionId(routeVersionId)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)
                .lifecycleStatus("PUBLISHED")
                .currentVersionId(versionId)
                .build();
    }

    private void stubCandidatePqcPrerequisites(MesQaInspectionRegulationDO... regulations) {
        stubFormalRouteQaContext(1001L, 448L, regulations);
    }

    private void stubFormalRouteQaContext(Long workOrderProductId, Long activeRouteVersionId,
                                          MesQaInspectionRegulationDO... regulations) {
        stubFormalRouteQaContext(workOrderProductId, activeRouteVersionId, activeRouteSnapshotJson(List.of(regulations)),
                regulations);
    }

    private void stubFormalRouteQaContext(Long workOrderProductId, Long activeRouteVersionId, String routeSnapshotJson,
                                          MesQaInspectionRegulationDO... regulations) {
        List<MesQaInspectionRegulationDO> regulationList = List.of(regulations);
        LinkedHashSet<Long> routeItemIds = new LinkedHashSet<>();
        routeItemIds.add(workOrderProductId);
        regulationList.stream().map(MesQaInspectionRegulationDO::getProductId).forEach(routeItemIds::add);
        routeItemIds.add(924005L);
        List<MesProRouteProductDO> routeProducts = routeItemIds.stream()
                .map(itemId -> MesProRouteProductDO.builder()
                        .id(7000L + itemId)
                        .routeId(922119L)
                        .itemId(itemId)
                        .build())
                .toList();
        lenient().when(routeProductMapper.selectListByRouteId(922119L)).thenReturn(routeProducts);
        lenient().when(itemMapper.selectListByIds(any())).thenAnswer(invocation -> {
            Collection<Long> requestedItemIds = invocation.getArgument(0);
            return requestedItemIds.stream()
                    .map(itemId -> MesMdItemDO.builder().id(itemId).productMasterId(11L).build())
                    .toList();
        });
        lenient().when(routeProductMapper.selectListByItemIds(any())).thenAnswer(invocation -> {
            Collection<Long> requestedItemIds = invocation.getArgument(0);
            return requestedItemIds.contains(workOrderProductId)
                    ? List.of(MesProRouteProductDO.builder()
                    .id(7001L)
                    .routeId(922119L)
                    .itemId(workOrderProductId)
                    .build())
                    : List.of();
        });
        lenient().when(routeProductMapper.selectListByRouteIds(any())).thenReturn(routeProducts);
        lenient().when(routeMapper.selectBatchIds(any())).thenReturn(List.of(MesProRouteDO.builder()
                .id(922119L)
                .code("ROUTE-922119")
                .build()));
        lenient().when(routeVersionMapper.selectListByRouteIds(any())).thenReturn(List.of(MesProRouteVersionDO.builder()
                .id(activeRouteVersionId)
                .routeId(922119L)
                .versionNo("V-ACTIVE")
                .active(Boolean.TRUE)
                .lifecycleStatus("ACTIVE")
                .routeSnapshotJson(routeSnapshotJson)
                .build()));
        lenient().when(routeVersionMapper.selectById(activeRouteVersionId)).thenReturn(MesProRouteVersionDO.builder()
                .id(activeRouteVersionId)
                .routeId(922119L)
                .versionNo("V-ACTIVE")
                .active(Boolean.TRUE)
                .lifecycleStatus("ACTIVE")
                .routeSnapshotJson(routeSnapshotJson)
                .build());
        lenient().when(itemMapper.selectBatchIds(any())).thenReturn(List.of(MesMdItemDO.builder()
                .id(924005L)
                .code("ID")
                .name("球囊扩张压力泵")
                .build()));
        lenient().when(routeDccProjectBindingMapper.selectCurrentByRouteId(922119L)).thenReturn(MesRouteDccProjectBindingDO.builder()
                .id(61001L)
                .routeId(922119L)
                .dccProjectCodeId(147L)
                .version(1L)
                .build());
        lenient().when(dccProjectCodeMapper.selectById(147L)).thenReturn(DccProjectCodeDO.builder()
                .id(147L)
                .productMasterId(11L)
                .projectCode("ID")
                .projectName("球囊扩张压力泵")
                .status("ENABLE")
                .build());
        lenient().when(inspectionRegulationMapper.selectListByDccProjectCodeIds(any())).thenReturn(regulationList);
        if (!regulationList.isEmpty()) {
            lenient().when(inspectionRegulationVersionMapper.selectBatchIds(any())).thenAnswer(invocation ->
                    regulationList.stream()
                            .map(MesQaInspectionRegulationDO::getCurrentVersionId)
                            .map(versionId -> publishedRegulationVersion(versionId, true, null))
                            .toList());
            lenient().when(inspectionRegulationItemMapper.selectListByVersionIds(any())).thenAnswer(invocation ->
                    regulationList.stream()
                            .map(MesQaInspectionRegulationDO::getCurrentVersionId)
                            .flatMap(versionId -> defaultPqcItems(versionId).stream())
                            .toList());
            lenient().when(inspectionRegulationProcessMapper.selectListByVersionIds(any())).thenAnswer(invocation ->
                    regulationList.stream()
                            .map(MesQaInspectionRegulationDO::getCurrentVersionId)
                            .map(MesTeamLeaderActiveOrderServiceTest::qaProcess)
                            .toList());
        }
    }

    private static MesQaInspectionRegulationVersionDO publishedRegulationVersion(
            Boolean finalInspectionApplicable, String reason) {
        return publishedRegulationVersion(9902L, finalInspectionApplicable, reason);
    }

    private static MesQaInspectionRegulationVersionDO publishedRegulationVersion(
            Long id, Boolean finalInspectionApplicable, String reason) {
        return MesQaInspectionRegulationVersionDO.builder()
                .id(id)
                .regulationId(9901L)
                .versionNo("V21-QA-1")
                .lifecycleStatus("PUBLISHED")
                .finalInspectionApplicable(finalInspectionApplicable)
                .finalInspectionNotApplicableReason(reason)
                .inspectionTypeRulesJson("""
                        [
                          {"key":"FIRST","inspectionType":"FIRST","label":"首检","required":true,"fixedQuantity":5},
                          {"key":"PATROL","inspectionType":"PATROL","label":"巡检","required":true},
                          {"key":"FINAL","inspectionType":"FINAL","label":"末检","required":%s,"fixedQuantity":3}
                        ]
                        """.formatted(Boolean.TRUE.equals(finalInspectionApplicable)))
                .snapshotJson("{}")
                .build();
    }

    private static List<MesQaInspectionRegulationItemDO> defaultPqcItems() {
        return defaultPqcItems(9902L);
    }

    private static String activeRouteSnapshotJson(List<MesQaInspectionRegulationDO> regulations) {
        List<MesQaInspectionRegulationDO> source = regulations == null || regulations.isEmpty()
                ? List.of(publishedRegulation(9902L)) : regulations;
        String nodes = source.stream()
                .map(regulation -> "{\"routeProcessId\":" + regulation.getRouteProcessId()
                        + ",\"processId\":" + regulation.getProcessId()
                        + ",\"processCode\":\"" + processCode(regulation.getProcessId()) + "\""
                        + ",\"processName\":\"" + processName(regulation.getProcessId()) + "\""
                        + ",\"sopFileUrl\":null,\"sort\":10}")
                .collect(java.util.stream.Collectors.joining(","));
        String configs = source.stream()
                .map(regulation -> "{\"routeId\":922119,\"routeProcessId\":" + regulation.getRouteProcessId()
                        + ",\"useType\":\"SCHEDULE\",\"enabled\":true,\"productionQuantityFactor\":1.000000}")
                .collect(java.util.stream.Collectors.joining(","));
        String productionConfigs = source.stream()
                .map(regulation -> "{\"routeProcessId\":" + regulation.getRouteProcessId()
                        + ",\"processId\":" + regulation.getProcessId()
                        + ",\"overagePercent\":10,\"lossReasons\":[],"
                        + "\"deviceSelectionGroups\":[],\"parameterRules\":[]}")
                .collect(java.util.stream.Collectors.joining(","));
        String batchUseConfigs = source.stream()
                .map(regulation -> "{\"routeProcessId\":" + regulation.getRouteProcessId()
                        + ",\"inputMaterialIds\":[],\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}")
                .collect(java.util.stream.Collectors.joining(","));
        return """
                {
                  "configSnapshots": {
                    "flowGraph": {
                      "nodes": [%s]
                    },
                    "scheduleUseConfigs": [%s],
                    "productionProcessConfigSchemaVersion": 1,
                    "productionProcessConfigs": [%s],
                    "batchUseConfigs": [%s]
                  }
                }
                """.formatted(nodes, configs, productionConfigs, batchUseConfigs);
    }

    @org.junit.jupiter.api.Test
    void routeAdmissionRejectsMissingOrMalformedSopBindingAndAcceptsExplicitUnbound() {
        var workOrder = MesProWorkOrderDO.builder().id(123L).quantity(new BigDecimal("10")).build();
        String valid = activeRouteSnapshotJson(1);
        for (String sop : new String[] {"null", "\"\"", "\"/formal/sop.pdf\""}) {
            var version = MesProRouteVersionDO.builder().id(456L)
                    .routeSnapshotJson(valid.replace("\"sopFileUrl\":null", "\"sopFileUrl\":" + sop)).build();
            java.util.List<?> result = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                    service, "toRouteProcessSources", workOrder, version);
            assertEquals(1, result.size());
        }
        for (String snapshot : new String[] {valid.replace("\"sopFileUrl\":null,", ""),
                valid.replace("\"sopFileUrl\":null", "\"sopFileUrl\":123")}) {
            var version = MesProRouteVersionDO.builder().id(456L).routeSnapshotJson(snapshot).build();
            assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                    service, "toRouteProcessSources", workOrder, version));
        }
    }

    private static String activeRouteSnapshotJson(int processCount) {
        String nodes = java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> "{\"routeProcessId\":" + (928600L + index)
                        + ",\"processId\":" + (6000L + index)
                        + ",\"processCode\":\"" + processCode(6000L + index) + "\""
                        + ",\"processName\":\"" + processName(6000L + index) + "\""
                        + ",\"sopFileUrl\":null,\"sort\":" + (index * 10) + "}")
                .collect(java.util.stream.Collectors.joining(","));
        String configs = java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> "{\"routeId\":922119,\"routeProcessId\":" + (928600L + index)
                        + ",\"useType\":\"SCHEDULE\",\"enabled\":true,\"productionQuantityFactor\":1.000000}")
                .collect(java.util.stream.Collectors.joining(","));
        String productionConfigs = java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> "{\"routeProcessId\":" + (928600L + index)
                        + ",\"processId\":" + (6000L + index)
                        + ",\"overagePercent\":10,\"lossReasons\":[],"
                        + "\"deviceSelectionGroups\":[],\"parameterRules\":[]}")
                .collect(java.util.stream.Collectors.joining(","));
        String batchUseConfigs = java.util.stream.IntStream.rangeClosed(1, processCount)
                .mapToObj(index -> "{\"routeProcessId\":" + (928600L + index)
                        + ",\"inputMaterialIds\":[],\"outputMaterialIds\":[1002],\"outputMaterialQuantityFactors\":{\"1002\":1}}")
                .collect(java.util.stream.Collectors.joining(","));
        return """
                {
                  "configSnapshots": {
                    "flowGraph": {
                      "nodes": [%s]
                    },
                    "scheduleUseConfigs": [%s],
                    "productionProcessConfigSchemaVersion": 1,
                    "productionProcessConfigs": [%s],
                    "batchUseConfigs": [%s]
                  }
                }
                """.formatted(nodes, configs, productionConfigs, batchUseConfigs);
    }

    private static String activeRouteSnapshotJsonWithRouteIdentity(int processCount) {
        String snapshot = activeRouteSnapshotJson(processCount);
        return snapshot.replaceFirst("\\{\\s*\\\"configSnapshots\\\":",
                "{\\\"routeId\\\":922119,\\\"routeCode\\\":\\\"ROUTE-001\\\","
                        + "\\\"routeName\\\":\\\"冻结工艺路线\\\",\\\"configSnapshots\\\":");
    }

    private static String withProductionDeviceConfiguration(
            String routeSnapshotJson, Long routeProcessId, String deviceGroupsJson, String parameterRulesJson) {
        JSONObject root = JSON.parseObject(routeSnapshotJson);
        JSONArray configs = root.getJSONObject("configSnapshots").getJSONArray("productionProcessConfigs");
        JSONObject config = configs.stream()
                .map(JSONObject.class::cast)
                .filter(item -> Objects.equals(routeProcessId, item.getLong("routeProcessId")))
                .findFirst()
                .orElseThrow();
        config.put("deviceSelectionGroups", JSON.parseArray(deviceGroupsJson));
        config.put("parameterRules", JSON.parseArray(parameterRulesJson));
        return JSON.toJSONString(root, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue);
    }

    private static List<MesQaInspectionRegulationItemDO> defaultPqcItems(Long regulationVersionId) {
        return List.of(
                pqcItem(regulationVersionId, "FIRST", 5, null),
                pqcItem(regulationVersionId, "PATROL", null, new BigDecimal("0.4")),
                pqcItem(regulationVersionId, "FINAL", 3, null));
    }

    private static MesQaInspectionRegulationProcessDO qaProcess(Long regulationVersionId) {
        return MesQaInspectionRegulationProcessDO.builder()
                .id(regulationVersionId + 10000L)
                .regulationVersionId(regulationVersionId)
                .processCode("ID-QA-001")
                .processName("清洗")
                .sort(1)
                .build();
    }

    private static MesQaInspectionRegulationProcessDO qaProcess(Long regulationVersionId, Long qaProcessId,
                                                                 String processCode, String processName, int sort) {
        return MesQaInspectionRegulationProcessDO.builder()
                .id(qaProcessId)
                .regulationVersionId(regulationVersionId)
                .processCode(processCode)
                .processName(processName)
                .sort(sort)
                .build();
    }

    private static MesQaInspectionRegulationItemDO pqcItem(String inspectionType, Integer fixedQuantity,
                                                           BigDecimal patrolRatio) {
        return pqcItem(9902L, inspectionType, fixedQuantity, patrolRatio);
    }

    private static MesQaInspectionRegulationItemDO pqcItem(Long regulationVersionId, String inspectionType,
                                                           Integer fixedQuantity, BigDecimal patrolRatio) {
        return pqcItem(regulationVersionId, regulationVersionId + 10000L,
                inspectionType, fixedQuantity, patrolRatio);
    }

    private static MesQaInspectionRegulationItemDO pqcItem(Long regulationVersionId, Long qaProcessId,
                                                           String inspectionType, Integer fixedQuantity,
                                                           BigDecimal patrolRatio) {
        return MesQaInspectionRegulationItemDO.builder()
                .regulationVersionId(regulationVersionId)
                .qaProcessId(qaProcessId)
                .inspectionType(inspectionType)
                .itemCode(inspectionType + "-001")
                .itemName(inspectionType + " 检验项目")
                .inspectionMethod("目视")
                .standardText("符合规程")
                .resultType("BOOLEAN")
                .firstInspectionQuantity(fixedQuantity)
                .inspectionLevel("PATROL".equals(inspectionType) ? "I" : null).aql(patrolRatio)
                .build();
    }

    private static void assertPqcTask(MesPqcInspectionTaskDO task, Long routeProcessId, Long processId,
                                      String inspectionType, String inspectionRuleKey, String shiftCode,
                                      Integer plannedInspectionQuantity, LocalDate businessDate) {
        assertEquals(8101L, task.getActiveOrderId());
        assertEquals(9001L, task.getWorkOrderId());
        assertEquals(922119L, task.getRouteId());
        assertEquals(448L, task.getRouteVersionId());
        assertEquals(routeProcessId, task.getRouteProcessId());
        assertEquals(processId, task.getProcessId());
        assertEquals(19902L, task.getQaProcessId());
        assertEquals(9902L, task.getRegulationVersionId());
        assertEquals(inspectionType, task.getInspectionType());
        assertEquals(inspectionRuleKey, task.getInspectionRuleKey());
        assertEquals(businessDate, task.getBusinessDate());
        assertEquals(shiftCode, task.getShiftCode());
        assertEquals(1, task.getRoundNo());
        assertEquals(plannedInspectionQuantity, task.getPlannedInspectionQuantity());
        assertEquals(0, task.getActualInspectionQuantity());
        assertEquals("PENDING", task.getTaskStatus());
    }

    private static void assertSnapshot(MesProcessPoolActiveOrderProcessSnapshotDO snapshot, Long activeOrderId,
                                       Long workOrderId, Long routeId, Long routeVersionId, Long routeProcessId,
                                       Long processId, String erpQuantity, String factor, String plannedQuantity) {
        assertEquals(activeOrderId, snapshot.getActiveOrderId());
        assertEquals(workOrderId, snapshot.getWorkOrderId());
        assertEquals(routeId, snapshot.getRouteId());
        assertEquals(routeVersionId, snapshot.getRouteVersionId());
        assertEquals(routeProcessId, snapshot.getRouteProcessId());
        assertEquals(processId, snapshot.getProcessId());
        assertEquals(processCode(processId), snapshot.getProcessCodeSnapshot());
        assertEquals(processName(processId), snapshot.getProcessNameSnapshot());
        assertAmount(erpQuantity, snapshot.getErpFixedQuantitySnapshot());
        assertAmount(factor, snapshot.getProductionQuantityFactorSnapshot());
        assertAmount(plannedQuantity, snapshot.getPlannedQuantitySnapshot());
        assertEquals("[]", snapshot.getParameterSnapshotJson());
        assertEquals(MesDeviceParameterSnapshotCodec.sha256("[]"), snapshot.getParameterSnapshotSha256());
        assertEquals(MesDeviceParameterSnapshotCodec.STATE_FROZEN, snapshot.getParameterSnapshotState());
        assertEquals("[]", snapshot.getDeviceSelectionSnapshotJson());
        assertEquals(MesDeviceSelectionSnapshotCodec.sha256("[]"),
                snapshot.getDeviceSelectionSnapshotSha256());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static String processCode(Long processId) {
        return "PROC-" + processId;
    }

    private static String processName(Long processId) {
        return "工序" + processId;
    }

    private static MesProcessPoolDeviceParameterRuleDO parameterRule(
            Long id, Long routeProcessId, Long processId, Long deviceId, String code, String upperLimit) {
        return MesProcessPoolDeviceParameterRuleDO.builder()
                .id(id)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .deviceId(deviceId)
                .parameterCode(code)
                .parameterName(code)
                .unit("MPa")
                .lowerLimit(BigDecimal.ZERO)
                .upperLimit(new BigDecimal(upperLimit))
                .valueType("DECIMAL")
                .enabled(Boolean.TRUE)
                .build();
    }
}
