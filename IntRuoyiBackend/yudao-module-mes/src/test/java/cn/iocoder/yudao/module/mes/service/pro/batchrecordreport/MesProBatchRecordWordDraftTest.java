package cn.iocoder.yudao.module.mes.service.pro.batchrecordreport;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalOrchestrator;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordDefinitionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordReportDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordVersionMigrationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordDefinitionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordReportMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordVersionMigrationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrPermissionScopeDetailResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrPermissionScopeService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteControlledContentAdapter;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotIdentityWriter;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProBatchRecordWordDraftTest {
    private final MesProBatchRecordReportServiceImpl service = new MesProBatchRecordReportServiceImpl();
    private final MesProBatchRecordDefinitionMapper definitions = inject("definitionMapper", MesProBatchRecordDefinitionMapper.class);
    private final MesProBatchRecordVersionMapper versions = inject("versionMapper", MesProBatchRecordVersionMapper.class);
    private final MesProBatchRecordReportMapper reports = inject("reportMapper", MesProBatchRecordReportMapper.class);
    private final MesProBatchRecordVersionMigrationItemMapper evidence = inject("migrationItemMapper", MesProBatchRecordVersionMigrationItemMapper.class);
    private final DccProjectCodeMapper projects = inject("dccProjectCodeMapper", DccProjectCodeMapper.class);
    private final MesRouteDccProjectBindingMapper projectsRoutes = inject("routeDccProjectBindingMapper", MesRouteDccProjectBindingMapper.class);
    private final MesProBatchRecordJimuReportGateway gateway = inject("jimuReportGateway", MesProBatchRecordJimuReportGateway.class);
    private final BusinessApprovalOrchestrator approval = inject("businessApprovalOrchestrator", BusinessApprovalOrchestrator.class);
    private final SecurityFrameworkService security = inject("securityFrameworkService", SecurityFrameworkService.class);
    private final MesProBatchRecordRouteGenerationService generation = spy(new MesProBatchRecordRouteGenerationServiceImpl());
    private final MesProBatchRecordDocParser parser = new MesProBatchRecordDocParser();
    private MockMultipartFile file;

    private <T> T inject(String name, Class<T> type) {
        T dependency = mock(type);
        ReflectionTestUtils.setField(service, name, dependency);
        return dependency;
    }

    @BeforeEach
    void setUp() throws IOException {
        TenantContextHolder.setTenantId(42L);
        ReflectionTestUtils.setField(service, "docParser", parser);
        try (var doc = Objects.requireNonNull(getClass().getResourceAsStream("/fixtures/pressure-pump-record.doc"))) {
            file = new MockMultipartFile("file", "record.doc", "application/msword", doc);
        }
        var project = DccProjectCodeDO.builder().id(1L).projectName("泵").projectCode("P1")
                .status(DccProjectCodeStatusConstants.ENABLE).build();
        when(projects.selectById(1L)).thenReturn(project);
        when(projects.selectByIdForUpdate(1L)).thenReturn(project);
        ReflectionTestUtils.setField(service, "routeGenerationService", generation);
    }

    @AfterEach
    void tearDown() { TenantContextHolder.clear(); }

    private MesProBatchRecordDraftPreview preview() {
        return service.previewWordDraft(file, "A", "泵", 1L, 7L);
    }

    private MesProBatchRecordImportResult save(String token) {
        return service.importWordDraft(file, "A", "泵", 1L, 7L, token);
    }

    private void allowInserts() {
        when(definitions.insert(any(MesProBatchRecordDefinitionDO.class))).thenAnswer(call -> {
            call.<MesProBatchRecordDefinitionDO>getArgument(0).setId(9L);
            return 1;
        });
        when(versions.insert(any(MesProBatchRecordVersionDO.class))).thenAnswer(call -> {
            call.<MesProBatchRecordVersionDO>getArgument(0).setId(21L);
            return 1;
        });
        when(reports.insert(any(MesProBatchRecordReportDO.class))).thenReturn(1);
        when(evidence.insert(any(MesProBatchRecordVersionMigrationItemDO.class))).thenReturn(1);
        when(gateway.ensureElectronicBatchRecordCategoryId()).thenReturn("category");
        when(gateway.saveOrUpdateReport(any())).thenAnswer(call -> {
            MesProBatchRecordJimuReportSaveReq request = call.getArgument(0);
            assertTrue(request.insertOnly());
            assertNull(request.existingReportId());
            return new MesProBatchRecordGeneratedReport("r-" + request.reportCode(), request.reportCode(), request.reportName());
        });
    }

    @Test
    void pageRouteKeyUsesTheSameWordParserForPreviewAndSaveWithoutRunningRegularImport() throws IOException {
        var expected = parser.parseWord(file.getBytes(), file.getOriginalFilename());
        var preview = service.previewWordDraft(file, "B", "泵", 1L, 7L);
        assertEquals(expected.stream().map(MesProBatchRecordDraftPreview.Table::from).toList(), preview.tables());
        allowInserts();
        var result = service.importWordDraft(file, "B", "泵", 1L, 7L, preview.snapshotToken());
        assertEquals(expected.stream().map(MesProBatchRecordParsedTable::getTableTitle).toList(),
                result.reports().stream().map(MesProBatchRecordReportView::tableTitle).toList());
        assertTrue(result.reports().stream().allMatch(report -> "B".equals(report.routeKey())));
    }

    @Test
    void realWordPreviewAndFirstImportNeverActivateSubmitRebuildOrWriteDcc() {
        var preview = preview();
        assertEquals("V1.0", preview.targetVersionNo());
        assertNull(preview.currentVersionNo());
        assertEquals(15, preview.tables().size());
        assertTrue(preview.tables().get(0).rows().stream().flatMap(List::stream)
                .anyMatch(cell -> cell.text() != null && cell.text().contains("产品信息")));
        verifyNoInteractions(gateway, approval, versions, evidence, reports);
        allowInserts();
        var result = save(preview.snapshotToken());
        assertEquals("DRAFT", result.versionStatus());
        assertNull(result.routeId());
        assertNull(result.approvalInstanceId());
        assertEquals(15, result.createdCount());
        assertEquals(0, result.updatedCount());
        verifyNoInteractions(approval);
        verify(definitions, never()).updateCurrentVersionIfMatch(any(), any(), any());
        verify(projects, never()).updateById(any(DccProjectCodeDO.class));
        verify(generation, times(2)).validateUploadedWordRoute(anyList());
        verifyNoMoreInteractions(generation);
        var saved = ArgumentCaptor.forClass(MesProBatchRecordVersionMigrationItemDO.class);
        verify(evidence).insert(saved.capture());
        assertEquals("WORD_DRAFT_ONLY", saved.getValue().getDiffType());
        assertEquals("FIRST_IMPORT", saved.getValue().getSourceLogicalKey());
        assertEquals("VERSION:" + result.batchRecordVersionId(), saved.getValue().getTargetLogicalKey());
        assertTrue(saved.getValue().getMatchEvidenceJson().contains("产品信息"));
    }

    @Test
    void actorChangeOrRacingDraftInvalidatesPreviewBeforeAnyInsert() {
        var preview = preview();
        assertThrows(ServiceException.class, () -> service.importWordDraft(file, "A", "泵", 1L, 8L, preview.snapshotToken()));
        var def = MesProBatchRecordDefinitionDO.builder().id(9L).routeKey("A").batchRecordName("泵").build();
        when(definitions.selectByNameAndRouteKey("泵", "A")).thenReturn(def);
        when(definitions.selectByIdForUpdate(9L)).thenReturn(def);
        when(versions.selectListByDefinitionId(9L)).thenReturn(List.of(MesProBatchRecordVersionDO.builder()
                .id(22L).versionNo("V1.0").status("DRAFT").remark("WORD_DRAFT_ONLY").build()));
        assertThrows(ServiceException.class, () -> save(preview.snapshotToken()));
        assertNull(preview().snapshotToken());
        verify(versions, never()).insert(any(MesProBatchRecordVersionDO.class));
        verifyNoInteractions(gateway, approval, evidence);
    }

    @Test
    void currentReportChangesUnderSameVersionAreDetectedAndNewDraftDoesNotReplaceCurrent() {
        var def = MesProBatchRecordDefinitionDO.builder().id(9L).routeKey("A").batchRecordName("泵").currentVersionId(20L).build();
        var source = MesProBatchRecordVersionDO.builder().id(20L).definitionId(9L).versionNo("V1.0").status("APPROVED").build();
        when(definitions.selectByNameAndRouteKey("泵", "A")).thenReturn(def);
        when(definitions.selectByIdForUpdate(9L)).thenReturn(def);
        when(versions.selectListByDefinitionId(9L)).thenReturn(List.of(source));
        var report = new MesProBatchRecordReportDO();
        report.setSourceTableIndex(1);
        report.setFormSlotType("MAIN");
        report.setReportId("old");
        report.setReportCode("old-code");
        report.setProjectCode("P1");
        report.setTableTitle("原表");
        when(reports.selectListByDefinitionIdAndVersionId(9L, 20L)).thenReturn(List.of(report));
        when(gateway.getReportJsonReadOnly("old")).thenReturn("{rows:{'0':{cells:{'0':{text:'旧值',edhrSignature:{label:'复核'}}}}}}",
                "{rows:{'0':{cells:{'0':{text:'编辑后'}}}}}");
        when(gateway.previewReportJson(any(), eq("old-code"))).thenReturn("{rows:{'0':{cells:{'0':{text:'新值'}}}}}");
        var first = preview();
        assertTrue(first.changes().stream().anyMatch(c -> "旧值".equals(c.before()) && "新值".equals(c.after())));
        assertTrue(first.changes().stream().anyMatch(c -> c.item().contains("签名") && "REMOVED".equals(c.type())));
        assertThrows(ServiceException.class, () -> save(first.snapshotToken()));
        verify(gateway, never()).saveOrUpdateReport(any());
        allowInserts();
        var draft = save(preview().snapshotToken());
        assertEquals(20L, draft.sourceBatchRecordVersionId());
        assertEquals("V2.0", draft.versionNo());
        assertEquals("DRAFT", draft.versionStatus());
        verify(evidence).insert(argThat((MesProBatchRecordVersionMigrationItemDO item) -> "CONFIRM_REQUIRED".equals(item.getRiskLevel())
                && "VERSION:20".equals(item.getSourceLogicalKey()) && ("VERSION:" + draft.batchRecordVersionId()).equals(item.getTargetLogicalKey())));
        verify(definitions, never()).updateCurrentVersionIfMatch(any(), any(), any());
        verifyNoInteractions(approval);
    }

    @Test
    void routeReadAndCreatePermissionsAreIndependentAndNoMutationHappensDuringPreview() {
        var routeMapper = inject("routeMapper", MesProRouteMapper.class);
        var routeVersions = inject("routeVersionMapper", MesProRouteVersionMapper.class);
        when(projectsRoutes.selectCurrentListByDccProjectCodeId(1L)).thenReturn(List.of(
                MesRouteDccProjectBindingDO.builder().id(90L).routeId(5L).dccProjectCodeId(1L).build()));
        assertThrows(ServiceException.class, this::preview);
        when(security.hasPermission("mes:pro-route:version-query")).thenReturn(true);
        when(routeMapper.selectById(5L)).thenReturn(route());
        when(routeVersions.selectActiveByRouteId(5L)).thenReturn(active());
        var preview = preview();
        assertNull(preview.snapshotToken());
        assertTrue(preview.blockers().contains("缺少路线候选创建权限"));
        assertTrue(preview.blockers().stream().anyMatch(b -> b.contains("名称或顺序")));
        verifyNoInteractions(approval, gateway, evidence);
    }

    private static MesProRouteDO route() { return MesProRouteDO.builder().id(5L).name("装配路线").build(); }

    private static MesProRouteVersionDO active() {
        var version = MesProRouteVersionDO.builder().id(12L).routeId(5L).versionNo("V1.0").active(true)
                .lifecycleStatus("ACTIVE").build();
        MesProRouteVersionSnapshotIdentityWriter.apply(version, """
                {"routeId":5,"other":"保留","configSnapshots":{"flowGraph":{"nodes":[
                  {"routeProcessId":31,"processId":21,"sort":1,"processName":"装配工序"}],"edges":[]},
                  "routeStartProductionLeaders":[{"userId":9}],"batchRecordAttachmentOwners":[],
                  "batchUseConfigs":[{"routeProcessId":31,"sopFileUrl":null,"materials":[4],
                    "formBindings":[{"id":"slot"}],"batchRecordReports":[
                      {"formSlotType":"MAIN","batchRecordReportId":"old","reportSort":3,"ownerRoleKey":"original","routeBindingId":42},
                      {"formSlotType":"FORM","batchRecordReportId":"extra","reportSort":2}]}]}}
                """);
        return version;
    }

    private static List<MesProBatchRecordParsedTable> tables() {
        return List.of(MesProBatchRecordParsedTable.builder().sourceTableIndex(1).tableTitle("产品信息").build(),
                MesProBatchRecordParsedTable.builder().sourceTableIndex(2).tableTitle("装配工序生产记录").build());
    }

    @Test
    void onlyMainIsReplacedOnADetachedSnapshotAndOtherConfigurationRemainsIntact() {
        var active = active();
        var errors = new ArrayList<String>();
        var plan = MesProBatchRecordDraftRoute.inspect(route(), active, null, tables(), new ArrayList<>(), errors);
        assertTrue(errors.isEmpty(), errors.toString());
        var binding = plan.bindings().get(0);
        JSONObject replacement = JSON.parseObject("{batchRecordReportId:'new',reportSort:1,ownerRoleKey:'not-used'}");
        binding.replaceMain(replacement);
        var main = binding.reports().getJSONObject(0);
        assertEquals("new", main.getString("batchRecordReportId"));
        assertEquals("original", main.getString("ownerRoleKey"));
        assertEquals(3, main.getIntValue("reportSort"));
        assertFalse(main.containsKey("routeBindingId"));
        assertEquals("extra", binding.reports().getJSONObject(1).getString("batchRecordReportId"));
        assertEquals("slot", binding.config().getJSONArray("formBindings").getJSONObject(0).getString("id"));
        assertEquals(4, binding.config().getJSONArray("materials").getIntValue(0));
        assertTrue(binding.config().containsKey("sopFileUrl"));
        assertEquals("保留", plan.snapshot().getString("other"));
        assertTrue(active.getRouteSnapshotJson().contains("\"old\""));
    }

    @Test
    void invalidHashMissingIndependentArraysAndPendingCandidateBlockInsteadOfRebuilding() {
        var active = active();
        var errors = new ArrayList<String>();
        var pending = MesProRouteVersionDO.builder().routeId(5L).active(false).lifecycleStatus("PENDING_APPROVAL").build();
        assertNull(MesProBatchRecordDraftRoute.inspect(route(), active, pending, tables(), new ArrayList<>(), errors));
        active.setRouteSnapshotSha256("changed");
        assertNull(MesProBatchRecordDraftRoute.inspect(route(), active, null, tables(), new ArrayList<>(), errors));
        MesProRouteVersionSnapshotIdentityWriter.apply(active, active.getRouteSnapshotJson().replace("formBindings", "otherSlots"));
        assertNull(MesProBatchRecordDraftRoute.inspect(route(), active, null, tables(), new ArrayList<>(), errors));
        assertEquals(3, errors.size());
        assertTrue(errors.get(2).contains("formBindings"));
    }

    @Test
    void omittedAssignmentsRemainAbsentAndMalformedAssignmentsStillBlock() {
        for (String key : List.of("routeStartProductionLeaders", "batchRecordAttachmentOwners")) {
            var active = active();
            var snapshot = JSON.parseObject(active.getRouteSnapshotJson());
            var configs = snapshot.getJSONObject("configSnapshots");
            configs.remove(key);
            MesProRouteVersionSnapshotIdentityWriter.apply(active, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
            var errors = new ArrayList<String>();
            var plan = MesProBatchRecordDraftRoute.inspect(route(), active, null, tables(), new ArrayList<>(), errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(configs, plan.snapshot().getJSONObject("configSnapshots"));
            assertFalse(plan.snapshot().getJSONObject("configSnapshots").containsKey(key));

            configs.put(key, "invalid");
            MesProRouteVersionSnapshotIdentityWriter.apply(active, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
            assertNull(MesProBatchRecordDraftRoute.inspect(route(), active, null, tables(), new ArrayList<>(), errors));
            assertTrue(errors.get(0).contains(key));
        }
    }

    @Test
    void informationTablesAreNotProcessesAndUnrecognizedProcessContentCannotBeSkipped() {
        var body = new ArrayList<>(tables());
        body.add(MesProBatchRecordParsedTable.builder().sourceTableIndex(3).tableTitle("物料平衡")
                .rows(List.of(List.of(MesProBatchRecordParsedCell.builder().text("清洗工序生产记录").build()))).build());
        var errors = new ArrayList<String>();
        MesProBatchRecordDraftRoute.inspect(route(), active(), null, body, new ArrayList<>(), errors);
        assertTrue(errors.stream().anyMatch(msg -> msg.contains("表 3") && msg.contains("标题未识别")));
        errors.clear();
        MesProBatchRecordDraftRoute.inspect(route(), active(), null, List.of(body.get(0)), new ArrayList<>(), errors);
        assertTrue(errors.stream().anyMatch(msg -> msg.contains("未识别到工序")));
    }

    @Test
    void idRevisionThreeBindsOnlyThirteenProcessTablesByOriginalIndex() {
        var names = List.of("粗洗", "精洗", "清洁", "组装Ⅰ", "光固Ⅰ", "硅化Ⅰ", "硅化Ⅱ", "组装Ⅱ",
                "检测", "光固Ⅱ", "单包装", "中包装", "大包装");
        var titles = new ArrayList<>(List.of("产品信息", "配件进货批号信息", "主要原材料（A类物料）批号信息及物料平衡", "装配及包装信息"));
        var active = active();
        var snapshot = JSON.parseObject(active.getRouteSnapshotJson());
        var configs = snapshot.getJSONObject("configSnapshots");
        var nodes = configs.getJSONObject("flowGraph").getJSONArray("nodes");
        var uses = configs.getJSONArray("batchUseConfigs");
        nodes.clear();
        uses.clear();
        for (int i = 0; i < names.size(); i++) {
            titles.add(names.get(i) + "工序生产记录");
            var node = new JSONObject();
            node.put("routeProcessId", 100 + i);
            node.put("processId", 200 + i);
            node.put("sort", i + 1);
            node.put("processName", names.get(i) + "工序");
            nodes.add(node);
            var use = new JSONObject();
            use.put("routeProcessId", 100 + i);
            use.put("formBindings", List.of());
            use.put("batchRecordReports", List.of());
            uses.add(use);
        }
        MesProRouteVersionSnapshotIdentityWriter.apply(active, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
        var body = new ArrayList<MesProBatchRecordParsedTable>();
        for (var title : titles) {
            body.add(MesProBatchRecordParsedTable.builder().sourceTableIndex(body.size() + 1).tableTitle(title).build());
        }
        var errors = new ArrayList<String>();
        var plan = MesProBatchRecordDraftRoute.inspect(route(), active, null, body, new ArrayList<>(), errors);
        assertTrue(errors.isEmpty(), errors.toString());
        assertEquals(17, body.size());
        assertEquals(13, plan.bindings().size());
        for (int i = 0; i < names.size(); i++) {
            assertEquals(i + 5, plan.bindings().get(i).tableIndex());
            assertEquals(100L + i, plan.bindings().get(i).routeProcessId());
        }
        body.get(6).setTableTitle("清洗工序生产记录");
        MesProBatchRecordDraftRoute.inspect(route(), active, null, body, new ArrayList<>(), errors);
        assertTrue(errors.stream().anyMatch(msg -> msg.contains("清洁工序") && msg.contains("清洗工序")));
    }

    @Test
    void savingIntoExistingCandidateOnlyUpdatesBindingSnapshotAndPreservesMetadata() {
        var versions = mock(MesProRouteVersionMapper.class);
        var scopes = mock(MesProEdhrPermissionScopeService.class);
        var devices = mock(MesProRouteDeviceIdentitySnapshotService.class);
        ReflectionTestUtils.setField(generation, "routeVersionMapper", versions);
        ReflectionTestUtils.setField(generation, "permissionScopeService", scopes);
        ReflectionTestUtils.setField(generation, "deviceIdentitySnapshots", devices);
        ReflectionTestUtils.setField(generation, "routeControlledContentAdapter", mock(MesProRouteControlledContentAdapter.class));
        when(scopes.saveRules(any())).thenReturn(new MesProEdhrPermissionScopeDetailResult().setScopeId(91L));
        when(versions.updateById(any(MesProRouteVersionDO.class))).thenReturn(1);
        var active = active();
        var candidate = MesProRouteVersionDO.builder().id(13L).routeId(5L).sourceRouteVersionId(12L)
                .versionNo("V2").active(false).lifecycleStatus("DRAFT").remark("已有调整")
                .changeSummaryJson("{\"owner\":7}").build();
        var snapshot = JSON.parseObject(active.getRouteSnapshotJson());
        snapshot.put("other", "候选工艺参数");
        snapshot.getJSONObject("configSnapshots").remove("routeStartProductionLeaders");
        snapshot.getJSONObject("configSnapshots").remove("batchRecordAttachmentOwners");
        MesProRouteVersionSnapshotIdentityWriter.apply(candidate, MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
        var body = new ArrayList<>(tables());
        body.add(1, MesProBatchRecordParsedTable.builder().sourceTableIndex(2).tableTitle("装配及包装信息").build());
        body.get(2).setSourceTableIndex(3);
        var errors = new ArrayList<String>();
        var plan = MesProBatchRecordDraftRoute.inspect(route(), active, candidate, body, new ArrayList<>(), errors);
        assertTrue(errors.isEmpty(), errors.toString());
        var saved = body.stream().map(t -> MesProBatchRecordReportView.builder().batchRecordDefinitionId(9L)
                .batchRecordVersionId(21L).formSlotType("MAIN").sourceTableIndex(t.getSourceTableIndex())
                .tableTitle(t.getTableTitle()).reportId("new-" + t.getSourceTableIndex()).build()).toList();
        assertThrows(ServiceException.class, () -> generation.saveDraftBindings(plan, saved.subList(0, 2), 9L, 21L));
        verifyNoInteractions(scopes, versions);
        var result = generation.saveDraftBindings(plan, saved, 9L, 21L);
        assertEquals(1, result.batchRecordRouteBindingCount());
        assertEquals(13L, result.routeVersionId());
        var arg = ArgumentCaptor.forClass(MesProRouteVersionDO.class);
        verify(versions).updateById(arg.capture());
        var patch = arg.getValue();
        assertEquals(13L, patch.getId());
        assertNull(patch.getRemark());
        assertNull(patch.getChangeSummaryJson());
        assertNull(patch.getActive());
        assertNull(patch.getLifecycleStatus());
        assertEquals("已有调整", candidate.getRemark());
        assertEquals("{\"owner\":7}", candidate.getChangeSummaryJson());
        assertEquals(new MesProRouteSnapshotCanonicalizer().sha256(patch.getRouteSnapshotJson()), patch.getRouteSnapshotSha256());
        var after = JSON.parseObject(patch.getRouteSnapshotJson());
        assertEquals("候选工艺参数", after.getString("other"));
        var config = after.getJSONObject("configSnapshots");
        assertFalse(config.containsKey("routeStartProductionLeaders"));
        assertFalse(config.containsKey("batchRecordAttachmentOwners"));
        var use = config.getJSONArray("batchUseConfigs").getJSONObject(0);
        assertTrue(use.containsKey("sopFileUrl"));
        assertEquals("slot", use.getJSONArray("formBindings").getJSONObject(0).getString("id"));
        assertEquals("new-3", use.getJSONArray("batchRecordReports").getJSONObject(0).getString("batchRecordReportId"));
        assertEquals("extra", use.getJSONArray("batchRecordReports").getJSONObject(1).getString("batchRecordReportId"));
        verify(scopes).saveRules(argThat(c -> c.getRules().isEmpty() && "31|new-3".equals(c.getObjectId())));
        verify(devices).captureDraft(13L);
        verify(versions, never()).insert(any(MesProRouteVersionDO.class));
    }
}
