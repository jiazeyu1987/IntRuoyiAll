package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.model.*;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalEffectExecutor;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalOrchestrator;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalPolicyResolveService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.version.MesProRouteVersionCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationApproval.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 独立运行：只模拟数据访问、BPM 和发布边界，实际运行预检、草稿状态机和终审执行器。 */
class MesProRouteProductMigrationTest {
    private final MesProRouteProductMigrationMapper migrations = mock(MesProRouteProductMigrationMapper.class);
    private final MesProRouteMapper routes = mock(MesProRouteMapper.class);
    private final MesProRouteVersionMapper versions = mock(MesProRouteVersionMapper.class);
    private final MesProRouteProductMapper products = mock(MesProRouteProductMapper.class);
    private final MesProRouteProductBomMapper boms = mock(MesProRouteProductBomMapper.class);
    private final MesMdItemMapper items = mock(MesMdItemMapper.class);
    private final DccProjectAccessService projects = mock(DccProjectAccessService.class);
    private final BusinessApprovalOrchestrator bpm = mock(BusinessApprovalOrchestrator.class);
    private final BusinessApprovalPolicyResolveService policies = mock(BusinessApprovalPolicyResolveService.class);
    private final MesProRouteVersionWorkflowService workflow = mock(MesProRouteVersionWorkflowService.class);
    private final MesProRouteVersionLifecycleService lifecycle = mock(MesProRouteVersionLifecycleService.class);
    private final MesProRouteControlledContentAdapter content = mock(MesProRouteControlledContentAdapter.class);
    private final PermissionApi permissions = mock(PermissionApi.class);
    private final MesMigrationSnapshotCheck snapshots = mock(MesMigrationSnapshotCheck.class);
    private final MesProRouteProductMigrationService service = new MesProRouteProductMigrationService(migrations, routes,
            versions, products, boms, items, new MesProRouteSnapshotCanonicalizer(), mock(MesProCraftService.class),
            projects, provider(bpm), policies, snapshots);
    private final MesProRouteProductMigrationApproval executor = new MesProRouteProductMigrationApproval(service,
            versions, products, provider(workflow), provider(lifecycle), content, mock(MesProRouteDeviceIdentitySnapshotService.class), permissions);
    private final MesMdItemDO item = MesMdItemDO.builder().id(30L).code("P30").specification("M-1").status(0).build();
    private final MesMdProductBomDO material = MesMdProductBomDO.builder().itemId(30L).bomItemId(40L)
            .status(0).quantity(BigDecimal.ONE).build();
    private final MesProRouteProductDO product = MesProRouteProductDO.builder().id(71L).routeId(1L).itemId(30L).quantity(2).build();
    private final MesProRouteProductBomDO bom = MesProRouteProductBomDO.builder().id(81L).routeId(1L).processId(20L)
            .productId(30L).itemId(40L).quantity(BigDecimal.ONE).build();
    private MockedStatic<SecurityFrameworkUtils> login;
    private MesProRouteProductMigrationDO draft;
    private BusinessApprovalRequest request;
    private MesProRouteVersionDO source, target;

