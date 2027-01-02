package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcPatrolItemQuantityDraftSaveReqVO.ReturnSource;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesFrontlineReturnCorrectionService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderActionLog;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamLeaderScopeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemEquipmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceSelectionSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MesFrontlinePqcContextServiceTest {

    private int submissionScrapQuantity;

    @Test
    void inspectionItemWithoutEquipmentUsesVisualInspectionLabel() throws Exception {
        MesQaInspectionRegulationItemDO item = new MesQaInspectionRegulationItemDO();
        item.setItemCode("VISUAL-CHECK");
        item.setItemName("外观");
        item.setInspectionTool(null);
        item.setSamplingPlanText("全检");

        Method toInspectionItem = MesFrontlinePqcContextServiceImpl.class.getDeclaredMethod(
                "toInspectionItem", MesQaInspectionRegulationItemDO.class, List.class);
        toInspectionItem.setAccessible(true);
        MesFrontlinePqcInspectionItem result = (MesFrontlinePqcInspectionItem) toInspectionItem.invoke(
                null, item, List.of());

        assertEquals("目测", result.inspectionTool());
    }

    @Test
    void initialSubmissionKeepsPassingInspectionWithPositiveScrap() {
        submissionScrapQuantity = 1;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {20017, 120})
    void defaultInspectionTotalUsesProductionQuantity(long productionQuantity) {
        assertEquals(productionQuantity, MesFrontlinePqcContextServiceImpl
                .defaultInspectionTotal(BigDecimal.valueOf(productionQuantity)));
        assertThrows(ServiceException.class, () -> MesFrontlinePqcContextServiceImpl.defaultInspectionTotal(null));
        assertThrows(ServiceException.class, () -> MesFrontlinePqcContextServiceImpl.defaultInspectionTotal(new BigDecimal("0.5")));
    }

    @Test
    void resolveSelectedEquipmentAcceptsTrimmedManualEquipmentTextWithoutId() {
        MesFrontlinePqcInspectionItem item = new MesFrontlinePqcInspectionItem(
                "ID-001", "外观", "目视", "合格", "检验设备", "全检",
                null, null, "", null, true, "QUALITATIVE",
                List.of(new MesFrontlinePqcInspectionItem.EquipmentOption(
                        1101L, "EQ-001", "放大镜", "B09031", false, 1)));
        MesFrontlinePqcSubmitCommand.ItemResult result = MesFrontlinePqcSubmitCommand.ItemResult.builder()
                .itemCode("ID-001")
                .selectedEquipmentNumber("  临时专用检具 A-01  ")
                .sampleValues(List.of("合格"))
                .build();

        MesFrontlinePqcInspectionItem.EquipmentOption resolved =
                MesFrontlinePqcContextServiceImpl.resolveSelectedEquipment(item, result);

        assertNull(resolved.equipmentId());
        assertNull(resolved.equipmentCode());
        assertNull(resolved.equipmentName());
        assertEquals("临时专用检具 A-01", resolved.equipmentNumber());
    }

    @Test
    void resolveSelectedEquipmentAllowsEmptySelectionWhenEquipmentOptionsExist() {
        MesFrontlinePqcInspectionItem item = new MesFrontlinePqcInspectionItem(
                "ID-001", "牢固度", "拉力检验", "合格", "压力表", "全检",
                null, null, "", null, true, "QUALITATIVE",
                List.of(new MesFrontlinePqcInspectionItem.EquipmentOption(
                        1101L, "EQ-001", "压力表", "B09031", false, 1)));
        MesFrontlinePqcSubmitCommand.ItemResult result = MesFrontlinePqcSubmitCommand.ItemResult.builder()
                .itemCode("ID-001")
                .sampleValues(List.of("合格"))
                .build();

        assertNull(MesFrontlinePqcContextServiceImpl.resolveSelectedEquipment(item, result));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"目测", "手感", "目测、手感"})
    void submitUnconfiguredInspectionToolPersistsThroughOriginalHistorySnapshot(String tool) throws Exception {
        var command = preparePqcSubmit("FIRST", "FIRST", "FIRST");
        var firstItem = publishedItem("FIRST");
        firstItem.setInspectionTool(tool);
        when(regulationItemMapper.selectListByVersionId(REGULATION_VERSION_ID))
                .thenReturn(List.of(firstItem, publishedItem("PATROL")));
        command.getItemResults().get(0).setSelectedEquipmentNumber(tool);

        service.submitPqcInspection(3001L, command);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<MesPqcInspectionPieceDetailDO>> detailsCaptor =
                ArgumentCaptor.forClass(java.util.Collection.class);
        verify(pieceDetailMapper).insertBatch(detailsCaptor.capture());
        for (var detail : detailsCaptor.getValue()) {
            assertNull(detail.getSelectedEquipmentId());
            assertNull(detail.getSelectedEquipmentName());
            assertEquals(tool, detail.getSelectedEquipmentNumber());
        }
        var requestCaptor = ArgumentCaptor.forClass(MesProcessPoolCreatePqcInspectionReqDTO.class);
        verify(eventService).createPqcInspectionEvent(requestCaptor.capture());
        Map<?, ?> payload = JsonUtils.parseObject(requestCaptor.getValue().getRawPayload(), Map.class);
        Method readOriginal = cn.iocoder.yudao.module.mes.service.pro.processpool.team
                .MesTeamLeaderActiveOrderDetailServiceImpl.class.getDeclaredMethod(
                        "resolvePqcSubmittedItemDetails", Object.class, Long.class);
        readOriginal.setAccessible(true);
        @SuppressWarnings("unchecked")
        var originalRows = (List<cn.iocoder.yudao.module.mes.service.pro.processpool.team
                .MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail>) readOriginal.invoke(
                        null, payload.get("pqcItemDetails"), ACTIVE_ORDER_ID);
        assertEquals(2, originalRows.size());
        assertTrue(originalRows.stream().allMatch(row -> tool.equals(row.getSelectedEquipmentNumber())));
    }

    @Test
    void unconfiguredInspectionToolRejectsAnInventedDeviceAndKeepsEmptyOldRequestsEmpty() {
        var item = new MesFrontlinePqcInspectionItem(
                "ID-001", "外观", "触摸检验", "合格", "手感", "全检",
                null, null, "", null, false, "QUALITATIVE", List.of());
        var result = MesFrontlinePqcSubmitCommand.ItemResult.builder()
                .itemCode("ID-001").sampleValues(List.of("合格")).build();
        assertNull(MesFrontlinePqcContextServiceImpl.resolveSelectedEquipment(item, result));
        result.setSelectedEquipmentNumber("目测");
        var error = assertThrows(ServiceException.class,
                () -> MesFrontlinePqcContextServiceImpl.resolveSelectedEquipment(item, result));
        assertEquals("检验项目“外观”的器具与检验规程不一致，请刷新后核对规程中的器具。", error.getMessage());
        result.setSelectedEquipmentNumber("手感");
        result.setSelectedEquipmentId(1101L);
        assertThrows(ServiceException.class, () -> MesFrontlinePqcContextServiceImpl.resolveSelectedEquipment(item, result));
    }

    @Test
    void processResponseKeepsTaskIdentityOnlyInTaskOptions() {
        Set<String> forbiddenProcessFields = Set.of(
                "pqcTaskId", "inspectionRuleKey", "taskStatus", "inspectionType",
                "businessDate", "shiftCode", "roundNo", "plannedInspectionQuantity");

        List<String> duplicatedTaskFields = Arrays.stream(MesFrontlinePqcProcessRespVO.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName)
                .filter(forbiddenProcessFields::contains)
                .toList();

        assertEquals(List.of(), duplicatedTaskFields);
    }

    private static final long WORK_ORDER_ID = 1001L;
    private static final long ROUTE_ID = 2001L;
    private static final long ROUTE_VERSION_ID = 3001L;
    private static final long PRODUCT_ID = 4001L;
    private static final long ACTIVE_ORDER_ID = 5001L;
    private static final long DCC_PROJECT_ID = 6001L;
    private static final long REGULATION_ID = 7001L;
    private static final long REGULATION_VERSION_ID = 8001L;
    private static final long QA_PROCESS_ID = 9001L;

    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    private MesProWorkOrderMapper workOrderMapper;
    private MesProRouteMapper routeMapper;
    private MesProRouteVersionMapper routeVersionMapper;
    private DccProjectCodeMapper dccProjectCodeMapper;
    private MesQaInspectionRegulationMapper regulationMapper;
    private MesQaInspectionRegulationVersionMapper versionMapper;
    private MesQaInspectionRegulationProcessMapper regulationProcessMapper;
    private MesQaInspectionRegulationItemMapper regulationItemMapper;
    private MesQaInspectionRegulationItemEquipmentMapper regulationItemEquipmentMapper;
    private MesPqcInspectionTaskMapper pqcTaskMapper;
    private MesProProcessPoolEventMapper processPoolEventMapper;
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private MesPqcInspectionPieceDetailMapper pieceDetailMapper;
    private MesProcessPoolTeamLeaderScopeMapper scopeMapper;
    private MesProcessPoolTeamDeviceMapper teamDeviceMapper;
    private AdminUserApi adminUserApi;
    private MesProcessPoolEventService eventService;
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private MesProBatchRecordExecutionSignatureService signatureService;
    private MesQaInspectionRegulationService regulationService;
    private MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService;
    private MesMdItemService itemService;
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    private GxpAuditService gxpAuditService;
    private MesFrontlinePqcContextService service;
    private boolean actualPersonnelScopes;
    private boolean selfSubmission;
    private boolean explicitUnboundEquipment;
    private boolean currentEquipmentConfigured;
    private boolean selectBoundCommonEquipment;
    private boolean missingLockedSnapshot;
    private String lockedSnapshotOverride;
    private boolean legacyUnboundEquipment;
    private boolean foreignPersonnelScope;
    private boolean projectlessCommonSubmission;

    @Test
    void projectlessLockedCommonTaskCanBeSubmittedWithItsOwnItemsAndSignature() {
        projectlessCommonSubmission = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
        verify(pqcItemEquipmentConfigService).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                eq(null), eq(REGULATION_VERSION_ID), eq(Set.of("ID-001")));
        verify(dccProjectCodeMapper, never()).selectById(anyLong());
    }

    @Test
    void rejectedOldPersonnelEnableKeepsActualUniqueOwnerAndAllowsBSubmissionAndAssignment() throws Exception {
        var db = new cn.iocoder.yudao.module.mes.service.pro.MesSa36Sa38MapperFixture();
        db.table(MesProcessPoolTeamLeaderScopeDO.class,"mes_pro_process_pool_team_leader_scope");
        db.register(MesProcessPoolTeamLeaderScopeMapper.class);
        scopeMapper=db.mapper(MesProcessPoolTeamLeaderScopeMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"scopeMapper",scopeMapper);
        actualPersonnelScopes=true;
        var permissions=mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        when(permissions.hasAnyRoles(3002L,"pqc_permission")).thenReturn(true);
        when(permissions.hasAnyPermissions(anyLong(),anyString())).thenReturn(true);
        var personnel=new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelServiceImpl(
                scopeMapper,adminUserApi,permissions,mock(cn.iocoder.yudao.module.system.api.permission.RoleApi.class));
        var authority=mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class);
        when(authority.lockTenantApprovalAuthority(1L)).thenReturn(new cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO(1L, 1L));
        org.springframework.test.util.ReflectionTestUtils.setField(personnel,"qualificationAuthority",authority);
        var owners=new cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffOwnerResolver();
        var users=mock(cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper.class);
        when(users.selectById(anyLong())).thenAnswer(call -> {
            var user=new cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO()
                    .setId(call.getArgument(0)).setStatus(0);user.setTenantId(1L);return user;
        });
        org.springframework.test.util.ReflectionTestUtils.setField(owners,"users",users);
        org.springframework.test.util.ReflectionTestUtils.setField(owners,"permissions",permissions);
        org.springframework.test.util.ReflectionTestUtils.setField(owners,"scopes",scopeMapper);
        cn.iocoder.yudao.framework.tenant.core.util.TenantUtils.execute(1L, () -> db.transaction.executeWithoutResult(tx -> {
            var foreign=pqcEmployeeScope(3000L,3002L).setId(67L).setEnabled(true);foreign.setTenantId(2L);scopeMapper.insert(foreign);
            var old=pqcEmployeeScope(3000L,3002L).setId(66L).setEnabled(true);old.setTenantId(1L);scopeMapper.insert(old);
            personnel.updatePersonnelStatus(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO
                    .builder().leaderUserId(3000L).scopeId(66L).enabled(false).build());
            Long b=personnel.linkFormalInspector(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelLinkReqBO
                    .builder().leaderUserId(3001L).systemUserId(3002L).build());
            assertEquals(1L,scopeMapper.selectById(b).getTenantId());
            assertEquals(1,scopeMapper.selectActivePqcEmployeeScopesByEmployeeUserId(3002L).size());
            var before=db.jdbc.queryForList("SELECT * FROM mes_pro_process_pool_team_leader_scope ORDER BY id");
            var ex=assertThrows(ServiceException.class, () -> personnel.updatePersonnelStatus(
                    cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO
                            .builder().leaderUserId(3000L).scopeId(66L).enabled(true).build()));
            assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_PQC_PERSONNEL_OCCUPIED_BY_OTHER_LEADER.getCode(),ex.getCode());
            assertEquals(before,db.jdbc.queryForList("SELECT * FROM mes_pro_process_pool_team_leader_scope ORDER BY id"));
            assertEquals(3001L,scopeMapper.selectActivePqcEmployeeScopesByEmployeeUserId(3002L).get(0).getLeaderUserId());
            submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST","FIRST","FIRST","confirmed");
            personnel.updatePersonnelStatus(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO
                    .builder().leaderUserId(3001L).scopeId(b).enabled(true).build());
            personnel.updatePersonnelStatus(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO
                    .builder().leaderUserId(3001L).scopeId(b).enabled(false).build());
            personnel.updatePersonnelStatus(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO
                    .builder().leaderUserId(3000L).scopeId(66L).enabled(true).build());
            assertEquals(3000L,scopeMapper.selectActivePqcEmployeeScopesByEmployeeUserId(3002L).get(0).getLeaderUserId());
        }));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {
            "NULL, 1040506118, PQC 损耗数量不能为空，请填写损耗数量",
            "-1, 1040506119, PQC 损耗数量不能小于 0，当前损耗数量为 -1",
            "6, 1040506120, PQC 损耗数量（6）不能大于实际检验数量（5），请核对后提交"
    }, nullValues = "NULL")
    void initialSubmissionReportsExactScrapQuantityViolationBeforeSigning(
            Integer scrapQuantity, Integer errorCode, String message) {
        long taskId = 9101L;
        when(pqcTaskMapper.selectInitialByIdForUpdate(taskId)).thenReturn(pendingTask(taskId));
        when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                .thenReturn(List.of(pqcEmployeeScope(3001L, 3002L)));
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(3001L), enabledUser(3002L)));
        var command = MesFrontlinePqcSubmitCommand.builder()
                .activeOrderId(ACTIVE_ORDER_ID).pqcTaskId(taskId)
                .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                .actualEmployeeId(3002L).inspectionTotal(5L).actualInspectionQuantity(5).scrapQuantity(scrapQuantity)
                .signaturePassword("test-password").build();

        var error = assertThrows(ServiceException.class, () -> service.submitPqcInspection(3001L, command));

        assertEquals(errorCode, error.getCode());
        assertEquals(message, error.getMessage());
        verify(signatureService, never()).validatePqcSubmitSignature(any(), any());
        verify(eventService, never()).createPqcInspectionEvent(any());
        verify(pqcTaskMapper, never()).updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void shouldKeepBoundCommonSnapshotEquipmentWhenDynamicConfigIsEmpty() throws Exception {
        var item = new MesFrontlinePqcProcessRespVO.PqcInspectionItem();
        item.setItemCode("COMMON-BOUND");
        var equipment = new MesFrontlinePqcProcessRespVO.PqcEquipmentOption();
        equipment.setEquipmentId(7L);
        equipment.setEquipmentNumber("EQ-7");
        item.setEquipmentOptions(List.of(equipment));
        var method = MesFrontlinePqcContextServiceImpl.class.getDeclaredMethod("applyCurrentEquipmentOptions",
                Long.class, Long.class, List.class, Map.class);
        method.setAccessible(true);
        method.invoke(service, null, 1L, List.of(item), Map.of());
        assertEquals(true, item.getEquipmentRequired());
        assertEquals("EQ-7", item.getEquipmentOptions().get(0).getEquipmentNumber());
    }

    @BeforeEach
    void setUp() {
        activeOrderMapper = mock(MesProcessPoolActiveOrderMapper.class);
        processPoolEventMapper = mock(MesProProcessPoolEventMapper.class);
        processSnapshotMapper = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        workOrderMapper = mock(MesProWorkOrderMapper.class);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(workOrderMapper.selectByIdForUpdate(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        routeMapper = mock(MesProRouteMapper.class);
        routeVersionMapper = mock(MesProRouteVersionMapper.class);
        dccProjectCodeMapper = mock(DccProjectCodeMapper.class);
        regulationMapper = mock(MesQaInspectionRegulationMapper.class);
        versionMapper = mock(MesQaInspectionRegulationVersionMapper.class);
        regulationProcessMapper = mock(MesQaInspectionRegulationProcessMapper.class);
        regulationItemMapper = mock(MesQaInspectionRegulationItemMapper.class);
        regulationItemEquipmentMapper = mock(MesQaInspectionRegulationItemEquipmentMapper.class);
        when(regulationItemEquipmentMapper.selectListByVersionId(anyLong())).thenReturn(List.of());
        regulationService = mock(MesQaInspectionRegulationService.class);
        pqcItemEquipmentConfigService = mock(MesPqcItemEquipmentConfigService.class);
        pqcTaskMapper = mock(MesPqcInspectionTaskMapper.class);
        pieceDetailMapper = mock(MesPqcInspectionPieceDetailMapper.class);
        itemService = mock(MesMdItemService.class);
        scopeMapper = mock(MesProcessPoolTeamLeaderScopeMapper.class);
        teamDeviceMapper = mock(MesProcessPoolTeamDeviceMapper.class);
        when(teamDeviceMapper.selectBatchIds(any())).thenReturn(List.of(
                MesProcessPoolTeamDeviceDO.builder().id(2101L).deviceCode("FM")
                        .deviceName("压力表").enabled(true).deviceStatus("ENABLED").build()));
        adminUserApi = mock(AdminUserApi.class);
        eventService = mock(MesProcessPoolEventService.class);
        pqcRecordMapper = mock(MesProProcessPoolPqcRecordMapper.class);
        signatureService = mock(MesProBatchRecordExecutionSignatureService.class);
        nonconformanceReviewService = mock(MesProEdhrNonconformanceReviewService.class);
        gxpAuditService = mock(GxpAuditService.class);
        service = new MesFrontlinePqcContextServiceImpl(activeOrderMapper, processPoolEventMapper,
                processSnapshotMapper,
                teamDeviceMapper,
                workOrderMapper, routeMapper, routeVersionMapper, dccProjectCodeMapper,
                regulationMapper, versionMapper, regulationProcessMapper, regulationItemMapper,
                regulationService, pqcItemEquipmentConfigService, pqcTaskMapper,
                pieceDetailMapper, itemService, scopeMapper,
                adminUserApi, eventService, pqcRecordMapper, signatureService, nonconformanceReviewService,
                gxpAuditService);
        var sampling = new MesPqcSamplingRecalculation();
        org.springframework.test.util.ReflectionTestUtils.setField(sampling, "regulationItemMapper", regulationItemMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(sampling, "regulationVersionMapper", versionMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(sampling, "regulationProcessMapper", regulationProcessMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "samplingRecalculation", sampling);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "roundReleaseStateService",
                mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pqcCoverageService", mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "concessionProgressResolver",
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver(
                        mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper.class)));
        var historyReader = mock(MesFrontlinePqcReviewHistoryReader.class);
        when(historyReader.read(any(), any(), any())).thenReturn(
                new MesFrontlinePqcReviewHistoryReader.Projection("PENDING", List.of()));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pqcReviewHistoryReader", historyReader);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "productionTimeReader",
                mock(MesPqcProductionTimeReader.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "dailyProduction",
                mock(MesPqcDailyProduction.class));
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
    }

    @Test
    void listActiveOrdersExcludesCompletedOrderEvenWithPendingInspectionOnSameWorkOrder() {
        List<MesProcessPoolActiveOrderDO> activeOrders = List.of(
                activeOrder(5001L, 1001L, LocalDateTime.of(2026, 8, 12, 8, 0)),
                activeOrder(5002L, 1001L, LocalDateTime.of(2026, 8, 12, 8, 1)),
                activeOrder(5003L, 1001L, LocalDateTime.of(2026, 8, 12, 8, 2)).setBusinessStatus("COMPLETED"));
        when(activeOrderMapper.selectActiveList()).thenReturn(activeOrders);
        when(pqcTaskMapper.selectActiveOrderIdsByTaskStatus(Set.of(5001L, 5002L, 5003L), "PENDING"))
                .thenReturn(Set.of(5001L, 5003L));
        when(workOrderMapper.selectListByIds(any())).thenReturn(List.of(workOrder(1001L).setMaterialSpecification("20 mL")));
        when(routeMapper.selectListByIdsIgnoreDeleted(any())).thenReturn(List.of(route()));
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(routeVersion(PRODUCT_ID));
        when(itemService.getItemMap(Set.of(PRODUCT_ID))).thenReturn(Map.of(PRODUCT_ID, productItem()));

        List<MesFrontlineActiveOrderCandidate> result = service.listActiveOrders();

        assertEquals(List.of(5002L, 5001L),
                result.stream().map(MesFrontlineActiveOrderCandidate::activeOrderId).toList());
        assertEquals(List.of(1001L, 1001L),
                result.stream().map(MesFrontlineActiveOrderCandidate::workOrderId).toList());
        assertEquals(List.of("20 mL", "20 mL"),
                result.stream().map(MesFrontlineActiveOrderCandidate::productSpecification).toList());
        assertEquals(List.of(ROUTE_VERSION_ID, ROUTE_VERSION_ID),
                result.stream().map(MesFrontlineActiveOrderCandidate::routeVersionId).toList());
        verify(pqcTaskMapper).selectInitialListByActiveOrderIds(Set.of(5001L, 5002L));
    }

    @Test
    void listActiveOrdersProgressCountsConfirmedAndMissingTasksAndExcludesCancelled() {
        prepareActiveOrderList(routeVersion());
        var confirmed = MesPqcInspectionTaskDO.builder().id(1L).activeOrderId(ACTIVE_ORDER_ID).inspectionType("FIRST")
                .taskStatus("CONFIRMED").build();
        var submitted = MesPqcInspectionTaskDO.builder().id(2L).activeOrderId(ACTIVE_ORDER_ID).inspectionType("FIRST")
                .taskStatus("SUBMITTED").build();
        var pending = MesPqcInspectionTaskDO.builder().id(3L).activeOrderId(ACTIVE_ORDER_ID).inspectionType("FIRST")
                .taskStatus("PENDING").build();
        var cancelled = MesPqcInspectionTaskDO.builder().id(4L).activeOrderId(ACTIVE_ORDER_ID).inspectionType("FIRST")
                .taskStatus("CANCELLED").build();
        when(pqcTaskMapper.selectInitialListByActiveOrderIds(Set.of(ACTIVE_ORDER_ID)))
                .thenReturn(List.of(confirmed, submitted, pending, cancelled));
        var coverage = (cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService)
                org.springframework.test.util.ReflectionTestUtils.getField(service, "pqcCoverageService");
        when(coverage.missingExpectedPqcTaskIdentities(any(), eq(List.of(confirmed, submitted, pending)), any()))
                .thenReturn(List.of("missing"));
        assertEquals(new BigDecimal("25.000000"), service.listActiveOrders().get(0).inspectionProgressPercent());

        when(pqcTaskMapper.selectInitialListByActiveOrderIds(Set.of(ACTIVE_ORDER_ID))).thenReturn(List.of());
        assertEquals(new BigDecimal("0.000000"), service.listActiveOrders().get(0).inspectionProgressPercent());
    }

    @Test
    void listActiveOrdersUsesFrozenExecutionIdentityWithoutPublishedProductMembership() {
        prepareActiveOrderList(routeVersion(PRODUCT_ID + 1));

        assertEquals(ACTIVE_ORDER_ID, service.listActiveOrders().get(0).activeOrderId());

        // An eDHR order can use a route published without any scheduling product list.
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(
                routeVersion().setRouteSnapshotJson("{\"configSnapshots\":{}}"));
        assertEquals(ROUTE_VERSION_ID, service.listActiveOrders().get(0).routeVersionId());
    }

    @Test
    void listActiveOrdersRetainsPublishedVersionAndRouteOwnershipChecks() {
        for (MesProRouteVersionDO invalid : List.of(
                routeVersion().setRouteId(ROUTE_ID + 1),
                routeVersion().setActive(false).setLifecycleStatus("DRAFT"),
                routeVersion().setActive(false).setLifecycleStatus("ACTIVE"))) {
            prepareActiveOrderList(invalid);
            assertThrows(ServiceException.class, service::listActiveOrders);
        }
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(null);
        assertThrows(ServiceException.class, service::listActiveOrders);
    }

    @Test
    void listActiveOrdersKeepsSupersededFrozenVersionAndBlocksMissingQaSources() {
        prepareActiveOrderList(routeVersion().setActive(false).setLifecycleStatus("SUPERSEDED"));
        assertEquals(ROUTE_VERSION_ID, service.listActiveOrders().get(0).routeVersionId());

        MesProcessPoolActiveOrderDO order = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0)).setPqcQaSourceVersionIdsJson(null);
        when(activeOrderMapper.selectActiveList()).thenReturn(List.of(order));
        assertTrue(service.listActiveOrders().get(0).readBlocked());
    }

    private void prepareActiveOrderList(MesProRouteVersionDO version) {
        when(activeOrderMapper.selectActiveList()).thenReturn(List.of(activeOrder(
                ACTIVE_ORDER_ID, WORK_ORDER_ID, LocalDateTime.of(2026, 8, 12, 8, 0))));
        when(workOrderMapper.selectListByIds(any())).thenReturn(List.of(workOrder(WORK_ORDER_ID)));
        when(routeMapper.selectListByIdsIgnoreDeleted(any())).thenReturn(List.of(route()));
        when(routeVersionMapper.selectById(ROUTE_VERSION_ID)).thenReturn(version);
        when(itemService.getItemMap(Set.of(PRODUCT_ID))).thenReturn(Map.of(PRODUCT_ID, productItem()));
    }

    @Test
    void listActiveOrdersBlocksModernEvidenceWithMissingFrozenAql() {
        prepareActiveOrderList(routeVersion(PRODUCT_ID));
        var task = pendingTaskForSource(7002L, REGULATION_VERSION_ID, QA_PROCESS_ID, "ID-001",
                "PATROL", "PATROL", "PATROL");
        task.setInspectionSamplingPlanJson("{\"ID-001\":{\"standard\":\"GB/T 2828.1-2012\",\"totalQuantity\":50,"+
                "\"inspectionLevel\":\"I\",\"aql\":null,\"sampleCode\":\"D\",\"nominalSampleSize\":8,"+
                "\"adjustedSampleCode\":\"D\",\"adjustedSampleSize\":8,\"aqlArrow\":\"NONE\","+
                "\"inspectionQuantity\":5,\"fullInspection\":false}}");
        String originalEvidence = task.getInspectionSamplingPlanJson();
        prepareCurrentPatrolStandard();
        when(pqcTaskMapper.selectInitialListByActiveOrderIds(Set.of(ACTIVE_ORDER_ID))).thenReturn(List.of(task));
        var candidate = service.listActiveOrders().get(0);
        assertTrue(candidate.readBlocked());
        assertNotNull(candidate.readBlockReason());
        assertNull(candidate.inspectionProgressPercent());
        assertEquals(originalEvidence, task.getInspectionSamplingPlanJson());
    }

    @Test
    void listActiveOrdersBlocksMissingPatrolSamplingSnapshot() {
        prepareActiveOrderList(routeVersion(PRODUCT_ID));
        var task = pendingTaskForSource(7001L, REGULATION_VERSION_ID, QA_PROCESS_ID, "ID-001",
                "PATROL", "PATROL", "PATROL");
        task.setInspectionSamplingPlanJson(null);
        String originalEvidence = task.getInspectionSamplingPlanJson();
        prepareCurrentPatrolStandard();
        when(pqcTaskMapper.selectInitialListByActiveOrderIds(Set.of(ACTIVE_ORDER_ID))).thenReturn(List.of(task));
        var candidate = service.listActiveOrders().get(0);
        assertTrue(candidate.readBlocked());
        assertNotNull(candidate.readBlockReason());
        assertNull(candidate.inspectionProgressPercent());
        assertEquals(originalEvidence, task.getInspectionSamplingPlanJson());
    }

    @Test
    void frozenWorkOrderRemainsVisibleButCannotEnterPqcFilling() {
        prepareActiveOrderList(routeVersion());
        MesProWorkOrderDO order = workOrder(WORK_ORDER_ID).setTemporaryFrozen(true);
        when(workOrderMapper.selectListByIds(any())).thenReturn(List.of(order));

        MesFrontlineActiveOrderCandidate blocked = service.listActiveOrders().get(0);
        assertEquals(ACTIVE_ORDER_ID, blocked.activeOrderId());
        assertTrue(blocked.readBlocked());
        assertEquals("生产工单已冻结或作废，暂不可填写PQC", blocked.readBlockReason());

        order.setTemporaryFrozen(false);
        assertFalse(service.listActiveOrders().get(0).readBlocked());
    }

    @Test
    void lockedQaProjectionRejectsTaskFromUnknownQaProcess() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(9101L).activeOrderId(ACTIVE_ORDER_ID)
                        .routeProcessId(30001L).processId(40001L)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(9999L)
                        .inspectionRuleKey("FIRST").inspectionType("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("FIRST").roundNo(1)
                        .plannedInspectionQuantity(5).taskStatus("PENDING").build()));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.listProcessesByActiveOrder(ACTIVE_ORDER_ID));

        assertEquals(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH.getCode(), error.getCode());
        verify(regulationService).getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID);
        verify(dccProjectCodeMapper, never()).selectEnabledList();
    }

    @ParameterizedTest
    @MethodSource("commonProjectIdentities")
    void lockedCommonQaProjectionAllowsTheCommonRegulationsOwnDccProject(Long commonDccProjectId) {
        long commonRegulationId = 7002L;
        long commonVersionId = 8002L;
        long commonQaProcessId = 9002L;
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        activeOrder.setPqcQaSourceVersionIdsJson("[8001,8002]");
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(versionMapper.selectById(commonVersionId)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(commonVersionId).regulationId(commonRegulationId).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(commonRegulationId)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(commonRegulationId).dccProjectCodeId(commonDccProjectId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON).build());
        when(regulationService.getLockedCommonVersionForOrder(commonRegulationId, commonVersionId))
                .thenReturn(lockedQaAggregate(commonDccProjectId, commonRegulationId, commonVersionId,
                        "PUBLISHED", qaPublishedProcess(commonQaProcessId, "COMMON-PACK-001", "初包装", 2,
                                qaPublishedItem("COMMON-001", List.of("PATROL")))));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                pendingTaskForSource(9101L, REGULATION_VERSION_ID, QA_PROCESS_ID,
                        "ID-001", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9102L, commonVersionId, commonQaProcessId,
                        "COMMON-001", "PATROL", "PATROL_AM", "AM")));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        assertEquals(2, result.size());
        assertEquals(List.of("PRODUCT_QA", "COMMON_PACKAGING"), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getRegulationSourceType).toList());
        assertEquals(commonDccProjectId, result.get(1).getDccProjectCodeId());
        assertEquals(commonVersionId, result.get(1).getRegulationVersionId());
        verify(regulationService).getLockedCommonVersionForOrder(commonRegulationId, commonVersionId);
        verify(pqcItemEquipmentConfigService).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                eq(commonDccProjectId), eq(commonVersionId), eq(List.of("COMMON-001")));
    }

    @ParameterizedTest
    @MethodSource("commonProjectIdentities")
    void lockedCommonQaProjectionPreservesSnapshotBoundEquipment(Long commonDccProjectId) {
        long commonRegulationId = 7002L;
        long commonVersionId = 8002L;
        long commonQaProcessId = 9002L;
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        activeOrder.setPqcQaSourceVersionIdsJson("[8001,8002]");
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(versionMapper.selectById(commonVersionId)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(commonVersionId).regulationId(commonRegulationId).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(commonRegulationId)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(commonRegulationId).dccProjectCodeId(commonDccProjectId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON).build());
        var boundItem = qaPublishedItem("COMMON-001", List.of("PATROL"));
        var boundOption = new MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption();
        boundOption.setEquipmentId(7L);
        boundOption.setEquipmentCode("EQ-7");
        boundOption.setEquipmentName("检测仪");
        boundOption.setDefaultFlag(true);
        boundOption.setSort(1);
        boundOption.setEquipmentNumber("EQ-7");
        boundItem.setEquipmentOptions(List.of(boundOption));
        boundItem.setEquipmentRequired(true);
        when(regulationService.getLockedCommonVersionForOrder(commonRegulationId, commonVersionId))
                .thenReturn(lockedQaAggregate(commonDccProjectId, commonRegulationId, commonVersionId,
                        "PUBLISHED", qaPublishedProcess(commonQaProcessId, "COMMON-PACK-001", "初包装", 2,
                                boundItem)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                pendingTaskForSource(9101L, REGULATION_VERSION_ID, QA_PROCESS_ID,
                        "ID-001", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9102L, commonVersionId, commonQaProcessId,
                        "COMMON-001", "PATROL", "PATROL_AM", "AM")));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        assertEquals(2, result.size());
        assertEquals(List.of("PRODUCT_QA", "COMMON_PACKAGING"), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getRegulationSourceType).toList());
        assertEquals(commonDccProjectId, result.get(1).getDccProjectCodeId());
        assertEquals(commonVersionId, result.get(1).getRegulationVersionId());
        verify(regulationService).getLockedCommonVersionForOrder(commonRegulationId, commonVersionId);
        assertEquals(true, result.get(1).getInspectionItems().get(0).getEquipmentRequired());
        assertEquals("EQ-7", result.get(1).getInspectionItems().get(0).getEquipmentOptions().get(0).getEquipmentNumber());
        verify(pqcItemEquipmentConfigService, never()).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                eq(commonDccProjectId), eq(commonVersionId), any());
    }

    @ParameterizedTest
    @MethodSource("commonProjectIdentities")
    void lockedCommonQaProjectionPreservesExplicitNoEquipment(Long commonDccProjectId) {
        long commonRegulationId = 7002L;
        long commonVersionId = 8002L;
        long commonQaProcessId = 9002L;
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        activeOrder.setPqcQaSourceVersionIdsJson("[8001,8002]");
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(versionMapper.selectById(commonVersionId)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(commonVersionId).regulationId(commonRegulationId).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(commonRegulationId)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(commonRegulationId).dccProjectCodeId(commonDccProjectId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON).build());
        var boundItem = qaPublishedItem("COMMON-001", List.of("PATROL"));
        var boundOption = new MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption();
        boundOption.setEquipmentId(7L);
        boundOption.setEquipmentCode("EQ-7");
        boundOption.setEquipmentName("检测仪");
        boundOption.setDefaultFlag(true);
        boundOption.setSort(1);
        boundOption.setEquipmentNumber("EQ-7");
        boundItem.setEquipmentOptions(List.of());
        boundItem.setEquipmentRequired(false);
        when(regulationService.getLockedCommonVersionForOrder(commonRegulationId, commonVersionId))
                .thenReturn(lockedQaAggregate(commonDccProjectId, commonRegulationId, commonVersionId,
                        "PUBLISHED", qaPublishedProcess(commonQaProcessId, "COMMON-PACK-001", "初包装", 2,
                                boundItem)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                pendingTaskForSource(9101L, REGULATION_VERSION_ID, QA_PROCESS_ID,
                        "ID-001", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9102L, commonVersionId, commonQaProcessId,
                        "COMMON-001", "PATROL", "PATROL_AM", "AM")));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        assertEquals(2, result.size());
        assertEquals(List.of("PRODUCT_QA", "COMMON_PACKAGING"), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getRegulationSourceType).toList());
        assertEquals(commonDccProjectId, result.get(1).getDccProjectCodeId());
        assertEquals(commonVersionId, result.get(1).getRegulationVersionId());
        verify(regulationService).getLockedCommonVersionForOrder(commonRegulationId, commonVersionId);
        assertEquals(false, result.get(1).getInspectionItems().get(0).getEquipmentRequired());
        assertTrue(result.get(1).getInspectionItems().get(0).getEquipmentOptions().isEmpty());
        verify(pqcItemEquipmentConfigService, never()).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                eq(commonDccProjectId), eq(commonVersionId), any());
    }

    private static Stream<Arguments> commonProjectIdentities() {
        return Stream.of(Arguments.of(6002L), Arguments.of((Long) null));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "初包装过程检验规程, '[8001,8002,8003]'",
            "美联初包装过程检验规程, '[8001,8003,8002]'"
    })
    void listProcessesPlacesCommonPackagingAfterAllProductQaProcesses(String smallPackaging, String sourceVersions) {
        long commonDccProjectId = 6002L;
        long commonRegulationId = 7002L;
        long commonVersionId = 8002L;
        long secondCommonDccProjectId = 6003L;
        long secondCommonRegulationId = 7003L;
        long secondCommonVersionId = 8003L;
        long firstCommonQaProcessId = 1002L;
        long secondCommonQaProcessId = 1003L;
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 9, 16, 8, 0));
        activeOrder.setPqcQaSourceVersionIdsJson(sourceVersions);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        var product = lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(9001L, "PRODUCT-QA-001", "清洗", 1,
                                qaPublishedItem("PRODUCT-001", List.of("FIRST"))),
                        qaPublishedProcess(9002L, "PRODUCT-QA-002", "清洁", 2,
                                qaPublishedItem("PRODUCT-002", List.of("FIRST"))),
                        qaPublishedProcess(9003L, "PRODUCT-QA-003", "组装螺杆八组件", 3,
                                qaPublishedItem("PRODUCT-003", List.of("FIRST"))),
                        qaPublishedProcess(9004L, "PRODUCT-QA-004", "光固外套四组件", 4,
                                qaPublishedItem("PRODUCT-004", List.of("FIRST"))),
                        qaPublishedProcess(9005L, "PRODUCT-QA-005", "装配", 5,
                                qaPublishedItem("PRODUCT-005", List.of("FIRST"))),
                        qaPublishedProcess(9006L, "PRODUCT-QA-006", "整体粘结", 6,
                                qaPublishedItem("PRODUCT-006", List.of("FIRST"))));
        product.setBatchRanges(java.util.stream.Stream.of("BEFORE", "ONLY", "AFTER").map(mode -> {
            var rule = new cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.BatchRange();
            rule.setStartKey("C:8002:COMMON-PACK-001");
            rule.setName(mode);
            rule.setMode(mode);
            return rule;
        }).toList());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(product);
        when(versionMapper.selectById(commonVersionId)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(commonVersionId).regulationId(commonRegulationId).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(commonRegulationId)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(commonRegulationId).dccProjectCodeId(commonDccProjectId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON).build());
        when(versionMapper.selectById(secondCommonVersionId)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(secondCommonVersionId).regulationId(secondCommonRegulationId).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(secondCommonRegulationId)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(secondCommonRegulationId).dccProjectCodeId(secondCommonDccProjectId)
                .ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON).build());
        when(regulationService.getLockedCommonVersionForOrder(commonRegulationId, commonVersionId))
                .thenReturn(lockedQaAggregate(commonDccProjectId, commonRegulationId, commonVersionId,
                        "PUBLISHED", qaPublishedProcess(firstCommonQaProcessId, "COMMON-PACK-001",
                                smallPackaging, 1,
                                qaPublishedItem("COMMON-001", List.of("PATROL")))));
        when(regulationService.getLockedCommonVersionForOrder(secondCommonRegulationId, secondCommonVersionId))
                .thenReturn(lockedQaAggregate(secondCommonDccProjectId, secondCommonRegulationId,
                        secondCommonVersionId, "PUBLISHED", qaPublishedProcess(secondCommonQaProcessId,
                                "COMMON-PACK-002", "大中包装过程检验规程", 1,
                                qaPublishedItem("COMMON-002", List.of("FIRST")))));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                pendingTaskForSource(9101L, REGULATION_VERSION_ID, 9001L,
                        "PRODUCT-001", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9102L, REGULATION_VERSION_ID, 9002L,
                        "PRODUCT-002", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9103L, REGULATION_VERSION_ID, 9003L,
                        "PRODUCT-003", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9104L, REGULATION_VERSION_ID, 9004L,
                        "PRODUCT-004", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9105L, REGULATION_VERSION_ID, 9005L,
                        "PRODUCT-005", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9106L, REGULATION_VERSION_ID, 9006L,
                        "PRODUCT-006", "FIRST", "FIRST", "FIRST"),
                pendingTaskForSource(9107L, commonVersionId, firstCommonQaProcessId,
                        "COMMON-001", "PATROL", "PATROL_AM", "AM"),
                pendingTaskForSource(9108L, secondCommonVersionId, secondCommonQaProcessId,
                        "COMMON-002", "FIRST", "FIRST", "FIRST")));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        assertEquals(8, result.size());
        assertEquals(List.of("BEFORE", "BEFORE", "BEFORE", "BEFORE", "BEFORE", "BEFORE", "ONLY", "AFTER"),
                result.stream().map(MesFrontlinePqcProcessRespVO::getBatchRangeName).toList());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getQaProcessSort).toList());
        assertEquals(List.of("PRODUCT_QA", "PRODUCT_QA", "PRODUCT_QA", "PRODUCT_QA", "PRODUCT_QA",
                "PRODUCT_QA", "COMMON_PACKAGING", "COMMON_PACKAGING"), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getRegulationSourceType).toList());
        assertEquals(List.of(9001L, 9002L, 9003L, 9004L, 9005L, 9006L,
                firstCommonQaProcessId, secondCommonQaProcessId), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getQaProcessId).toList());
        assertEquals(List.of("清洗", "清洁", "组装螺杆八组件", "光固外套四组件", "装配", "整体粘结",
                "小包装", "中大包装"), result.stream()
                .map(MesFrontlinePqcProcessRespVO::getQaProcessName).toList());
    }

    @Test
    void explicitUnboundEquipmentBlocksContextUntilRealConfigurationIsAdded() {
        var source = qaPublishedItem("ID-001", List.of("FIRST"));
        source.setInspectionTool("检测专用泵筒");
        source.setEquipmentUnboundReason("原文要求泵筒，真实台账待补齐");
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 20, 8, 0)));
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("RETIRED", qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "牢固度", 1, source)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of());
        var error = assertThrows(ServiceException.class, () -> service.listProcessesByActiveOrder(ACTIVE_ORDER_ID));
        assertTrue(error.getMessage().contains("请先在QA补齐设备配置"));
        assertTrue(error.getMessage().contains("原文要求泵筒，真实台账待补齐"));
        when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(anyLong(), anyLong(), any()))
                .thenReturn(Map.of("ID-001", List.of(new MesPqcItemEquipmentOption(
                        "ID-001", 1101L, "REAL-001", "检测专用泵筒", "REAL-001", true, 1))));
        var result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);
        assertEquals(1, result.get(0).getInspectionItems().get(0).getEquipmentOptions().size());
        assertEquals("原文要求泵筒，真实台账待补齐", result.get(0).getInspectionItems().get(0).getEquipmentUnboundReason());
        verify(regulationService, org.mockito.Mockito.times(2)).getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID);
    }

    @Test
    void directSubmitCannotBypassUnboundEquipmentGuard() {
        explicitUnboundEquipment = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void commonSubmitUsesBoundLockedSnapshotWithoutReadingDynamicConfiguration() {
        projectlessCommonSubmission = true;
        selectBoundCommonEquipment = true;
        lockedSnapshotOverride = "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"itemName\":\"外观\",\"equipmentRequired\":true,\"equipmentOptions\":[{\"equipmentId\":7,\"equipmentCode\":\"EQ-7\",\"equipmentName\":\"检测仪\",\"equipmentNumber\":\"EQ-7\",\"defaultFlag\":true,\"sort\":1}]}]}]}";
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
        verify(pqcItemEquipmentConfigService, never()).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                org.mockito.ArgumentMatchers.isNull(), eq(REGULATION_VERSION_ID), any());
    }

    @Test
    void commonSubmitPreservesExplicitNoEquipmentWithoutReadingDynamicConfiguration() {
        projectlessCommonSubmission = true;
        selectBoundCommonEquipment = false;
        lockedSnapshotOverride = "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"equipmentRequired\":false,\"equipmentOptions\":[]}]}]}";
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
        verify(pqcItemEquipmentConfigService, never()).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                org.mockito.ArgumentMatchers.isNull(), eq(REGULATION_VERSION_ID), any());
    }

    @Test
    void commonTaskCanSubmitWithLockedCommonVersionAndNoProductProject() {
        projectlessCommonSubmission = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
        verify(pqcItemEquipmentConfigService).listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                org.mockito.ArgumentMatchers.isNull(), eq(REGULATION_VERSION_ID), eq(Set.of("ID-001")));
    }

    @Test
    void directSubmitUsesCurrentEquipmentToReleaseHistoricalUnboundState() {
        explicitUnboundEquipment = true;
        currentEquipmentConfigured = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void directSubmitRejectsMissingLockedVersionSnapshot() {
        explicitUnboundEquipment = true;
        missingLockedSnapshot = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void directSubmitRejectsIncompleteLockedSnapshot() {
        explicitUnboundEquipment = true;
        lockedSnapshotOverride = "{\"processes\":[{\"items\":[{\"itemCode\":\"OTHER\"}]}]}";
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void directSubmitRejectsDuplicateLockedSnapshotItem() {
        explicitUnboundEquipment = true;
        lockedSnapshotOverride = "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\"},{\"itemCode\":\"ID-001\"}]}]}";
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void historicalSnapshotWithoutUnboundReasonRemainsExecutable() {
        explicitUnboundEquipment = true;
        legacyUnboundEquipment = true;
        lockedSnapshotOverride = "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"itemName\":\"目测\"}]}]}";
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void listProcessesAppliesLastSelectedEquipmentForActualEmployeeAndItem() {
        long loginUserId = 3001L;
        long actualEmployeeId = 3002L;
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 20, 8, 0));
        MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem equipmentItem =
                qaPublishedItem("ID-001", List.of("FIRST"));
        equipmentItem.setInspectionTool("砝码");
        equipmentItem.setEquipmentOptions(List.of(
                MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption.builder()
                        .equipmentId(1101L).equipmentCode("FM").equipmentName("砝码")
                        .equipmentNumber("FM-001").defaultFlag(false).sort(1).build()));
        when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(anyLong(), anyLong(), any()))
                .thenReturn(Map.of("ID-001", List.of(new MesPqcItemEquipmentOption(
                        "ID-001", 1101L, "FM", "砝码", "FM-001", false, 1))));

        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "牢固度", 1, equipmentItem)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(9101L).activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("FIRST").inspectionType("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 20)).shiftCode("FIRST").roundNo(1)
                        .plannedInspectionQuantity(5).taskStatus("PENDING").build()));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());
        when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                .thenReturn(List.of(pqcEmployeeScope(loginUserId, actualEmployeeId)));
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(loginUserId), enabledUser(actualEmployeeId)));
        when(pieceDetailMapper.selectLatestSelectedEquipmentByActualEmployeeAndItemCode(actualEmployeeId, "ID-001"))
                .thenReturn(MesPqcInspectionPieceDetailDO.builder()
                        .selectedEquipmentId(1101L)
                        .selectedEquipmentNumber("FM-001")
                        .build());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(
                ACTIVE_ORDER_ID, loginUserId, actualEmployeeId);

        verify((MesPqcProductionTimeReader) org.springframework.test.util.ReflectionTestUtils
                .getField(service, "productionTimeReader")).apply(ACTIVE_ORDER_ID, result);
        MesFrontlinePqcProcessRespVO.PqcInspectionItem processItem = result.get(0).getInspectionItems().get(0);
        assertEquals(1101L, processItem.getLastSelectedEquipmentId());
        assertEquals("FM-001", processItem.getLastSelectedEquipmentNumber());
        MesFrontlinePqcProcessRespVO.PqcInspectionItem taskItem =
                result.get(0).getPqcTaskOptions().get(0).getInspectionItems().get(0);
        assertEquals(1101L, taskItem.getLastSelectedEquipmentId());
        assertEquals("FM-001", taskItem.getLastSelectedEquipmentNumber());
        verify(pieceDetailMapper).selectLatestSelectedEquipmentByActualEmployeeAndItemCode(actualEmployeeId,
                "ID-001");
    }

    private MesPqcInspectionTaskDO prepareReturnedPatrol() {
        var order = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID, LocalDateTime.now());
        order.setTenantId(1L);
        when(activeOrderMapper.selectByIdForUpdate(ACTIVE_ORDER_ID)).thenReturn(order);
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(3001L), enabledUser(3002L)));
        var returns = mock(MesFrontlineReturnCorrectionService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "ownReturnService", returns);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "actionLog", mock(MesActiveOrderActionLog.class));
        var item = new MesFrontlineReturnCorrectionService.PqcItem("ID-001", "外观", "QUALITATIVE", null,
                null, null, null, null, null, null, java.util.Collections.nCopies(35, "合格"));
        var fields = new MesFrontlineReturnCorrectionService.PqcFields(35, 0, List.of(item));
        when(returns.getOwnReturned(9401L, ACTIVE_ORDER_ID, 15L, 2L, 3001L, "PQC"))
                .thenReturn(new MesFrontlineReturnCorrectionService.ReturnDetail(null, null, fields, null, Map.of(), null, List.of()));
        var task = pendingTask(9101L, "PATROL", "PATROL", "AM").setTaskStatus("SUBMITTED")
                .setSubmittedEventId(9401L).setActualInspectionQuantity(35);
        when(pqcTaskMapper.selectInitialByIdForUpdate(9101L)).thenReturn(task);
        return task;
    }

    @Test
    void ownReturnedPatrolCanChangeSignedQuantityAndRestoreMinimumWithoutChangingSignedRecord() {
        var task = prepareReturnedPatrol();
        var source = new ReturnSource(9401L, 15L, 2L);
        when(pqcTaskMapper.updateReturnedPatrolItemQuantities(eq(9101L), eq(ACTIVE_ORDER_ID), eq(9401L), anyString()))
                .thenAnswer(invocation -> {
                    task.setDraftInspectionItemQuantityJson(invocation.getArgument(3));
                    return 1;
                });
        for (int count : List.of(37, 1, 1)) {
            assertEquals(Map.of("ID-001", count), service.savePatrolInspectionItemQuantityDraft(
                    3001L, ACTIVE_ORDER_ID, 9101L, "ID-001", count, source));
            assertEquals("{\"ID-001\":" + count + "}", task.getDraftInspectionItemQuantityJson());
            assertEquals(35, task.getActualInspectionQuantity());
            assertEquals("SUBMITTED", task.getTaskStatus());
        }
        verify(pqcTaskMapper, never()).updateDraftPatrolItemQuantities(anyLong(), anyLong(), any());
    }

    @Test
    void returnedPatrolRejectsWrongActorRoundRevisionTaskAndClosedOrder() {
        var task = prepareReturnedPatrol();
        var source = new ReturnSource(9401L, 15L, 2L);
        for (var candidate : Arrays.asList(null, new ReturnSource(9401L, 14L, 2L), new ReturnSource(9401L, 15L, 1L))) {
            assertThrows(ServiceException.class, () -> service.savePatrolInspectionItemQuantityDraft(
                    3001L, ACTIVE_ORDER_ID, 9101L, "ID-001", 37, candidate));
        }
        assertThrows(ServiceException.class, () -> service.savePatrolInspectionItemQuantityDraft(
                3002L, ACTIVE_ORDER_ID, 9101L, "ID-001", 37, source));
        assertThrows(ServiceException.class, () -> service.savePatrolInspectionItemQuantityDraft(
                3001L, ACTIVE_ORDER_ID, 9101L, "ID-001", 0, source));
        task.setSubmittedEventId(9402L);
        assertThrows(ServiceException.class, () -> service.savePatrolInspectionItemQuantityDraft(
                3001L, ACTIVE_ORDER_ID, 9101L, "ID-001", 37, source));
        task.setSubmittedEventId(9401L);
        activeOrderMapper.selectByIdForUpdate(ACTIVE_ORDER_ID).setBusinessStatus("COMPLETED");
        assertThrows(ServiceException.class, () -> service.savePatrolInspectionItemQuantityDraft(
                3001L, ACTIVE_ORDER_ID, 9101L, "ID-001", 37, source));
        verify(pqcTaskMapper, never()).updateReturnedPatrolItemQuantities(anyLong(), anyLong(), anyLong(), any());
    }

    private MesFrontlinePqcSubmitCommand preparePqcSubmit(String inspectionType, String ruleKey, String shiftCode) {
        long loginUserId = 3001L;
        long actualEmployeeId = selfSubmission ? loginUserId : 3002L;
        long pqcTaskId = 9101L;
        long pqcEventId = 9401L;
        long signatureId = 9301L;
        LocalDateTime submitTime = LocalDateTime.of(2026, 8, 19, 15, 30);
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID, submitTime);
        var pending = pendingTask(pqcTaskId, inspectionType, ruleKey, shiftCode);
        if (explicitUnboundEquipment) {
            pending.setQaItemCode(null);
            pending.setPlannedInspectionQuantity(2);
            pending.setInspectionItemPlanJson("{\"ID-001\":2}");
        }
        when(pqcTaskMapper.selectInitialByIdForUpdate(pqcTaskId)).thenReturn(pending);
        when(pqcTaskMapper.updateById(any(MesPqcInspectionTaskDO.class))).thenReturn(1);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, 30001L, 40001L))
                .thenReturn(processSnapshot(30001L, 40001L));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L),
                processSnapshot(30002L, 40002L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of(
                        productionSubmitEvent(9201L, 30001L, 40001L),
                        productionSubmitEvent(9202L, 30001L, 40001L),
                        productionSubmitEvent(9203L, 30002L, 40002L)));
        if (!actualPersonnelScopes) {
            when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                    .thenReturn(selfSubmission ? (foreignPersonnelScope
                            ? List.of(pqcEmployeeScope(4001L, 4002L)) : List.of())
                            : List.of(pqcEmployeeScope(loginUserId, actualEmployeeId)));
        }
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(loginUserId), enabledUser(actualEmployeeId)));
        when(regulationProcessMapper.selectById(QA_PROCESS_ID)).thenReturn(MesQaInspectionRegulationProcessDO.builder()
                .id(QA_PROCESS_ID).regulationVersionId(REGULATION_VERSION_ID).build());
        when(versionMapper.selectById(REGULATION_VERSION_ID)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(REGULATION_VERSION_ID).regulationId(REGULATION_ID).lifecycleStatus("PUBLISHED")
                .snapshotJson(missingLockedSnapshot ? null : lockedSnapshotOverride != null ? lockedSnapshotOverride : explicitUnboundEquipment && !missingLockedSnapshot ? "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"itemName\":\"牢固度\",\"equipmentUnboundReason\":\"检测专用泵筒待补齐真实台账\"}]}]}" : "{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"itemName\":\"外观\"}]}]}").build());
        if (currentEquipmentConfigured) {
            when(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(anyLong(), anyLong(), any()))
                    .thenReturn(Map.of("ID-001", List.of(new MesPqcItemEquipmentOption(
                            "ID-001", 1101L, "REAL-001", "检测专用泵筒", "REAL-001", true, 1))));
        }
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(REGULATION_ID).dccProjectCodeId(projectlessCommonSubmission ? null : DCC_PROJECT_ID)
                .ownerModule(projectlessCommonSubmission ? MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON
                        : MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA).build());
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(DccProjectCodeDO.builder()
                .id(DCC_PROJECT_ID).build());
        when(regulationItemMapper.selectListByVersionId(REGULATION_VERSION_ID))
                .thenReturn("PATROL".equals(inspectionType) ? List.of(publishedItem(inspectionType))
                        : List.of(publishedItem(inspectionType), publishedItem("PATROL")));
        when(pqcTaskMapper.updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString()))
                .thenReturn(1);
        when(signatureService.recordPqcSubmitSignature(actualEmployeeId, pqcTaskId,
                "sign-123", "PQC任务" + pqcTaskId + "正式提交"))
                .thenReturn(signatureId);
        when(eventService.createPqcInspectionEvent(any(MesProcessPoolCreatePqcInspectionReqDTO.class)))
                .thenReturn(pqcEventId);
        when(pqcTaskMapper.updateSubmittedEventId(pqcTaskId, pqcEventId)).thenReturn(1);
        when(pieceDetailMapper.selectListByTaskId(pqcTaskId)).thenReturn(List.of(
                MesPqcInspectionPieceDetailDO.builder()
                        .id(9601L).taskId(pqcTaskId).sampleNo(1).itemCode("ID-001")
                        .itemName("外观").measuredValue("合格").itemResult("合格")
                        .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                        .build()));
        when(processPoolEventMapper.selectById(pqcEventId)).thenReturn(MesProProcessPoolEventDO.builder()
                .id(pqcEventId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK")
                .feedbackSourceId(pqcTaskId)
                .signatureId(signatureId)
                .actualEmployeeId(actualEmployeeId).signatureUserId(actualEmployeeId)
                .signatureSnapshot(pqcIdentitySnapshot(signatureId, actualEmployeeId, pqcTaskId))
                .serverSubmitTime(submitTime)
                .build());
        when(pqcRecordMapper.selectByEventId(pqcEventId)).thenReturn(MesProProcessPoolPqcRecordDO.builder()
                .id(9501L)
                .eventId(pqcEventId)
                .productionSubmitEventId(null)
                .signatureId(signatureId)
                .actualEmployeeId(actualEmployeeId).signatureUserId(actualEmployeeId)
                .inspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                .serverSubmitTime(submitTime)
                .build());

        return MesFrontlinePqcSubmitCommand.builder()
                .activeOrderId(ACTIVE_ORDER_ID)
                .pqcTaskId(pqcTaskId)
                .regulationVersionId(REGULATION_VERSION_ID)
                .qaProcessId(QA_PROCESS_ID)
                .actualEmployeeId(actualEmployeeId)
                .inspectionTotal(2L).actualInspectionQuantity(2)
                .scrapQuantity(submissionScrapQuantity)
                .signaturePassword("sign-123")
                .itemResults(List.of(MesFrontlinePqcSubmitCommand.ItemResult.builder()
                        .itemCode("ID-001")
                        .sampleValues(List.of("合格", "合格"))
                        .selectedEquipmentId(selectBoundCommonEquipment ? 7L : null)
                        .selectedEquipmentNumber(selectBoundCommonEquipment ? "EQ-7" : null)
                        .build()))
                .rawPayload(Map.of(
                        "nonconformanceDescription", "must-not-be-written",
                        "pqcDraft", Map.of("defectDescription", "must-not-be-written")))
                .clientSubmitTime(submitTime)
                .build();
    }

    @Test
    void submitProcessSignsOnceAndPersistsSeparateEventsAndAudits() {
        var first = preparePqcSubmit("FIRST", "FIRST", "FIRST");
        var second = JsonUtils.parseObject(JsonUtils.toJsonString(first), MesFrontlinePqcSubmitCommand.class);
        second.setPqcTaskId(9102L);
        when(pqcTaskMapper.selectInitialByIdForUpdate(9102L)).thenReturn(pendingTask(9102L, "FIRST", "FIRST", "FIRST"));
        var time = first.getClientSubmitTime();
        when(signatureService.recordPqcProcessSignature(eq(3002L), eq(first.getSignaturePassword()), any()))
                .thenReturn(new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult(
                        9301L, "VALID", time, time.minusDays(1), null, null, null, null, null, null));
        when(eventService.createPqcInspectionEvent(any())).thenReturn(9401L, 9402L);
        when(pqcTaskMapper.updateSubmittedEventId(9102L, 9402L)).thenReturn(1);
        var details = pieceDetailMapper.selectListByTaskId(9101L);
        when(pieceDetailMapper.selectListByTaskId(9102L)).thenReturn(details);
        when(processPoolEventMapper.selectById(9402L)).thenReturn(MesProProcessPoolEventDO.builder()
                .id(9402L).eventType("PQC_INSPECTION").feedbackSourceType("MES_PQC_INSPECTION_TASK")
                .feedbackSourceId(9102L).signatureId(9301L).actualEmployeeId(3002L).signatureUserId(3002L)
                .signatureSnapshot(pqcIdentitySnapshot(9301L, 3002L, 9102L)).serverSubmitTime(time).build());
        when(pqcRecordMapper.selectByEventId(9402L)).thenReturn(MesProProcessPoolPqcRecordDO.builder()
                .id(9502L).eventId(9402L).signatureId(9301L).actualEmployeeId(3002L).signatureUserId(3002L)
                .inspectionResult("SUCCESS").serverSubmitTime(time).build());
        var results = service.submitPqcProcess(3001L, List.of(first, second));
        var signingLocks = org.mockito.Mockito.inOrder(gxpAuditService, signatureService, activeOrderMapper);
        signingLocks.verify(gxpAuditService).acquireLedgerLock();
        signingLocks.verify(signatureService).lockPqcSigningAuthority();
        signingLocks.verify(activeOrderMapper).selectByIdForUpdate(first.getActiveOrderId());
        assertEquals(List.of(9401L, 9402L), results.stream().map(MesFrontlinePqcSubmitResult::pqcEventId).toList());
        assertEquals(List.of(9301L, 9301L), results.stream().map(MesFrontlinePqcSubmitResult::signatureId).toList());
        verify(signatureService).recordPqcProcessSignature(eq(3002L), eq(first.getSignaturePassword()), any());
        var events = org.mockito.ArgumentCaptor.forClass(MesProcessPoolCreatePqcInspectionReqDTO.class);
        verify(eventService, org.mockito.Mockito.times(2)).createPqcInspectionEvent(events.capture());
        for (var event : events.getAllValues()) {
            var snapshot = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(event.getSignatureSnapshot());
            assertEquals(time.toString(), snapshot.path("signedAt").asText());
            assertEquals(time.minusDays(1).toString(), snapshot.path("businessOccurredAt").asText());
        }
        verify(signatureService, never()).recordPqcSubmitSignature(any(), any(), any(), any());
        verify(gxpAuditService, org.mockito.Mockito.times(2)).append(any());
    }

    @Test
    void rejectDuplicateForeignAndInvalidTasksBeforeSigningOrWriting() {
        var first = preparePqcSubmit("FIRST", "FIRST", "FIRST");
        var second = JsonUtils.parseObject(JsonUtils.toJsonString(first), MesFrontlinePqcSubmitCommand.class);
        assertThrows(ServiceException.class, () -> service.submitPqcProcess(3001L, List.of(first, second)));
        second.setPqcTaskId(9102L);
        second.setQaProcessId(QA_PROCESS_ID + 1);
        assertThrows(ServiceException.class, () -> service.submitPqcProcess(3001L, List.of(first, second)));
        second.setQaProcessId(QA_PROCESS_ID);
        assertThrows(ServiceException.class, () -> service.submitPqcProcess(3001L, List.of(first, second)));
        verify(signatureService, never()).recordPqcProcessSignature(any(), any(), any());
        verify(eventService, never()).createPqcInspectionEvent(any());
    }

    @ParameterizedTest(name = "{0} inspection with {3} formal work order")
    @MethodSource("adjustableTaskIdentities")
    void submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType(
            String inspectionType, String ruleKey, String shiftCode, String workState) {
        long loginUserId = 3001L;
        long actualEmployeeId = selfSubmission ? loginUserId : 3002L;
        long pqcTaskId = 9101L;
        long pqcEventId = 9401L;
        long signatureId = 9301L;
        var command = preparePqcSubmit(inspectionType, ruleKey, shiftCode);
        var activeOrder = activeOrderMapper.selectById(ACTIVE_ORDER_ID);
        if (explicitUnboundEquipment && !currentEquipmentConfigured && !legacyUnboundEquipment) {
            var error = assertThrows(ServiceException.class, () -> service.submitPqcInspection(loginUserId, command));
            if (missingLockedSnapshot) {
                assertTrue(error.getMessage().contains("lockedQaSnapshot缺失"));
            } else if (lockedSnapshotOverride != null) {
                assertTrue(error.getMessage().contains("lockedQaSnapshot.items"));
            } else {
                assertTrue(error.getMessage().contains("请先在QA补齐设备配置"));
                assertTrue(error.getMessage().contains("检测专用泵筒待补齐真实台账"));
            }
            verify(signatureService, never()).validatePqcSubmitSignature(any(), any());
            verify(eventService, never()).createPqcInspectionEvent(any());
            verify(pqcTaskMapper, never()).updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString());
            return;
        }
        if (!workState.equals("confirmed")) {
            var persisted = workOrder(WORK_ORDER_ID);
            persisted.setStatus(workState.equals("canceled") ? 3 : workState.equals("finished") || workState.equals("released") ? 2 : 1);
            if (workState.equals("foreign")) persisted.setTenantId(2L);
            if (workState.equals("released")) persisted.setReleaseDecisionId(99L);
            if (workState.equals("frozen")) persisted.setTemporaryFrozen(true);
            if (workState.equals("completed")) activeOrder.setBusinessStatus("COMPLETED");
            if (workState.equals("locked")) {
                var releaseState = (cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService)
                        org.springframework.test.util.ReflectionTestUtils.getField(service, "roundReleaseStateService");
                when(releaseState.isReleaseApplicationLockedForUpdate(ACTIVE_ORDER_ID)).thenReturn(true);
            }
            when(workOrderMapper.selectByIdForUpdate(WORK_ORDER_ID)).thenReturn(workState.equals("missing") ? null : persisted);
            if (!workState.equals("finished")) {
                assertThrows(ServiceException.class, () -> service.submitPqcInspection(loginUserId, command));
                verify(pqcTaskMapper, never()).updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString());
                verify(signatureService, never()).recordPqcSubmitSignature(any(), any(), any(), any());
                verify(eventService, never()).createPqcInspectionEvent(any());
                verify(gxpAuditService, never()).append(any());
                return;
            }
        }
        MesFrontlinePqcSubmitResult result = service.submitPqcInspection(loginUserId, command);

        assertEquals(pqcEventId, result.pqcEventId());
        if (selectBoundCommonEquipment) {
            @SuppressWarnings("unchecked")
            ArgumentCaptor<java.util.Collection<MesPqcInspectionPieceDetailDO>> detailsCaptor =
                    ArgumentCaptor.forClass(java.util.Collection.class);
            verify(pieceDetailMapper).insertBatch(detailsCaptor.capture());
            assertEquals(2, detailsCaptor.getValue().size());
            for (var detail : detailsCaptor.getValue()) {
                assertEquals(7L, detail.getSelectedEquipmentId());
                assertEquals("EQ-7", detail.getSelectedEquipmentCode());
                assertEquals("检测仪", detail.getSelectedEquipmentName());
                assertEquals("EQ-7", detail.getSelectedEquipmentNumber());
            }
        }
        var lockOrder = org.mockito.Mockito.inOrder(gxpAuditService, signatureService, activeOrderMapper, pqcTaskMapper, workOrderMapper);
        lockOrder.verify(gxpAuditService).acquireLedgerLock();
        lockOrder.verify(signatureService).lockPqcSigningAuthority();
        lockOrder.verify(activeOrderMapper).selectByIdForUpdate(ACTIVE_ORDER_ID);
        lockOrder.verify(pqcTaskMapper).selectInitialByIdForUpdate(pqcTaskId);
        lockOrder.verify(workOrderMapper).selectByIdForUpdate(WORK_ORDER_ID);
        verify(nonconformanceReviewService).ensurePqcSubmissionNotFrozen(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                "PQC提交");
        verify(pqcTaskMapper).updateSubmittedIfPending(eq(pqcTaskId), eq(2), anyString(), anyString(), anyString());
        assertNull(command.getProductionSubmitEventId());
        ArgumentCaptor<MesProcessPoolCreatePqcInspectionReqDTO> requestCaptor =
                ArgumentCaptor.forClass(MesProcessPoolCreatePqcInspectionReqDTO.class);
        verify(eventService).createPqcInspectionEvent(requestCaptor.capture());
        MesProcessPoolCreatePqcInspectionReqDTO request = requestCaptor.getValue();
        assertNull(request.getProductionSubmitEventId());
        assertEquals("SUCCESS", request.getInspectionResult());
        assertNotNull(request.getRawPayload());
        Map<String, Object> rawPayload = JsonUtils.parseObject(request.getRawPayload(), Map.class);
        assertNull(rawPayload.get("productionSubmitEventId"));
        assertEquals(2, rawPayload.get("inspectionTotal"));
        if ("FIRST".equals(inspectionType)) {
            assertEquals(Map.of("ID-001", explicitUnboundEquipment ? 2 : 1), rawPayload.get("inspectionItemPlan"));
            assertEquals(Map.of(), rawPayload.get("inspectionSamplingPlan"));
        }
        assertEquals(submissionScrapQuantity, rawPayload.get("scrapQuantity"));
        assertNull(rawPayload.get("nonconformanceDescription"));
        assertNull(rawPayload.get("defectDescription"));
        Map<String, Object> pqcDraft = JsonUtils.parseObject(
                JsonUtils.toJsonString(rawPayload.get("pqcDraft")), Map.class);
        assertNull(pqcDraft.get("nonconformanceDescription"));
        assertNull(pqcDraft.get("defectDescription"));
        verify(processPoolEventMapper, never()).selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID);
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand audit = auditCaptor.getValue();
        assertEquals("mes.pqc.submit", audit.getOperationId());
        assertNotNull(audit.getPerformedBy(), "actual employee must not default to device LoginUser");
        Map<?, ?> performedBy = JsonUtils.parseObject(audit.getPerformedBy(), Map.class);
        assertEquals(String.valueOf(actualEmployeeId), String.valueOf(performedBy.get("actorId")));
        assertEquals("SYSTEM_USER", performedBy.get("actorType"));
        assertEquals("user-" + actualEmployeeId, performedBy.get("username"));
        assertEquals("员工" + actualEmployeeId, performedBy.get("displayName"));
        assertEquals(audit.getPerformedBy(), MesFrontlineAuditIdentity.persistedPqc(
                JsonUtils.parseObject(request.getSignatureSnapshot(), Map.class).get("performedBy"), actualEmployeeId));
        assertTrue(!JsonUtils.toJsonString(audit).contains("sign-123"));
        assertEquals("PQC_SUBMIT:" + pqcTaskId + ":" + pqcEventId, audit.getIdempotencyKey());
        assertEquals("SUBMITTED", audit.getAfterState().getState());
        assertEquals(String.valueOf(signatureId), audit.getSignatureRecordId());
        assertEquals("MES_PQC_INSPECTION_TASK:" + pqcTaskId, audit.getSubjectId());
        assertTrue(audit.getAfterState().getCanonicalJson().contains("\"taskStatus\":\"SUBMITTED\""));
        assertTrue(audit.getAfterState().getCanonicalJson().contains("\"submittedEventId\":" + pqcEventId));
        assertTrue(audit.getAfterState().getCanonicalJson().contains("\"submittedContentHash\""));
    }

    @Test
    void unassignedSelfCanSubmitEveryInspectionTypeWithOwnFormalSignature() {
        selfSubmission = true;
        for (Arguments identity : adjustableTaskIdentities().filter(a -> "confirmed".equals(a.get()[3])).toList()) {
            // Each invocation gets a fresh service and collaborators, as ordinary parameterized tests do.
            setUp();
            submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType(
                    (String) identity.get()[0], (String) identity.get()[1], (String) identity.get()[2], "confirmed");
        }
    }

    @Test
    void unrelatedTeamDoesNotBlockSelfFormalSubmission() {
        selfSubmission = true;
        foreignPersonnelScope = true;
        submitPqcInspectionPermitsAdjustedActualQuantityForEveryInspectionType("FIRST", "FIRST", "FIRST", "confirmed");
    }

    @Test
    void ownSubmittedReceiptRemainsReadableAfterTeamAssignmentRemoved() {
        long userId = 3001L;
        long taskId = 9101L;
        long eventId = 9401L;
        LocalDateTime time = LocalDateTime.of(2026, 8, 19, 15, 30);
        var task = pendingTask(taskId).setTaskStatus("SUBMITTED").setSubmittedEventId(eventId)
                .setSubmittedContentHash("formal-content-hash");
        var event = MesProProcessPoolEventDO.builder().id(eventId).actualEmployeeId(userId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK").feedbackSourceId(taskId)
                .signatureId(9301L).serverSubmitTime(time).build();
        when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                .thenReturn(List.of());
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(userId), enabledUser(3002L)));
        when(pqcTaskMapper.selectById(taskId)).thenReturn(task);
        when(processPoolEventMapper.selectListPqcByTaskId("MES_PQC_INSPECTION_TASK", taskId))
                .thenReturn(List.of(event));
        when(processPoolEventMapper.selectById(eventId)).thenReturn(event);
        when(pqcRecordMapper.selectByEventId(eventId)).thenReturn(MesProProcessPoolPqcRecordDO.builder()
                .id(9501L).eventId(eventId).signatureId(9301L).serverSubmitTime(time)
                .inspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS).build());

        var receipt = service.getSubmittedPqcInspection(userId, taskId).orElseThrow();
        assertEquals(eventId, receipt.pqcEventId());
        assertEquals("formal-content-hash", receipt.payloadHash());
        event.setActualEmployeeId(3002L);
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.getSubmittedPqcInspection(userId, taskId));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                .PRO_FRONTLINE_PQC_EMPLOYEE_NOT_BOUND.getCode(), error.getCode());
    }

    @Test
    void submitPqcInspectionPropagatesGxpAuditFailureAfterFormalPqcWrites() {
        long loginUserId = 3001L;
        long actualEmployeeId = 3002L;
        long pqcTaskId = 9101L;
        long pqcEventId = 9401L;
        long signatureId = 9301L;
        LocalDateTime submitTime = LocalDateTime.of(2026, 8, 19, 15, 30);
        when(pqcTaskMapper.selectInitialByIdForUpdate(pqcTaskId)).thenReturn(pendingTask(pqcTaskId));
        when(pqcTaskMapper.updateById(any(MesPqcInspectionTaskDO.class))).thenReturn(1);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(
                activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID, submitTime));
        when(processSnapshotMapper.selectByActiveOrderAndProcess(ACTIVE_ORDER_ID, 30001L, 40001L))
                .thenReturn(processSnapshot(30001L, 40001L));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(scopeMapper.selectActiveScopesByLeaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC))
                .thenReturn(List.of(pqcEmployeeScope(loginUserId, actualEmployeeId)));
        when(adminUserApi.getUserList(any())).thenReturn(List.of(enabledUser(loginUserId), enabledUser(actualEmployeeId)));
        when(regulationProcessMapper.selectById(QA_PROCESS_ID)).thenReturn(
                MesQaInspectionRegulationProcessDO.builder().id(QA_PROCESS_ID)
                        .regulationVersionId(REGULATION_VERSION_ID).build());
        when(versionMapper.selectById(REGULATION_VERSION_ID)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder().id(REGULATION_VERSION_ID)
                        .regulationId(REGULATION_ID).lifecycleStatus("PUBLISHED").snapshotJson("{\"processes\":[{\"items\":[{\"itemCode\":\"ID-001\",\"itemName\":\"外观\"}]}]}").build());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(
                MesQaInspectionRegulationDO.builder().id(REGULATION_ID).dccProjectCodeId(DCC_PROJECT_ID).build());
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(
                DccProjectCodeDO.builder().id(DCC_PROJECT_ID).build());
        when(regulationItemMapper.selectListByVersionId(REGULATION_VERSION_ID))
                .thenReturn(List.of(publishedItem("FIRST"), publishedItem("PATROL")));
        when(pqcTaskMapper.updateSubmittedIfPending(anyLong(), any(), anyString(), anyString(), anyString()))
                .thenReturn(1);
        when(signatureService.recordPqcSubmitSignature(actualEmployeeId, pqcTaskId,
                "sign-123", "PQC任务" + pqcTaskId + "正式提交")).thenReturn(signatureId);
        when(eventService.createPqcInspectionEvent(any(MesProcessPoolCreatePqcInspectionReqDTO.class)))
                .thenReturn(pqcEventId);
        when(pqcTaskMapper.updateSubmittedEventId(pqcTaskId, pqcEventId)).thenReturn(1);
        when(processPoolEventMapper.selectById(pqcEventId)).thenReturn(MesProProcessPoolEventDO.builder()
                .id(pqcEventId).eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK").feedbackSourceId(pqcTaskId)
                .signatureUserId(actualEmployeeId)
                .signatureSnapshot(pqcIdentitySnapshot(signatureId, actualEmployeeId, pqcTaskId))
                .actualEmployeeId(actualEmployeeId).signatureId(signatureId).serverSubmitTime(submitTime).build());
        when(pqcRecordMapper.selectByEventId(pqcEventId)).thenReturn(MesProProcessPoolPqcRecordDO.builder()
                .id(9501L).eventId(pqcEventId).signatureId(signatureId)
                .actualEmployeeId(actualEmployeeId).signatureUserId(actualEmployeeId)
                .inspectionResult(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                .serverSubmitTime(submitTime).build());
        when(pieceDetailMapper.selectListByTaskId(pqcTaskId)).thenReturn(List.of(
                MesPqcInspectionPieceDetailDO.builder().id(9601L).taskId(pqcTaskId)
                        .sampleNo(1).itemCode("ID-001").measuredValue("合格")
                        .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS).build()));
        doThrow(new IllegalStateException("gxp append failed")).when(gxpAuditService).append(any(GxpAuditCommand.class));

        MesFrontlinePqcSubmitCommand command = MesFrontlinePqcSubmitCommand.builder()
                .activeOrderId(ACTIVE_ORDER_ID).pqcTaskId(pqcTaskId)
                .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                .actualEmployeeId(actualEmployeeId).inspectionTotal(1L).actualInspectionQuantity(1).scrapQuantity(0)
                .signaturePassword("sign-123")
                .itemResults(List.of(MesFrontlinePqcSubmitCommand.ItemResult.builder()
                        .itemCode("ID-001").sampleValues(List.of("合格")).build()))
                .rawPayload(Map.of()).clientSubmitTime(submitTime).build();

        assertThrows(IllegalStateException.class, () -> service.submitPqcInspection(loginUserId, command));
        verify(gxpAuditService).acquireLedgerLock();
        verify(gxpAuditService).append(any(GxpAuditCommand.class));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"missing", "actor", "domain", "signature", "record", "name"})
    void pqcAuditRejectsMissingOrMismatchedFormalIdentity(String invalid) {
        Map<String, Object> performed = new java.util.LinkedHashMap<>(Map.of(
                "actorId", "3002", "actorType", "SYSTEM_USER", "displayName", "正式检验员", "username", "pqc.3002"));
        if ("actor".equals(invalid)) performed.put("actorId", "3001");
        if ("domain".equals(invalid)) performed.put("actorType", "MES_EMPLOYEE_PROFILE");
        if ("name".equals(invalid)) performed.put("displayName", " ");
        MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder()
                .id(9401L).actualEmployeeId(3002L).signatureUserId(3002L).signatureId(9301L)
                .signatureSnapshot("missing".equals(invalid) ? null : JsonUtils.toJsonString(Map.of(
                        "signatureId", 9301L, "actorId", 3002L, "pqcTaskId", 9101L,
                        "actionType", "PQC_SUBMIT", "performedBy", performed)))
                .build();
        if ("signature".equals(invalid)) event.setSignatureUserId(3001L);
        MesProProcessPoolPqcRecordDO record = MesProProcessPoolPqcRecordDO.builder()
                .id(9501L).eventId(9401L).actualEmployeeId(3002L).signatureUserId(3002L).signatureId(9301L).build();
        if ("record".equals(invalid)) record.setActualEmployeeId(3001L);
        when(processPoolEventMapper.selectById(9401L)).thenReturn(event);
        when(pqcRecordMapper.selectByEventId(9401L)).thenReturn(record);
        when(pieceDetailMapper.selectListByTaskId(9101L)).thenReturn(List.of(
                MesPqcInspectionPieceDetailDO.builder().id(9601L).taskId(9101L).build()));
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "appendPqcSubmitGxpAudit", pendingTask(9101L), 9401L));
        verify(gxpAuditService, never()).append(any());
    }

    private static Stream<Arguments> adjustableTaskIdentities() {
        return Stream.of(
                Arguments.of("FIRST", "FIRST", "FIRST"),
                Arguments.of("PATROL", "PATROL_AM", "AM"),
                Arguments.of("PATROL", "PATROL_PM", "PM"),
                Arguments.of("FINAL", "FINAL", "FINAL"))
                .flatMap(identity -> Stream.of("confirmed", "canceled", "finished", "missing", "foreign", "released", "frozen", "completed", "locked")
                        .map(state -> Arguments.of(identity.get()[0], identity.get()[1], identity.get()[2], state)));
    }

    @Test
    void lockedQaProjectionIgnoresCancelledLegacyTaskOutsideCurrentQaSnapshot() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(9001L).activeOrderId(ACTIVE_ORDER_ID)
                        .regulationVersionId(39L).qaProcessId(null)
                        .inspectionType("FINAL").businessDate(LocalDate.of(2026, 8, 8))
                        .shiftCode("FINAL").roundNo(1).plannedInspectionQuantity(3)
                        .taskStatus("CANCELLED").build(),
                MesPqcInspectionTaskDO.builder().id(9101L).activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("FIRST").inspectionType("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("FIRST").roundNo(1)
                        .plannedInspectionQuantity(5).taskStatus("PENDING").build()));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of());

        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        assertEquals(1, result.size());
        assertEquals(List.of(9101L), result.get(0).getPqcTaskOptions().stream()
                .map(MesFrontlinePqcProcessRespVO.PqcTaskOption::getPqcTaskId).toList());
        assertNull(result.get(0).getPqcTaskOptions().get(0).getQaItemCode());
        assertEquals(1, result.get(0).getTaskSummary().getTotalCount());
        assertEquals(0, result.get(0).getTaskSummary().getCancelledCount());
    }

    @Test
    void listProcessesRejectsLegacyTasksBoundToProductionProcesses() {
        MesProcessPoolActiveOrderDO order = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        order.setDccProjectCodeId(DCC_PROJECT_ID);
        order.setQaRegulationId(REGULATION_ID);
        order.setQaRegulationVersionId(REGULATION_VERSION_ID);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(order);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("RETIRED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "QA装配", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")),
                                qaPublishedItem("ID-002", List.of("FIRST")))));
        List<MesPqcInspectionTaskDO> tasks = List.of(
                partialMethodTask(9102L, 30003L, 40003L, "ID-001", "PENDING"),
                partialMethodTask(9103L, 30001L, 40001L, "ID-002", "PENDING"),
                partialMethodTask(9101L, 30001L, 40001L, "ID-001", "SUBMITTED"),
                partialMethodTask(9104L, 30003L, 40003L, "ID-002", "PENDING"));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(tasks);
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30003L, 40003L).setProcessNameSnapshot("后续生产工序"),
                processSnapshot(30001L, 40001L).setProcessNameSnapshot("当前生产工序")));

        var error = assertThrows(ServiceException.class, () -> service.listProcessesByActiveOrder(ACTIVE_ORDER_ID));
        assertEquals(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH.getCode(), error.getCode());
    }

    private static MesPqcInspectionTaskDO partialMethodTask(
            long id, long routeProcessId, long processId, String itemCode, String status) {
        return MesPqcInspectionTaskDO.builder().id(id).activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(routeProcessId).processId(processId)
                .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID).qaItemCode(itemCode)
                .inspectionRuleKey("FIRST").inspectionType("FIRST").businessDate(LocalDate.of(2026, 8, 12))
                .shiftCode("FIRST").roundNo(1).plannedInspectionQuantity(5).taskStatus(status).build();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {100, 10030})
    void listProcessesByActiveOrderIdUsesLockedQaSnapshotAndDedicatedProjection(int orderQuantity) {
        // 已生成的检验任务自带业务日期，读取工序不依赖订单加入时间。
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID, null);
        activeOrder.setDccProjectCodeId(DCC_PROJECT_ID);
        activeOrder.setQaRegulationId(REGULATION_ID);
        activeOrder.setQaRegulationVersionId(REGULATION_VERSION_ID);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(
                workOrder(WORK_ORDER_ID).setQuantity(BigDecimal.valueOf(orderQuantity)));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess firstProcess =
                qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                        qaPublishedItem("ID-001", List.of("FIRST", "PATROL", "FINAL")));
        MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess secondProcess =
                qaPublishedProcess(9002L, "ID-QA-002", "精洗", 2,
                        qaPublishedItem("ID-002", List.of("PATROL")));
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("RETIRED", firstProcess, secondProcess));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(9101L).activeOrderId(ACTIVE_ORDER_ID)
                        .actualInspectionQuantity(5).submittedEventId(10101L)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("PATROL").inspectionType("PATROL")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("PATROL").roundNo(2)
                        .inspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("ID-001", cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(new BigDecimal("50"), "I", new BigDecimal("2.5"))))).plannedInspectionQuantity(5).taskStatus("CONFIRMED").build(),
                MesPqcInspectionTaskDO.builder().id(9102L).activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("FIRST").inspectionType("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("FIRST").roundNo(1)
                        .plannedInspectionQuantity(5).taskStatus("PENDING").build(),
                MesPqcInspectionTaskDO.builder().id(9103L).activeOrderId(ACTIVE_ORDER_ID)
                        .actualInspectionQuantity(5).submittedEventId(10103L)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("PATROL").inspectionType("PATROL")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("PATROL").roundNo(1)
                        .inspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("ID-001", cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(new BigDecimal("50"), "I", new BigDecimal("2.5"))))).plannedInspectionQuantity(5).taskStatus("SUBMITTED").build(),
                MesPqcInspectionTaskDO.builder().id(9104L).activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(null).processId(null)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode(null).inspectionItemPlanJson("{\"ID-001\":5}")
                        .inspectionRuleKey("FINAL").inspectionType("FINAL")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("FINAL").roundNo(1)
                        .inspectionItemPlanJson("{\"ID-001\":3}").plannedInspectionQuantity(3).taskStatus("CANCELLED").build()));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L),
                processSnapshot(30003L, 40003L)));
        when(processPoolEventMapper.selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID))
                .thenReturn(List.of(
                        productionSubmitEvent(9201L, 30001L, 40001L),
                        productionSubmitEvent(9202L, 30002L, 40002L),
                        productionSubmitEvent(9203L, 30003L, 40003L)));

        for (long taskId : List.of(9101L, 9103L)) {
            var event = new MesProProcessPoolEventDO().setId(taskId + 1000)
                    .setActualEmployeeId(401L).setSignatureUserId(401L).setSignatureId(taskId + 2000)
                    .setSignatureSnapshot(pqcIdentitySnapshot(taskId + 2000, 401L, taskId))
                    .setServerSubmitTime(LocalDateTime.of(2026, 8, 19, 10, 0))
                    .setRawPayload(taskId == 9101L ? "{\"scrapQuantity\":0}"
                            : "{\"scrapQuantity\":0,\"pqcResubmissionRejectedReviewId\":301}");
            event.setTenantId(1L);
            when(processPoolEventMapper.selectListPqcByTaskId("MES_PQC_INSPECTION_TASK", taskId))
                    .thenReturn(List.of(event));
            when(pieceDetailMapper.selectListByTaskId(taskId)).thenReturn(
                    java.util.stream.IntStream.rangeClosed(1, 5).mapToObj(sample ->
                            new MesPqcInspectionPieceDetailDO().setTaskId(taskId).setItemCode("ID-001")
                                    .setSampleNo(sample).setMeasuredValue("合格")).toList());
        }
        var resubmittedAt = LocalDateTime.of(2026, 8, 20, 11, 30);
        when(processPoolEventMapper.selectPqcResubmittedAt(10103L, 1L)).thenReturn(resubmittedAt);
        when(pqcTaskMapper.selectLatestSubmittedForWorkOrder(WORK_ORDER_ID)).thenReturn(
                MesPqcInspectionTaskDO.builder().actualInspectionQuantity(8).submittedEventId(10103L).build());
        List<MesFrontlinePqcProcessRespVO> result = service.listProcessesByActiveOrder(ACTIVE_ORDER_ID);

        result.stream().flatMap(process -> process.getPqcTaskOptions().stream())
                .filter(option -> "PENDING".equals(option.getTaskStatus()))
                .forEach(option -> assertEquals((long) orderQuantity, option.getInspectionTotal()));
        assertEquals(2, result.size());
        assertEquals(List.of("清洗", "精洗"),
                result.stream().map(MesFrontlinePqcProcessRespVO::getQaProcessName).toList());
        assertEquals(ACTIVE_ORDER_ID, result.get(0).getActiveOrderId());
        assertEquals(REGULATION_VERSION_ID, result.get(0).getRegulationVersionId());
        assertEquals(List.of("FIRST", "PATROL", "FINAL"),
                result.get(0).getInspectionTypeRules().stream()
                        .map(MesFrontlinePqcProcessRespVO.QaInspectionTypeRule::getKey).toList());
        assertEquals("巡检", result.get(0).getInspectionTypeRules().get(1).getLabel());
        assertEquals("巡检轮次", result.get(0).getInspectionTypeRules().get(1).getRoundLabel());
        assertEquals("MANUAL_ROUND", result.get(0).getInspectionTypeRules().get(1).getTaskRule());
        assertEquals("REQUIRED", result.get(0).getInspectionTypeRules().get(1).getReleaseGate());
        MesFrontlinePqcProcessRespVO.PqcInspectionItem item = result.get(0).getInspectionItems().get(0);
        assertEquals(1, item.getItemSort());
        assertEquals("ID-001", item.getItemCode());
        assertEquals(List.of("FIRST", "PATROL", "FINAL"), item.getApplicableInspectionTypes());
        assertEquals(5, item.getFirstInspectionQuantity());
        assertEquals(new BigDecimal("25.00"), item.getAql());
        assertEquals(true, item.getCritical());
        assertEquals("任一件不合格即失败", item.getFailureRule());
        assertEquals("QA 发布来源", item.getSourceNote());
        assertEquals(12, item.getSourceOriginalPage());
        assertEquals("原始项目", item.getSourceOriginalItem());
        assertEquals("原始摘录", item.getSourceOriginalExcerpt());
        assertEquals("原始方法", item.getSourceOriginalMethod());
        MesFrontlinePqcProcessRespVO.PqcTaskOption pendingTask = result.get(0).getPqcTaskOptions().get(0);
        assertEquals(9102L, pendingTask.getPqcTaskId());
        assertEquals("FIRST", pendingTask.getInspectionRuleKey());
        assertEquals("PENDING", pendingTask.getTaskStatus());
        assertEquals("FIRST", pendingTask.getInspectionType());
        assertEquals(LocalDate.of(2026, 8, 12), pendingTask.getBusinessDate());
        assertEquals("FIRST", pendingTask.getShiftCode());
        assertEquals(1, pendingTask.getRoundNo());
        assertEquals(5, pendingTask.getPlannedInspectionQuantity());
        assertEquals((long) orderQuantity, pendingTask.getInspectionTotal());
        assertEquals(5, pendingTask.getInspectionItems().get(0).getPlannedInspectionQuantity());
        assertNull(pendingTask.getInspectionItems().get(0).getSamplingEvidence());
        assertEquals("MIXED", result.get(0).getTaskSummary().getState());
        assertEquals(4, result.get(0).getTaskSummary().getTotalCount());
        assertEquals(1, result.get(0).getTaskSummary().getPendingCount());
        assertEquals(1, result.get(0).getTaskSummary().getSubmittedCount());
        assertEquals(1, result.get(0).getTaskSummary().getConfirmedCount());
        assertEquals(1, result.get(0).getTaskSummary().getCancelledCount());
        assertEquals(List.of("FIRST", "PATROL", "PATROL", "FINAL"),
                result.get(0).getPqcTaskOptions().stream()
                        .map(MesFrontlinePqcProcessRespVO.PqcTaskOption::getInspectionRuleKey).toList());
        assertEquals(List.of("PENDING", "SUBMITTED", "CONFIRMED", "CANCELLED"),
                result.get(0).getPqcTaskOptions().stream()
                        .map(MesFrontlinePqcProcessRespVO.PqcTaskOption::getTaskStatus).toList());
        assertEquals(LocalDateTime.of(2026, 8, 19, 10, 0), result.get(0).getPqcTaskOptions().get(2).getSubmittedAt());
        assertEquals(resubmittedAt, result.get(0).getPqcTaskOptions().get(1).getSubmittedAt());
        assertEquals(resubmittedAt.toLocalDate(), result.get(0).getPqcTaskOptions().get(1).getSubmittedDate());
        assertEquals(LocalDate.of(2026, 8, 12), result.get(0).getPqcTaskOptions().get(1).getBusinessDate());
        verify(processPoolEventMapper, never()).selectPqcResubmittedAt(10101L, 1L);
        assertEquals(List.of(10, 20, 20, 40), result.get(0).getPqcTaskOptions().stream()
                .map(MesFrontlinePqcProcessRespVO.PqcTaskOption::getRuleSort).toList());
        assertEquals("PATROL",
                result.get(0).getPqcTaskOptions().get(1).getInspectionTypeRule().getKey());
        assertEquals("巡检",
                result.get(0).getPqcTaskOptions().get(1).getInspectionTypeRule().getLabel());
        assertEquals(List.of("FIRST", "PATROL", "FINAL"), result.get(0).getPqcTaskOptions().get(1)
                .getInspectionItems().get(0).getApplicableInspectionTypes());
        assertEquals("NOT_CREATED", result.get(1).getTaskSummary().getState());
        assertEquals(0, result.get(1).getTaskSummary().getTotalCount());
        assertEquals(0, result.get(1).getTaskSummary().getPendingCount());
        assertEquals(0, result.get(1).getTaskSummary().getSubmittedCount());
        assertEquals(0, result.get(1).getTaskSummary().getConfirmedCount());
        assertEquals(0, result.get(1).getTaskSummary().getCancelledCount());
        assertEquals(List.of(), result.get(1).getPqcTaskOptions());
        assertEquals(List.of(), result.get(0).getProductionSubmitCandidates());
        assertEquals(List.of(), result.get(1).getProductionSubmitCandidates());
        verify(pqcTaskMapper).selectInitialListByActiveOrderId(ACTIVE_ORDER_ID);
        // One detail list per signed task, independent of the number of samples or order size.
        verify(pieceDetailMapper).selectListByTaskId(9101L);
        verify(pieceDetailMapper).selectListByTaskId(9103L);
        verifyNoMoreInteractions(pieceDetailMapper);
        verify(processSnapshotMapper, never()).selectListByActiveOrderId(ACTIVE_ORDER_ID);
        verify(processPoolEventMapper, never()).selectProductionSubmitsByWorkOrderAndRoute(WORK_ORDER_ID, ROUTE_ID);
        verify(regulationService).getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID);
        verify(regulationMapper, never()).selectById(REGULATION_ID);
        verify(versionMapper, never()).selectById(REGULATION_VERSION_ID);
        verify(regulationProcessMapper, never()).selectListByVersionId(REGULATION_VERSION_ID);
        verify(regulationItemMapper, never()).selectListByVersionId(REGULATION_VERSION_ID);
    }

    @Test
    void listProcessesByActiveOrderIdRejectsNullTaskRecordWithServiceException() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        activeOrder.setDccProjectCodeId(DCC_PROJECT_ID);
        activeOrder.setQaRegulationId(REGULATION_ID);
        activeOrder.setQaRegulationVersionId(REGULATION_VERSION_ID);
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        List<MesPqcInspectionTaskDO> invalidTasks = new java.util.ArrayList<>();
        invalidTasks.add(null);
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(30001L, 40001L)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(invalidTasks);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.listProcessesByActiveOrder(ACTIVE_ORDER_ID));

        assertEquals(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH.getCode(), error.getCode());
    }

    @Test
    void lockedQaProjectionRejectsTaskFromCurrentRouteNodeNotFrozenByOrder() {
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(ACTIVE_ORDER_ID, WORK_ORDER_ID,
                LocalDateTime.of(2026, 8, 12, 8, 0));
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder);
        when(workOrderMapper.selectById(WORK_ORDER_ID)).thenReturn(workOrder(WORK_ORDER_ID));
        when(routeMapper.selectByIdIgnoreDeleted(ROUTE_ID)).thenReturn(route());
        when(regulationService.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID))
                .thenReturn(lockedQaAggregate("PUBLISHED",
                        qaPublishedProcess(QA_PROCESS_ID, "ID-QA-001", "清洗", 1,
                                qaPublishedItem("ID-001", List.of("FIRST")))));
        when(processSnapshotMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                processSnapshot(980645L, 922985L)));
        when(pqcTaskMapper.selectInitialListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                MesPqcInspectionTaskDO.builder().id(9105L).activeOrderId(ACTIVE_ORDER_ID)
                        .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID).routeVersionId(ROUTE_VERSION_ID)
                        .routeProcessId(9908090160L).processId(922985L)
                        .regulationVersionId(REGULATION_VERSION_ID).qaProcessId(QA_PROCESS_ID)
                        .qaItemCode("ID-001").inspectionRuleKey("FIRST").inspectionType("FIRST")
                        .businessDate(LocalDate.of(2026, 8, 12)).shiftCode("FIRST").roundNo(1)
                        .plannedInspectionQuantity(5).taskStatus("PENDING").build()));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.listProcessesByActiveOrder(ACTIVE_ORDER_ID));

        assertEquals(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH.getCode(), error.getCode());
    }

    private static MesProcessPoolActiveOrderDO activeOrder(long id, long workOrderId, LocalDateTime joinedAt) {
        return MesProcessPoolActiveOrderDO.builder().id(id).workOrderId(workOrderId).routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID).activeStatus("ACTIVE").businessStatus("ACTIVE")
                .dccProjectCodeId(DCC_PROJECT_ID).qaRegulationId(REGULATION_ID)
                .qaRegulationVersionId(REGULATION_VERSION_ID)
                .pqcQaSourceVersionIdsJson("[" + REGULATION_VERSION_ID + "]")
                .joinedAt(joinedAt).build();
    }

    private static MesProWorkOrderDO workOrder(long id) {
        var row = MesProWorkOrderDO.builder().id(id).code("WO-" + id).name("活跃订单")
                .productId(PRODUCT_ID).quantity(new BigDecimal("100")).status(1).build();
        row.setTenantId(1L); return row;
    }

    private static MesProRouteDO route() {
        return MesProRouteDO.builder().id(ROUTE_ID).code("RT-ID").name("球囊扩张压力泵路线").build();
    }

    private static MesProRouteVersionDO routeVersion(Long... productIds) {
        List<Map<String, Long>> products = java.util.Arrays.stream(productIds)
                .map(id -> Map.of("itemId", id)).toList();
        return MesProRouteVersionDO.builder().id(ROUTE_VERSION_ID).routeId(ROUTE_ID).active(true)
                .lifecycleStatus("ACTIVE").routeSnapshotJson(JsonUtils.toJsonString(
                        Map.of("configSnapshots", Map.of("products", products)))).build();
    }

    private static MesMdItemDO productItem() {
        return MesMdItemDO.builder().id(PRODUCT_ID).code("PUMP-001").name("球囊扩张压力泵").build();
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO lockedQaAggregate(
            String lifecycleStatus,
            MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess... processes) {
        return lockedQaAggregate(DCC_PROJECT_ID, REGULATION_ID, REGULATION_VERSION_ID,
                lifecycleStatus, processes);
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO lockedQaAggregate(
            Long dccProjectCodeId, long regulationId, long regulationVersionId,
            String lifecycleStatus,
            MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess... processes) {
        return MesQaInspectionRegulationPublishedVersionRespVO.builder()
                .dccProjectCodeId(dccProjectCodeId)
                .regulationId(regulationId)
                .publishedVersionId(regulationVersionId)
                .versionNo("G/0")
                .lifecycleStatus(lifecycleStatus)
                .finalInspectionApplicable(true)
                .inspectionTypeRules(List.of(
                        qaInspectionTypeRule("FIRST", "FIRST", "首检", "首检第1轮", 10),
                        qaInspectionTypeRule("PATROL", "PATROL", "巡检", "巡检轮次", 20),
                        qaInspectionTypeRule("FINAL", "FINAL", "末检", "末检第1轮", 40)))
                .processes(List.of(processes))
                .build();
    }

    private static MesPqcInspectionTaskDO pendingTaskForSource(
            long taskId, long regulationVersionId, long qaProcessId, String qaItemCode,
            String inspectionType, String inspectionRuleKey, String shiftCode) {
        var row = MesPqcInspectionTaskDO.builder()
                .id(taskId)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(null)
                .processId(null)
                .regulationVersionId(regulationVersionId)
                .qaProcessId(qaProcessId)
                .qaItemCode(null)
                .inspectionRuleKey(inspectionType)
                .inspectionType(inspectionType)
                .businessDate(LocalDate.of(2026, 8, 12))
                .shiftCode(inspectionType)
                .roundNo("PM".equals(shiftCode) ? 2 : 1)
                .plannedInspectionQuantity(5)
                .taskStatus("PENDING")
                .build();
        row.setInspectionItemPlanJson(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.encode(Map.of(qaItemCode, 5)));
        if ("PATROL".equals(inspectionType)) {
            row.setInspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of(qaItemCode,
                    cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(new BigDecimal("50"), "I", new BigDecimal("2.5")))));
        }
        row.setTenantId(1L); return row;
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule qaInspectionTypeRule(
            String key, String inspectionType, String label, String roundLabel, int fixedQuantity) {
        return MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule.builder()
                .key(key)
                .inspectionType(inspectionType)
                .label(label)
                .roundLabel(roundLabel)
                .required(true)
                .fixedQuantity(fixedQuantity)
                .taskRule("PATROL".equals(inspectionType) ? "MANUAL_ROUND" : "ONCE")
                .releaseGate("REQUIRED")
                .build();
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess qaPublishedProcess(
            long id,
            String code,
            String name,
            int sort,
            MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem... items) {
        return MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess.builder()
                .qaProcessId(id)
                .processCode(code)
                .processName(name)
                .sort(sort)
                .items(List.of(items))
                .build();
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem qaPublishedItem(
            String code,
            List<String> applicableInspectionTypes) {
        return MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem.builder()
                .itemSort(1)
                .itemCode(code)
                .itemName("外观")
                .inspectionMethod("目测")
                .standardText("应符合要求")
                .inspectionTool("目测")
                .samplingPlanText("按规程抽样")
                .resultType("BOOLEAN")
                .applicableInspectionTypes(applicableInspectionTypes)
                .firstInspectionQuantity(applicableInspectionTypes.contains("FIRST") ? 5 : null)
                .inspectionLevel("I").aql(applicableInspectionTypes.contains("PATROL") ? new BigDecimal("25.00") : null)
                .critical(true)
                .failureRule("任一件不合格即失败")
                .sourceNote("QA 发布来源")
                .sourceOriginalPage(12)
                .sourceOriginalItem("原始项目")
                .sourceOriginalExcerpt("原始摘录")
                .sourceOriginalMethod("原始方法")
                .build();
    }

    private static String inspectionTypeRulesJson() {
        return """
                [
                  {"key":"FIRST","inspectionType":"FIRST","label":"首检","roundLabel":"首检第1轮","required":true,"fixedQuantity":5,"taskRule":"ON_START","releaseGate":"REQUIRED"},
                  {"key":"PATROL","inspectionType":"PATROL","label":"巡检","roundLabel":"巡检轮次","required":true,"taskRule":"MANUAL_ROUND","releaseGate":"REQUIRED"},
                  {"key":"FINAL","inspectionType":"FINAL","label":"末检","roundLabel":"末检第1轮","required":true,"fixedQuantity":3,"taskRule":"ON_COMPLETE","releaseGate":"REQUIRED"}
                ]
                """;
    }

    private static MesPqcInspectionTaskDO pendingTask(long taskId) {
        return pendingTask(taskId, "FIRST", "FIRST", "FIRST");
    }

    private static MesPqcInspectionTaskDO pendingTask(long taskId,
                                                       String inspectionType,
                                                       String inspectionRuleKey,
                                                       String shiftCode) {
        var task = MesPqcInspectionTaskDO.builder()
                .id(taskId)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(null)
                .processId(null)
                .qaProcessId(QA_PROCESS_ID)
                .qaItemCode(null)
                .regulationVersionId(REGULATION_VERSION_ID)
                .inspectionType(inspectionType)
                .inspectionRuleKey(inspectionType)
                .businessDate(LocalDate.of(2026, 8, 19))
                .shiftCode(inspectionType)
                .roundNo("PM".equals(shiftCode) ? 2 : 1)
                .plannedInspectionQuantity(1)
                .taskStatus("PENDING")
                .build();
        task.setInspectionItemPlanJson("{\"ID-001\":1}");
        if ("PATROL".equals(inspectionType)) {
            task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(Map.of("ID-001",
                    cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(BigDecimal.ONE, "I", new BigDecimal("0.4")))));
        }
        task.setTenantId(1L);
        return task;
    }

    private void prepareCurrentPatrolStandard() {
        when(versionMapper.selectById(REGULATION_VERSION_ID)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(REGULATION_VERSION_ID).regulationId(REGULATION_ID).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(REGULATION_ID).currentVersionId(REGULATION_VERSION_ID).build());
        var process = MesQaInspectionRegulationProcessDO.builder().id(QA_PROCESS_ID)
                .regulationVersionId(REGULATION_VERSION_ID).processCode("ID-QA-001").build();
        when(regulationProcessMapper.selectById(QA_PROCESS_ID)).thenReturn(process);
        when(regulationProcessMapper.selectListByVersionId(REGULATION_VERSION_ID)).thenReturn(List.of(process));
        when(regulationItemMapper.selectListByVersionId(REGULATION_VERSION_ID))
                .thenReturn(List.of(currentPatrolStandardItem()));
    }

    private static MesQaInspectionRegulationItemDO currentPatrolStandardItem() {
        return MesQaInspectionRegulationItemDO.builder()
                .regulationVersionId(REGULATION_VERSION_ID)
                .qaProcessId(QA_PROCESS_ID)
                .inspectionType("PATROL")
                .itemCode("ID-001")
                .inspectionLevel("I")
                .aql(new BigDecimal("25.00"))
                .build();
    }

    private static MesQaInspectionRegulationItemDO publishedItem() {
        return publishedItem("FIRST");
    }

    private static MesQaInspectionRegulationItemDO publishedItem(String inspectionType) {
        return MesQaInspectionRegulationItemDO.builder()
                .id(8101L)
                .regulationVersionId(REGULATION_VERSION_ID)
                .qaProcessId(QA_PROCESS_ID)
                .inspectionType(inspectionType)
                .itemSort(1)
                .itemCode("ID-001")
                .itemName("外观")
                .inspectionMethod("目测")
                .inspectionTool("目测")
                .standardText("应合格")
                .samplingPlanText("全检")
                .resultType("BOOLEAN")
                .inspectionLevel("PATROL".equals(inspectionType) ? "I" : null)
                .aql("PATROL".equals(inspectionType) ? new BigDecimal("0.4") : null)
                .firstInspectionQuantity(1)
                .build();
    }

    private static MesProcessPoolTeamLeaderScopeDO pqcEmployeeScope(long loginUserId, long actualEmployeeId) {
        return MesProcessPoolTeamLeaderScopeDO.builder()
                .leaderUserId(loginUserId)
                .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC)
                .scopeType(MesProcessPoolTeamLeaderScopeDO.SCOPE_TYPE_EMPLOYEE)
                .employeeUserId(actualEmployeeId)
                .enabled(true)
                .build();
    }

    private static String pqcIdentitySnapshot(long signatureId, long employeeId, long taskId) {
        return JsonUtils.toJsonString(Map.of("signatureId", signatureId, "actorId", employeeId,
                "pqcTaskId", taskId, "actionType", "PQC_SUBMIT", "performedBy", Map.of(
                        "actorId", String.valueOf(employeeId), "actorType", "SYSTEM_USER",
                        "displayName", "员工" + employeeId, "username", "user-" + employeeId)));
    }

    private static AdminUserRespDTO enabledUser(long userId) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(userId);
        user.setUsername("user-" + userId);
        user.setNickname("员工" + userId);
        user.setStatus(0);
        return user;
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot(long routeProcessId, long processId) {
        String parameterSnapshotJson = "[]";
        String deviceSelectionSnapshotJson = "[{\"deviceGroupKey\":\"DEFAULT\",\"selectionMode\":\"SINGLE\",\"deviceIds\":[2101]}]";
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID).routeProcessId(routeProcessId).processId(processId)
                .parameterSnapshotState(MesDeviceParameterSnapshotCodec.STATE_FROZEN)
                .parameterSnapshotJson(parameterSnapshotJson)
                .parameterSnapshotSha256(MesDeviceParameterSnapshotCodec.sha256(parameterSnapshotJson))
                .deviceSelectionSnapshotJson(deviceSelectionSnapshotJson)
                .deviceSelectionSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(deviceSelectionSnapshotJson))
                .build();
    }

    private static MesProProcessPoolEventDO productionSubmitEvent(long id, long routeProcessId, long processId) {
        return MesProProcessPoolEventDO.builder().id(id)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                .routeProcessId(routeProcessId).processId(processId)
                .serverSubmitTime(LocalDateTime.of(2026, 8, 12, 10, 0).plusMinutes(id)).build();
    }
}
