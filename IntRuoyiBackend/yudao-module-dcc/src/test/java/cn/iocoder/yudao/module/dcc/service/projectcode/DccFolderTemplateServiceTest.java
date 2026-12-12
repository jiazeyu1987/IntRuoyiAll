package cn.iocoder.yudao.module.dcc.service.projectcode;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@Import({DccFolderTemplateService.class, cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService.class})
class DccFolderTemplateServiceTest extends BaseDbUnitTest {
    @Resource private DccFolderTemplateService service;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean private DccFolderTemplateMapper templates;
    @Resource private DccProjectCodeMapper projects;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean private DccProjectFolderMapper folders;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean private DccFolderTemplateHistoryMapper history;
    @MockitoBean private PermissionApi permissions;
    @MockitoBean private cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService projectAccess;
    @MockitoBean private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService audit;
    @Test void unifiedAuditFailureRollsBackTemplateAndChangeHistory() {
        doThrow(new IllegalStateException("统一审计写入失败")).when(audit).append(any());
        assertThrows(RuntimeException.class, () -> service.save(7L, new DccFolderTemplateService.Save(null, "审计原子性", null, true, structure("文件"), "测试操作")));
        assertTrue(templates.selectList().isEmpty());
        assertTrue(history.selectList().isEmpty());
    }
    @BeforeEach void permissions() { when(permissions.hasAnyPermissions(7L, "dcc:project-code:update")).thenReturn(true); }
    @Test void invalidDeletionReasonReportsReasonErrorAndLeavesTemplateAndHistoryUnchanged() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "保留模板", null, true, structure("文件"), "创建模板"));
        clearInvocations(audit);
        for (String reason : java.util.Arrays.asList(null, "", "   ", "原".repeat(501))) {
            var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> service.delete(7L, id, reason));
            var expected = cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectAttributeErrors.CHANGE_REASON_INVALID;
            assertEquals(expected.getCode(), failure.getCode());
            assertEquals(expected.getMsg(), failure.getMessage());
            assertNotNull(templates.selectById(id));
            assertEquals(1, history.selectList().size());
        }
        verifyNoInteractions(audit);
    }
    @Test void clearingDescriptionPersistsNullAndAuditMatchesSavedRow() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "清空说明", "原说明", true, structure("文件"), "创建模板"));
        service.save(7L, new DccFolderTemplateService.Save(id, "清空说明", null, true, structure("文件"), "清空旧说明"));
        var persisted = templates.selectById(id);
        assertNull(persisted.getDescription(), "必须从数据库真正清除旧说明，不能仅响应/审计显示为空");
        var commands = org.mockito.ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(audit, times(2)).append(commands.capture());
        var after = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(
                commands.getAllValues().get(1).getAfterState().getCanonicalJson(), DccFolderTemplateDO.class);
        assertEquals(persisted.getDescription(), after.getDescription());
        assertEquals(persisted.getStructureJson(), after.getStructureJson());
    }
    @Test void zeroChangeHistoryInsertCannotSaveTemplateOrAppendSuccessAudit() {
        Long id=service.save(7L,new DccFolderTemplateService.Save(null,"原模板",null,true,structure("旧目录"),"建立模板"));
        clearInvocations(audit);
        doReturn(0).when(history).insert(any(DccFolderTemplateHistoryDO.class));
        var failure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.save(7L,
                new DccFolderTemplateService.Save(id,"未保存新名称",null,true,structure("新目录"),"修改目录模板")));
        assertEquals(cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectAttributeErrors.WRITE_INCOMPLETE.getCode(),failure.getCode());
        assertEquals("原模板",templates.selectById(id).getName());
        assertTrue(templates.selectById(id).getStructureJson().contains("旧目录"));
        assertEquals(1,history.selectList().size());verifyNoInteractions(audit);
    }
    @Test void zeroTemplateDeleteCannotReportDeletionOrRecordDeletedHistory() {
        Long id=service.save(7L,new DccFolderTemplateService.Save(null,"保留模板",null,true,structure("正式目录"),"建立模板"));
        clearInvocations(audit);
        doReturn(0).when(templates).deleteById(id);
        var failure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.delete(7L,id,"删除未使用模板"));
        assertEquals(cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectAttributeErrors.WRITE_INCOMPLETE.getCode(),failure.getCode());
        assertNotNull(templates.selectById(id));assertEquals(1,history.selectList().size());verifyNoInteractions(audit);
    }
    private DccFolderTemplateStructure structure(String leaf) {
        return new DccFolderTemplateStructure(List.of(
                new DccFolderTemplateStructure.Node("child", "root", leaf, 1),
                new DccFolderTemplateStructure.Node("root", null, "根目录", 0)));
    }
    private Long project(String code) {
        var row = DccProjectCodeDO.builder().projectName(code).projectCode(code).status("ENABLE").build();
        row.setTenantId(1L); projects.insert(row); return row.getId();
    }
    @Test void permissionOnlySaveHasAuditableChangesNoApproval() {
        assertThrows(RuntimeException.class, () -> service.save(8L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("旧"), "测试新增")));
        assertTrue(templates.selectList().isEmpty());
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", "说明", true, structure("旧"), "测试新增"));
        service.save(7L, new DccFolderTemplateService.Save(id, "模板", "新说明", true, structure("新"), "测试修改"));
        assertEquals(7L, templates.selectById(id).getEditedByUserId());
        var changes = history.selectList();
        assertEquals(2, changes.size());
        assertTrue(changes.get(1).getBeforeJson().contains("旧"));
        assertTrue(changes.get(1).getAfterJson().contains("新"));
    }
    @Test void generatedFoldersAreIndependentAndSnapshotIsFrozenAtRequest() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("旧"), "测试新增"));
        String snapshot = service.captureForRequest(id);
        service.save(7L, new DccFolderTemplateService.Save(id, "模板", null, true, structure("新"), "测试修改"));
        Long first = project("P1");
        var rows = service.generate(first, id, snapshot);
        assertEquals(2, rows.size());
        assertEquals(rows.get(0).getId(), rows.get(1).getParentId());
        assertEquals("旧", rows.get(1).getName());
        Long second = project("P2");
        var secondRows = service.generate(second, id, service.captureForRequest(id));
        assertEquals("新", secondRows.get(1).getName());
        assertNotEquals(rows.get(0).getId(), secondRows.get(0).getId());
        assertEquals("旧", service.listProjectFolders(first).get(1).getName());
        assertThrows(RuntimeException.class, () -> service.requireProjectFolder(second, rows.get(1).getId()));
        assertThrows(RuntimeException.class, () -> service.generate(first, id, snapshot));
    }
    @Test void usedTemplateCannotDeleteButCanDisableWithoutTouchingFolders() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("文件"), "测试操作"));
        String snapshot = service.captureForRequest(id);
        Long project = project("P");
        service.generate(project, id, snapshot);
        assertThrows(RuntimeException.class, () -> service.delete(7L, id, "删除模板"));
        service.save(7L, new DccFolderTemplateService.Save(id, "模板", null, false, structure("文件"), "测试操作"));
        assertThrows(RuntimeException.class, () -> service.captureForRequest(id));
        assertEquals(2, service.listProjectFolders(project).size());
        Long unused = service.save(7L, new DccFolderTemplateService.Save(null, "未用", null, true, structure("文件"), "测试操作"));
        service.delete(7L, unused, "删除未使用模板");
        assertNull(templates.selectById(unused));
    }
    @Test void disabledProjectCannotGenerateEvenFromAnOtherwiseValidFrozenSnapshot() {
        Long template = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("文件"), "创建模板"));
        String snapshot = service.captureForRequest(template);
        Long projectId = project("DISABLED-GENERATION");
        var project = projects.selectById(projectId);
        project.setStatus("DISABLE"); projects.updateById(project);
        assertThrows(RuntimeException.class, () -> service.generate(projectId, template, snapshot));
        assertTrue(folders.listByProject(projectId).isEmpty());
    }
    @Test void generationMustRejectExistingFoldersEvenIfAnEarlierPlainReadWouldBeEmpty() {
        Long template = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("文件"), "创建模板"));
        String snapshot = service.captureForRequest(template);
        Long projectId = project("CURRENT-GENERATION");
        var first = service.generate(projectId, template, snapshot);
        clearInvocations(folders);
        // Model an earlier RR consistent-read snapshot; the production current read remains real H2 SQL.
        doReturn(List.of()).when(folders).listByProject(projectId);
        assertThrows(RuntimeException.class, () -> service.generate(projectId, template, snapshot));
        assertEquals(first.size(), folders.listByProjectForUpdate(projectId).size());
        verify(folders, never()).listByProject(projectId);
        verify(folders, never()).insert(any(DccProjectFolderDO.class));
    }
    @Test void cycleMissingParentDuplicateSiblingAndEmptyStructureReject() {
        for (var invalid : List.of(
                new DccFolderTemplateStructure(List.of()),
                new DccFolderTemplateStructure(List.of(new DccFolderTemplateStructure.Node("x", "x", "循环", 0))),
                new DccFolderTemplateStructure(List.of(new DccFolderTemplateStructure.Node("x", "missing", "缺父", 0))),
                new DccFolderTemplateStructure(List.of(new DccFolderTemplateStructure.Node("a", null, "重复", 0),
                        new DccFolderTemplateStructure.Node("b", null, "重复", 1))))) {
            assertThrows(RuntimeException.class, () -> service.save(7L, new DccFolderTemplateService.Save(null, "错误", null, true, invalid, "非法结构校验")));
        }
        assertTrue(templates.selectList().isEmpty());
    }

    @Test void existingProjectCanAppendTemplateWithoutChangingExistingFoldersOrTemplateStructure() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "追加模板", null, true, structure("文件"), "创建模板"));
        String original = templates.selectById(id).getStructureJson();
        Long projectId = project("EXISTING");
        var manual = new DccProjectFolderDO();
        manual.setTenantId(1L); manual.setProjectCodeId(projectId); manual.setParentId(0L);
        manual.setName("手工目录"); manual.setSortOrder(0); manual.setActive(true); folders.insert(manual);
        var copied = service.applyToProject(7L, projectId, id, "已有项目应用模板");
        assertEquals(3, folders.listByProject(projectId).size());
        assertEquals("手工目录", folders.selectById(manual.getId()).getName());
        assertNull(folders.selectById(manual.getId()).getSourceTemplateId());
        assertEquals(copied.get(0).getId(), copied.get(1).getParentId());
        assertTrue(copied.stream().allMatch(row -> id.equals(row.getSourceTemplateId())));
        copied.get(1).setName("项目单独改名"); folders.updateById(copied.get(1));
        assertEquals(original, templates.selectById(id).getStructureJson());
        assertTrue(templates.selectById(id).getEverUsed());
        verify(projectAccess).assertProjectEditorOrOwner(7L, projectId);
    }

    @Test void projectLeaderCanApplyOwnTemplateWithoutBeingAllowedToEditTheTemplateLibrary() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "负责人使用模板", null, true, structure("文件"), "创建模板"));
        String original = templates.selectById(id).getStructureJson();
        Long projectId = project("LEADER-APPLY");
        when(permissions.hasAnyRoles(8L, "dcc_project_leader")).thenReturn(true);
        when(projectAccess.hasProjectLeader(8L, projectId)).thenReturn(true);
        assertEquals(2, service.applyToProject(8L, projectId, id, "本人项目应用模板").size());
        assertEquals(original, templates.selectById(id).getStructureJson());
        assertThrows(RuntimeException.class, () -> service.save(8L,
                new DccFolderTemplateService.Save(id, "不能修改模板", null, true, structure("修改"), "禁止修改模板库")));
        assertThrows(RuntimeException.class, () -> service.delete(8L, id, "禁止删除模板"));
        assertEquals(original, templates.selectById(id).getStructureJson());
    }

    @Test void templateApplicationRejectsOtherProjectsAndUsersWithoutLeaderRole() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("文件"), "创建模板"));
        Long projectId = project("OTHER-PROJECT");
        when(permissions.hasAnyRoles(8L, "dcc_project_leader")).thenReturn(true);
        assertThrows(RuntimeException.class, () -> service.applyToProject(8L, projectId, id, "不是本人项目"));
        when(projectAccess.hasProjectLeader(8L, projectId)).thenReturn(true);
        when(permissions.hasAnyRoles(8L, "dcc_project_leader")).thenReturn(false);
        assertThrows(RuntimeException.class, () -> service.applyToProject(8L, projectId, id, "没有负责人角色"));
        assertTrue(folders.listByProject(projectId).isEmpty());
        assertFalse(templates.selectById(id).getEverUsed());
    }

    @Test void duplicateRootRejectsWholeApplicationAndLeavesUsageMarkerUnchanged() {
        Long first = service.save(7L, new DccFolderTemplateService.Save(null, "原模板", null, true, structure("原文件"), "创建模板"));
        Long next = service.save(7L, new DccFolderTemplateService.Save(null, "冲突模板", null, true, structure("新文件"), "创建模板"));
        Long projectId = project("CONFLICT");
        service.generate(projectId, first, service.captureForRequest(first));
        clearInvocations(audit);
        var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.applyToProject(7L, projectId, next, "应用冲突模板"));
        assertEquals(cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectAttributeErrors.FOLDER_NAME_CONFLICT.getCode(), failure.getCode());
        assertEquals(2, folders.listByProject(projectId).size());
        assertFalse(templates.selectById(next).getEverUsed());
        verifyNoInteractions(audit);
    }

    @Test void renamedOrDeletedTemplateCopyReportsSourceConflictAndLeavesProjectUnchanged() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "重复来源", null, true, structure("文件"), "创建模板"));
        Long projectId = project("SOURCE-CONFLICT");
        var copied = service.applyToProject(7L, projectId, id, "首次应用");
        copied.get(0).setName("项目已改名"); folders.updateById(copied.get(0));
        for (boolean deleted : List.of(false, true)) {
            if (deleted) copied.forEach(row -> folders.deleteById(row.getId()));
            clearInvocations(audit);
            var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> service.applyToProject(7L, projectId, id, "再次应用"));
            assertEquals(cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectAttributeErrors.FOLDER_SOURCE_CONFLICT.getCode(), failure.getCode());
            assertEquals(deleted ? 0 : 2, folders.listByProject(projectId).size());
            verifyNoInteractions(audit);
        }
    }

    @Test void applyingTemplateRollsBackAllFoldersAndUsageOnAuditFailure() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, true, structure("文件"), "创建模板"));
        Long projectId = project("APPLY-ROLLBACK");
        doThrow(new IllegalStateException("审计失败")).when(audit).append(any());
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, "应用模板"));
        assertTrue(folders.listByProject(projectId).isEmpty());
        assertFalse(templates.selectById(id).getEverUsed());
    }

    @Test void applyingTemplateRequiresPermissionProjectAccessEnabledTenantProjectAndActiveTemplate() {
        Long id = service.save(7L, new DccFolderTemplateService.Save(null, "模板", null, false, structure("文件"), "创建停用模板"));
        Long projectId = project("APPLY-GUARDS");
        assertThrows(RuntimeException.class, () -> service.applyToProject(8L, projectId, id, "无权限"));
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, "停用模板"));
        service.save(7L, new DccFolderTemplateService.Save(id, "模板", null, true, structure("文件"), "启用模板"));
        doThrow(new IllegalStateException("无项目权限")).when(projectAccess).assertProjectEditorOrOwner(7L, projectId);
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, "无项目权限"));
        reset(projectAccess);
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, " "));
        var project = projects.selectById(projectId);
        project.setStatus("DISABLE"); projects.updateById(project);
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, "停用项目"));
        project.setStatus("ENABLE"); project.setTenantId(2L); projects.updateById(project);
        assertThrows(RuntimeException.class, () -> service.applyToProject(7L, projectId, id, "跨租户项目"));
        assertTrue(folders.listByProject(projectId).isEmpty());
        assertFalse(templates.selectById(id).getEverUsed());
    }
}
