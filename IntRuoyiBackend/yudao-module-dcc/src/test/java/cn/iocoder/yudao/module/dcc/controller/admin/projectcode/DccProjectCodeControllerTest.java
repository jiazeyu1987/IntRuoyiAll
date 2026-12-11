package cn.iocoder.yudao.module.dcc.controller.admin.projectcode;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleBatchSaveReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleSaveReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodeAssociatedFileAiCategoryRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodeRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodeSaveReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodeUpdateReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectAccessRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mockStatic;

class DccProjectCodeControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private DccProjectCodeController controller;

    @Mock
    private DccProjectCodeService projectCodeService;

    @Mock
    private DccProjectAccessService projectAccessService;

    @Test
    void createProjectCode_mapsCreateEndpointRequiresPermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("createProjectCode", DccProjectCodeSaveReqVO.class);
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/create", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:create"));

        DccProjectCodeSaveReqVO reqVO = new DccProjectCodeSaveReqVO();
        reqVO.setProjectName("项目A");
        reqVO.setProjectCode("CODE-A");
        reqVO.setStatus("ENABLE");
        when(projectCodeService.createProjectCode(reqVO)).thenReturn(101L);

        CommonResult<Long> result = controller.createProjectCode(reqVO);

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals(101L, result.getData());
        verify(projectCodeService).createProjectCode(reqVO);
    }

    @Test
    void updateProjectCode_mapsUpdateEndpointRequiresPermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("updateProjectCode", DccProjectCodeUpdateReqVO.class);
        PutMapping mapping = method.getAnnotation(PutMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/update", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:update"));

        DccProjectCodeUpdateReqVO reqVO = new DccProjectCodeUpdateReqVO();
        reqVO.setId(101L);
        reqVO.setProjectName("项目A");
        reqVO.setProjectCode("CODE-A");
        reqVO.setStatus("DISABLE");

        CommonResult<Boolean> result = controller.updateProjectCode(reqVO);

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertTrue(Boolean.TRUE.equals(result.getData()));
        verify(projectCodeService).updateProjectCode(reqVO);
        verify(projectAccessService).assertProjectMetadataEditable(SecurityFrameworkUtils.getLoginUserId(), 101L);
    }

    @Test
    void deleteProjectCode_mapsDeleteEndpointRequiresPermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("deleteProjectCode", Long.class);
        DeleteMapping mapping = method.getAnnotation(DeleteMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/delete", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:delete"));

        CommonResult<Boolean> result = controller.deleteProjectCode(101L);

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertTrue(Boolean.TRUE.equals(result.getData()));
        verify(projectCodeService).deleteProjectCode(101L);
    }

    @Test
    void getProjectCodePage_mapsAssociatedFileCountToResponse() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("getProjectCodePage",
                DccProjectCodePageReqVO.class);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/page", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:query"));

        DccProjectCodePageReqVO reqVO = new DccProjectCodePageReqVO();
        DccProjectCodeDO row = DccProjectCodeDO.builder()
                .id(101L)
                .projectCode("IRPTCA")
                .projectName("IRPTCA")
                .status("ENABLE")
                .associatedFileCount(7L)
                .build();
        CommonResult<PageResult<DccProjectCodeRespVO>> result;
        try (MockedStatic<SecurityFrameworkUtils> securityFrameworkUtilsMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityFrameworkUtilsMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(projectCodeService.getProjectMetadataPage(99L, reqVO)).thenReturn(new PageResult<>(List.of(row), 1L));
            result = controller.getProjectCodePage(reqVO);
        }

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals(7L, result.getData().getList().get(0).getAssociatedFileCount());
        verify(projectCodeService).getProjectMetadataPage(99L, reqVO);
    }

    @Test
    void getAssociatedFileAiCategoryCandidates_mapsEndpointRequiresUpdatePermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("getAssociatedFileAiCategoryCandidates",
                Long.class);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/{id:\\d+}/associated-files/ai-category-candidates", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:update"));
        assertTrue(preAuthorize.value().contains("dcc:controlled-file:update"));

        DccProjectCodeAssociatedFileAiCategoryRespVO candidate =
                DccProjectCodeAssociatedFileAiCategoryRespVO.builder()
                        .fileId(201L)
                        .fileName("项目策划书.pdf")
                        .currentStage(null)
                        .currentFileType(null)
                        .matched(Boolean.FALSE)
                        .build();
        CommonResult<List<DccProjectCodeAssociatedFileAiCategoryRespVO>> result;
        try (MockedStatic<SecurityFrameworkUtils> securityFrameworkUtilsMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityFrameworkUtilsMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(projectCodeService.getAssociatedFileAiCategoryCandidates(99L, 101L)).thenReturn(List.of(candidate));
            result = controller.getAssociatedFileAiCategoryCandidates(101L);
        }

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals(201L, result.getData().get(0).getFileId());
        verify(projectCodeService).getAssociatedFileAiCategoryCandidates(99L, 101L);
    }

    @Test
    void getProjectAccessRules_mapsFormalAccessEndpointRequiresQueryPermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("getProjectAccessRules", Long.class);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/{id:\\d+}/access-rules", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:query"));

        when(projectAccessService.getProjectAccessRules(101L)).thenReturn(List.of(rule("USER", 99L, "OWNER")));

        CommonResult<List<DccProjectAccessRuleRespVO>> result = controller.getProjectAccessRules(101L);

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals("OWNER", result.getData().get(0).getAccessLevel());
        verify(projectAccessService).getProjectAccessRules(101L);
    }

    @Test
    void replaceProjectAccessRules_acceptsScopedLeaderWithoutGlobalUpdatePermission() throws Exception {
        var method = DccProjectCodeController.class.getDeclaredMethod("replaceProjectAccessRules",
                Long.class, DccProjectAccessRuleBatchSaveReqVO.class);
        var security = org.mockito.Mockito.mock(cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService.class);
        var context = new org.springframework.expression.spel.support.StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, beanName) -> security);
        var expression = new org.springframework.expression.spel.standard.SpelExpressionParser()
                .parseExpression(method.getAnnotation(PreAuthorize.class).value());
        when(security.hasRole("dcc_project_leader")).thenReturn(true);
        assertTrue(Boolean.TRUE.equals(expression.getValue(context, Boolean.class)));
        when(security.hasRole("dcc_project_leader")).thenReturn(false);
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(expression.getValue(context, Boolean.class)));
    }

    @Test
    void applyFolderTemplate_acceptsLeaderRoleWithoutGrantingTemplateEditing() throws Exception {
        var method = DccProjectFolderMaintenanceController.class.getDeclaredMethod("applyTemplate",
                Long.class, DccProjectFolderMaintenanceController.ApplyTemplate.class);
        var security = org.mockito.Mockito.mock(cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService.class);
        var context = new org.springframework.expression.spel.support.StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, beanName) -> security);
        var parser = new org.springframework.expression.spel.standard.SpelExpressionParser();
        when(security.hasRole("dcc_project_leader")).thenReturn(true);
        assertTrue(Boolean.TRUE.equals(parser.parseExpression(method.getAnnotation(PreAuthorize.class).value()).getValue(context, Boolean.class)));
        var save = DccFolderTemplateController.class.getDeclaredMethod("save",
                cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderTemplateService.Save.class);
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(parser.parseExpression(save.getAnnotation(PreAuthorize.class).value()).getValue(context, Boolean.class)));
        when(security.hasRole("dcc_project_leader")).thenReturn(false);
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(parser.parseExpression(method.getAnnotation(PreAuthorize.class).value()).getValue(context, Boolean.class)));
    }

    @Test
    void replaceProjectAccessRules_mapsFormalAccessEndpointRequiresUpdateOrLeaderAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("replaceProjectAccessRules",
                Long.class, DccProjectAccessRuleBatchSaveReqVO.class);
        PutMapping mapping = method.getAnnotation(PutMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/{id:\\d+}/access-rules", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:update"));

        DccProjectAccessRuleSaveReqVO saveReqVO = new DccProjectAccessRuleSaveReqVO();
        saveReqVO.setSubjectType("USER");
        saveReqVO.setSubjectId(99L);
        saveReqVO.setAccessLevel("OWNER");
        saveReqVO.setActive(true);
        DccProjectAccessRuleBatchSaveReqVO reqVO = new DccProjectAccessRuleBatchSaveReqVO();
        reqVO.setRules(List.of(saveReqVO));
        when(projectAccessService.replaceProjectAccessRules(101L, reqVO.getRules()))
                .thenReturn(List.of(rule("USER", 99L, "OWNER")));

        CommonResult<List<DccProjectAccessRuleRespVO>> result = controller.replaceProjectAccessRules(101L, reqVO);

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals(99L, result.getData().get(0).getSubjectId());
        verify(projectAccessService).replaceProjectAccessRules(101L, reqVO.getRules());
    }

    @Test
    void classifyAssociatedFileByName_mapsEndpointRequiresUpdatePermissionAndDelegates() throws Exception {
        Method method = DccProjectCodeController.class.getDeclaredMethod("classifyAssociatedFileByName",
                Long.class, Long.class);
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(mapping);
        assertEquals("/{id:\\d+}/associated-files/{fileId:\\d+}/ai-category", mapping.value()[0]);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("dcc:project-code:update"));
        assertTrue(preAuthorize.value().contains("dcc:controlled-file:update"));

        DccProjectCodeAssociatedFileAiCategoryRespVO response =
                DccProjectCodeAssociatedFileAiCategoryRespVO.builder()
                        .fileId(201L)
                        .fileName("项目策划书.pdf")
                        .targetStage("01 plan 策划")
                        .targetFileType("项目策划书")
                        .matched(Boolean.TRUE)
                        .build();
        CommonResult<DccProjectCodeAssociatedFileAiCategoryRespVO> result;
        try (MockedStatic<SecurityFrameworkUtils> securityFrameworkUtilsMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityFrameworkUtilsMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            when(projectCodeService.classifyAssociatedFileByName(99L, 101L, 201L)).thenReturn(response);
            result = controller.classifyAssociatedFileByName(101L, 201L);
        }

        assertTrue(Boolean.TRUE.equals(result.isSuccess()));
        assertEquals("01 plan 策划", result.getData().getTargetStage());
        verify(projectCodeService).classifyAssociatedFileByName(99L, 101L, 201L);
    }

    private static DccProjectAccessRuleDO rule(String subjectType, Long subjectId, String accessLevel) {
        DccProjectAccessRuleDO rule = new DccProjectAccessRuleDO();
        rule.setDccProjectCodeId(101L);
        rule.setSubjectType(subjectType);
        rule.setSubjectId(subjectId);
        rule.setAccessLevel(accessLevel);
        rule.setActive(true);
        return rule;
    }
}
