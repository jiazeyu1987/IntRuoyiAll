package cn.iocoder.yudao.module.dcc.service.category;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.category.vo.DccCategoryDirectoryBindingSaveReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.category.vo.DccFileCategorySaveReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccCategoryDirectoryBindingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccCategoryViewMatrixRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDistributionRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryPermissionRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryTrainingRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileUploadPolicyDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.route.DccCategoryApprovalRouteDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccCategoryDirectoryBindingMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccCategoryViewMatrixRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryDistributionRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryPermissionRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryTrainingRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.directory.DccFileDirectoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileUploadPolicyMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.route.DccCategoryApprovalRouteMapper;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryLifecycleStageEnum;
import cn.iocoder.yudao.module.dcc.dal.dataobject.route.DccCategoryApprovalRouteNodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.route.DccCategoryApprovalRouteNodeMapper;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileRouteSnapshotDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileRouteSnapshotMapper;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileTemporaryFileMapper;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeAssignmentFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeAssignmentFileMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_DELETE_CHILD_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_DELETE_RELATION_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_DELETE_REFERENCED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_LIFECYCLE_STAGE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_DIRECTORY_NOT_EXISTS;

@Service
@Validated
public class DccFileCategoryAdminServiceImpl implements DccFileCategoryAdminService {

    @Resource private DccCategoryApprovalRouteNodeMapper routeNodeMapper;
    @Resource private DccControlledFileRouteSnapshotMapper routeSnapshotMapper;
    @Resource private DccControlledFileTemporaryFileMapper temporaryFileMapper;
    @Resource private DccProjectCodeAssignmentFileMapper assignmentFileMapper;

    private static final String LOCAL_SOURCE = "LOCAL";