    private static <T> ObjectProvider<T> provider(T instance) {
        return new ObjectProvider<>() {
            @Override public T getObject() { return instance; }
        };
    }

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(9L);
        login = mockStatic(SecurityFrameworkUtils.class);
        login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(5L);
        source = route(1L, 20L);
        target = route(2L, 20L);
        when(items.selectByIdForUpdate(30L)).thenReturn(item);
        when(items.selectByIdForUpdate(40L)).thenReturn(MesMdItemDO.builder().id(40L).status(0).build());
        when(migrations.lockWorkOrder(30L)).thenReturn(null);
        when(migrations.lockUnmatchedSchedule(anyLong(), anyLong())).thenReturn(null);
        when(migrations.lockUnmatchedBatch(anyLong())).thenReturn(null);
        when(migrations.lockActiveOrder(30L)).thenReturn(null);
        when(migrations.lockSchedule(30L)).thenReturn(null);
        when(migrations.lockBatch(30L)).thenReturn(null);
        when(migrations.lockEnabledBom(30L)).thenReturn(List.of(material));
        when(products.selectListByItemId(30L)).thenReturn(List.of(product));
        when(products.selectListByRouteId(1L)).thenReturn(List.of(product));
        when(boms.selectList(1L, null, null)).thenReturn(List.of(bom));
        when(migrations.insert(any(MesProRouteProductMigrationDO.class))).thenAnswer(invocation -> {
            draft = invocation.getArgument(0);
            draft.setId(91L);
            return 1;
        });
        when(migrations.lock(91L)).thenAnswer(invocation -> draft);
        when(migrations.updateById(any(MesProRouteProductMigrationDO.class))).thenReturn(1);
        when(policies.resolve(any())).thenReturn(policy(BusinessApprovalPolicyMode.BPM_REQUIRED));
        when(bpm.submit(any())).thenAnswer(invocation -> {
            BusinessApprovalContext context = invocation.getArgument(0);
            executor.precheck(context);
            request = BusinessApprovalRequest.builder().requestId(101L).tenantId(9L).context(context)
                    .status(BusinessApprovalRequestStatus.PENDING_BPM).policyMode(BusinessApprovalPolicyMode.BPM_REQUIRED)
                    .processDefinitionKey(PROCESS).effectExecutorCode(CODE).processInstanceId("bpm-1").build();
            executor.markPending(context, request);
            return request;
        });
        when(permissions.getUserIdsWithAllPermissions(List.of(6L), "mes:pro-route:version-publish", "bpm:task:update"))
                .thenReturn(Set.of(6L));
        when(permissions.getUserIdsWithAllPermissions(List.of(5L), "mes:pro-route:update", "mes:pro-route:version-create",
                "mes:pro-route:version-submit")).thenReturn(Set.of(5L));
    }

    @AfterEach
    void clear() {
        login.close();
        TenantContextHolder.clear();
    }

    private BusinessApprovalPolicyResolution policy(BusinessApprovalPolicyMode mode) {
        return BusinessApprovalPolicyResolution.from(BusinessApprovalPolicy.builder().mode(mode)
                .processDefinitionKey(PROCESS).effectExecutorCode(CODE).build());
    }

    private MesProRouteVersionDO route(long id, long process) {
        var version = MesProRouteVersionDO.builder().id(id + 10).routeId(id).versionNo("V1").active(true)
                .lifecycleStatus("ACTIVE").build();
        String json = """
                {"routeId":%1$d,"routeCode":"R%1$d","routeName":"流程%1$d","status":0,"configSnapshots":{
                  "flowGraph":{"nodes":[{"routeProcessId":100,"processId":%2$d,"sort":1,"sopFileUrl":null}],"edges":[]},
                  "products":%3$s,"productBoms":%4$s,"scheduleConfigs":[],"batchUseConfigs":[],"scheduleUseConfigs":[],
                  "routeStartProductionLeaders":[{"productionLineId":%1$d,"candidateSourceType":"USER","candidateSourceIds":[607]}],
                  "productionProcessConfigSchemaVersion":1,"productionProcessConfigs":[{"routeProcessId":100,"processId":%2$d,
                    "overagePercent":0,"lossReasons":[],"deviceSelectionGroups":[],"parameterRules":[]}]}}
                """.formatted(id, process, id == 1 ? "{\"30\":" + JSON.toJSONString(product) + "}" : "[]",
                id == 1 ? JSON.toJSONString(List.of(bom)) : "[]");
        MesProRouteVersionSnapshotIdentityWriter.apply(version, json);
        when(routes.selectByIdForUpdate(id)).thenReturn(MesProRouteDO.builder().id(id).name("流程" + id).code("R" + id)
                .nodeType("FLOW").status(0).build());
        when(versions.selectActiveByRouteIdForUpdate(id)).thenReturn(version);
        when(migrations.lockOpenVersion(id)).thenReturn(null);
        when(migrations.lockProjectBinding(id)).thenReturn(MesRouteDccProjectBindingDO.builder().id(id + 50)
                .version(1L).routeId(id).dccProjectCodeId(id + 200).build());
        return version;
    }

    private String preview() { return service.preview(30L, 1L, 2L).fingerprint(); }

    private void create() {
        assertEquals(91L, service.create(30L, 1L, 2L, preview(), "  产线调整  "));
        when(migrations.lockConflicts(30L, 1L, 2L)).thenReturn(List.of(91L));
    }

    private void pending() {
        create();
        service.submit(91L);
        assertEquals("PENDING", draft.getStatus());
        assertEquals(5L, draft.getApplicantId());
        assertEquals("产线调整", draft.getReason());
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void moveOnlyTheChosenProductAndItsBomWithoutMutatingPublishedSnapshots() {
        String before = source.getRouteSnapshotJson(), other = target.getRouteSnapshotJson();
        create();
        var plan = service.verify(draft, List.of(5L));
        assertEquals("DRAFT", draft.getStatus());
        assertEquals(1, draft.getBomCount());
        assertTrue(plan.source().products().isEmpty());
        assertTrue(plan.source().boms().isEmpty());
        assertEquals(2L, plan.target().products().getJSONObject(0).getLong("routeId"));
        assertFalse(plan.target().products().getJSONObject(0).containsKey("id"));
        assertEquals(40L, plan.target().boms().getJSONObject(0).getLong("itemId"));
        assertFalse(plan.target().boms().getJSONObject(0).containsKey("id"));
        assertEquals(before, source.getRouteSnapshotJson());
        assertEquals(other, target.getRouteSnapshotJson());
        verify(versions, never()).updateById(any(MesProRouteVersionDO.class));
        verifyNoInteractions(workflow, lifecycle, bpm);
    }

    @ParameterizedTest
    @ValueSource(longs = {201, 202})
    void cannotPreviewCreateOrSubmitWithoutEditingEitherProject(long project) {
        String token = preview();
        create();
        doThrow(new SecurityException()).when(projects).assertProjectEditorOrOwner(5L, project);
        assertThrows(SecurityException.class, this::preview);
        assertThrows(SecurityException.class, () -> service.create(30L, 1L, 2L, token, "原因"));
        assertThrows(SecurityException.class, () -> service.submit(91L));
        assertThrows(SecurityException.class, () -> service.cancel(91L));
        verify(migrations, times(1)).insert(any(MesProRouteProductMigrationDO.class));
        assertEquals("DRAFT", draft.getStatus());
        verifyNoInteractions(bpm, workflow, lifecycle);
    }

    @ParameterizedTest
    @CsvSource({"5,201", "5,202", "6,201", "6,202"})
    void approvalRechecksBothProjectsOfBothUsers(long user, long project) {
        pending();
        doThrow(new SecurityException()).when(projects).assertProjectEditorOrOwner(user, project);
        assertThrows(SecurityException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        verifyNoInteractions(workflow, lifecycle);
        assertEquals("PENDING", draft.getStatus());
    }

    @Test
    void historyDoesNotLeakTheOtherProject() {
        create();
        when(migrations.history(1L)).thenReturn(List.of(draft));
        when(projects.listReadableProjectIds(5L)).thenReturn(List.of(201L)).thenReturn(List.of(201L, 202L));
        assertTrue(service.history(1L).isEmpty());
        assertEquals(List.of(draft), service.history(1L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"model", "bom", "quantity", "material", "process", "projection", "otherOwner", "candidate",
            "otherCandidate", "migration", "production", "active", "schedule", "batch", "checksum"})
    void invalidDataAndUnfinishedBusinessBlockThePreview(String problem) {
        switch (problem) {
            case "model" -> item.setSpecification("  ");
            case "bom" -> when(migrations.lockEnabledBom(30L)).thenReturn(List.of());
            case "quantity" -> material.setQuantity(BigDecimal.ZERO);
            case "material" -> when(items.selectByIdForUpdate(40L)).thenReturn(null);
            case "process" -> route(2, 21);
            case "projection" -> bom.setQuantity(BigDecimal.TEN);
            case "otherOwner" -> when(products.selectListByItemId(30L)).thenReturn(List.of(product, product));
            case "candidate" -> when(migrations.lockOpenVersion(2L)).thenReturn(98L);
            case "otherCandidate" -> when(products.selectOtherRouteVersionItemIds(1L)).thenReturn(List.of("[30]"));
            case "migration" -> when(migrations.lockConflicts(30L, 1L, 2L)).thenReturn(List.of(99L));
            case "production" -> when(migrations.lockWorkOrder(30L)).thenReturn(71L);
            case "active" -> when(migrations.lockActiveOrder(30L)).thenReturn(72L);
            case "schedule" -> when(migrations.lockSchedule(30L)).thenReturn(73L);
            case "batch" -> when(migrations.lockBatch(30L)).thenReturn(74L);
            case "checksum" -> target.setRouteSnapshotSha256("invalid");
            default -> fail(problem);
        }
        assertThrows(ServiceException.class, this::preview);
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void changedVersionOrBomOrProjectRequiresNewPreviewAndExistingOrderBlocksApproval() {
        var token = preview();
        material.setQuantity(BigDecimal.TEN);
        assertThrows(ServiceException.class, () -> service.create(30L, 1L, 2L, token, "原因"));
        pending();
        target.setId(92L);
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        target.setId(12L);
        migrations.lockProjectBinding(1L).setVersion(2L);
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        migrations.lockProjectBinding(1L).setVersion(1L);
        when(migrations.lockActiveOrder(30L)).thenReturn(71L);
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void targetMustSupportProductModelInBothInputAndOutputGroups() {
        String groups = """
                [{"routeProcessId":100,"processId":20,"inputMaterialIds":[40,41],"outputMaterialIds":[30,31],
                  "inputMaterialGroups":[{"mode":"MODEL","materialIds":[40,41],"modelByMaterialId":{"40":"M-1","41":"M-2"}}],
                  "outputMaterialGroups":[{"mode":"MODEL","materialIds":[30,31],"modelByMaterialId":{"30":"M-1","31":"M-3"}}]}]
                """;
        MesProRouteVersionSnapshotIdentityWriter.apply(target,
                target.getRouteSnapshotJson().replace("\"batchUseConfigs\":[]", "\"batchUseConfigs\":" + groups));
        assertNotNull(preview());
        for (String spec : List.of("M-2", "M-3")) {
            item.setSpecification(spec);
            assertTrue(assertThrows(ServiceException.class, this::preview).getMessage().contains(spec));
        }
    }

    @Test
    void targetDeviceParametersMustAlsoCoverTheProductModel() {
        String rules = """
                "deviceSelectionGroups":[{"deviceGroupKey":"g","selectionMode":"SINGLE","deviceIds":[80]}],
                "parameterRules":[{"routeProcessId":100,"processId":20,"deviceId":80,"parameterCode":"P",
                 "parameterName":"压力","valueType":"INTEGER","validationMode":"REQUIRED","standardText":"按型号",
                 "ranges":[{"productSpecification":"M-1","lowerLimit":1,"upperLimit":2}]}]
                """;
        MesProRouteVersionSnapshotIdentityWriter.apply(target, target.getRouteSnapshotJson()
                .replace("\"deviceSelectionGroups\":[],\"parameterRules\":[]", rules));
        assertNotNull(preview());
        item.setSpecification("M-2");
        assertTrue(assertThrows(ServiceException.class, this::preview).getMessage().contains("M-2"));
    }

    @Test
    void policyAndSubmissionPrecheckMustBothPass() {
        create();
        when(policies.resolve(any())).thenReturn(policy(BusinessApprovalPolicyMode.SIGNATURE_REQUIRED));
        assertThrows(ServiceException.class, () -> service.submit(91L));
        verifyNoInteractions(bpm);
        when(policies.resolve(any())).thenReturn(policy(BusinessApprovalPolicyMode.BPM_REQUIRED));
        item.setSpecification("M-2");
        assertThrows(ServiceException.class, () -> service.submit(91L));
        assertEquals("DRAFT", draft.getStatus());
    }

    @Test
    void rejectDirectPublishSelfApprovalUnprivilegedAndMismatchedCallbacks() {
        pending();
        var context = request.getContext();
        assertThrows(ServiceException.class, () -> executor.executeDirect(context, request));
        assertThrows(ServiceException.class, () -> executor.executeApproved(context, request, 5L));
        assertThrows(ServiceException.class, () -> executor.executeApproved(context, request, 7L));
        assertThrows(ServiceException.class, () -> executor.executeApproved(context, request.toBuilder().tenantId(8L).build(), 6L));
        assertThrows(ServiceException.class, () -> executor.executeApproved(context, request.toBuilder().requestId(11L).build(), 6L));
        assertThrows(ServiceException.class, () -> executor.executeApproved(context.toBuilder().objectVersion("changed").build(), request, 6L));
        executor.reject(context, request, 6L, "资料有误");
        assertEquals("REJECTED", draft.getStatus());
        assertThrows(ServiceException.class, () -> executor.executeApproved(context, request, 6L));
        verifyNoInteractions(workflow, lifecycle);
    }

    private void directPolicy() {
        when(policies.resolve(any())).thenReturn(policy(BusinessApprovalPolicyMode.DIRECT));
        doAnswer(invocation -> {
            BusinessApprovalContext context = invocation.getArgument(0);
            executor.precheck(context);
            request = BusinessApprovalRequest.builder().requestId(101L).tenantId(9L).context(context)
                    .status(BusinessApprovalRequestStatus.DIRECT_EXECUTING).policyMode(BusinessApprovalPolicyMode.DIRECT)
                    .effectExecutorCode(CODE).processDefinitionKey(PROCESS).build();
            return request.withStatus(BusinessApprovalRequestStatus.DIRECT_EXECUTED, executor.executeDirect(context, request));
        }).when(bpm).submit(any());
    }

    @Test
    void directPublishRequiresPublisherAndAppliesWithoutCreatingBpmInstance() {
        create();
        directPolicy();
        when(permissions.getUserIdsWithAllPermissions(List.of(5L), "mes:pro-route:update", "mes:pro-route:version-create",
                "mes:pro-route:version-submit")).thenReturn(Set.of(), Set.of(5L));
        assertThrows(ServiceException.class, () -> service.submit(91L));
        assertEquals("DRAFT", draft.getStatus());
        verifyNoInteractions(workflow, lifecycle);
        stubPublication();
        assertEquals("APPLIED", service.submit(91L));
        assertEquals(101L, draft.getApprovalRequestId());
        assertNull(draft.getProcessInstanceId());
        assertNotNull(draft.getSubmittedTime());
        assertEquals(5L, draft.getDecisionBy());
        assertEquals(5L, draft.getApplicantId());
        assertEquals(102L, draft.getPublishedTargetVersionId());
        verify(content, times(2)).recordSubmitted(any(), eq(5L), isNull());
        verify(content, times(2)).recordApproved(any(), eq(5L), startsWith("BUSINESS_APPROVAL:101:DIRECT_APPROVED:"));
        assertThrows(ServiceException.class, () -> service.submit(91L));
    }

    @Test
    void directPolicyDoesNotConvertPending() {
        pending();
        directPolicy();
        assertThrows(ServiceException.class, () -> service.submit(91L));
        assertEquals("PENDING", draft.getStatus());
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void directCorrectionChecksOccupancyAndPublishesEachRouteOnce() {
        saveBatch();
        directPolicy();
        when(migrations.lockSchedule(32L)).thenReturn(71L);
        assertThrows(ServiceException.class, () -> service.submit(91L));
        verifyNoInteractions(workflow, lifecycle);
        when(migrations.lockSchedule(32L)).thenReturn(null);
        stubPublication();
        doAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            if (id == 102L) bound.subList(0, 2).forEach(row -> row.setRouteId(2L));
            if (id == 103L) bound.get(2).setRouteId(3L);
            return MesProRouteVersionDO.builder().id(id).active(true).lifecycleStatus("ACTIVE").build();
        }).when(lifecycle).publishCandidate(anyLong(), eq(5L));
        assertEquals("APPLIED", service.submit(91L));
        verify(workflow, times(3)).createCandidate(any());
        var ordered = inOrder(lifecycle);
        for (long id : List.of(101L, 102L, 103L)) ordered.verify(lifecycle).publishCandidate(id, 5L);
        assertTrue(batchRows.stream().allMatch(row -> "APPLIED".equals(row.getStatus()) && row.getProcessInstanceId() == null));
        assertEquals(101L, batchRows.get(0).getApprovalRequestId());
        assertNull(batchRows.get(1).getApprovalRequestId());
        assertEquals(List.of(102L, 102L, 103L), batchRows.stream().map(MesProRouteProductMigrationDO::getPublishedTargetVersionId).toList());
    }

    @Test
    void ordersAdmittedAfterPreviewArePreservedBeforePublication() {
        saveBatch(true);
        assertTrue(batchRows.stream().allMatch(MesProRouteProductMigrationDO::isFutureOnly));
        verify(migrations, never()).insertOrderPins(anyLong(), any(), any());
        var old = new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 6L, 500L, 1, 0);
        var late = new MesProRouteProductMigrationMapper.OrderRoute(401L, 1L, 11L, 501L, 1, 0);
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(old, late));
        when(migrations.insertOrderPins(9L, batchRows.get(0), List.of(old, late))).thenReturn(2);
        directPolicy();
        stubPublication();
        doAnswer(call -> {
            Long id = call.getArgument(0);
            if (id == 102L) bound.subList(0, 2).forEach(row -> row.setRouteId(2L));
            if (id == 103L) bound.get(2).setRouteId(3L);
            return MesProRouteVersionDO.builder().id(id).active(true).lifecycleStatus("ACTIVE").build();
        }).when(lifecycle).publishCandidate(anyLong(), eq(5L));
        assertEquals("APPLIED", service.submit(91L));
        var order = inOrder(migrations, workflow);
        order.verify(migrations).insertOrderPins(9L, batchRows.get(0), List.of(old, late));
        order.verify(workflow, times(3)).createCandidate(any());
        verify(migrations, times(1)).insertOrderPins(anyLong(), any(), any());
    }

    @Test
    void futureOnlyModeIsPartOfFingerprintAndDoesNotRelaxBomAndVersionConflicts() {
        var lines = correction();
        var normal = service.previewCorrection(1L, lines);
        assertThrows(ServiceException.class, () -> service.createCorrection(1L, lines, normal.fingerprint(), "改变模式", true));
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(
                new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 6L, 500L, 1, 0),
                new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 7L, 502L, 1, 0)));
        when(migrations.lockAnyMasterBom(31L)).thenReturn(7L);
        var preview = service.previewCorrection(1L, lines, true);
        assertNull(preview.fingerprint());
        assertTrue(preview.checks().get(0).problem().contains("400"));
        assertTrue(preview.checks().get(1).problem().contains("BOM"));
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void singleOptInPreservesOnlyActiveAndRechecksPreviouslyPinnedOrders() {
        correction();
        var old = new MesProRouteProductMigrationMapper.OrderRoute(400L, 4L, 6L, 500L, 1, 1);
        var active = new MesProRouteProductMigrationMapper.OrderRoute(401L, 1L, 11L, 501L, 1, 0);
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(old, active));
        when(migrations.lockWorkOrder(30L)).thenReturn(400L);
        assertThrows(ServiceException.class, this::preview);
        var preview = service.preview(30L, 1L, 2L, true);
        assertEquals(91L, service.create(30L, 1L, 2L, preview.fingerprint(), "仅切换后续入池", true));
        when(migrations.insertOrderPins(9L, batchRows.get(0), List.of(active))).thenReturn(1);
        directPolicy();
        stubPublication();
        doAnswer(call -> {
            Long id = call.getArgument(0);
            if (id == 102L) bound.get(0).setRouteId(2L);
            return MesProRouteVersionDO.builder().id(id).active(true).lifecycleStatus("ACTIVE").build();
        }).when(lifecycle).publishCandidate(anyLong(), eq(5L));
        assertEquals("APPLIED", service.submit(91L));
        verify(snapshots, atLeast(3)).requirePreservable(30L, old);
        verify(migrations).insertOrderPins(9L, batchRows.get(0), List.of(active));
    }

    @Test
    void historicalWarningIsVisibleAndPartOfSingleAndBatchPreviews() {
        var lines = correction();
        var order = new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 6L, 500L, 1, 0);
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(order));
        var clean = service.preview(30L, 1L, 2L, true);
        var batch = service.previewCorrection(1L, lines, true);
        when(snapshots.requirePreservable(30L, order)).thenReturn(List.of("77:digest"));
        var warned = service.preview(30L, 1L, 2L, true);
        var warnedBatch = service.previewCorrection(1L, lines, true);
        assertTrue(warned.warning().contains("旧单不补系数"));
        assertEquals(warned.warning(), warnedBatch.checks().get(0).warning());
        assertNotNull(warnedBatch.fingerprint());
        assertNotEquals(clean.fingerprint(), warned.fingerprint());
        assertNotEquals(batch.fingerprint(), warnedBatch.fingerprint());
        assertThrows(ServiceException.class, () -> service.createCorrection(1L, lines, batch.fingerprint(), "旧预览", true));
        verify(migrations, never()).insertOrderPins(anyLong(), any(), any());
    }

    @Test
    void approvalChecksNewSnapshotDamageBeforeAnyCandidateOrPin() {
        saveBatch(true);
        service.submit(91L);
        var active = new MesProRouteProductMigrationMapper.OrderRoute(401L, 1L, 11L, 501L, 1, 0);
        when(migrations.lockMigrationOrders(32L)).thenReturn(List.of(active));
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("快照损坏"))
                .when(snapshots).requirePreservable(32L, active);
        assertTrue(assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L))
                .getMessage().contains("快照损坏"));
        verify(migrations, never()).insertOrderPins(anyLong(), any(), any());
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void directPublishRechecksHistoricalScheduleAfterSavingCorrection() {
        saveBatch(true);
        directPolicy();
        when(migrations.lockUnmatchedSchedule(30L, 1L)).thenReturn(new MesProRouteProductMigrationMapper.ScheduleConflict(
                77L, "SCH-77", "MO-88", 100L, null, "生产订单已完成，但无法确认原排产和关联任务均未执行"));
        assertThrows(ServiceException.class, () -> service.submit(91L));
        verify(migrations, never()).insertOrderPins(anyLong(), any(), any());
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void unmatchedScheduleBatchUpgradeAndBomCannotUsePreservation() {
        assertThrows(ServiceException.class, () -> service.preview(30L, 1L, 2L, true));
        correction();
        when(migrations.lockUnmatchedSchedule(30L, 1L)).thenReturn(new MesProRouteProductMigrationMapper.ScheduleConflict(
                77L, "SCH-77", "MO-88", 100L, 101L, "排产与活跃订单的工艺版本不同"));
        String message = assertThrows(ServiceException.class, () -> service.preview(30L, 1L, 2L, true)).getMessage();
        assertTrue(message.contains("排产工单 77（SCH-77），生产订单 MO-88：排产与活跃订单的工艺版本不同"));
        assertTrue(message.contains("排产版本编号 100，活跃版本编号 101"));
        when(migrations.lockUnmatchedSchedule(30L, 1L)).thenReturn(null);
        when(migrations.lockUnmatchedBatch(30L)).thenReturn(78L);
        assertTrue(assertThrows(ServiceException.class, () -> service.preview(30L, 1L, 2L, true))
                .getMessage().contains("执行批次 78"));
        when(migrations.lockUnmatchedBatch(30L)).thenReturn(null);
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(
                new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 6L, 500L, 0, 0)));
        assertThrows(ServiceException.class, () -> service.preview(30L, 1L, 2L, true));
    }

    @Test
    void incompletePinWriteStopsPublication() {
        saveBatch(true);
        directPolicy();
        when(migrations.lockMigrationOrders(30L)).thenReturn(List.of(
                new MesProRouteProductMigrationMapper.OrderRoute(400L, 1L, 6L, 500L, 1, 0)));
        assertThrows(ServiceException.class, () -> service.submit(91L));
        verify(migrations).insertOrderPins(anyLong(), any(), any());
        verifyNoInteractions(workflow, lifecycle);
    }

    private void stubPublication() {
        when(workflow.createCandidate(any())).thenAnswer(invocation -> {
            MesProRouteVersionCreateReqVO create = invocation.getArgument(0);
            return MesProRouteVersionDO.builder().routeId(create.getRouteId()).id(100 + create.getRouteId())
                    .active(false).lifecycleStatus("DRAFT").sourceRouteVersionId(create.getSourceRouteVersionId()).build();
        });
        when(versions.updateById(any(MesProRouteVersionDO.class))).thenReturn(1);
        when(lifecycle.publishCandidate(anyLong(), anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            if (id == 102L) product.setRouteId(2L);
            return MesProRouteVersionDO.builder().id(id).active(true).lifecycleStatus("ACTIVE").build();
        });
    }

    @Test
    void bpmApprovalPublishesBothCandidatesAndReplayIsRejected() {
        pending();
        stubPublication();
        executor.executeApproved(request.getContext(), request, 6L);
        var order = inOrder(lifecycle);
        order.verify(lifecycle).publishCandidate(101L, 6L);
        order.verify(lifecycle).publishCandidate(102L, 6L);
        verify(content, times(2)).recordApproved(argThat(version -> "bpm-1".equals(version.getApprovalProcessInstanceId())),
                eq(6L), anyString());
        assertEquals("APPLIED", draft.getStatus());
        assertEquals(101L, draft.getPublishedSourceVersionId());
        assertEquals(102L, draft.getPublishedTargetVersionId());
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
    }

    @Test
    void failedSecondPublishRequestsRollbackRatherThanCommittingTheFirst() {
        pending();
        stubPublication();
        doThrow(new IllegalStateException("目标发布失败")).when(lifecycle).publishCandidate(102L, 6L);
        var manager = mock(PlatformTransactionManager.class);
        var tx = mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(tx);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(manager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var factory = new ProxyFactory(executor);
        factory.addAdvice(interceptor);
        var proxy = (BusinessApprovalEffectExecutor) factory.getProxy();
        assertThrows(IllegalStateException.class, () -> proxy.executeApproved(request.getContext(), request, 6L));
        verify(lifecycle).publishCandidate(101L, 6L);
        verify(manager).rollback(tx);
        verify(manager, never()).commit(any());
        assertEquals("PENDING", draft.getStatus());
    }

    private final List<MesProRouteProductMigrationDO> batchRows = new java.util.ArrayList<>();
    private final List<MesProRouteProductDO> bound = new java.util.ArrayList<>();

    private List<MesProRouteProductMigrationService.CorrectionLine> correction() {
        route(3L, 99L);
        for (long id : List.of(2L, 3L)) {
            when(routes.selectByCode("R" + id)).thenReturn(MesProRouteDO.builder().id(id).code("R" + id).build());
        }
        var lines = new java.util.ArrayList<MesProRouteProductMigrationService.CorrectionLine>();
        for (long id = 30; id <= 32; id++) {
            var material = MesMdItemDO.builder().id(id).code("P" + id).specification("M-1").status(0).build();
            var row = MesProRouteProductDO.builder().id(1000 + id).routeId(1L).itemId(id).quantity(2).build();
            when(items.selectByCode(material.getCode())).thenReturn(material);
            when(items.selectByIdForUpdate(id)).thenReturn(material);
            when(products.selectListByItemId(id)).thenReturn(List.of(row));
            when(migrations.lockAnyMasterBom(id)).thenReturn(null);
            when(migrations.lockAnyProcessBom(id)).thenReturn(null);
            when(migrations.lockStartedWorkOrder(id)).thenReturn(null);
            when(migrations.lockActiveOrder(id)).thenReturn(null);
            when(migrations.lockSchedule(id)).thenReturn(null);
            when(migrations.lockBatch(id)).thenReturn(null);
            bound.add(row);
            lines.add(new MesProRouteProductMigrationService.CorrectionLine(material.getCode(), "R1", id == 32 ? "R3" : "R2"));
        }
        when(migrations.lockEnabledBom(30L)).thenReturn(List.of());
        when(products.selectListByRouteId(1L)).thenReturn(bound);
        when(boms.selectList(1L, null, null)).thenReturn(List.of());
        var root = JSON.parseObject(source.getRouteSnapshotJson());
        root.getJSONObject("configSnapshots").put("products", bound);
        root.getJSONObject("configSnapshots").put("productBoms", List.of());
        MesProRouteVersionSnapshotIdentityWriter.apply(source, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(root));
        when(migrations.insert(any(MesProRouteProductMigrationDO.class))).thenAnswer(call -> {
            MesProRouteProductMigrationDO row = call.getArgument(0);
            row.setId(91L + batchRows.size());
            batchRows.add(row);
            return 1;
        });
        when(migrations.lockCorrection(91L)).thenReturn(batchRows);
        when(migrations.lock(91L)).thenAnswer(call -> batchRows.get(0));
        when(migrations.lock(92L)).thenAnswer(call -> batchRows.get(1));
        return lines;
    }

    private void saveBatch() {
        saveBatch(false);
    }

    private void saveBatch(boolean futureOnly) {
        var lines = correction();
        var preview = service.previewCorrection(1L, lines, futureOnly);
        assertNotNull(preview.fingerprint(), preview.checks().toString());
        assertEquals(91L, service.createCorrection(1L, lines, preview.fingerprint(), "核对归属", futureOnly));
        assertEquals(3, batchRows.size());
        when(migrations.lockConflicts(anyLong(), eq(1L), anyLong())).thenReturn(List.of(91L,92L,93L));
    }

    @Test
    void correctionPublishesSharedSourceAndEachTargetOnceAfterOneApproval() {
        saveBatch();
        assertThrows(ServiceException.class, () -> service.submit(92L));
        service.submit(91L);
        verify(bpm).submit(any());
        assertTrue(batchRows.stream().allMatch(row -> "PENDING".equals(row.getStatus())));
        assertNull(batchRows.get(1).getApprovalRequestId());
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 5L));
        stubPublication();
        doAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            if (id == 102L) bound.subList(0,2).forEach(row -> row.setRouteId(2L));
            if (id == 103L) bound.get(2).setRouteId(3L);
            return MesProRouteVersionDO.builder().id(id).active(true).lifecycleStatus("ACTIVE").build();
        }).when(lifecycle).publishCandidate(anyLong(), eq(6L));
        executor.executeApproved(request.getContext(), request, 6L);
        verify(workflow, times(3)).createCandidate(any());
        var ordered = inOrder(lifecycle);
        for (long id : List.of(101L,102L,103L)) ordered.verify(lifecycle).publishCandidate(id, 6L);
        assertTrue(batchRows.stream().allMatch(row -> "APPLIED".equals(row.getStatus()) && row.getPublishedSourceVersionId() == 101L));
        assertEquals(List.of(102L,102L,103L), batchRows.stream().map(MesProRouteProductMigrationDO::getPublishedTargetVersionId).toList());
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
    }

    @Test
    void correctionDoesNotRelaxOrdinaryMigrationAndCannotIgnoreBomOrInFlightBusiness() {
        var lines = correction();
        assertThrows(ServiceException.class, this::preview);
        String hash = service.previewCorrection(1L, lines).fingerprint();
        when(migrations.lockAnyMasterBom(30L)).thenReturn(77L);
        when(migrations.lockAnyProcessBom(31L)).thenReturn(78L);
        when(migrations.lockStartedWorkOrder(32L)).thenReturn(79L);
        var preview = service.previewCorrection(1L, lines);
        assertNull(preview.fingerprint());
        assertTrue(preview.checks().stream().allMatch(row -> row.problem() != null));
        assertThrows(ServiceException.class, () -> service.createCorrection(1L, lines, hash, "不可部分保存"));
        assertTrue(batchRows.isEmpty());
    }

    @Test
    void correctionChecksAllTargetsAndOriginalSource() {
        var lines = correction();
        assertThrows(ServiceException.class, () -> service.previewCorrection(1L, List.of(lines.get(0), lines.get(0))));
        assertThrows(ServiceException.class, () -> service.previewCorrection(1L, List.of(
                new MesProRouteProductMigrationService.CorrectionLine("P30", "X", "R2"))));
        assertThrows(ServiceException.class, () -> service.previewCorrection(1L, List.of(
                new MesProRouteProductMigrationService.CorrectionLine("P30", "R1", "missing"))));
        when(migrations.lockOpenVersion(3L)).thenReturn(123L);
        assertThrows(ServiceException.class, () -> service.previewCorrection(1L, lines));
        when(migrations.lockOpenVersion(3L)).thenReturn(null);
        doThrow(new IllegalStateException("无项目权限")).when(projects).assertProjectEditorOrOwner(5L,203L);
        assertThrows(IllegalStateException.class, () -> service.previewCorrection(1L, lines));
    }

    @Test
    void correctionRejectsDriftAndRejectsAllRowsTogether() {
        saveBatch();
        service.submit(91L);
        when(migrations.lockActiveOrder(32L)).thenReturn(21L);
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        when(migrations.lockActiveOrder(32L)).thenReturn(null);
        target.setId(88L);
        assertThrows(ServiceException.class, () -> executor.executeApproved(request.getContext(), request, 6L));
        executor.reject(request.getContext(), request, 6L, "重新核对");
        assertTrue(batchRows.stream().allMatch(row -> "REJECTED".equals(row.getStatus())));
        verifyNoInteractions(workflow, lifecycle);
    }

    @Test
    void correctionCannotBePartiallyReadOrCancelled() {
        saveBatch();
        when(migrations.history(2L)).thenReturn(List.of(batchRows.get(1)));
        when(migrations.correction(91L)).thenReturn(batchRows);
        when(projects.listReadableProjectIds(5L)).thenReturn(List.of(201L,202L), List.of(201L,202L,203L));
        assertTrue(service.history(2L).isEmpty());
        assertEquals(batchRows, service.history(2L));
        assertThrows(ServiceException.class, () -> service.cancel(92L));
        service.cancel(91L);
        assertTrue(batchRows.stream().allMatch(row -> "CANCELLED".equals(row.getStatus())));
    }
}