    @Resource private cn.iocoder.yudao.module.dcc.service.file.DccStorageMappingMutationGuard storageMappingGuard;
    @Resource
    private DccFileCategoryMapper categoryMapper;
    @Resource
    private DccCategoryDirectoryBindingMapper bindingMapper;
    @Resource
    private DccFileCategoryPermissionRuleMapper permissionRuleMapper;
    @Resource
    private DccCategoryViewMatrixRuleMapper viewMatrixRuleMapper;
    @Resource
    private DccFileCategoryDistributionRuleMapper distributionRuleMapper;
    @Resource
    private DccFileCategoryTrainingRuleMapper trainingRuleMapper;
    @Resource
    private DccFileDirectoryMapper directoryMapper;
    @Resource
    private DccCategoryApprovalRouteMapper routeMapper;
    @Resource
    private DccControlledFileMapper controlledFileMapper;
    @Resource
    private DccControlledFileMasterMapper controlledFileMasterMapper;
    @Resource
    private DccControlledFileUploadPolicyMapper uploadPolicyMapper;
    @Resource
    private DccFileTypeTaxonomyAdminService fileTypeTaxonomyAdminService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCategory(DccFileCategorySaveReqVO reqVO) {
        DccFileCategoryDO.requireApprovalSourceMode(reqVO.getApprovalSourceMode());
        DccFileCategoryDO category = BeanUtils.toBean(reqVO, DccFileCategoryDO.class);
        validateCodeAvailable(category.getCode(), null);
        applyLocalSourceDefault(category);
        applyLifecycleStageFromFileTypeTaxonomy(category);
        applyRequirementDefaults(category);
        fileTypeTaxonomyAdminService.validateCategoryMapping(category.getFileTypeTaxonomyId(), null,
                Boolean.TRUE.equals(category.getActive()));
        try {
            if (categoryMapper.insert(category) != 1 || category.getId() == null) {
                throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "新增类别");
            }
        } catch (DuplicateKeyException ex) {
            rethrowCodeConflict(category.getCode(), null, ex);
        }
        if (reqVO.getDirectoryBinding() != null) {
            bindDirectory(category.getId(), reqVO.getDirectoryBinding());
        }
        return category.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCategory(DccFileCategorySaveReqVO reqVO) {
        DccFileCategoryDO.requireApprovalSourceMode(reqVO.getApprovalSourceMode());
        DccFileCategoryDO existing = validateCategoryExists(reqVO.getId());
        validateCodeAvailable(reqVO.getCode(), reqVO.getId());
        if (!Objects.equals(existing.getFileTypeTaxonomyId(), reqVO.getFileTypeTaxonomyId())
                && (controlledFileMapper.selectCount(DccControlledFileDO::getCategoryId, existing.getId()) > 0
                || controlledFileMasterMapper.selectCount(DccControlledFileMasterDO::getCategoryId, existing.getId()) > 0)) {
            throw exception(DccFileCategoryAdminErrors.USED_TYPE_CHANGE_FORBIDDEN);
        }
        DccFileCategoryDO category = BeanUtils.toBean(reqVO, DccFileCategoryDO.class);
        applyLifecycleStageFromFileTypeTaxonomy(category);
        fileTypeTaxonomyAdminService.validateCategoryMapping(category.getFileTypeTaxonomyId(), category.getId(),
                Boolean.TRUE.equals(category.getActive()));
        try {
            if (categoryMapper.updateById(category) != 1) {
                throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "修改类别");
            }
        } catch (DuplicateKeyException ex) {
            rethrowCodeConflict(category.getCode(), category.getId(), ex);
        }
        if (reqVO.getDirectoryBinding() != null) {
            bindDirectory(category.getId(), reqVO.getDirectoryBinding());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @com.mzt.logapi.starter.annotation.LogRecord(type = "DCC文件类别", subType = "停用文件类别",
            bizNo = "{{#id}}", success = "停用文件类别 {{#id}}", fail = "停用文件类别失败 {{#id}}")
    public void disableCategory(Long id) {
        DccFileCategoryDO existing = categoryMapper.selectMatrixCategoryForUpdate(
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId(), id);
        if (existing == null) {
            throw exception(FILE_CATEGORY_NOT_EXISTS);
        }
        if (Boolean.FALSE.equals(existing.getActive())) {
            return;
        }
        // 停用历史类别不修改分类、目录及审批配置；重新启用仍走完整配置校验。
        DccFileCategoryDO update = DccFileCategoryDO.builder().id(id).active(Boolean.FALSE).build();
        if (categoryMapper.updateById(update) != 1) {
            throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "停用类别");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        validateCategoryExists(id);
        validateCategoryDeletable(id);
        if (categoryMapper.deleteById(id) != 1) {
            throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "删除类别");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUnusedConfiguration(Long id) {
        storageMappingGuard.requireCategoryUnmapped(id);
        validateCategoryExists(id);
        if (categoryMapper.selectCount(DccFileCategoryDO::getParentId, id) > 0) {
            throw exception(FILE_CATEGORY_DELETE_CHILD_EXISTS);
        }
        if (controlledFileMapper.selectCount(DccControlledFileDO::getCategoryId, id) > 0
                || controlledFileMasterMapper.selectCount(DccControlledFileMasterDO::getCategoryId, id) > 0
                || temporaryFileMapper.selectCount(DccControlledFileTemporaryFileDO::getCategoryId, id) > 0
                || assignmentFileMapper.selectCount(DccProjectCodeAssignmentFileDO::getCategoryIdSnapshot, id) > 0) {
            throw exception(FILE_CATEGORY_DELETE_REFERENCED);
        }
        var routes = routeMapper.selectList(DccCategoryApprovalRouteDO::getCategoryId, id);
        for (var route : routes) {
            if (routeSnapshotMapper.selectCount(DccControlledFileRouteSnapshotDO::getSourceApprovalMatrixId, route.getId()) > 0) {
                throw exception(DccCategoryApprovalMatrixAdminErrors.MATRIX_IN_USE);
            }
        }
        // 仅清理此类别拥有的配置；实际目录、审批岗位、文件和历史证据不在删除范围内。
        for (var route : routes) {
            routeNodeMapper.delete(DccCategoryApprovalRouteNodeDO::getRouteId, route.getId());
        }
        routeMapper.delete(DccCategoryApprovalRouteDO::getCategoryId, id);
        bindingMapper.delete(DccCategoryDirectoryBindingDO::getCategoryId, id);
        permissionRuleMapper.delete(DccFileCategoryPermissionRuleDO::getCategoryId, id);
        viewMatrixRuleMapper.delete(DccCategoryViewMatrixRuleDO::getCategoryId, id);
        distributionRuleMapper.delete(DccFileCategoryDistributionRuleDO::getCategoryId, id);
        trainingRuleMapper.delete(DccFileCategoryTrainingRuleDO::getCategoryId, id);
        uploadPolicyMapper.delete(DccControlledFileUploadPolicyDO::getCategoryId, id);
        if (categoryMapper.deleteById(id) != 1) {
            throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "删除类别及配套配置");
        }
    }

    @Override
    public DccFileCategoryDO getCategory(Long id) {
        return validateCategoryExists(id);
    }

    @Override
    public List<DccFileCategoryDO> getCategoryList() {
        var categories = categoryMapper.selectList();
        categories.forEach(category -> DccFileCategoryDO.requireApprovalSourceMode(category.getApprovalSourceMode()));
        return categories;
    }

    @Override
    public Map<Long, Long> getCategoryDirectoryBindingMap() {
        return convertMap(bindingMapper.selectList(DccCategoryDirectoryBindingDO::getActive, Boolean.TRUE),
                DccCategoryDirectoryBindingDO::getCategoryId, DccCategoryDirectoryBindingDO::getDirectoryId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccCategoryDirectoryBindingDO bindDirectory(Long categoryId, DccCategoryDirectoryBindingSaveReqVO reqVO) {
        storageMappingGuard.requireCategoryUnmapped(categoryId);
        validateCategoryExists(categoryId);
        if (directoryMapper.selectById(reqVO.getDirectoryId()) == null) {
            throw exception(FILE_DIRECTORY_NOT_EXISTS);
        }
        // This relation is single-binding configuration data; physical delete prevents
        // historical logic-deleted rows from continuing to occupy the unique pair.
        long existingBindingCount = bindingMapper.selectCount(DccCategoryDirectoryBindingDO::getCategoryId, categoryId);
        int deletedBindingCount = bindingMapper.deleteAllByCategoryIdForce(categoryId);
        if (deletedBindingCount < existingBindingCount || deletedBindingCount < 0) {
            throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "删除原目录绑定");
        }
        DccCategoryDirectoryBindingDO binding = new DccCategoryDirectoryBindingDO();
        binding.setCategoryId(categoryId);
        binding.setDirectoryId(reqVO.getDirectoryId());
        binding.setActive(reqVO.getActive());
        if (bindingMapper.insert(binding) != 1 || binding.getId() == null) {
            throw exception(DccFileCategoryAdminErrors.WRITE_INCOMPLETE, "绑定目录");
        }
        return binding;
    }

    private DccFileCategoryDO validateCategoryExists(Long id) {
        DccFileCategoryDO category = categoryMapper.selectById(id);
        if (category == null) {
            throw exception(FILE_CATEGORY_NOT_EXISTS);
        }
        DccFileCategoryDO.requireApprovalSourceMode(category.getApprovalSourceMode());
        return category;
    }

    private void validateCategoryDeletable(Long id) {
        if (categoryMapper.selectCount(DccFileCategoryDO::getParentId, id) > 0) {
            throw exception(FILE_CATEGORY_DELETE_CHILD_EXISTS);
        }
        if (controlledFileMapper.selectCount(DccControlledFileDO::getCategoryId, id) > 0
                || controlledFileMasterMapper.selectCount(DccControlledFileMasterDO::getCategoryId, id) > 0) {
            throw exception(FILE_CATEGORY_DELETE_REFERENCED);
        }
        if (bindingMapper.selectCount(DccCategoryDirectoryBindingDO::getCategoryId, id) > 0
                || permissionRuleMapper.selectCount(DccFileCategoryPermissionRuleDO::getCategoryId, id) > 0
                || viewMatrixRuleMapper.selectCount(DccCategoryViewMatrixRuleDO::getCategoryId, id) > 0
                || distributionRuleMapper.selectCount(DccFileCategoryDistributionRuleDO::getCategoryId, id) > 0
                || trainingRuleMapper.selectCount(DccFileCategoryTrainingRuleDO::getCategoryId, id) > 0
                || routeMapper.selectCount(DccCategoryApprovalRouteDO::getCategoryId, id) > 0
                || uploadPolicyMapper.selectCount(DccControlledFileUploadPolicyDO::getCategoryId, id) > 0) {
            throw exception(FILE_CATEGORY_DELETE_RELATION_EXISTS);
        }
    }

    private void applyLifecycleStageFromFileTypeTaxonomy(DccFileCategoryDO category) {
        DccFileTypeTaxonomyPath path = validateFileTypeTaxonomy(category.getFileTypeTaxonomyId());
        category.setLifecycleStage("其他".equals(path.level1())
                ? DccFileCategoryLifecycleStageEnum.GENERAL.getCode()
                : resolveLifecycleStageFromTaxonomyStage(path.level2(), category.getCode()));
    }

    private DccFileTypeTaxonomyPath validateFileTypeTaxonomy(Long fileTypeTaxonomyId) {
        if (fileTypeTaxonomyId == null) {
            throw exception(FILE_CATEGORY_LIFECYCLE_STAGE_INVALID, "fileTypeTaxonomyId");
        }
        return fileTypeTaxonomyAdminService.resolveActivePath(fileTypeTaxonomyId);
    }

    private String resolveLifecycleStageFromTaxonomyStage(String taxonomyStageName, String categoryCode) {
        if (!StringUtils.hasText(taxonomyStageName)) {
            throw exception(FILE_CATEGORY_LIFECYCLE_STAGE_INVALID, categoryCode);
        }
        String normalizedStageName = taxonomyStageName.trim().toLowerCase();
        if (normalizedStageName.contains("设计和开发策划") || normalizedStageName.contains("plan")
                || Objects.equals(normalizedStageName, "清单")) {
            return DccFileCategoryLifecycleStageEnum.PLAN.getCode();
        }
        if (normalizedStageName.contains("输入") || normalizedStageName.contains("input")) {
            return DccFileCategoryLifecycleStageEnum.INPUT.getCode();
        }
        if (normalizedStageName.contains("输出") || normalizedStageName.contains("output")) {
            return DccFileCategoryLifecycleStageEnum.OUTPUT.getCode();
        }
        if (normalizedStageName.contains("验证") || normalizedStageName.contains("verification")) {
            return DccFileCategoryLifecycleStageEnum.VERIFICATION.getCode();
        }
        if (normalizedStageName.contains("确认") || normalizedStageName.contains("validation")) {
            return DccFileCategoryLifecycleStageEnum.VALIDATION.getCode();
        }
        if (normalizedStageName.contains("转换") || normalizedStageName.contains("转移")
                || normalizedStageName.contains("注册资料") || normalizedStageName.contains("变更")
                || normalizedStageName.contains("transfer")) {
            return DccFileCategoryLifecycleStageEnum.TRANSFER.getCode();
        }
        return DccFileCategoryLifecycleStageEnum.GENERAL.getCode();
    }

    public static String resolveLifecycleStageForCategory(String code, String name) {
        if (!StringUtils.hasText(code)) {
            throw exception(FILE_CATEGORY_LIFECYCLE_STAGE_INVALID, name);
        }
        String categoryCode = code.trim().toUpperCase();
        String categoryName = StringUtils.hasText(name) ? name.trim() : "";
        if (Set.of("DCC_FVM_DHF_004", "DCC_FVM_DHF_005", "DCC_FVM_DHF_010").contains(categoryCode)) {
            return DccFileCategoryLifecycleStageEnum.PLAN.getCode();
        }
        if (Set.of("DCC_FVM_DHF_001", "DCC_FVM_DHF_002", "DCC_FVM_DHF_003", "DCC_FVM_DHF_006",
                "DCC_FVM_DHF_007", "DCC_FVM_DHF_008", "DCC_FVM_DHF_009").contains(categoryCode)) {
            return DccFileCategoryLifecycleStageEnum.INPUT.getCode();
        }
        if (categoryCode.matches("DCC_FVM_DMR_\\d{3}") || "DCC_FVM_DHF_011".equals(categoryCode)) {
            return DccFileCategoryLifecycleStageEnum.OUTPUT.getCode();
        }
        if (Set.of("DCC_FVM_DHF_012", "DCC_FVM_DHF_013", "DCC_FVM_DHF_014", "DCC_FVM_DHF_015",
                "DCC_FVM_DHF_016").contains(categoryCode)) {
            return DccFileCategoryLifecycleStageEnum.VERIFICATION.getCode();
        }
        if (Set.of("DCC_FVM_DHF_017", "DCC_FVM_DHF_018", "DCC_FVM_DHF_020", "DCC_FVM_DHF_021",
                "DCC_FVM_DHF_022", "DCC_FVM_DHF_023", "DCC_FVM_DHF_024", "DCC_FVM_DHF_025",
                "DCC_FVM_DHF_026", "DCC_FVM_DHF_027", "DCC_FVM_DHF_028", "DCC_FVM_DHF_029")
                .contains(categoryCode)) {
            return DccFileCategoryLifecycleStageEnum.VALIDATION.getCode();
        }
        if ("DCC_FVM_DHF_019".equals(categoryCode) || categoryCode.matches("DCC_FVM_DHF_03[0-5]")
                || categoryCode.startsWith("DCC_OTHER_TEMPLATE_")) {
            return DccFileCategoryLifecycleStageEnum.TRANSFER.getCode();
        }
        if (Set.of("项目立项书", "项目策划书", "风险管理计划").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.PLAN.getCode();
        }
        if (Set.of("市场调研报告", "技术调研报告", "临床注册路径分析", "专利检索与分析报告",
                "同类产品测试方案、报告", "不良事件调研报告", "法规、标准清单").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.INPUT.getCode();
        }
        if (Set.of("风险管理报告", "产品技术要求", "生产用设备清单", "检验用设备清单", "BOM表",
                "产品说明书", "成品图纸", "零配件图纸", "包装设计", "标签、合格证", "物资采购清单",
                "采购技术要求", "工艺流程图", "工序卡/作业指导书", "项目间通用工序卡/作业指导书",
                "来料检验规程", "过程检验规程", "成品检验规程", "检验记录表单", "生产记录表单",
                "标准测试方法", "设备采购技术要求", "生产/检验用工装模具采购技术要求及设计图纸",
                "生产/检验用工装模具维护保养规范", "生产/检验用工装模具维护保养记录表").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.OUTPUT.getCode();
        }
        if (Set.of("验证主计划", "设计验证方案", "设计验证报告", "通用验证方案", "通用验证报告").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.VERIFICATION.getCode();
        }
        if (Set.of("运输包装验证方案/报告", "货架寿命验证方案/报告", "性能评价方案和报告", "产品过程确认主计划",
                "设备安装确认（IQ）方案", "设备安装确认（IQ）报告", "过程运行确认（OQ）方案",
                "过程运行确认（OQ）报告", "过程性能确认（PQ）方案", "过程性能确认（PQ）报告",
                "过程确认总结报告", "灭菌确认方案/报告").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.VALIDATION.getCode();
        }
        if (Set.of("设计转移方案/报告", "首次注册资料汇编", "延续注册资料汇编", "变更注册资料汇编",
                "首次备案资料汇编", "变更备案资料汇编", "生产许可/备案资料汇编").contains(categoryName)) {
            return DccFileCategoryLifecycleStageEnum.TRANSFER.getCode();
        }
        throw exception(FILE_CATEGORY_LIFECYCLE_STAGE_INVALID, code + "/" + name);
    }

    private void rethrowCodeConflict(String code, Long excludeId, DuplicateKeyException ex) {
        if (!categoryMapper.selectReservedCodeForUpdate(
                TenantContextHolder.getRequiredTenantId(), code, excludeId).isEmpty()) {
            throw exception(DccFileCategoryAdminErrors.CODE_EXISTS);
        }
        throw ex;
    }

    private void validateCodeAvailable(String code, Long excludeId) {
        if (categoryMapper.countReservedCode(TenantContextHolder.getRequiredTenantId(), code, excludeId) > 0) {
            throw exception(DccFileCategoryAdminErrors.CODE_EXISTS);
        }
    }

    private void applyRequirementDefaults(DccFileCategoryDO category) {
        if (category.getDistributionRequired() == null) {
            category.setDistributionRequired(Boolean.TRUE);
        }
        if (category.getTrainingRequired() == null) {
            category.setTrainingRequired(Boolean.TRUE);
        }
    }

    private void applyLocalSourceDefault(DccFileCategoryDO category) {
        if (!StringUtils.hasText(category.getSource())) {
            category.setSource(LOCAL_SOURCE);
        }
    }

}
