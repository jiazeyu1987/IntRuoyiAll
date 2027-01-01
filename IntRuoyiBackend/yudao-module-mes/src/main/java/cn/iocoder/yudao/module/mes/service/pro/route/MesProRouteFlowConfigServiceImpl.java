package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.dal.dataobject.formcenter.FormTemplateVersionDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormTemplateVersionMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteBatchRecordAttachmentOwnerInitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteBatchRecordAttachmentOwnerRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteBatchRecordAttachmentOwnerSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteDeviceParameterRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteDeviceParameterRuleSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteDeviceParameterRuleDeleteReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowBatchRecordRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowBatchRecordSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowConfigSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowFormBindingRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowFormBindingSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowProcessConfigRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteFlowProcessConfigSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteProcessDeviceParameterDeviceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteProcessDeviceParameterRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteStartProductionLeaderItemSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteStartProductionLeaderProductionLineRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteStartProductionLeaderRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesProRouteStartProductionLeaderSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordReportDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamProcessDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessBatchRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordReportMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessBatchRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProRouteFlowConfigTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrPermissionGateCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrPermissionGateService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordFormSlotType;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.role.RoleSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleCategoryDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleCategoryMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMapper;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_PROCESS_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_ROUTE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_ENABLED_USER_NOT_ENOUGH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_ROLE_CATEGORY_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_EXECUTION_MODE_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_FILLER_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_FILLER_SOURCE_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_PUBLISHED_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_SLOT_TYPE_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_INCOMPLETE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_INCONSISTENT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_RECORD_CATEGORY_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_REQUIRED_POLICY_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_PRODUCTION_QUANTITY_FACTOR_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_VALIDATION_PROFILE_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_TYPE_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PROCESS_IDENTITY_AMBIGUOUS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PROCESS_IDENTITY_NOT_FOUND;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_DEVICE_UNAVAILABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED;

@Service
@Validated
public class MesProRouteFlowConfigServiceImpl implements MesProRouteFlowConfigService {

    public static final String RECORD_CATEGORY_BATCH = "BATCH_RECORD";
    public static final String RECORD_CATEGORY_INTERNAL = "INTERNAL_RECORD";
    public static final String VALIDATION_PROFILE_BATCH = "CONTROLLED_BATCH";
    public static final String VALIDATION_PROFILE_INTERNAL = "INTERNAL_TRACE";
    public static final String SLOT_TYPE_MAIN = "MAIN";
    public static final String SLOT_TYPE_LOSS_REPORT = "LOSS_REPORT";
    public static final String SLOT_TYPE_PROCESS_INSPECTION = "PROCESS_INSPECTION";
    public static final String SLOT_TYPE_PARAMETER_RECORD = "PARAMETER_RECORD";
    public static final String REQUIRED_POLICY_REQUIRED = "REQUIRED";
    public static final String REQUIRED_POLICY_CONDITIONAL_REQUIRED = "CONDITIONAL_REQUIRED";
    public static final String REQUIRED_POLICY_OPTIONAL = "OPTIONAL";
    public static final String REQUIRED_POLICY_SKIPPABLE_CONTROLLED = "SKIPPABLE_CONTROLLED";
    public static final String ARCHIVE_VISIBILITY_FINAL_DHR = "FINAL_DHR";
    public static final String ARCHIVE_VISIBILITY_INTERNAL_REVIEW = "INTERNAL_REVIEW";
    public static final String ARCHIVE_VISIBILITY_AUDIT_ONLY = "AUDIT_ONLY";
    public static final String ARCHIVE_VISIBILITY_ATTACHMENT_REFERENCE = "ATTACHMENT_REFERENCE";
    public static final String OWNER_ROLE_PRODUCTION = "PRODUCTION";
    public static final String OWNER_ROLE_QUALITY = "QUALITY";
    public static final String OWNER_ROLE_EQUIPMENT = "EQUIPMENT";
    private static final String CANDIDATE_SOURCE_TYPE_USER = "USER";
    private static final String CANDIDATE_SOURCE_TYPE_USERS = "USERS";
    private static final String CANDIDATE_SOURCE_TYPE_ROLE = "ROLE";
    private static final String EXECUTION_MODE_SEQUENTIAL = "SEQUENTIAL";
    private static final String EXECUTION_MODE_PARALLEL = "PARALLEL";
    private static final BigDecimal DEFAULT_PRODUCTION_QUANTITY_FACTOR = new BigDecimal("1.000000");
    private static final String SNAPSHOT_CONFIGS_KEY = "configSnapshots";
    private static final String FLOW_GRAPH_KEY = "flowGraph";
    private static final String BATCH_USE_CONFIGS_KEY = "batchUseConfigs";
    private static final String SCHEDULE_USE_CONFIGS_KEY = "scheduleUseConfigs";
    private static final String BATCH_RECORD_ATTACHMENT_OWNERS_KEY = "batchRecordAttachmentOwners";
    public static final String ROUTE_START_PRODUCTION_LEADERS_KEY = "routeStartProductionLeaders";
    private static final String BATCH_RECORD_ROLE_CATEGORY_CODE = "batch-record";
    private static final String DEVICE_STATUS_ENABLED = "ENABLED";
    private static final int BATCH_RECORD_ATTACHMENT_MIN_USERS = 2;
    private static final int BATCH_RECORD_ATTACHMENT_MAX_USERS = 4;
    private static final Set<String> DEVICE_PARAMETER_NUMERIC_VALUE_TYPES = Set.of(
            MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER,
            MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_DECIMAL);
    private static final Set<String> READABLE_CANDIDATE_STATUSES = Set.of(
            MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT,
            MesProRouteVersionLifecycleServiceImpl.STATUS_PENDING_APPROVAL,
            MesProRouteVersionLifecycleServiceImpl.STATUS_READY_TO_PUBLISH);
    private static final Set<String> READABLE_CLOSED_CANDIDATE_SNAPSHOT_STATUSES = Set.of(
            MesProRouteVersionLifecycleServiceImpl.STATUS_REJECTED,
            MesProRouteVersionLifecycleServiceImpl.STATUS_CANCELLED);
    private static final List<BatchRecordAttachmentDefinition> BATCH_RECORD_ATTACHMENT_DEFINITIONS = List.of(
            new BatchRecordAttachmentDefinition("INCOMING_INSPECTION_REPORT", "来料检报告",
                    "BATCH_ATTACHMENT_INCOMING_INSPECTION_REPORT_UPLOAD_1", "来料检报告上传1", 1),
            new BatchRecordAttachmentDefinition("STERILIZATION_REPORT", "灭菌报告",
                    "BATCH_ATTACHMENT_STERILIZATION_REPORT_UPLOAD_1", "灭菌报告上传1", 2),
            new BatchRecordAttachmentDefinition("FINISHED_PRODUCT_INSPECTION_REPORT", "成品检报告",
                    "BATCH_ATTACHMENT_FINISHED_PRODUCT_INSPECTION_REPORT_UPLOAD_1", "成品检报告上传1", 3),
            new BatchRecordAttachmentDefinition("FINISHED_PRODUCT_INSPECTION_RECORD", "成品检记录",
                    "BATCH_ATTACHMENT_FINISHED_PRODUCT_INSPECTION_RECORD_UPLOAD_1", "成品检记录上传1", 4));

    private record BatchRecordAttachmentDefinition(String code, String name, String defaultRoleCode,
                                                   String defaultRoleName, int sort) {
    }

    private enum RouteVersionBatchBindingReadStrategy {
        SNAPSHOT,
        CURRENT_PROCESS_SETTINGS
    }

    @Resource
    private MesProRouteMapper routeMapper;
    @Resource
    private MesProRouteProcessMapper routeProcessMapper;
    @Resource
    private MesProRouteVersionMapper routeVersionMapper;
    @Resource
    private MesProRouteDeviceIdentitySnapshotService deviceIdentitySnapshots;
    @Resource
    private MesProRouteProcessService routeProcessService;
    @Resource
    private MesProProcessMapper processMapper;
    @Resource
    private MesProcessPoolTeamDeviceMapper teamDeviceMapper;
    @Resource
    private MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    @Resource
    private MesProcessPoolDeviceParameterRuleMapper deviceParameterRuleMapper;
    @Resource
    private MesProRouteFlowConfigMapper routeFlowConfigMapper;
    @Resource
    private MesProRouteFlowProcessConfigMapper routeFlowProcessConfigMapper;
    @Resource
    private MesProRouteFlowProcessBatchRecordMapper routeFlowProcessBatchRecordMapper;
    @Resource
    private MesProBatchRecordReportMapper batchRecordReportMapper;
    @Resource
    private MesMdItemService itemService;
    @Resource
    private FormTemplateVersionMapper formTemplateVersionMapper;
    @Resource
    private MesProEdhrPermissionGateService permissionGateService;
    @Resource
    private MesProRouteCandidateConfigService routeCandidateConfigService;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private RoleApi roleApi;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private RoleService roleService;
    @Resource
    private RoleMapper roleMapper;
    @Resource
    private RoleCategoryMapper roleCategoryMapper;
    @Resource
    private PermissionService permissionService;

    @Override
    public List<MesProRouteFlowProcessConfigRespVO> getRouteFlowProcessConfigList(Long routeId, String useType) {
        return getRouteFlowProcessConfigList(routeId, useType, null);
    }

    @Override
    public List<MesProRouteFlowProcessConfigRespVO> getRouteFlowProcessConfigList(
            Long routeId, String useType, Long routeVersionId) {
        MesProRouteFlowConfigTypeEnum flowConfigType = validateUseType(useType);
        validateRouteExists(routeId);
        if (routeVersionId != null) {
            MesProRouteVersionDO routeVersion = requireReadableRouteVersion(routeVersionId, routeId);
            if (isReadableCandidate(routeVersion)) {
                return getRouteVersionSnapshotFlowProcessConfigList(
                        routeVersion, flowConfigType, resolveCandidateBatchBindingReadStrategy(routeVersion));
            }
            if (isPublishedSnapshotRouteVersion(routeVersion) || isClosedCandidateSnapshotRouteVersion(routeVersion)) {
                return getRouteVersionSnapshotFlowProcessConfigList(
                        routeVersion, flowConfigType, RouteVersionBatchBindingReadStrategy.SNAPSHOT);
            }
        }
        MesProRouteVersionDO activeRouteVersion = routeVersionMapper.selectActiveByRouteId(routeId);
        if (isActiveRouteVersion(activeRouteVersion)) {
            return getRouteVersionSnapshotFlowProcessConfigList(
                    activeRouteVersion, flowConfigType, RouteVersionBatchBindingReadStrategy.SNAPSHOT);
        }
        List<MesProRouteProcessDO> routeProcesses = routeProcessMapper.selectListByRouteId(routeId);
        Map<Long, MesProRouteProcessDO> routeProcessMap =
                convertMap(routeProcesses, MesProRouteProcessDO::getId);
        Map<Long, MesProProcessDO> processMap = convertMap(
                processMapper.selectBatchIds(convertSet(routeProcesses, MesProRouteProcessDO::getProcessId)),
                MesProProcessDO::getId);
        MesProRouteFlowConfigDO flowConfig =
                routeFlowConfigMapper.selectByRouteIdAndUseType(routeId, flowConfigType.getType());
        List<MesProRouteFlowProcessConfigDO> ownedProcessConfigs =
                routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(routeId, flowConfigType.getType()).stream()
                        .filter(config -> MesProRouteFlowContextMatcher.isProcessConfigOwnedBy(
                                flowConfig, config, routeId, flowConfigType.getType()))
                        .toList();
        Map<Long, MesProRouteFlowProcessConfigDO> configBySnapshotRouteProcessId =
                convertMap(ownedProcessConfigs, MesProRouteFlowProcessConfigDO::getRouteProcessId);
        Map<Long, MesProRouteFlowProcessConfigDO> flowProcessConfigMap = new LinkedHashMap<>();
        for (MesProRouteFlowProcessConfigDO config : ownedProcessConfigs) {
            Long currentRouteProcessId = routeProcessMap.containsKey(config.getRouteProcessId())
                    ? config.getRouteProcessId()
                    : routeProcessService.resolveCurrentRouteProcess(
                            config.getRouteProcessId(), routeId, null).getId();
            flowProcessConfigMap.putIfAbsent(currentRouteProcessId, config);
        }
        Boolean routeConfigEnabled = Boolean.TRUE;
        List<MesProRouteFlowProcessBatchRecordDO> batchRecords =
                flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                        ? routeFlowProcessBatchRecordMapper.selectListByRouteIdAndUseType(routeId, flowConfigType.getType())
                        : Collections.emptyList();
        batchRecords = batchRecords.stream()
                .filter(record -> isOwnedByProcessConfig(
                        record, configBySnapshotRouteProcessId.get(record.getRouteProcessId()),
                        routeId, flowConfigType.getType()))
                .toList();
        Map<Long, List<MesProRouteFlowProcessBatchRecordDO>> batchRecordMap = batchRecords.stream()
                .collect(Collectors.groupingBy(record -> routeProcessMap.containsKey(record.getRouteProcessId())
                                ? record.getRouteProcessId()
                                : routeProcessService.resolveCurrentRouteProcess(
                                        record.getRouteProcessId(), routeId, null).getId(),
                        LinkedHashMap::new, Collectors.toList()));
        Map<String, MesProBatchRecordReportDO> reportMap = loadReportMap(batchRecords.stream()
                .map(MesProRouteFlowProcessBatchRecordDO::getBatchRecordReportId)
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        List<MesProRouteFlowProcessConfigRespVO> result = new ArrayList<>(routeProcesses.size());
        for (MesProRouteProcessDO routeProcess : routeProcesses) {
            MesProRouteFlowProcessConfigRespVO vo = new MesProRouteFlowProcessConfigRespVO();
            vo.setRouteProcessId(routeProcess.getId());
            vo.setSort(routeProcess.getSort());
            vo.setUseType(flowConfigType.getType());
            vo.setRouteConfigEnabled(routeConfigEnabled);
            vo.setBaseBatchRecordReportId(routeProcess.getBatchRecordReportId());
            MesProProcessDO process = processMap.get(routeProcess.getProcessId());
            if (process != null) {
                vo.setProcessCode(process.getCode());
                vo.setProcessName(process.getName());
            }
            MesProRouteFlowProcessConfigDO config = flowProcessConfigMap.get(routeProcess.getId());
            if (config == null) {
                vo.setEnabled(Boolean.TRUE);
                vo.setExecutionMode(null);
                vo.setProductionQuantityFactor(DEFAULT_PRODUCTION_QUANTITY_FACTOR);
                vo.setInputMaterialIds(Collections.emptyList());
                vo.setOutputMaterialIds(Collections.emptyList());
                vo.setOutputMaterialQuantityFactors(Collections.emptyMap());
                vo.setBatchRecordReports(Collections.emptyList());
                vo.setFormBindings(Collections.emptyList());
                result.add(vo);
                continue;
            }
            vo.setEnabled(Boolean.TRUE);
            vo.setExecutionMode(null);
            vo.setProductionQuantityFactor(resolveProductionQuantityFactor(
                    config.getRouteProcessId(), config.getProductionQuantityFactor()));
            vo.setInputMaterialIds(Collections.emptyList());
            vo.setOutputMaterialIds(Collections.emptyList());
            vo.setOutputMaterialQuantityFactors(Collections.emptyMap());
            vo.setBatchRecordReports(toBatchRecordRespList(
                    batchRecordMap.getOrDefault(routeProcess.getId(), Collections.emptyList()), reportMap));
            vo.setFormBindings(toFormBindingRespList(
                    batchRecordMap.getOrDefault(routeProcess.getId(), Collections.emptyList())));
            vo.setRemark(config.getRemark());
            result.add(vo);
        }
        return result;
    }

    private List<MesProRouteFlowProcessConfigRespVO> getRouteVersionSnapshotFlowProcessConfigList(
            MesProRouteVersionDO routeVersion,
            MesProRouteFlowConfigTypeEnum flowConfigType,
            RouteVersionBatchBindingReadStrategy batchBindingReadStrategy) {
        JSONObject configSnapshots = resolveCandidateConfigSnapshots(routeVersion);
        List<MesProRouteProcessDO> snapshotRouteProcesses = parseCandidateRouteProcessesFromConfigSnapshots(
                routeVersion, configSnapshots);
        Map<Long, MesProProcessDO> snapshotProcessMap = loadProcessMap(snapshotRouteProcesses);
        List<MesProRouteProcessDO> routeProcesses = resolveRouteProcessesForSnapshotRead(
                routeVersion, snapshotRouteProcesses);
        Map<Long, MesProProcessDO> processMap = routeProcesses == snapshotRouteProcesses
                ? snapshotProcessMap
                : loadProcessMap(routeProcesses);
        Map<Long, MesProRouteFlowProcessConfigSaveReqVO> configMap = parseCandidateUseConfigMap(
                routeVersion,
                configSnapshots.get(flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                        ? BATCH_USE_CONFIGS_KEY : SCHEDULE_USE_CONFIGS_KEY));
        boolean readCurrentBatchBindings = batchBindingReadStrategy
                == RouteVersionBatchBindingReadStrategy.CURRENT_PROCESS_SETTINGS;
        if (!readCurrentBatchBindings) {
            configMap = projectCandidateUseConfigMapToRouteProcesses(
                    routeVersion, configMap, snapshotRouteProcesses, snapshotProcessMap, routeProcesses, processMap);
        }
        List<MesProRouteFlowProcessBatchRecordDO> dynamicBatchRecords =
                readCurrentBatchBindings && flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                        ? selectCurrentOwnedBatchRecords(routeVersion.getRouteId(), flowConfigType)
                        : Collections.emptyList();
        Map<Long, List<MesProRouteFlowProcessBatchRecordDO>> dynamicBatchRecordMap =
                readCurrentBatchBindings && flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                        ? groupCurrentBatchRecordsBySnapshotRouteProcessId(
                                routeVersion, routeProcesses, processMap, dynamicBatchRecords)
                        : Collections.emptyMap();
        Map<String, MesProBatchRecordReportDO> reportMap = loadReportMap(
                collectReadableBatchReportIds(flowConfigType, configMap, dynamicBatchRecords));
        boolean replacementEnabled = flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                && InputReplacements.enabled(configSnapshots);
        List<MesProRouteFlowProcessConfigRespVO> result = new ArrayList<>(routeProcesses.size());
        for (MesProRouteProcessDO routeProcess : routeProcesses) {
            MesProProcessDO process = processMap.get(routeProcess.getProcessId());
            if (process == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
            }
            MesProRouteFlowProcessConfigSaveReqVO config = configMap.get(routeProcess.getId());
            MesProRouteFlowProcessConfigRespVO vo = new MesProRouteFlowProcessConfigRespVO();
            vo.setRouteProcessId(routeProcess.getId());
            vo.setSort(routeProcess.getSort());
            vo.setProcessCode(process.getCode());
            vo.setProcessName(process.getName());
            vo.setUseType(flowConfigType.getType());
            vo.setRouteConfigEnabled(Boolean.TRUE);
            vo.setBaseBatchRecordReportId(routeProcess.getBatchRecordReportId());
            vo.setEnabled(Boolean.TRUE);
            vo.setExecutionMode(null);
            vo.setProductionQuantityFactor(config == null
                    ? DEFAULT_PRODUCTION_QUANTITY_FACTOR
                    : resolveProductionQuantityFactor(routeProcess.getId(), config.getProductionQuantityFactor()));
            vo.setInputMaterialIds(config == null
                    ? Collections.emptyList()
                    : normalizeRouteProcessMaterialIds(config.getInputMaterialIds()));
            vo.setOutputMaterialIds(config == null
                    ? Collections.emptyList()
                    : normalizeRouteProcessMaterialIds(config.getOutputMaterialIds()));
            vo.setOutputMaterialQuantityFactors(config == null
                    ? Collections.emptyMap() : config.getOutputMaterialQuantityFactors());
            vo.setInputBalanceClasses(InputBalanceClasses.resolve(vo.getInputMaterialIds(),
                    config == null ? null : config.getInputBalanceClasses()));
            vo.setInputReplacementEnabled(replacementEnabled);
            vo.setInputReplacements(config == null ? null : config.getInputReplacements());
            vo.setInputMaterialGroups(config == null ? null : config.getInputMaterialGroups());
            vo.setOutputMaterialGroups(config == null ? null : config.getOutputMaterialGroups());
            vo.setOutputCompletionMode(config == null ? MesOutputCompletionRule.ALL
                    : MesOutputCompletionRule.mode(config.getOutputCompletionMode(), vo.getOutputMaterialIds().size()));
            if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                    && readCurrentBatchBindings
                    && !shouldReadCandidateBatchBindingSnapshot(routeVersion, config)) {
                List<MesProRouteFlowProcessBatchRecordDO> records = dynamicBatchRecordMap.getOrDefault(
                        routeProcess.getId(), Collections.emptyList());
                vo.setBatchRecordReports(toBatchRecordRespList(records, reportMap));
                vo.setFormBindings(toFormBindingRespList(records));
            } else {
                vo.setBatchRecordReports(flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH && config != null
                        ? toCandidateBatchRecordRespList(config, reportMap)
                        : Collections.emptyList());
                vo.setFormBindings(flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH && config != null
                        ? toCandidateFormBindingRespList(config)
                        : Collections.emptyList());
            }
            vo.setRemark(config == null ? null : config.getRemark());
            result.add(vo);
        }
        return result;
    }

    private List<MesProRouteProcessDO> resolveRouteProcessesForSnapshotRead(
            MesProRouteVersionDO routeVersion,
            List<MesProRouteProcessDO> snapshotRouteProcesses) {
        if (isActiveRouteVersion(routeVersion)) {
            List<MesProRouteProcessDO> currentRouteProcesses = routeProcessMapper.selectListByRouteId(routeVersion.getRouteId());
            if (CollUtil.isEmpty(currentRouteProcesses) && CollUtil.isNotEmpty(snapshotRouteProcesses)) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
            }
            return currentRouteProcesses;
        }
        return snapshotRouteProcesses;
    }

    private Map<Long, MesProRouteFlowProcessConfigSaveReqVO> projectCandidateUseConfigMapToRouteProcesses(
            MesProRouteVersionDO routeVersion,
            Map<Long, MesProRouteFlowProcessConfigSaveReqVO> configMap,
            List<MesProRouteProcessDO> snapshotRouteProcesses,
            Map<Long, MesProProcessDO> snapshotProcessMap,
            List<MesProRouteProcessDO> targetRouteProcesses,
            Map<Long, MesProProcessDO> targetProcessMap) {
        if (configMap.isEmpty()) {
            return configMap;
        }
        Map<Long, MesProRouteProcessDO> targetRouteProcessById =
                convertMap(targetRouteProcesses, MesProRouteProcessDO::getId);
        Map<String, MesProRouteProcessDO> targetRouteProcessByIdentity = buildRouteProcessByIdentity(
                routeVersion.getRouteId(), targetRouteProcesses, targetProcessMap);
        Map<Long, MesProRouteProcessDO> snapshotRouteProcessById =
                convertMap(snapshotRouteProcesses, MesProRouteProcessDO::getId);
        Map<Long, MesProRouteFlowProcessConfigSaveReqVO> result = new LinkedHashMap<>();
        Map<Long, List<Long>> sourceRouteProcessIdsByTargetId = new LinkedHashMap<>();
        for (Map.Entry<Long, MesProRouteFlowProcessConfigSaveReqVO> entry : configMap.entrySet()) {
            Long configRouteProcessId = entry.getKey();
            MesProRouteProcessDO sourceRouteProcess = resolveCandidateUseConfigRouteProcess(
                    routeVersion, configRouteProcessId, targetRouteProcessById, snapshotRouteProcessById);
            MesProProcessDO sourceProcess = targetProcessMap.get(sourceRouteProcess.getProcessId());
            if (sourceProcess == null) {
                sourceProcess = snapshotProcessMap.get(sourceRouteProcess.getProcessId());
            }
            if (sourceProcess == null) {
                sourceProcess = processMapper.selectById(sourceRouteProcess.getProcessId());
            }
            String processIdentity = requireProcessIdentity(routeVersion.getRouteId(), sourceRouteProcess, sourceProcess);
            MesProRouteProcessDO targetRouteProcess = targetRouteProcessByIdentity.get(processIdentity);
            if (targetRouteProcess == null) {
                throw exception(PRO_ROUTE_PROCESS_IDENTITY_NOT_FOUND,
                        routeVersion.getRouteId(), sourceRouteProcess.getProcessId(), sourceRouteProcess.getId(),
                        processIdentity);
            }
            List<Long> sourceRouteProcessIds = sourceRouteProcessIdsByTargetId.computeIfAbsent(
                    targetRouteProcess.getId(), key -> new ArrayList<>());
            sourceRouteProcessIds.add(configRouteProcessId);
            if (sourceRouteProcessIds.size() > 1) {
                throw exception(PRO_ROUTE_PROCESS_IDENTITY_AMBIGUOUS,
                        routeVersion.getRouteId(), targetRouteProcess.getProcessId(), processIdentity,
                        sourceRouteProcessIds);
            }
            result.put(targetRouteProcess.getId(), copyCandidateUseConfig(entry.getValue(), targetRouteProcess.getId()));
        }
        return result;
    }

    private MesProRouteProcessDO resolveCandidateUseConfigRouteProcess(
            MesProRouteVersionDO routeVersion,
            Long routeProcessId,
            Map<Long, MesProRouteProcessDO> targetRouteProcessById,
            Map<Long, MesProRouteProcessDO> snapshotRouteProcessById) {
        MesProRouteProcessDO routeProcess = targetRouteProcessById.get(routeProcessId);
        if (routeProcess != null) {
            return routeProcess;
        }
        routeProcess = snapshotRouteProcessById.get(routeProcessId);
        if (routeProcess != null) {
            return routeProcess;
        }
        routeProcess = routeProcessMapper.selectById(routeProcessId);
        if (routeProcess == null || !Objects.equals(routeVersion.getRouteId(), routeProcess.getRouteId())) {
            throw exception(PRO_ROUTE_PROCESS_IDENTITY_NOT_FOUND,
                    routeVersion.getRouteId(), null, routeProcessId, null);
        }
        return routeProcess;
    }

    private MesProRouteFlowProcessConfigSaveReqVO copyCandidateUseConfig(
            MesProRouteFlowProcessConfigSaveReqVO source,
            Long routeProcessId) {
        MesProRouteFlowProcessConfigSaveReqVO copy = new MesProRouteFlowProcessConfigSaveReqVO();
        copy.setRouteProcessId(routeProcessId);
        copy.setEnabled(source.getEnabled());
        copy.setExecutionMode(source.getExecutionMode());
        copy.setProductionQuantityFactor(source.getProductionQuantityFactor());
        copy.setInputMaterialIds(source.getInputMaterialIds());
        copy.setInputBalanceClasses(source.getInputBalanceClasses());
        copy.setOutputMaterialIds(source.getOutputMaterialIds());
        copy.setInputReplacements(source.getInputReplacements());
        copy.setInputMaterialGroups(source.getInputMaterialGroups());
        copy.setOutputMaterialGroups(source.getOutputMaterialGroups());
        copy.setOutputCompletionMode(source.getOutputCompletionMode());
        copy.setOutputMaterialQuantityFactors(source.getOutputMaterialQuantityFactors());
        copy.setBatchRecordReports(source.getBatchRecordReports());
        copy.setFormBindings(source.getFormBindings());
        copy.setBatchRecordBindingSnapshotExplicit(source.getBatchRecordBindingSnapshotExplicit());
        copy.setRemark(source.getRemark());
        return copy;
    }

    private boolean shouldReadCandidateBatchBindingSnapshot(
            MesProRouteVersionDO routeVersion,
            MesProRouteFlowProcessConfigSaveReqVO config) {
        return routeVersion != null
                && MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT.equals(routeVersion.getLifecycleStatus())
                && config != null
                && Boolean.TRUE.equals(config.getBatchRecordBindingSnapshotExplicit());
    }

    private Map<Long, MesProProcessDO> loadProcessMap(List<MesProRouteProcessDO> routeProcesses) {
        return convertMap(
                processMapper.selectBatchIds(convertSet(routeProcesses, MesProRouteProcessDO::getProcessId)),
                MesProProcessDO::getId);
    }

    private RouteVersionBatchBindingReadStrategy resolveCandidateBatchBindingReadStrategy(
            MesProRouteVersionDO routeVersion) {
        if (isReadableCandidate(routeVersion)) {
            return RouteVersionBatchBindingReadStrategy.CURRENT_PROCESS_SETTINGS;
        }
        return RouteVersionBatchBindingReadStrategy.SNAPSHOT;
    }

    private List<MesProRouteFlowProcessBatchRecordDO> selectCurrentOwnedBatchRecords(
            Long routeId,
            MesProRouteFlowConfigTypeEnum flowConfigType) {
        if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH) {
            return Collections.emptyList();
        }
        MesProRouteFlowConfigDO flowConfig =
                routeFlowConfigMapper.selectByRouteIdAndUseType(routeId, flowConfigType.getType());
        Map<Long, MesProRouteFlowProcessConfigDO> configByRouteProcessId =
                routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(routeId, flowConfigType.getType()).stream()
                        .filter(config -> MesProRouteFlowContextMatcher.isProcessConfigOwnedBy(
                                flowConfig, config, routeId, flowConfigType.getType()))
                        .collect(Collectors.toMap(MesProRouteFlowProcessConfigDO::getRouteProcessId,
                                config -> config, (left, right) -> left, LinkedHashMap::new));
        return routeFlowProcessBatchRecordMapper.selectListByRouteIdAndUseType(routeId, flowConfigType.getType()).stream()
                .filter(record -> isOwnedByProcessConfig(record, configByRouteProcessId.get(record.getRouteProcessId()),
                        routeId, flowConfigType.getType()))
                .toList();
    }

    private Map<Long, List<MesProRouteFlowProcessBatchRecordDO>> groupCurrentBatchRecordsBySnapshotRouteProcessId(
            MesProRouteVersionDO routeVersion,
            List<MesProRouteProcessDO> snapshotRouteProcesses,
            Map<Long, MesProProcessDO> snapshotProcessMap,
            List<MesProRouteFlowProcessBatchRecordDO> currentBatchRecords) {
        if (CollUtil.isEmpty(currentBatchRecords)) {
            return Collections.emptyMap();
        }
        Map<Long, Long> currentToSnapshotRouteProcessIdMap =
                buildCurrentToSnapshotRouteProcessIdMap(routeVersion, snapshotRouteProcesses, snapshotProcessMap);
        Map<Long, List<MesProRouteFlowProcessBatchRecordDO>> result = new LinkedHashMap<>();
        for (MesProRouteFlowProcessBatchRecordDO record : currentBatchRecords) {
            Long snapshotRouteProcessId = currentToSnapshotRouteProcessIdMap.get(record.getRouteProcessId());
            if (snapshotRouteProcessId == null) {
                continue;
            }
            result.computeIfAbsent(snapshotRouteProcessId, key -> new ArrayList<>()).add(record);
        }
        return result;
    }

    private Map<Long, Long> buildCurrentToSnapshotRouteProcessIdMap(
            MesProRouteVersionDO routeVersion,
            List<MesProRouteProcessDO> snapshotRouteProcesses,
            Map<Long, MesProProcessDO> snapshotProcessMap) {
        Map<Long, Long> routeProcessIdMap = new LinkedHashMap<>();
        Map<String, MesProRouteProcessDO> snapshotRouteProcessByIdentity = buildRouteProcessByIdentity(
                routeVersion.getRouteId(), snapshotRouteProcesses, snapshotProcessMap);
        for (MesProRouteProcessDO snapshotRouteProcess : snapshotRouteProcesses) {
            routeProcessIdMap.put(snapshotRouteProcess.getId(), snapshotRouteProcess.getId());
        }

        List<MesProRouteProcessDO> currentRouteProcesses = routeProcessMapper.selectListByRouteId(routeVersion.getRouteId());
        Map<Long, MesProProcessDO> currentProcessMap = loadProcessMap(currentRouteProcesses);
        Map<String, List<MesProRouteProcessDO>> currentRouteProcessesByIdentity = new LinkedHashMap<>();
        for (MesProRouteProcessDO currentRouteProcess : currentRouteProcesses) {
            String processIdentity = requireProcessIdentity(
                    routeVersion.getRouteId(), currentRouteProcess, currentProcessMap.get(currentRouteProcess.getProcessId()));
            currentRouteProcessesByIdentity
                    .computeIfAbsent(processIdentity, key -> new ArrayList<>())
                    .add(currentRouteProcess);
        }

        for (Map.Entry<String, MesProRouteProcessDO> entry : snapshotRouteProcessByIdentity.entrySet()) {
            List<MesProRouteProcessDO> currentMatches = currentRouteProcessesByIdentity.get(entry.getKey());
            if (CollUtil.isEmpty(currentMatches)) {
                continue;
            }
            if (currentMatches.size() > 1) {
                throw exception(PRO_ROUTE_PROCESS_IDENTITY_AMBIGUOUS,
                        routeVersion.getRouteId(), entry.getValue().getProcessId(), entry.getKey(),
                        currentMatches.stream().map(MesProRouteProcessDO::getId).toList());
            }
            routeProcessIdMap.put(currentMatches.get(0).getId(), entry.getValue().getId());
        }
        return routeProcessIdMap;
    }

    private Map<String, MesProRouteProcessDO> buildRouteProcessByIdentity(
            Long routeId,
            List<MesProRouteProcessDO> routeProcesses,
            Map<Long, MesProProcessDO> processMap) {
        Map<String, MesProRouteProcessDO> routeProcessByIdentity = new LinkedHashMap<>();
        for (MesProRouteProcessDO routeProcess : routeProcesses) {
            String processIdentity = requireProcessIdentity(
                    routeId, routeProcess, processMap.get(routeProcess.getProcessId()));
            MesProRouteProcessDO existing = routeProcessByIdentity.putIfAbsent(processIdentity, routeProcess);
            if (existing != null) {
                throw exception(PRO_ROUTE_PROCESS_IDENTITY_AMBIGUOUS,
                        routeId, routeProcess.getProcessId(), processIdentity,
                        List.of(existing.getId(), routeProcess.getId()));
            }
        }
        return routeProcessByIdentity;
    }

    private String requireProcessIdentity(Long routeId, MesProRouteProcessDO routeProcess, MesProProcessDO process) {
        String processCode = process == null ? null : StrUtil.trim(process.getCode());
        if (StrUtil.isBlank(processCode)) {
            throw exception(PRO_ROUTE_PROCESS_IDENTITY_NOT_FOUND,
                    routeId,
                    routeProcess == null ? null : routeProcess.getProcessId(),
                    routeProcess == null ? null : routeProcess.getId(),
                    processCode);
        }
        return processCode;
    }

    private JSONObject resolveCandidateConfigSnapshots(MesProRouteVersionDO routeVersion) {
        if (routeVersion == null || StrUtil.isBlank(routeVersion.getRouteSnapshotJson())) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion == null ? null : routeVersion.getId());
        }
        JSONObject snapshot;
        try {
            snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        } catch (RuntimeException ex) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        JSONObject configSnapshots = snapshot == null ? null : snapshot.getJSONObject(SNAPSHOT_CONFIGS_KEY);
        if (configSnapshots == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        return configSnapshots;
    }

    private List<MesProRouteProcessDO> parseCandidateRouteProcessesFromConfigSnapshots(MesProRouteVersionDO routeVersion,
                                                                    JSONObject configSnapshots) {
        JSONObject flowGraph = configSnapshots.getJSONObject(FLOW_GRAPH_KEY);
        if (flowGraph == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        return parseCandidateRouteProcesses(routeVersion, flowGraph);
    }

    private List<MesProRouteProcessDO> parseCandidateRouteProcesses(MesProRouteVersionDO routeVersion,
                                                                    JSONObject flowGraph) {
        JSONArray nodes = flowGraph.getJSONArray("nodes");
        if (nodes == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        List<MesProRouteProcessDO> routeProcesses = new ArrayList<>();
        for (Object value : nodes) {
            JSONObject node = toCandidateJsonObject(routeVersion, value);
            Long routeProcessId = node.getLong("routeProcessId");
            if (routeProcessId == null) {
                routeProcessId = node.getLong("clientRouteProcessId");
            }
            Long processId = node.getLong("processId");
            Integer sort = node.getInteger("sort");
            if (routeProcessId == null || processId == null || sort == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
            }
            routeProcesses.add(MesProRouteProcessDO.builder()
                    .id(routeProcessId)
                    .routeId(routeVersion.getRouteId())
                    .processId(processId)
                    .workstationId(node.getLong("routeProcessWorkstationId"))
                    .sort(sort)
                    .keyFlag(Boolean.TRUE.equals(node.getBoolean("keyFlag")))
                    .checkFlag(Boolean.TRUE.equals(node.getBoolean("checkFlag")))
                    .batchRecordReportId(StrUtil.blankToDefault(node.getString("batchRecordReportId"), null))
                    .build());
        }
        routeProcesses.sort(Comparator.comparing(
                MesProRouteProcessDO::getSort, Comparator.nullsLast(Integer::compareTo)));
        return routeProcesses;
    }

    private Map<Long, MesProRouteFlowProcessConfigSaveReqVO> parseCandidateUseConfigMap(
            MesProRouteVersionDO routeVersion,
            Object snapshot) {
        if (snapshot == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        Map<Long, MesProRouteFlowProcessConfigSaveReqVO> result = new LinkedHashMap<>();
        for (JSONObject config : candidateUseRows(routeVersion, snapshot)) {
            addCandidateUseConfig(routeVersion, result, config);
        }
        return result;
    }

    private List<JSONObject> candidateUseRows(MesProRouteVersionDO routeVersion, Object snapshot) {
        List<JSONObject> result = new ArrayList<>();
        if (snapshot instanceof JSONObject configsByRouteProcessId) {
            for (Map.Entry<String, Object> entry : configsByRouteProcessId.entrySet()) {
                JSONObject config = toCandidateJsonObject(routeVersion, entry.getValue());
                if (config.getLong("routeProcessId") == null) {
                    config.put("routeProcessId", parseCandidateRouteProcessIdKey(routeVersion, entry.getKey()));
                }
                result.add(config);
            }
            return result;
        }
        if (snapshot instanceof JSONArray configs) {
            for (Object value : configs) {
                result.add(toCandidateJsonObject(routeVersion, value));
            }
            return result;
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
    }

    private void addCandidateUseConfig(MesProRouteVersionDO routeVersion,
                                       Map<Long, MesProRouteFlowProcessConfigSaveReqVO> result,
                                       JSONObject config) {
        Long routeProcessId = config.getLong("routeProcessId");
        if (routeProcessId == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        MesProRouteFlowProcessConfigSaveReqVO reqVO = new MesProRouteFlowProcessConfigSaveReqVO();
        reqVO.setRouteProcessId(routeProcessId);
        reqVO.setEnabled(config.getBoolean("enabled"));
        reqVO.setExecutionMode(config.getString("executionMode"));
        reqVO.setProductionQuantityFactor(config.getBigDecimal("productionQuantityFactor"));
        reqVO.setInputMaterialIds(parseCandidateSourceIds(config.get("inputMaterialIds")));
        reqVO.setOutputMaterialIds(parseCandidateSourceIds(config.get("outputMaterialIds")));
        MesRouteMaterialGroups.validateRoute(config);
        reqVO.setInputBalanceClasses(InputBalanceClasses.read(config, reqVO.getInputMaterialIds()));
        if (config.containsKey(InputReplacements.KEY)) reqVO.setInputReplacements(InputReplacements.read(config));
        reqVO.setInputMaterialGroups(MesRouteMaterialGroups.read(config, MesRouteMaterialGroups.INPUT));
        reqVO.setOutputMaterialGroups(MesRouteMaterialGroups.read(config, MesRouteMaterialGroups.OUTPUT));
        reqVO.setOutputCompletionMode(MesOutputCompletionRule.mode(config));
        reqVO.setOutputMaterialQuantityFactors(normalizeOutputMaterialQuantityFactors(reqVO.getOutputMaterialIds(),
                parseOutputMaterialQuantityFactors(config.get("outputMaterialQuantityFactors"))));
        reqVO.setBatchRecordReports(parseCandidateBatchRecordReports(config));
        reqVO.setFormBindings(parseCandidateFormBindings(config));
        reqVO.setBatchRecordBindingSnapshotExplicit(config.getBoolean("batchRecordBindingSnapshotExplicit"));
        reqVO.setRemark(config.getString("remark"));
        result.put(routeProcessId, reqVO);
    }

    private List<MesProRouteFlowFormBindingSaveReqVO> parseCandidateFormBindings(JSONObject config) {
        JSONArray bindings = config.getJSONArray("formBindings");
        if (bindings == null || bindings.isEmpty()) {
            return Collections.emptyList();
        }
        List<MesProRouteFlowFormBindingSaveReqVO> result = new ArrayList<>();
        for (int index = 0; index < bindings.size(); index++) {
            JSONObject binding = toCandidateJsonObject(null, bindings.get(index));
            Long templateId = binding.getLong("formTemplateId");
            if (templateId == null) {
                templateId = binding.getLong("templateId");
            }
            if (templateId == null) {
                continue;
            }
            result.add(toCandidateFormBindingSaveReqVO(binding, index + 1));
        }
        return result;
    }

    private MesProRouteFlowFormBindingSaveReqVO toCandidateFormBindingSaveReqVO(JSONObject binding, int defaultSort) {
        Integer reportSort = binding.getInteger("reportSort");
        Long templateId = binding.getLong("formTemplateId");
        if (templateId == null) {
            templateId = binding.getLong("templateId");
        }
        return new MesProRouteFlowFormBindingSaveReqVO()
                .setFormBindingKey(binding.getString("formBindingKey"))
                .setGlobalSyncKey(binding.getString("globalSyncKey"))
                .setFormTemplateId(templateId)
                .setFormTemplateName(StrUtil.blankToDefault(binding.getString("formTemplateName"),
                        binding.getString("formTemplateNameSnapshot")))
                .setFormSlotType(binding.getString("formSlotType"))
                .setLastPublishedTemplateVersionId(binding.getLong("lastPublishedTemplateVersionId"))
                .setLastPublishedTemplateVersionNo(binding.getString("lastPublishedTemplateVersionNo"))
                .setInstanceScope(binding.getString("instanceScope"))
                .setSharedFormKey(binding.getString("sharedFormKey"))
                .setFillableScopeJson(binding.getString("fillableScopeJson"))
                .setRecordCategory(binding.getString("recordCategory"))
                .setValidationProfile(binding.getString("validationProfile"))
                .setRecordbookEnabled(binding.getBoolean("recordbookEnabled"))
                .setPermissionScopeId(binding.getLong("permissionScopeId"))
                .setRecordCategorySnapshotHash(binding.getString("recordCategorySnapshotHash"))
                .setRequiredPolicy(binding.getString("requiredPolicy"))
                .setRequiredConditionJson(binding.getString("requiredConditionJson"))
                .setOwnerRoleKey(binding.getString("ownerRoleKey"))
                .setArchiveVisibility(binding.getString("archiveVisibility"))
                .setSlotConfigSnapshotHash(binding.getString("slotConfigSnapshotHash"))
                .setCandidateSourceType(binding.getString("candidateSourceType"))
                .setCandidateSourceIds(parseCandidateSourceIds(binding.get("candidateSourceIds")))
                .setCandidateSourceNames(parseCandidateSourceNames(binding.get("candidateSourceNames")))
                .setReportSort(reportSort == null ? defaultSort : reportSort)
                .setRemark(binding.getString("remark"));
    }

    private List<MesProRouteFlowFormBindingRespVO> toCandidateFormBindingRespList(
            MesProRouteFlowProcessConfigSaveReqVO config) {
        return normalizeFormBindings(config).stream()
                .map(binding -> {
                    MesProRouteFlowFormBindingRespVO vo = new MesProRouteFlowFormBindingRespVO();
                    vo.setFormBindingKey(StrUtil.trim(binding.getFormBindingKey()));
                    vo.setGlobalSyncKey(binding.getGlobalSyncKey());
                    vo.setFormTemplateId(binding.getFormTemplateId());
                    vo.setFormTemplateName(StrUtil.trim(binding.getFormTemplateName()));
                    String formSlotType = resolveConfiguredFormSlotType(binding);
                    vo.setFormSlotType(formSlotType);
                    vo.setLastPublishedTemplateVersionId(binding.getLastPublishedTemplateVersionId());
                    vo.setLastPublishedTemplateVersionNo(binding.getLastPublishedTemplateVersionNo());
                    vo.setInstanceScope(resolveInstanceScope(binding.getInstanceScope()));
                    vo.setSharedFormKey(StrUtil.blankToDefault(StrUtil.trim(binding.getSharedFormKey()), null));
                    vo.setFillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(binding.getFillableScopeJson()), null));
                    vo.setRecordCategory(resolveRecordCategory(binding.getRecordCategory(), formSlotType));
                    vo.setValidationProfile(resolveValidationProfile(vo.getRecordCategory(), binding.getValidationProfile()));
                    vo.setRecordbookEnabled(resolveRecordbookEnabled(binding.getRecordbookEnabled(), vo.getRecordCategory()));
                    vo.setPermissionScopeId(binding.getPermissionScopeId());
                    vo.setRecordCategorySnapshotHash(binding.getRecordCategorySnapshotHash());
                    vo.setRequiredPolicy(resolveRequiredPolicy(binding.getRequiredPolicy()));
                    vo.setRequiredConditionJson(binding.getRequiredConditionJson());
                    vo.setOwnerRoleKey(resolveOwnerRoleKey(binding.getOwnerRoleKey(), formSlotType));
                    vo.setArchiveVisibility(resolveArchiveVisibility(binding.getArchiveVisibility()));
                    vo.setSlotConfigSnapshotHash(binding.getSlotConfigSnapshotHash());
                    vo.setCandidateSourceType(normalizeCandidateSourceTypeOptional(binding.getCandidateSourceType()));
                    vo.setCandidateSourceIds(normalizeCandidateSourceIds(binding));
                    vo.setCandidateSourceNames(normalizeCandidateSourceNames(binding.getCandidateSourceNames()));
                    vo.setReportSort(binding.getReportSort());
                    vo.setRemark(binding.getRemark());
                    return vo;
                })
                .toList();
    }

    private List<MesProRouteFlowBatchRecordSaveReqVO> parseCandidateBatchRecordReports(JSONObject config) {
        JSONArray reports = config.getJSONArray("batchRecordReports");
        if (reports == null) {
            String reportId = StrUtil.blankToDefault(config.getString("batchRecordReportId"),
                    config.getString("reportId"));
            if (StrUtil.isBlank(reportId)) {
                return Collections.emptyList();
            }
            return List.of(toCandidateBatchRecordSaveReqVO(config, 1));
        }
        List<MesProRouteFlowBatchRecordSaveReqVO> result = new ArrayList<>();
        for (int index = 0; index < reports.size(); index++) {
            JSONObject report = toCandidateJsonObject(null, reports.get(index));
            String reportId = StrUtil.blankToDefault(report.getString("batchRecordReportId"),
                    report.getString("reportId"));
            if (StrUtil.isBlank(reportId)) {
                continue;
            }
            result.add(toCandidateBatchRecordSaveReqVO(report, index + 1));
        }
        return result;
    }

    private MesProRouteFlowBatchRecordSaveReqVO toCandidateBatchRecordSaveReqVO(JSONObject report, int defaultSort) {
        String reportId = StrUtil.blankToDefault(report.getString("batchRecordReportId"), report.getString("reportId"));
        Integer reportSort = report.getInteger("reportSort");
        return new MesProRouteFlowBatchRecordSaveReqVO()
                .setBatchRecordReportId(reportId)
                .setFormSlotType(report.getString("formSlotType"))
                .setInstanceScope(report.getString("instanceScope"))
                .setSharedFormKey(report.getString("sharedFormKey"))
                .setFillableScopeJson(report.getString("fillableScopeJson"))
                .setRecordCategory(report.getString("recordCategory"))
                .setValidationProfile(report.getString("validationProfile"))
                .setRecordbookEnabled(report.getBoolean("recordbookEnabled"))
                .setRequiredPolicy(report.getString("requiredPolicy"))
                .setRequiredConditionJson(report.getString("requiredConditionJson"))
                .setOwnerRoleKey(report.getString("ownerRoleKey"))
                .setArchiveVisibility(report.getString("archiveVisibility"))
                .setPermissionScopeId(report.getLong("permissionScopeId"))
                .setReportSort(reportSort == null ? defaultSort : reportSort)
                .setRemark(report.getString("remark"));
    }

    private Set<String> collectCandidateBatchReportIds(
            MesProRouteFlowConfigTypeEnum flowConfigType,
            Map<Long, MesProRouteFlowProcessConfigSaveReqVO> configMap) {
        if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH) {
            return Collections.emptySet();
        }
        Set<String> reportIds = new LinkedHashSet<>();
        configMap.values().stream()
                .flatMap(config -> normalizeBatchRecordReports(config).stream())
                .map(MesProRouteFlowBatchRecordSaveReqVO::getBatchRecordReportId)
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .forEach(reportIds::add);
        return reportIds;
    }

    private Set<String> collectBatchReportIds(List<MesProRouteFlowProcessBatchRecordDO> records) {
        if (CollUtil.isEmpty(records)) {
            return Collections.emptySet();
        }
        return records.stream()
                .map(MesProRouteFlowProcessBatchRecordDO::getBatchRecordReportId)
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<String> collectReadableBatchReportIds(
            MesProRouteFlowConfigTypeEnum flowConfigType,
            Map<Long, MesProRouteFlowProcessConfigSaveReqVO> configMap,
            List<MesProRouteFlowProcessBatchRecordDO> currentBatchRecords) {
        Set<String> reportIds = new LinkedHashSet<>(collectBatchReportIds(currentBatchRecords));
        reportIds.addAll(collectCandidateBatchReportIds(flowConfigType, configMap));
        return reportIds;
    }

    private List<MesProRouteFlowBatchRecordRespVO> toCandidateBatchRecordRespList(
            MesProRouteFlowProcessConfigSaveReqVO config,
            Map<String, MesProBatchRecordReportDO> reportMap) {
        return normalizeBatchRecordReports(config).stream()
                .map(report -> {
                    MesProBatchRecordReportDO metadata = reportMap.get(StrUtil.trim(report.getBatchRecordReportId()));
                    String formSlotType = resolveConfiguredFormSlotType(report, metadata);
                    MesProRouteFlowBatchRecordRespVO vo = new MesProRouteFlowBatchRecordRespVO();
                    vo.setBatchRecordReportId(StrUtil.trim(report.getBatchRecordReportId()));
                    vo.setBatchRecordReportCode(metadata == null ? null : metadata.getReportCode());
                    vo.setBatchRecordReportName(metadata == null ? null : metadata.getReportName());
                    vo.setFormSlotType(formSlotType);
                    vo.setInstanceScope(resolveInstanceScope(report.getInstanceScope()));
                    vo.setSharedFormKey(StrUtil.blankToDefault(StrUtil.trim(report.getSharedFormKey()), null));
                    vo.setFillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(report.getFillableScopeJson()), null));
                    vo.setRecordCategory(resolveRecordCategory(report.getRecordCategory(), formSlotType));
                    vo.setValidationProfile(resolveValidationProfile(vo.getRecordCategory(), report.getValidationProfile()));
                    vo.setRecordbookEnabled(resolveRecordbookEnabled(report.getRecordbookEnabled(), vo.getRecordCategory()));
                    vo.setPermissionScopeId(report.getPermissionScopeId());
                    vo.setRequiredPolicy(resolveRequiredPolicy(report.getRequiredPolicy()));
                    vo.setRequiredConditionJson(report.getRequiredConditionJson());
                    vo.setOwnerRoleKey(resolveOwnerRoleKey(report.getOwnerRoleKey(), formSlotType));
                    vo.setArchiveVisibility(resolveArchiveVisibility(report.getArchiveVisibility()));
                    vo.setReportSort(report.getReportSort());
                    vo.setRemark(report.getRemark());
                    return vo;
                })
                .toList();
    }

    private Long parseCandidateRouteProcessIdKey(MesProRouteVersionDO routeVersion, String key) {
        try {
            return Long.valueOf(key);
        } catch (RuntimeException ex) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
    }

    private JSONObject toCandidateJsonObject(MesProRouteVersionDO routeVersion, Object value) {
        if (value instanceof JSONObject jsonObject) {
            return jsonObject;
        }
        JSONObject jsonObject = JSON.parseObject(JSON.toJSONString(value));
        if (jsonObject == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion == null ? null : routeVersion.getId());
        }
        return jsonObject;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRouteFlowConfig(MesProRouteFlowConfigSaveReqVO saveReqVO) {
        saveRouteFlowConfigInternal(saveReqVO, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRouteFlowConfigForConfigPackageImport(MesProRouteFlowConfigSaveReqVO saveReqVO) {
        saveRouteFlowConfigInternal(saveReqVO, false);
    }

    @Override
    public MesProRouteProcessDeviceParameterRespVO getRouteProcessDeviceParameterConfig(
            Long routeVersionId, Long routeProcessId) {
        RouteProductionConfigContext context = requireRouteProductionConfigContext(routeVersionId, routeProcessId);
        JSONObject processConfig = context.processConfig();
        Set<Long> deviceIds = collectProductionConfigDeviceIds(processConfig);
        Map<Long, MesProcessPoolTeamDeviceDO> deviceMap = deviceIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(teamDeviceMapper.selectBatchIds(deviceIds), MesProcessPoolTeamDeviceDO::getId);
        Map<Long, MesProRouteDeviceIdentitySnapshotService.Identity> identities = deviceIds.isEmpty()
                ? Map.of() : deviceIdentitySnapshots.require(routeVersionId, deviceIds);
        Map<Long, List<JSONObject>> rulesByDeviceId = productionParameterRulesByDeviceId(processConfig, deviceIds);
        List<MesProRouteProcessDeviceParameterDeviceRespVO> devices = deviceIds.stream()
                .map(id -> {
                    var identity = identities.get(id);
                    var current = deviceMap.get(id);
                    return new MesProcessPoolTeamDeviceDO().setId(id).setDeviceCode(identity.deviceCode())
                            .setDeviceName(identity.deviceName())
                            .setDeviceStatus(current == null ? "DELETED" : current.getDeviceStatus());
                })
                .sorted(Comparator.comparing(MesProcessPoolTeamDeviceDO::getDeviceCode,
                        Comparator.nullsLast(String::compareTo)))
                .map(device -> toRouteDeviceParameterDeviceRespFromSnapshot(
                        device, rulesByDeviceId.get(device.getId())))
                .toList();
        Long processId = processConfig.getLong("processId");
        String processName = processConfig.getString("processName");
        if (StrUtil.isBlank(processName)) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        return new MesProRouteProcessDeviceParameterRespVO()
                .setCraftId(processConfig.getLong("craftId"))
                .setCraftCode(processConfig.getString("craftCode"))
                .setCraftBindings(cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.bindings(processConfig)
                        .stream().map(binding -> {
                            JSONObject result = new JSONObject(true);
                            for (String key : List.of("craftId", "craftCode", "craftDeviceIds")) result.put(key, binding.get(key));
                            return result;
                        }).toList())
                .setRouteVersionId(context.version().getId())
                .setRouteSnapshotSha256(context.version().getRouteSnapshotSha256())
                .setRouteProcessId(routeProcessId)
                .setProcessId(processId)
                .setProcessName(processName)
                .setDevices(devices);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProRouteProcessDeviceParameterRespVO saveRouteProcessDeviceParameterRule(
            @Valid MesProRouteDeviceParameterRuleSaveReqVO saveReqVO) {
        List<String> optionValues = normalizeRouteDeviceParameterOptionValues(saveReqVO.getOptionValues());
        String defaultText = normalizeRouteDeviceParameterText(saveReqVO.getDefaultText());
        validateRouteDeviceParameterRule(saveReqVO, optionValues, defaultText);
        RouteProductionConfigContext context = requireRouteProductionConfigContext(
                saveReqVO.getRouteVersionId(), saveReqVO.getRouteProcessId());
        MesProcessPoolTeamDeviceDO device = requireRouteDevice(saveReqVO.getDeviceId());
        assertDeviceMappedToProductionConfig(context.processConfig(), device.getId());
        String parameterCode = requireNormalizedParameterCode(saveReqVO.getParameterCode());
        String originalParameterCode = StrUtil.isBlank(saveReqVO.getOriginalParameterCode())
                ? parameterCode : requireNormalizedParameterCode(saveReqVO.getOriginalParameterCode());
        if (context.processConfig().getLong("craftId") != null) {
            throw cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid("已关联工艺，请在工艺库统一修改参数");
        }
        JSONArray rules = context.processConfig().getJSONArray("parameterRules");
        JSONObject existing = null;
        JSONArray retained = new JSONArray();
        for (Object raw : rules) {
            JSONObject rule = requireProductionConfigObject(raw, "parameterRules[]");
            boolean sameDevice = Objects.equals(device.getId(), rule.getLong("deviceId"));
            String code = requireNormalizedParameterCode(rule.getString("parameterCode"));
            if (sameDevice && (Objects.equals(code, originalParameterCode)
                    || Objects.equals(code, parameterCode))) {
                if (existing == null && Objects.equals(code, originalParameterCode)) {
                    existing = rule;
                }
                continue;
            }
            retained.add(rule);
        }
        JSONObject rule = existing == null ? new JSONObject(true) : new JSONObject(existing);
        rule.put("routeProcessId", saveReqVO.getRouteProcessId());
        rule.put("processId", context.processConfig().getLong("processId"));
        rule.put("deviceId", device.getId());
        rule.put("parameterCode", parameterCode);
        rule.put("parameterName", normalizeRouteDeviceParameterText(saveReqVO.getParameterName()));
        rule.put("unit", normalizeRouteDeviceParameterText(saveReqVO.getUnit()));
        rule.put("lowerLimit", saveReqVO.getLowerLimit());
        rule.put("upperLimit", saveReqVO.getUpperLimit());
        rule.remove("validationMode");
        rule.remove("ranges");
        if (saveReqVO.getValidationMode() != null) rule.put("validationMode", saveReqVO.getValidationMode());
        if (saveReqVO.getRanges() != null) {
            rule.put("ranges", JSON.parseArray(JSON.toJSONString(saveReqVO.getRanges())));
        }
        rule.put("defaultValue", saveReqVO.getTargetValue());
        rule.put("valueType", normalizeRouteDeviceParameterText(saveReqVO.getValueType()));
        rule.put("standardText", normalizeRouteDeviceParameterText(saveReqVO.getStandardText()));
        rule.put("optionValuesJson", optionValues.isEmpty() ? null : JSON.toJSONString(optionValues));
        rule.put("defaultText", defaultText);
        rule.put("decimalScale", saveReqVO.getDecimalScale());
        cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRanges.validate(rule);
        rule.put("sort", existing == null ? retained.size() + 1 : existing.getInteger("sort"));
        retained.add(rule);
        context.processConfig().put("parameterRules", retained);
        saveProductionProcessConfigs(context, saveReqVO.getExpectedRouteSnapshotSha256());
        return getRouteProcessDeviceParameterConfig(saveReqVO.getRouteVersionId(), saveReqVO.getRouteProcessId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProRouteProcessDeviceParameterRespVO deleteRouteProcessDeviceParameterRule(
            @Valid MesProRouteDeviceParameterRuleDeleteReqVO deleteReqVO) {
        RouteProductionConfigContext context = requireRouteProductionConfigContext(
                deleteReqVO.getRouteVersionId(), deleteReqVO.getRouteProcessId());
        assertDeviceMappedToProductionConfig(context.processConfig(), deleteReqVO.getDeviceId());
        String parameterCode = requireNormalizedParameterCode(deleteReqVO.getParameterCode());
        JSONArray retained = new JSONArray();
        boolean removed = false;
        for (Object raw : context.processConfig().getJSONArray("parameterRules")) {
            JSONObject rule = requireProductionConfigObject(raw, "parameterRules[]");
            if (Objects.equals(deleteReqVO.getDeviceId(), rule.getLong("deviceId"))
                    && Objects.equals(parameterCode,
                    requireNormalizedParameterCode(rule.getString("parameterCode")))) {
                removed = true;
                continue;
            }
            retained.add(rule);
        }
        if (!removed) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "routeDeviceParameterRule=" + deleteReqVO.getDeviceId() + "|" + parameterCode);
        }
        context.processConfig().put("parameterRules", retained);
        saveProductionProcessConfigs(context, deleteReqVO.getExpectedRouteSnapshotSha256());
        return getRouteProcessDeviceParameterConfig(deleteReqVO.getRouteVersionId(),
                deleteReqVO.getRouteProcessId());
    }

    @Override
    public List<MesProRouteBatchRecordAttachmentOwnerRespVO> getBatchRecordAttachmentOwners(
            Long routeId, Long routeVersionId) {
        validateRouteExists(routeId);
        MesProRouteVersionDO routeVersion = routeVersionId == null
                ? routeVersionMapper.selectActiveByRouteId(routeId)
                : requireReadableRouteVersion(routeVersionId, routeId);
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> savedItems =
                routeVersion == null ? Collections.emptyMap()
                        : parseBatchRecordAttachmentOwnerSnapshot(routeVersion);
        return buildBatchRecordAttachmentOwnerRespList(savedItems, loadEnabledCurrentTenantUserMap());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<MesProRouteBatchRecordAttachmentOwnerRespVO> initializeBatchRecordAttachmentOwners(
            MesProRouteBatchRecordAttachmentOwnerInitReqVO initReqVO) {
        MesProRouteDO route = validateRouteExists(initReqVO.getRouteId());
        requireRouteBatchRecordConfigEditAbility(route, "初始化批记录附件负责人");
        MesProRouteVersionDO routeVersion = requireDraftCandidateVersion(initReqVO.getRouteVersionId(), route.getId());
        RoleCategoryDO category = requireBatchRecordRoleCategory();
        List<AdminUserDO> enabledUsers = loadEnabledCurrentTenantUsers();
        if (enabledUsers.size() < BATCH_RECORD_ATTACHMENT_MIN_USERS) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_ENABLED_USER_NOT_ENOUGH);
        }
        Map<Long, AdminUserDO> enabledUserMap = convertMap(enabledUsers, AdminUserDO::getId);
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> snapshotItems = new LinkedHashMap<>();
        Map<Long, List<Long>> initializedRoleUserIds = new LinkedHashMap<>();
        for (BatchRecordAttachmentDefinition definition : BATCH_RECORD_ATTACHMENT_DEFINITIONS) {
            RoleDO role = ensureBatchRecordAttachmentRole(definition, category);
            List<Long> assignedUserIds = ensureBatchRecordAttachmentRoleUsers(definition, role, enabledUsers, enabledUserMap);
            initializedRoleUserIds.put(role.getId(), assignedUserIds);
            snapshotItems.put(definition.code(), new MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO()
                    .setAttachmentCode(definition.code())
                    .setCandidateSourceType(CANDIDATE_SOURCE_TYPE_ROLE)
                    .setCandidateSourceIds(List.of(role.getId()))
                    .setCandidateSourceNames(List.of(formatRoleSnapshotName(role)))
                    .setRemark("工序开始批记录附件默认上传角色"));
        }
        List<MesProRouteBatchRecordAttachmentOwnerRespVO> result =
                buildBatchRecordAttachmentOwnerRespList(snapshotItems, enabledUserMap, initializedRoleUserIds);
        saveBatchRecordAttachmentOwnerSnapshot(routeVersion.getId(), result);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveBatchRecordAttachmentOwners(MesProRouteBatchRecordAttachmentOwnerSaveReqVO saveReqVO) {
        MesProRouteDO route = validateRouteExists(saveReqVO.getRouteId());
        requireRouteBatchRecordConfigEditAbility(route, "保存批记录附件负责人");
        MesProRouteVersionDO routeVersion = requireDraftCandidateVersion(saveReqVO.getRouteVersionId(), route.getId());
        Map<Long, AdminUserDO> enabledUserMap = loadEnabledCurrentTenantUserMap();
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> normalized =
                normalizeBatchRecordAttachmentOwnerSaveItems(saveReqVO.getItems(), enabledUserMap);
        List<MesProRouteBatchRecordAttachmentOwnerRespVO> result =
                buildBatchRecordAttachmentOwnerRespList(normalized, enabledUserMap);
        saveBatchRecordAttachmentOwnerSnapshot(routeVersion.getId(), result);
    }

    @Override
    public List<MesProRouteStartProductionLeaderProductionLineRespVO>
    getRouteStartProductionLeaderProductionLines(Long routeId, Long routeVersionId) {
        MesProRouteDO route = validateRouteExists(routeId);
        if (!isProductionLeaderExecutionRoute(route)) {
            if (routeVersionId != null) {
                requireReadableRouteVersion(routeVersionId, routeId);
            }
            return List.of();
        }
        return buildRouteStartProductionLeaderProductionLineRespList(routeId, routeVersionId);
    }

    @Override
    public List<MesProRouteStartProductionLeaderRespVO> getRouteStartProductionLeaders(
            Long routeId, Long routeVersionId) {
        MesProRouteDO route = validateRouteExists(routeId);
        if (!isProductionLeaderExecutionRoute(route)) {
            if (routeVersionId != null) {
                requireReadableRouteVersion(routeVersionId, routeId);
            }
            return List.of();
        }
        MesProRouteVersionDO routeVersion = routeVersionId == null
                ? routeVersionMapper.selectActiveByRouteId(routeId)
                : requireReadableRouteVersion(routeVersionId, routeId);
        List<MesProRouteStartProductionLeaderItemSaveReqVO> savedItems =
                routeVersion == null ? Collections.emptyList()
                        : parseRouteStartProductionLeaderSnapshot(routeVersion);
        Map<Long, MesProRouteStartProductionLeaderProductionLineRespVO> productionLineMap =
                convertMap(buildRouteStartProductionLeaderProductionLineRespList(routeId, routeVersionId),
                        MesProRouteStartProductionLeaderProductionLineRespVO::getProductionLineId);
        return buildRouteStartProductionLeaderRespList(savedItems, productionLineMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRouteStartProductionLeaders(MesProRouteStartProductionLeaderSaveReqVO saveReqVO) {
        MesProRouteDO route = validateRouteExists(saveReqVO.getRouteId());
        if (!isProductionLeaderExecutionRoute(route)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID,
                    "目录模板不参与生产组长执行授权，不能保存生产组长配置");
        }
        requireRouteBatchRecordConfigEditAbility(route, "保存工序开始生产组长");
        MesProRouteVersionDO routeVersion = requireDraftCandidateVersion(saveReqVO.getRouteVersionId(), route.getId());
        Map<Long, MesProRouteStartProductionLeaderProductionLineRespVO> productionLineMap =
                convertMap(buildRouteStartProductionLeaderProductionLineRespList(route.getId(), routeVersion.getId()),
                        MesProRouteStartProductionLeaderProductionLineRespVO::getProductionLineId);
        List<MesProRouteStartProductionLeaderItemSaveReqVO> normalized =
                normalizeRouteStartProductionLeaderSaveItems(saveReqVO.getItems(), productionLineMap);
        List<MesProRouteStartProductionLeaderRespVO> result =
                buildRouteStartProductionLeaderRespList(normalized, productionLineMap);
        saveRouteStartProductionLeaderSnapshot(routeVersion.getId(), result);
    }

    private boolean isProductionLeaderExecutionRoute(MesProRouteDO route) {
        if ("GROUP".equals(route.getNodeType())) {
            // 目录模板不承担生产执行授权；历史污染不参与解析。
            return false;
        }
        if (!"FLOW".equals(route.getNodeType())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID,
                    "流程节点类型无效：routeId=" + route.getId());
        }
        return true;
    }

    private List<MesProRouteStartProductionLeaderProductionLineRespVO>
    buildRouteStartProductionLeaderProductionLineRespList(Long routeId, Long routeVersionId) {
        MesProRouteDO route = validateRouteExists(routeId);
        List<MesProRouteProcessDO> routeProcesses =
                resolveRouteStartProductionLeaderRouteProcesses(routeId, routeVersionId);
        Map<Long, MesProProcessDO> processMap = convertMap(
                processMapper.selectBatchIds(convertSet(routeProcesses, MesProRouteProcessDO::getProcessId)),
                MesProProcessDO::getId);
        List<Long> routeProcessIds = new ArrayList<>();
        List<String> processNames = new ArrayList<>();
        for (MesProRouteProcessDO routeProcess : routeProcesses) {
            if (routeProcess == null || routeProcess.getId() == null || routeProcess.getProcessId() == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, "路线工序缺少身份");
            }
            routeProcessIds.add(routeProcess.getId());
            MesProProcessDO process = processMap.get(routeProcess.getProcessId());
            if (process != null && StrUtil.isNotBlank(process.getName())) {
                processNames.add(process.getName());
            }
        }
        return List.of(new MesProRouteStartProductionLeaderProductionLineRespVO()
                .setProductionLineId(route.getId())
                .setProductionLineCode(route.getCode())
                .setProductionLineName(route.getName())
                .setRouteProcessIds(routeProcessIds)
                .setProcessNames(processNames.stream().distinct().toList()));
    }

    private List<MesProRouteProcessDO> resolveRouteStartProductionLeaderRouteProcesses(
            Long routeId, Long routeVersionId) {
        if (routeVersionId == null) {
            return routeProcessMapper.selectListByRouteId(routeId);
        }
        MesProRouteVersionDO routeVersion = requireReadableRouteVersion(routeVersionId, routeId);
        return parseCandidateRouteProcessesFromConfigSnapshots(routeVersion,
                resolveCandidateConfigSnapshots(routeVersion));
    }

    private List<MesProRouteStartProductionLeaderItemSaveReqVO> parseRouteStartProductionLeaderSnapshot(
            MesProRouteVersionDO routeVersion) {
        Object snapshot = resolveExistingCandidateUseConfigSnapshot(routeVersion, ROUTE_START_PRODUCTION_LEADERS_KEY);
        if (snapshot == null) {
            return Collections.emptyList();
        }
        if (!(snapshot instanceof JSONArray items)) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        List<MesProRouteStartProductionLeaderItemSaveReqVO> result = new ArrayList<>();
        for (Object value : items) {
            JSONObject item = toCandidateJsonObject(routeVersion, value);
            Long productionLineId = item.getLong("productionLineId");
            if (productionLineId == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, "负责范围为空");
            }
            result.add(new MesProRouteStartProductionLeaderItemSaveReqVO()
                    .setProductionLineId(productionLineId)
                    .setCandidateSourceType(normalizeRouteStartProductionLeaderCandidateSourceType(
                            item.getString("candidateSourceType")))
                    .setCandidateSourceIds(normalizeRouteStartProductionLeaderCandidateSourceIds(
                            parseCandidateSourceIds(item.get("candidateSourceIds"))))
                    .setCandidateSourceNames(parseBatchRecordAttachmentCandidateSourceNames(
                            item.get("candidateSourceNames")))
                    .setRemark(item.getString("remark")));
        }
        return result;
    }

    private List<MesProRouteStartProductionLeaderItemSaveReqVO> normalizeRouteStartProductionLeaderSaveItems(
            List<MesProRouteStartProductionLeaderItemSaveReqVO> items,
            Map<Long, MesProRouteStartProductionLeaderProductionLineRespVO> productionLineMap) {
        if (CollUtil.isEmpty(items)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, "生产组长配置为空");
        }
        List<MesProRouteStartProductionLeaderItemSaveReqVO> result = new ArrayList<>();
        for (MesProRouteStartProductionLeaderItemSaveReqVO item : items) {
            if (item == null || item.getProductionLineId() == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, "负责范围为空");
            }
            if (!productionLineMap.containsKey(item.getProductionLineId())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID,
                        "productionLineId=" + item.getProductionLineId());
            }
            String sourceType = normalizeRouteStartProductionLeaderCandidateSourceType(item.getCandidateSourceType());
            List<Long> sourceIds = normalizeRouteStartProductionLeaderCandidateSourceIds(item.getCandidateSourceIds());
            validateRouteStartProductionLeaderCandidateSource(sourceType, sourceIds);
            result.add(new MesProRouteStartProductionLeaderItemSaveReqVO()
                    .setProductionLineId(item.getProductionLineId())
                    .setCandidateSourceType(sourceType)
                    .setCandidateSourceIds(sourceIds)
                    .setCandidateSourceNames(resolveRouteStartProductionLeaderCandidateSourceNames(
                            sourceType, sourceIds, item.getCandidateSourceNames()))
                    .setRemark(StrUtil.blankToDefault(StrUtil.trim(item.getRemark()), null)));
        }
        return result;
    }

    private List<MesProRouteStartProductionLeaderRespVO> buildRouteStartProductionLeaderRespList(
            List<MesProRouteStartProductionLeaderItemSaveReqVO> items,
            Map<Long, MesProRouteStartProductionLeaderProductionLineRespVO> productionLineMap) {
        List<MesProRouteStartProductionLeaderRespVO> result = new ArrayList<>();
        int sort = 1;
        for (MesProRouteStartProductionLeaderItemSaveReqVO item : items) {
            MesProRouteStartProductionLeaderProductionLineRespVO productionLine =
                    productionLineMap.get(item.getProductionLineId());
            if (productionLine == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID,
                        "productionLineId=" + item.getProductionLineId());
            }
            String sourceType = normalizeRouteStartProductionLeaderCandidateSourceType(item.getCandidateSourceType());
            List<Long> sourceIds = normalizeRouteStartProductionLeaderCandidateSourceIds(item.getCandidateSourceIds());
            result.add(new MesProRouteStartProductionLeaderRespVO()
                    .setProductionLineId(item.getProductionLineId())
                    .setProductionLineCode(productionLine.getProductionLineCode())
                    .setProductionLineName(productionLine.getProductionLineName())
                    .setCandidateSourceType(sourceType)
                    .setCandidateSourceIds(sourceIds)
                    .setCandidateSourceNames(resolveRouteStartProductionLeaderCandidateSourceNames(
                            sourceType, sourceIds, item.getCandidateSourceNames()))
                    .setSort(sort++)
                    .setRemark(StrUtil.blankToDefault(StrUtil.trim(item.getRemark()), null)));
        }
        result.sort(Comparator
                .comparing(MesProRouteStartProductionLeaderRespVO::getProductionLineId)
                .thenComparing(MesProRouteStartProductionLeaderRespVO::getSort));
        return result;
    }

    private void saveRouteStartProductionLeaderSnapshot(
            Long routeVersionId,
            List<MesProRouteStartProductionLeaderRespVO> leaders) {
        List<Map<String, Object>> snapshot = leaders.stream()
                .map(leader -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("productionLineId", leader.getProductionLineId());
                    item.put("productionLineCode", leader.getProductionLineCode());
                    item.put("productionLineName", leader.getProductionLineName());
                    item.put("candidateSourceType", leader.getCandidateSourceType());
                    item.put("candidateSourceIds", leader.getCandidateSourceIds());
                    item.put("candidateSourceNames", leader.getCandidateSourceNames());
                    item.put("sort", leader.getSort());
                    item.put("remark", leader.getRemark());
                    return item;
                })
                .toList();
        routeCandidateConfigService.saveConfigSnapshot(
                routeVersionId, ROUTE_START_PRODUCTION_LEADERS_KEY, snapshot);
    }

    private String normalizeRouteStartProductionLeaderCandidateSourceType(String candidateSourceType) {
        String normalized = StrUtil.trim(candidateSourceType);
        if (CANDIDATE_SOURCE_TYPE_USER.equals(normalized)
                || CANDIDATE_SOURCE_TYPE_USERS.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_USERS;
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_ROLE;
        }
        throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, candidateSourceType);
    }

    private List<Long> normalizeRouteStartProductionLeaderCandidateSourceIds(List<Long> ids) {
        List<Long> normalized = ids == null ? Collections.emptyList()
                : ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_START_PRODUCTION_LEADER_INVALID, "生产组长为空");
        }
        return normalized;
    }

    private void validateRouteStartProductionLeaderCandidateSource(String sourceType, List<Long> sourceIds) {
        if (CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            adminUserApi.validateUserList(sourceIds);
            return;
        }
        roleApi.validRoleList(sourceIds);
    }

    private List<String> resolveRouteStartProductionLeaderCandidateSourceNames(
            String sourceType,
            List<Long> sourceIds,
            List<String> configuredNames) {
        List<String> names = normalizeCandidateSourceNames(configuredNames);
        if (!names.isEmpty()) {
            return names;
        }
        if (CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            Map<Long, AdminUserDO> userMap = convertMap(adminUserService.getUserList(sourceIds), AdminUserDO::getId);
            return sourceIds.stream()
                    .map(userMap::get)
                    .filter(Objects::nonNull)
                    .map(this::formatUserSnapshotName)
                    .toList();
        }
        Map<Long, RoleDO> roleMap = convertMap(roleService.getRoleList(sourceIds), RoleDO::getId);
        return sourceIds.stream()
                .map(roleMap::get)
                .filter(Objects::nonNull)
                .map(this::formatRoleSnapshotName)
                .toList();
    }

    private void saveRouteFlowConfigInternal(MesProRouteFlowConfigSaveReqVO saveReqVO, boolean requireRouteEditPermission) {
        MesProRouteFlowConfigTypeEnum flowConfigType = validateUseType(saveReqVO.getUseType());
        MesProRouteDO route = validateRouteExists(saveReqVO.getRouteId());
        if (requireRouteEditPermission) {
            permissionGateService.requireAbility(new MesProEdhrPermissionGateCommand()
                    .setObjectType("ROUTE")
                    .setObjectId(String.valueOf(route.getId()))
                    .setAbility("ROUTE_EDIT")
                    .setRouteId(route.getId())
                    .setPermissionCode(resolveRouteFlowPermissionCode(flowConfigType))
                    .setActionName("保存路线工序使用配置"));
        }
        MesProRouteVersionDO routeVersion = requireDraftCandidateVersion(saveReqVO.getRouteVersionId(), route.getId());
        JSONObject configSnapshots = resolveCandidateConfigSnapshots(routeVersion);
        List<MesProRouteProcessDO> routeProcesses = parseCandidateRouteProcessesFromConfigSnapshots(routeVersion, configSnapshots);
        Map<Long, MesProRouteProcessDO> routeProcessMap =
                convertMap(routeProcesses, MesProRouteProcessDO::getId);
        Set<Long> validRouteProcessIds = new LinkedHashSet<>(routeProcessMap.keySet());
        for (MesProRouteFlowProcessConfigSaveReqVO processConfig : saveReqVO.getProcessConfigs()) {
            if (!validRouteProcessIds.contains(processConfig.getRouteProcessId())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_PROCESS_REQUIRED);
            }
        }
        Map<Long, MesProRouteFlowProcessConfigSaveReqVO> saveMap = new LinkedHashMap<>();
        for (MesProRouteFlowProcessConfigSaveReqVO processConfig : saveReqVO.getProcessConfigs()) {
            saveMap.put(processConfig.getRouteProcessId(), processConfig);
        }
        for (MesProRouteFlowProcessConfigSaveReqVO saveConfig : saveMap.values()) {
            validateBatchProcessConfig(flowConfigType, saveConfig);
        }
        if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH) {
            validateGlobalFormBindingGroups(new ArrayList<>(saveMap.values()), validRouteProcessIds);
        }
        String configKey = flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH
                ? BATCH_USE_CONFIGS_KEY : SCHEDULE_USE_CONFIGS_KEY;
        var snapshot = buildCandidateUseConfigSnapshot(routeVersion, configKey, flowConfigType,
                saveReqVO, validRouteProcessIds);
        if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH && saveReqVO.getInputReplacementEnabled() != null) {
            routeCandidateConfigService.saveConfigSnapshots(routeVersion.getId(), Map.of(
                    configKey, snapshot, InputReplacements.ENABLED, saveReqVO.getInputReplacementEnabled()));
        } else {
            routeCandidateConfigService.saveConfigSnapshot(routeVersion.getId(), configKey, snapshot);
        }
    }

    private Set<Long> resolveCandidateSaveRouteProcessIds(
            MesProRouteVersionDO routeVersion, Set<Long> currentRouteProcessIds) {
        if (routeVersion == null || StrUtil.isBlank(routeVersion.getRouteSnapshotJson())) {
            return currentRouteProcessIds;
        }
        JSONObject flowGraph = resolveCandidateConfigSnapshots(routeVersion).getJSONObject(FLOW_GRAPH_KEY);
        if (flowGraph == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        return parseCandidateRouteProcesses(routeVersion, flowGraph).stream()
                .map(MesProRouteProcessDO::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private MesProRouteVersionDO requireDraftCandidateVersion(Long routeVersionId, Long routeId) {
        if (routeVersionId == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(routeVersionId);
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        if (Objects.equals(routeVersion.getRouteId(), routeId)
                && Boolean.FALSE.equals(routeVersion.getActive())
                && MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT.equals(routeVersion.getLifecycleStatus())) {
            return routeVersion;
        }
        throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                routeVersion.getId(), routeVersion.getLifecycleStatus());
    }

    private MesProRouteVersionDO requireReadableCandidateVersion(Long routeVersionId, Long routeId) {
        if (routeVersionId == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(routeVersionId);
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        if (Objects.equals(routeVersion.getRouteId(), routeId)
                && Boolean.FALSE.equals(routeVersion.getActive())
                && READABLE_CANDIDATE_STATUSES.contains(routeVersion.getLifecycleStatus())) {
            return routeVersion;
        }
        throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                routeVersion.getId(), routeVersion.getLifecycleStatus());
    }

    private MesProRouteVersionDO requireReadableRouteVersion(Long routeVersionId, Long routeId) {
        MesProRouteVersionDO routeVersion = requireExistingRouteVersion(routeVersionId);
        if (Objects.equals(routeVersion.getRouteId(), routeId)
                && (isReadableCandidate(routeVersion)
                || isPublishedSnapshotRouteVersion(routeVersion)
                || isClosedCandidateSnapshotRouteVersion(routeVersion))) {
            return routeVersion;
        }
        throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                routeVersion.getId(), routeVersion.getLifecycleStatus());
    }

    private MesProRouteVersionDO requireExistingRouteVersion(Long routeVersionId) {
        if (routeVersionId == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(routeVersionId);
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        return routeVersion;
    }

    private boolean isReadableCandidate(MesProRouteVersionDO routeVersion) {
        return routeVersion != null
                && Boolean.FALSE.equals(routeVersion.getActive())
                && READABLE_CANDIDATE_STATUSES.contains(routeVersion.getLifecycleStatus());
    }

    private boolean isActiveRouteVersion(MesProRouteVersionDO routeVersion) {
        return routeVersion != null
                && Boolean.TRUE.equals(routeVersion.getActive())
                && MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE.equals(routeVersion.getLifecycleStatus());
    }

    private boolean isPublishedSnapshotRouteVersion(MesProRouteVersionDO routeVersion) {
        return isActiveRouteVersion(routeVersion)
                || (routeVersion != null
                && Boolean.FALSE.equals(routeVersion.getActive())
                && MesProRouteVersionLifecycleServiceImpl.STATUS_SUPERSEDED.equals(routeVersion.getLifecycleStatus()));
    }

    private boolean isClosedCandidateSnapshotRouteVersion(MesProRouteVersionDO routeVersion) {
        return routeVersion != null
                && Boolean.FALSE.equals(routeVersion.getActive())
                && READABLE_CLOSED_CANDIDATE_SNAPSHOT_STATUSES.contains(routeVersion.getLifecycleStatus());
    }

    private List<?> buildCandidateUseConfigSnapshot(
            MesProRouteVersionDO routeVersion,
            String configKey,
            MesProRouteFlowConfigTypeEnum flowConfigType,
            MesProRouteFlowConfigSaveReqVO saveReqVO,
            Set<Long> validRouteProcessIds) {
        Map<Long, MesProRouteFlowProcessConfigSaveReqVO> merged = new LinkedHashMap<>();
        Object existingSnapshot = resolveExistingCandidateUseConfigSnapshot(routeVersion, configKey);
        Map<Long, JSONObject> originalRows = new LinkedHashMap<>();
        if (existingSnapshot != null) {
            for (JSONObject original : candidateUseRows(routeVersion, existingSnapshot)) {
                addCandidateUseConfig(routeVersion, merged, original);
                originalRows.put(original.getLong("routeProcessId"), original);
            }
            merged.keySet().retainAll(validRouteProcessIds);
        }
        Set<Long> submitted = new LinkedHashSet<>();
        for (var row : saveReqVO.getProcessConfigs()) {
            if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH) {
                row.setBatchRecordBindingSnapshotExplicit(true);
            }
            submitted.add(row.getRouteProcessId());
            merged.put(row.getRouteProcessId(), row);
        }
        List<Object> result = new ArrayList<>();
        for (var row : merged.values()) {
            // 沿用原有的物料、表单及人员校验，但不能把只含可编辑字段的请求当成完整的报表快照。
            normalizeCandidateUseConfigSnapshot(routeVersion.getRouteId(), flowConfigType, row);
            Long id = row.getRouteProcessId();
            if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH) {
                result.add(row);
                continue;
            }
            JSONObject original = originalRows.get(id);
            Object saved = preserveBatchReportSnapshots(row, original, submitted.contains(id));
            if (original != null && Boolean.TRUE.equals(saveReqVO.getMaterialsAndBindingsOnly())) {
                if (submitted.contains(id)) {
                    JSONObject changes = JSON.parseObject(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(saved));
                    for (String field : List.of("inputMaterialIds", "inputBalanceClasses", InputReplacements.KEY, "outputMaterialIds", "inputMaterialGroups",
                            "outputMaterialGroups", "outputCompletionMode", "outputMaterialQuantityFactors",
                            "batchRecordReports", "batchRecordBindingSnapshotExplicit", "formBindings")) {
                        if (changes.containsKey(field)) original.put(field, changes.get(field));
                        else original.remove(field);
                    }
                }
                saved = original;
            }
            result.add(saved);
        }
        return result;
    }

    private Object preserveBatchReportSnapshots(MesProRouteFlowProcessConfigSaveReqVO row,
                                                JSONObject original, boolean submitted) {
        JSONArray previous = original == null ? null : original.getJSONArray("batchRecordReports");
        if (previous != null && !previous.isEmpty() && !submitted) return original;
        for (var report : row.getBatchRecordReports()) {
            report.setSlotConfigSnapshotHash(null); // 不接受客户端提供的快照身份
        }
        if (previous == null || previous.isEmpty() || row.getBatchRecordReports().isEmpty()) return row;
        JSONObject saved = JSON.parseObject(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(row));
        JSONArray reports = saved.getJSONArray("batchRecordReports");
        for (int i = 0; i < reports.size(); i++) {
            var incoming = row.getBatchRecordReports().get(i);
            for (int j = 0; j < previous.size(); j++) {
                JSONObject originalReport = previous.getJSONObject(j);
                var stored = toCandidateBatchRecordSaveReqVO(originalReport, j + 1);
                if (!Objects.equals(stored.getBatchRecordReportId(), incoming.getBatchRecordReportId())) continue;
                // 页面读取时会展开这两个默认值；未改动时保留原快照的字段形态。
                if (stored.getInstanceScope() == null && incoming.getInstanceScope() != null) {
                    stored.setInstanceScope(resolveInstanceScope(null));
                }
                if (stored.getRecordbookEnabled() == null && incoming.getRecordbookEnabled() != null) {
                    stored.setRecordbookEnabled(resolveRecordbookEnabled(null, stored.getRecordCategory()));
                }
                if (stored.equals(incoming)) reports.set(i, originalReport);
                break;
            }
        }
        return saved;
    }

    private MesProRouteFlowProcessConfigSaveReqVO normalizeCandidateUseConfigSnapshot(
            Long routeId,
            MesProRouteFlowConfigTypeEnum flowConfigType,
            MesProRouteFlowProcessConfigSaveReqVO processConfig) {
        processConfig.setExecutionMode(resolveExecutionMode(flowConfigType, processConfig.getExecutionMode()));
        processConfig.setProductionQuantityFactor(resolveProductionQuantityFactor(
                processConfig.getRouteProcessId(), processConfig.getProductionQuantityFactor()));
        if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH) {
            boolean explicitBatchBindingSnapshot =
                    Boolean.TRUE.equals(processConfig.getBatchRecordBindingSnapshotExplicit());
            processConfig.setInputMaterialIds(normalizeRouteProcessMaterialIds(
                    processConfig.getInputMaterialIds()));
            processConfig.setOutputMaterialIds(normalizeRouteProcessMaterialIds(
                    processConfig.getOutputMaterialIds()));
            processConfig.setOutputCompletionMode(MesOutputCompletionRule.mode(
                    processConfig.getOutputCompletionMode(), processConfig.getOutputMaterialIds().size()));
            processConfig.setInputBalanceClasses(InputBalanceClasses.resolve(
                    processConfig.getInputMaterialIds(), processConfig.getInputBalanceClasses()));
            processConfig.setOutputMaterialQuantityFactors(normalizeOutputMaterialQuantityFactors(
                    processConfig.getOutputMaterialIds(), processConfig.getOutputMaterialQuantityFactors()));
            processConfig.setBatchRecordReports(normalizeBatchRecordReports(processConfig));
            processConfig.setFormBindings(resolveAndNormalizeFormBindings(routeId, processConfig));
            processConfig.setBatchRecordBindingSnapshotExplicit(explicitBatchBindingSnapshot ? Boolean.TRUE : null);
        } else {
            processConfig.setInputMaterialIds(Collections.emptyList());
            processConfig.setOutputMaterialIds(Collections.emptyList());
            processConfig.setInputMaterialGroups(null);
            processConfig.setInputBalanceClasses(null);
            processConfig.setInputReplacements(null);
            processConfig.setOutputMaterialGroups(null);
            processConfig.setOutputCompletionMode(null);
            processConfig.setOutputMaterialQuantityFactors(Collections.emptyMap());
            processConfig.setFormBindings(Collections.emptyList());
            processConfig.setBatchRecordBindingSnapshotExplicit(null);
        }
        return processConfig;
    }

    private Object resolveExistingCandidateUseConfigSnapshot(MesProRouteVersionDO routeVersion, String configKey) {
        if (routeVersion == null || StrUtil.isBlank(routeVersion.getRouteSnapshotJson())) {
            return null;
        }
        JSONObject snapshot;
        try {
            snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        } catch (RuntimeException ex) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        if (snapshot == null || snapshot.isEmpty()) {
            return null;
        }
        JSONObject configSnapshots = snapshot.getJSONObject(SNAPSHOT_CONFIGS_KEY);
        return configSnapshots == null ? null : configSnapshots.get(configKey);
    }

    private Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> parseBatchRecordAttachmentOwnerSnapshot(
            MesProRouteVersionDO routeVersion) {
        Object snapshot = resolveExistingCandidateUseConfigSnapshot(routeVersion, BATCH_RECORD_ATTACHMENT_OWNERS_KEY);
        if (snapshot == null) {
            return Collections.emptyMap();
        }
        if (!(snapshot instanceof JSONArray items)) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
        }
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> result = new LinkedHashMap<>();
        for (Object value : items) {
            JSONObject item = toCandidateJsonObject(routeVersion, value);
            String attachmentCode = StrUtil.trim(item.getString("attachmentCode"));
            if (!isBatchRecordAttachmentCode(attachmentCode)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, attachmentCode);
            }
            result.put(attachmentCode, new MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO()
                    .setAttachmentCode(attachmentCode)
                    .setCandidateSourceType(normalizeBatchRecordAttachmentCandidateSourceType(
                            item.getString("candidateSourceType")))
                    .setCandidateSourceIds(normalizeBatchRecordAttachmentCandidateSourceIds(
                            parseCandidateSourceIds(item.get("candidateSourceIds"))))
                    .setCandidateSourceNames(parseBatchRecordAttachmentCandidateSourceNames(
                            item.get("candidateSourceNames")))
                    .setRemark(item.getString("remark")));
        }
        return result;
    }

    private Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> normalizeBatchRecordAttachmentOwnerSaveItems(
            List<MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> items,
            Map<Long, AdminUserDO> enabledUserMap) {
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> configuredByCode = new LinkedHashMap<>();
        for (MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO item : items) {
            String attachmentCode = StrUtil.trim(item.getAttachmentCode());
            if (!isBatchRecordAttachmentCode(attachmentCode)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, attachmentCode);
            }
            if (configuredByCode.putIfAbsent(attachmentCode, item) != null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, attachmentCode);
            }
        }
        Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> result = new LinkedHashMap<>();
        for (BatchRecordAttachmentDefinition definition : BATCH_RECORD_ATTACHMENT_DEFINITIONS) {
            MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO item = configuredByCode.get(definition.code());
            if (item == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, definition.code());
            }
            String sourceType = normalizeBatchRecordAttachmentCandidateSourceType(item.getCandidateSourceType());
            List<Long> sourceIds = normalizeBatchRecordAttachmentCandidateSourceIds(item.getCandidateSourceIds());
            validateBatchRecordAttachmentCandidateSource(sourceType, sourceIds, enabledUserMap);
            List<String> sourceNames = resolveBatchRecordAttachmentCandidateSourceNames(
                    sourceType, sourceIds, item.getCandidateSourceNames(), enabledUserMap);
            result.put(definition.code(), new MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO()
                    .setAttachmentCode(definition.code())
                    .setCandidateSourceType(sourceType)
                    .setCandidateSourceIds(sourceIds)
                    .setCandidateSourceNames(sourceNames)
                    .setRemark(StrUtil.blankToDefault(StrUtil.trim(item.getRemark()), null)));
        }
        return result;
    }

    private List<MesProRouteBatchRecordAttachmentOwnerRespVO> buildBatchRecordAttachmentOwnerRespList(
            Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> savedItems,
            Map<Long, AdminUserDO> enabledUserMap) {
        return buildBatchRecordAttachmentOwnerRespList(savedItems, enabledUserMap, Collections.emptyMap());
    }

    private List<MesProRouteBatchRecordAttachmentOwnerRespVO> buildBatchRecordAttachmentOwnerRespList(
            Map<String, MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO> savedItems,
            Map<Long, AdminUserDO> enabledUserMap,
            Map<Long, List<Long>> assignedUserIdsByRoleId) {
        List<MesProRouteBatchRecordAttachmentOwnerRespVO> result = new ArrayList<>();
        for (BatchRecordAttachmentDefinition definition : BATCH_RECORD_ATTACHMENT_DEFINITIONS) {
            MesProRouteBatchRecordAttachmentOwnerItemSaveReqVO savedItem = savedItems.get(definition.code());
            RoleDO defaultRole = roleMapper.selectByCode(definition.defaultRoleCode());
            List<Long> candidateSourceIds = savedItem == null
                    ? defaultRole == null ? Collections.emptyList() : List.of(defaultRole.getId())
                    : normalizeBatchRecordAttachmentCandidateSourceIds(savedItem.getCandidateSourceIds());
            String candidateSourceType = savedItem == null ? CANDIDATE_SOURCE_TYPE_ROLE
                    : normalizeBatchRecordAttachmentCandidateSourceType(savedItem.getCandidateSourceType());
            List<String> candidateSourceNames = savedItem == null
                    ? defaultRole == null ? List.of(definition.defaultRoleName()) : List.of(formatRoleSnapshotName(defaultRole))
                    : resolveBatchRecordAttachmentCandidateSourceNames(
                            candidateSourceType, candidateSourceIds, savedItem.getCandidateSourceNames(), enabledUserMap);
            Long defaultRoleId = defaultRole == null
                    ? resolveBatchRecordAttachmentDefaultRoleId(candidateSourceType, candidateSourceIds)
                    : defaultRole.getId();
            List<Long> assignedUserIds = resolveDefaultRoleAssignedEnabledUserIds(
                    defaultRoleId, enabledUserMap, assignedUserIdsByRoleId);
            result.add(new MesProRouteBatchRecordAttachmentOwnerRespVO()
                    .setAttachmentCode(definition.code())
                    .setAttachmentName(definition.name())
                    .setDefaultRoleCode(definition.defaultRoleCode())
                    .setDefaultRoleName(definition.defaultRoleName())
                    .setCandidateSourceType(candidateSourceType)
                    .setCandidateSourceIds(candidateSourceIds)
                    .setCandidateSourceNames(candidateSourceNames)
                    .setAssignedUserIds(assignedUserIds)
                    .setAssignedUserNames(assignedUserIds.stream()
                            .map(enabledUserMap::get)
                            .filter(Objects::nonNull)
                            .map(this::formatUserSnapshotName)
                            .toList())
                    .setSort(definition.sort())
                    .setRemark(savedItem == null ? null : savedItem.getRemark()));
        }
        return result;
    }

    private void saveBatchRecordAttachmentOwnerSnapshot(
            Long routeVersionId,
            List<MesProRouteBatchRecordAttachmentOwnerRespVO> owners) {
        List<Map<String, Object>> snapshot = owners.stream()
                .map(owner -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("attachmentCode", owner.getAttachmentCode());
                    item.put("attachmentName", owner.getAttachmentName());
                    item.put("defaultRoleCode", owner.getDefaultRoleCode());
                    item.put("defaultRoleName", owner.getDefaultRoleName());
                    item.put("candidateSourceType", owner.getCandidateSourceType());
                    item.put("candidateSourceIds", owner.getCandidateSourceIds());
                    item.put("candidateSourceNames", owner.getCandidateSourceNames());
                    item.put("sort", owner.getSort());
                    item.put("remark", owner.getRemark());
                    return item;
                })
                .toList();
        routeCandidateConfigService.saveConfigSnapshot(
                routeVersionId, BATCH_RECORD_ATTACHMENT_OWNERS_KEY, snapshot);
    }

    private RoleCategoryDO requireBatchRecordRoleCategory() {
        RoleCategoryDO category = roleCategoryMapper.selectByCode(BATCH_RECORD_ROLE_CATEGORY_CODE);
        if (category == null || !CommonStatusEnum.ENABLE.getStatus().equals(category.getStatus())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_ROLE_CATEGORY_REQUIRED);
        }
        return category;
    }

    private RoleDO ensureBatchRecordAttachmentRole(BatchRecordAttachmentDefinition definition,
                                                   RoleCategoryDO category) {
        RoleDO role = roleMapper.selectByCode(definition.defaultRoleCode());
        if (role != null) {
            if (!CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus())
                    || !Objects.equals(category.getId(), role.getCategoryId())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, definition.defaultRoleName());
            }
            return role;
        }
        RoleSaveReqVO reqVO = new RoleSaveReqVO();
        reqVO.setName(definition.defaultRoleName());
        reqVO.setCode(definition.defaultRoleCode());
        reqVO.setSort(900 + definition.sort());
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCategoryId(category.getId());
        reqVO.setRemark("工序开始批记录附件默认上传角色");
        Long roleId = roleService.createRole(reqVO, null);
        RoleDO created = new RoleDO();
        created.setId(roleId);
        created.setName(definition.defaultRoleName());
        created.setCode(definition.defaultRoleCode());
        created.setStatus(CommonStatusEnum.ENABLE.getStatus());
        created.setCategoryId(category.getId());
        return created;
    }

    private List<Long> ensureBatchRecordAttachmentRoleUsers(BatchRecordAttachmentDefinition definition,
                                                            RoleDO role,
                                                            List<AdminUserDO> enabledUsers,
                                                            Map<Long, AdminUserDO> enabledUserMap) {
        Set<Long> assignedUserIds = permissionService.getUserRoleIdListByRoleId(Set.of(role.getId()));
        List<Long> enabledAssignedUserIds = assignedUserIds.stream()
                .filter(enabledUserMap::containsKey)
                .sorted()
                .toList();
        if (CollUtil.isNotEmpty(assignedUserIds)) {
            // The default selection size applies only to an unassigned role.
            // Preserve an explicit assignment made by the tenant administrator.
            if (assignedUserIds.size() != enabledAssignedUserIds.size()) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, definition.defaultRoleName());
            }
            return enabledAssignedUserIds;
        }
        List<AdminUserDO> selectedUsers = selectDeterministicAttachmentUsers(definition, enabledUsers);
        for (AdminUserDO user : selectedUsers) {
            Set<Long> nextRoleIds = new LinkedHashSet<>(permissionService.getDirectRoleIds(user.getId()));
            if (nextRoleIds.add(role.getId())) {
                permissionService.assignUserRole(user.getId(), nextRoleIds,
                        "工艺路线批记录附件默认上传角色初始化",
                        "mes.route.batch-attachment.user-role:" + user.getId() + ":" + role.getId());
            }
        }
        return selectedUsers.stream()
                .map(AdminUserDO::getId)
                .filter(Objects::nonNull)
                .sorted()
                .toList();
    }

    private List<AdminUserDO> selectDeterministicAttachmentUsers(BatchRecordAttachmentDefinition definition,
                                                                 List<AdminUserDO> enabledUsers) {
        int maxCount = Math.min(BATCH_RECORD_ATTACHMENT_MAX_USERS, enabledUsers.size());
        int countRange = maxCount - BATCH_RECORD_ATTACHMENT_MIN_USERS + 1;
        int selectedCount = BATCH_RECORD_ATTACHMENT_MIN_USERS
                + Math.floorMod(Objects.hash(TenantContextHolder.getTenantId(), definition.defaultRoleCode()), countRange);
        return enabledUsers.stream()
                .sorted(Comparator
                        .comparingInt((AdminUserDO user) -> Math.floorMod(
                                Objects.hash(TenantContextHolder.getTenantId(), definition.defaultRoleCode(), user.getId()),
                                Integer.MAX_VALUE))
                        .thenComparing(AdminUserDO::getId))
                .limit(selectedCount)
                .toList();
    }

    private Map<Long, AdminUserDO> loadEnabledCurrentTenantUserMap() {
        return convertMap(loadEnabledCurrentTenantUsers(), AdminUserDO::getId);
    }

    private List<AdminUserDO> loadEnabledCurrentTenantUsers() {
        return adminUserService.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()).stream()
                .filter(user -> user.getId() != null)
                .filter(user -> CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus()))
                .collect(Collectors.toMap(AdminUserDO::getId, user -> user, (left, right) -> left, LinkedHashMap::new))
                .values()
                .stream()
                .sorted(Comparator.comparing(AdminUserDO::getId))
                .toList();
    }

    private List<Long> resolveDefaultRoleAssignedEnabledUserIds(RoleDO role,
                                                                Map<Long, AdminUserDO> enabledUserMap) {
        return resolveDefaultRoleAssignedEnabledUserIds(
                role == null ? null : role.getId(), enabledUserMap, Collections.emptyMap());
    }

    private List<Long> resolveDefaultRoleAssignedEnabledUserIds(Long roleId,
                                                                Map<Long, AdminUserDO> enabledUserMap,
                                                                Map<Long, List<Long>> assignedUserIdsByRoleId) {
        if (roleId == null) {
            return Collections.emptyList();
        }
        List<Long> assignedUserIds = assignedUserIdsByRoleId.get(roleId);
        if (assignedUserIds != null) {
            return assignedUserIds.stream()
                    .filter(enabledUserMap::containsKey)
                    .sorted()
                    .toList();
        }
        return permissionService.getUserRoleIdListByRoleId(Set.of(roleId)).stream()
                .filter(enabledUserMap::containsKey)
                .sorted()
                .toList();
    }

    private Long resolveBatchRecordAttachmentDefaultRoleId(String candidateSourceType, List<Long> candidateSourceIds) {
        if (!CANDIDATE_SOURCE_TYPE_ROLE.equals(candidateSourceType) || CollUtil.isEmpty(candidateSourceIds)) {
            return null;
        }
        return candidateSourceIds.get(0);
    }

    private List<String> resolveBatchRecordAttachmentCandidateSourceNames(
            String sourceType,
            List<Long> sourceIds,
            List<String> configuredNames,
            Map<Long, AdminUserDO> enabledUserMap) {
        List<String> names = normalizeCandidateSourceNames(configuredNames);
        if (!names.isEmpty()) {
            return names;
        }
        if (CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            return sourceIds.stream()
                    .map(enabledUserMap::get)
                    .filter(Objects::nonNull)
                    .map(this::formatUserSnapshotName)
                    .toList();
        }
        return roleService.getRoleList(sourceIds).stream()
                .filter(Objects::nonNull)
                .map(this::formatRoleSnapshotName)
                .toList();
    }

    private List<Long> normalizeBatchRecordAttachmentCandidateSourceIds(List<Long> ids) {
        List<Long> normalized = ids == null ? Collections.emptyList()
                : ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, "负责人为空");
        }
        return normalized;
    }

    private String normalizeBatchRecordAttachmentCandidateSourceType(String candidateSourceType) {
        String normalized = StrUtil.trim(candidateSourceType);
        if (CANDIDATE_SOURCE_TYPE_USER.equals(normalized)
                || CANDIDATE_SOURCE_TYPE_USERS.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_USERS;
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_ROLE;
        }
        throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, candidateSourceType);
    }

    private void validateBatchRecordAttachmentCandidateSource(String sourceType,
                                                              List<Long> sourceIds,
                                                              Map<Long, AdminUserDO> enabledUserMap) {
        if (CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            boolean allEnabledCurrentTenantUsers = sourceIds.stream().allMatch(enabledUserMap::containsKey);
            if (!allEnabledCurrentTenantUsers) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, sourceIds);
            }
            return;
        }
        roleService.validateRoleList(sourceIds);
    }

    private List<String> parseBatchRecordAttachmentCandidateSourceNames(Object rawValue) {
        if (rawValue == null) {
            return Collections.emptyList();
        }
        if (rawValue instanceof JSONArray array) {
            return normalizeCandidateSourceNames(array.stream()
                    .map(value -> value == null ? null : String.valueOf(value))
                    .toList());
        }
        if (rawValue instanceof List<?> list) {
            return normalizeCandidateSourceNames(list.stream()
                    .map(value -> value == null ? null : String.valueOf(value))
                    .toList());
        }
        String text = StrUtil.trim(String.valueOf(rawValue));
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        if (text.startsWith("[") && text.endsWith("]")) {
            return normalizeCandidateSourceNames(JSON.parseArray(text, String.class));
        }
        return normalizeCandidateSourceNames(List.of(text));
    }

    private boolean isBatchRecordAttachmentCode(String attachmentCode) {
        return BATCH_RECORD_ATTACHMENT_DEFINITIONS.stream()
                .anyMatch(definition -> definition.code().equals(attachmentCode));
    }

    private String formatRoleSnapshotName(RoleDO role) {
        if (role == null) {
            return "";
        }
        if (StrUtil.isNotBlank(role.getName()) && StrUtil.isNotBlank(role.getCode())) {
            return role.getName() + "（" + role.getCode() + "）";
        }
        return StrUtil.blankToDefault(role.getName(), role.getCode());
    }

    private String formatUserSnapshotName(AdminUserDO user) {
        if (user == null) {
            return "";
        }
        if (StrUtil.isNotBlank(user.getNickname()) && StrUtil.isNotBlank(user.getUsername())) {
            return user.getNickname() + "（" + user.getUsername() + "）";
        }
        return StrUtil.blankToDefault(user.getNickname(),
                StrUtil.blankToDefault(user.getUsername(), String.valueOf(user.getId())));
    }

    private void requireRouteBatchRecordConfigEditAbility(MesProRouteDO route, String actionName) {
        permissionGateService.requireAbility(new MesProEdhrPermissionGateCommand()
                .setObjectType("ROUTE")
                .setObjectId(String.valueOf(route.getId()))
                .setAbility("ROUTE_EDIT")
                .setRouteId(route.getId())
                .setPermissionCode("mes:pro-route:batch-record-config:update")
                .setActionName(actionName));
    }

    private MesProRouteFlowProcessConfigDO findHistoricalProcessConfig(
            MesProRouteFlowConfigDO flowConfig, Long routeId, Long currentRouteProcessId, String useType) {
        return routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(routeId, useType).stream()
                .filter(config -> MesProRouteFlowContextMatcher.isProcessConfigOwnedBy(
                        flowConfig, config, routeId, useType))
                .filter(config -> config.getRouteProcessId() != null)
                .filter(config -> Objects.equals(currentRouteProcessId,
                        routeProcessService.resolveCurrentRouteProcess(
                                config.getRouteProcessId(), routeId, null).getId()))
                .findFirst()
                .orElse(null);
    }

    private void validateBatchProcessConfig(MesProRouteFlowConfigTypeEnum flowConfigType,
                                            MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        if (saveConfig.getProductionQuantityFactor() != null
                && saveConfig.getProductionQuantityFactor().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_PRODUCTION_QUANTITY_FACTOR_INVALID, saveConfig.getRouteProcessId());
        }
        if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH) {
            return;
        }
        resolveExecutionMode(flowConfigType, saveConfig.getExecutionMode());
        validateRouteProcessMaterialIds(saveConfig);
    }

    private List<Long> normalizeRouteProcessMaterialIds(List<Long> materialIds) {
        if (CollUtil.isEmpty(materialIds)) {
            return Collections.emptyList();
        }
        return materialIds.stream()
                .filter(Objects::nonNull)
                .filter(materialId -> materialId > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream()
                .toList();
    }

    private void validateRouteProcessMaterialIds(MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        MesRouteMaterialGroups.validate(saveConfig.getInputMaterialIds(), saveConfig.getInputMaterialGroups(),
                saveConfig.getOutputMaterialIds(), saveConfig.getOutputMaterialGroups(), saveConfig.getOutputCompletionMode());
        List<Long> inputMaterialIds = normalizeRouteProcessMaterialIds(saveConfig.getInputMaterialIds());
        List<Long> outputMaterialIds = normalizeRouteProcessMaterialIds(saveConfig.getOutputMaterialIds());
        saveConfig.setInputMaterialIds(inputMaterialIds);
        InputReplacements.validate(inputMaterialIds, saveConfig.getInputReplacements(), itemService::getItemByCode);
        if (saveConfig.getInputReplacements() != null && saveConfig.getInputReplacements().isEmpty()) {
            saveConfig.setInputReplacements(null);
        }
        saveConfig.setInputBalanceClasses(InputBalanceClasses.resolve(inputMaterialIds, saveConfig.getInputBalanceClasses()));
        saveConfig.setOutputMaterialIds(outputMaterialIds);
        saveConfig.setOutputCompletionMode(MesOutputCompletionRule.mode(
                saveConfig.getOutputCompletionMode(), outputMaterialIds.size()));
        saveConfig.setOutputMaterialQuantityFactors(normalizeOutputMaterialQuantityFactors(
                outputMaterialIds, saveConfig.getOutputMaterialQuantityFactors()));
        Set<Long> materialIds = new LinkedHashSet<>();
        materialIds.addAll(inputMaterialIds);
        materialIds.addAll(outputMaterialIds);
        if (CollUtil.isEmpty(materialIds)) {
            return;
        }
        if (itemService.getItemMap(materialIds).size() != materialIds.size()) {
            throw exception(MD_ITEM_NOT_EXISTS);
        }
    }

    private Map<Long, BigDecimal> normalizeOutputMaterialQuantityFactors(
            List<Long> outputMaterialIds, Map<Long, BigDecimal> factors) {
        Map<Long, BigDecimal> configured = factors == null ? Collections.emptyMap() : factors;
        Map<Long, BigDecimal> normalized = new LinkedHashMap<>();
        for (Long id : outputMaterialIds) {
            BigDecimal factor = configured.getOrDefault(id, MesRouteOutputFactors.DEFAULT_FACTOR);
            if (id == null || id <= 0 || factor == null || factor.signum() <= 0 || normalized.putIfAbsent(id, factor) != null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, id);
            }
        }
        if (!normalized.keySet().containsAll(configured.keySet())) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, "outputMaterialQuantityFactors");
        }
        return normalized;
    }

    private Map<Long, BigDecimal> parseOutputMaterialQuantityFactors(Object raw) {
        if (raw == null) return Collections.emptyMap();
        if (!(raw instanceof JSONObject object)) throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, "outputMaterialQuantityFactors");
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        object.forEach((key, value) -> {
            try {
                Long id = Long.valueOf(key);
                if (!String.valueOf(id).equals(key)
                        || result.putIfAbsent(id, new BigDecimal(String.valueOf(value))) != null) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, "outputMaterialQuantityFactors");
                }
            } catch (NumberFormatException ex) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, "outputMaterialQuantityFactors");
            }
        });
        return result;
    }

    void validateGlobalFormBindingGroups(List<MesProRouteFlowProcessConfigSaveReqVO> processConfigs,
                                         Set<Long> validRouteProcessIds) {
        if (CollUtil.isEmpty(processConfigs) || CollUtil.isEmpty(validRouteProcessIds)) {
            return;
        }
        Map<String, Map<Long, MesProRouteFlowFormBindingSaveReqVO>> groupMembers = new LinkedHashMap<>();
        for (MesProRouteFlowProcessConfigSaveReqVO processConfig : processConfigs) {
            if (processConfig == null || processConfig.getRouteProcessId() == null
                    || CollUtil.isEmpty(processConfig.getFormBindings())) {
                continue;
            }
            for (MesProRouteFlowFormBindingSaveReqVO binding : processConfig.getFormBindings()) {
                if (binding == null || StrUtil.isBlank(binding.getGlobalSyncKey())) {
                    continue;
                }
                String groupKey = StrUtil.trim(binding.getGlobalSyncKey());
                Map<Long, MesProRouteFlowFormBindingSaveReqVO> members =
                        groupMembers.computeIfAbsent(groupKey, key -> new LinkedHashMap<>());
                if (members.putIfAbsent(processConfig.getRouteProcessId(), binding) != null) {
                    throw exception(PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_DUPLICATE, groupKey);
                }
            }
        }
        for (Map.Entry<String, Map<Long, MesProRouteFlowFormBindingSaveReqVO>> entry : groupMembers.entrySet()) {
            String groupKey = entry.getKey();
            Map<Long, MesProRouteFlowFormBindingSaveReqVO> members = entry.getValue();
            if (!members.keySet().containsAll(validRouteProcessIds) || members.size() != validRouteProcessIds.size()) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_INCOMPLETE, groupKey);
            }
            MesProRouteFlowFormBindingSaveReqVO standard = null;
            for (Long routeProcessId : validRouteProcessIds) {
                MesProRouteFlowFormBindingSaveReqVO binding = members.get(routeProcessId);
                if (binding == null) {
                    throw exception(PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_INCOMPLETE, groupKey);
                }
                if (standard == null) {
                    standard = binding;
                    continue;
                }
                if (!isSameGlobalFormBindingEditableConfig(standard, binding)) {
                    throw exception(PRO_ROUTE_FLOW_CONFIG_GLOBAL_FORM_GROUP_INCONSISTENT, groupKey);
                }
            }
        }
    }

    private boolean isSameGlobalFormBindingEditableConfig(MesProRouteFlowFormBindingSaveReqVO left,
                                                          MesProRouteFlowFormBindingSaveReqVO right) {
        return Objects.equals(left.getFormTemplateId(), right.getFormTemplateId())
                && Objects.equals(normalizeString(left.getFormTemplateName()), normalizeString(right.getFormTemplateName()))
                && Objects.equals(resolveComparableFormSlotType(left), resolveComparableFormSlotType(right))
                && Objects.equals(resolveComparableInstanceScope(left), resolveComparableInstanceScope(right))
                && Objects.equals(normalizeString(left.getSharedFormKey()), normalizeString(right.getSharedFormKey()))
                && Objects.equals(normalizeString(left.getFillableScopeJson()), normalizeString(right.getFillableScopeJson()))
                && Objects.equals(resolveComparableRecordCategory(left), resolveComparableRecordCategory(right))
                && Objects.equals(resolveComparableValidationProfile(left), resolveComparableValidationProfile(right))
                && Objects.equals(left.getRecordbookEnabled(), right.getRecordbookEnabled())
                && Objects.equals(left.getPermissionScopeId(), right.getPermissionScopeId())
                && Objects.equals(resolveComparableRequiredPolicy(left), resolveComparableRequiredPolicy(right))
                && Objects.equals(normalizeString(left.getRequiredConditionJson()), normalizeString(right.getRequiredConditionJson()))
                && Objects.equals(resolveComparableOwnerRoleKey(left), resolveComparableOwnerRoleKey(right))
                && Objects.equals(resolveComparableArchiveVisibility(left), resolveComparableArchiveVisibility(right))
                && Objects.equals(normalizeString(left.getCandidateSourceType()), normalizeString(right.getCandidateSourceType()))
                && Objects.equals(left.getCandidateSourceIds(), right.getCandidateSourceIds())
                && Objects.equals(left.getCandidateSourceNames(), right.getCandidateSourceNames())
                && Objects.equals(normalizeString(left.getRemark()), normalizeString(right.getRemark()));
    }

    private String resolveComparableFormSlotType(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getFormSlotType()), SLOT_TYPE_MAIN);
    }

    private String resolveComparableInstanceScope(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getInstanceScope()), "PROCESS");
    }

    private String resolveComparableRecordCategory(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getRecordCategory()), RECORD_CATEGORY_BATCH);
    }

    private String resolveComparableValidationProfile(MesProRouteFlowFormBindingSaveReqVO binding) {
        String recordCategory = resolveComparableRecordCategory(binding);
        String defaultProfile = RECORD_CATEGORY_INTERNAL.equals(recordCategory)
                ? VALIDATION_PROFILE_INTERNAL : VALIDATION_PROFILE_BATCH;
        return StrUtil.blankToDefault(StrUtil.trim(binding.getValidationProfile()), defaultProfile);
    }

    private String resolveComparableRequiredPolicy(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getRequiredPolicy()), REQUIRED_POLICY_REQUIRED);
    }

    private String resolveComparableOwnerRoleKey(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getOwnerRoleKey()), OWNER_ROLE_PRODUCTION);
    }

    private String resolveComparableArchiveVisibility(MesProRouteFlowFormBindingSaveReqVO binding) {
        return StrUtil.blankToDefault(StrUtil.trim(binding.getArchiveVisibility()), ARCHIVE_VISIBILITY_FINAL_DHR);
    }

    private String normalizeString(String value) {
        return StrUtil.blankToDefault(StrUtil.trim(value), null);
    }

    private String resolveExecutionMode(MesProRouteFlowConfigTypeEnum flowConfigType, String executionMode) {
        String normalized = StrUtil.blankToDefault(StrUtil.trim(executionMode), EXECUTION_MODE_SEQUENTIAL);
        if (EXECUTION_MODE_SEQUENTIAL.equals(normalized) || EXECUTION_MODE_PARALLEL.equals(normalized)) {
            return normalized;
        }
        throw exception(PRO_ROUTE_FLOW_CONFIG_EXECUTION_MODE_INVALID);
    }

    private BigDecimal resolveProductionQuantityFactor(Long routeProcessId, BigDecimal factor) {
        if (factor == null) {
            return DEFAULT_PRODUCTION_QUANTITY_FACTOR;
        }
        if (factor.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_PRODUCTION_QUANTITY_FACTOR_INVALID, routeProcessId);
        }
        return factor.setScale(6, RoundingMode.HALF_UP);
    }

    private String resolveRouteFlowPermissionCode(MesProRouteFlowConfigTypeEnum flowConfigType) {
        if (flowConfigType == MesProRouteFlowConfigTypeEnum.SCHEDULE) {
            return "mes:pro-route:schedule-config:update";
        }
        if (flowConfigType == MesProRouteFlowConfigTypeEnum.BATCH) {
            return "mes:pro-route:batch-record-config:update";
        }
        throw exception(PRO_ROUTE_FLOW_TYPE_INVALID);
    }

    private void replaceBatchRecordReports(MesProRouteDO route, MesProRouteFlowConfigTypeEnum flowConfigType,
                                           MesProRouteFlowProcessConfigDO processConfig,
                                           MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        Map<String, Long> existingPermissionScopeIds = loadExistingPermissionScopeIds(
                processConfig, flowConfigType);
        routeFlowProcessBatchRecordMapper.deleteByRouteProcessIdAndUseType(
                processConfig.getRouteProcessId(), flowConfigType.getType());
        if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH) {
            return;
        }
        List<MesProRouteFlowBatchRecordSaveReqVO> reports = normalizeBatchRecordReports(saveConfig);
        Map<String, MesProBatchRecordReportDO> reportMap = loadReportMap(reports.stream()
                .map(MesProRouteFlowBatchRecordSaveReqVO::getBatchRecordReportId)
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        for (MesProRouteFlowBatchRecordSaveReqVO report : reports) {
            Long permissionScopeId = resolvePermissionScopeId(report, existingPermissionScopeIds);
            String batchRecordReportId = StrUtil.trim(report.getBatchRecordReportId());
            MesProBatchRecordReportDO metadata = reportMap.get(batchRecordReportId);
            if (metadata == null || metadata.getBatchRecordDefinitionId() == null
                    || metadata.getBatchRecordVersionId() == null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_NOT_EXISTS);
            }
            String formSlotType = resolveConfiguredFormSlotType(report, metadata);
            String instanceScope = resolveInstanceScope(report.getInstanceScope());
            validateSharedFormBinding(instanceScope, report);
            String recordCategory = resolveRecordCategory(report.getRecordCategory(), formSlotType);
            String validationProfile = resolveValidationProfile(recordCategory, report.getValidationProfile());
            Boolean recordbookEnabled = resolveRecordbookEnabled(report.getRecordbookEnabled(), recordCategory);
            String requiredPolicy = resolveRequiredPolicy(report.getRequiredPolicy());
            String archiveVisibility = resolveArchiveVisibility(report.getArchiveVisibility());
            String ownerRoleKey = resolveOwnerRoleKey(report.getOwnerRoleKey(), formSlotType);
            String slotConfigSnapshotHash = buildSlotConfigSnapshotHash(route.getId(), processConfig.getRouteProcessId(),
                    report, permissionScopeId, formSlotType, requiredPolicy, archiveVisibility,
                    recordCategory, validationProfile);
            routeFlowProcessBatchRecordMapper.insert(MesProRouteFlowProcessBatchRecordDO.builder()
                    .routeFlowProcessConfigId(processConfig.getId())
                    .routeId(route.getId())
                    .routeProcessId(processConfig.getRouteProcessId())
                    .useType(flowConfigType.getType())
                    .batchRecordReportId(batchRecordReportId)
                    .batchRecordDefinitionId(metadata.getBatchRecordDefinitionId())
                    .batchRecordVersionId(metadata.getBatchRecordVersionId())
                    .formSlotType(formSlotType)
                    .instanceScope(instanceScope)
                    .sharedFormKey(StrUtil.blankToDefault(StrUtil.trim(report.getSharedFormKey()), null))
                    .fillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(report.getFillableScopeJson()), null))
                    .recordCategory(recordCategory)
                    .validationProfile(validationProfile)
                    .recordbookEnabled(recordbookEnabled)
                    .permissionScopeId(permissionScopeId)
                    .recordCategorySnapshotHash(buildRecordCategorySnapshotHash(route.getId(),
                            processConfig.getRouteProcessId(), report, permissionScopeId,
                            recordCategory, validationProfile))
                    .requiredPolicy(requiredPolicy)
                    .requiredConditionJson(StrUtil.blankToDefault(StrUtil.trim(report.getRequiredConditionJson()), null))
                    .ownerRoleKey(ownerRoleKey)
                    .archiveVisibility(archiveVisibility)
                    .slotConfigSnapshotHash(slotConfigSnapshotHash)
                    .reportSort(report.getReportSort())
                    .remark(report.getRemark())
                    .build());
        }
        insertDynamicFormBindings(route, flowConfigType, processConfig, saveConfig);
    }

    private void insertDynamicFormBindings(MesProRouteDO route, MesProRouteFlowConfigTypeEnum flowConfigType,
                                           MesProRouteFlowProcessConfigDO processConfig,
                                           MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        List<MesProRouteFlowFormBindingSaveReqVO> bindings =
                resolveAndNormalizeFormBindings(route.getId(), saveConfig);
        for (int index = 0; index < bindings.size(); index++) {
            MesProRouteFlowFormBindingSaveReqVO binding = bindings.get(index);
            String formSlotType = resolveConfiguredFormSlotType(binding);
            String recordCategory = resolveRecordCategory(binding.getRecordCategory(), formSlotType);
            String validationProfile = resolveValidationProfile(recordCategory, binding.getValidationProfile());
            Boolean recordbookEnabled = resolveRecordbookEnabled(binding.getRecordbookEnabled(), recordCategory);
            String requiredPolicy = resolveRequiredPolicy(binding.getRequiredPolicy());
            String ownerRoleKey = resolveOwnerRoleKey(binding.getOwnerRoleKey(), formSlotType);
            String archiveVisibility = resolveArchiveVisibility(binding.getArchiveVisibility());
            routeFlowProcessBatchRecordMapper.insert(MesProRouteFlowProcessBatchRecordDO.builder()
                    .routeFlowProcessConfigId(processConfig.getId())
                    .routeId(route.getId())
                    .routeProcessId(processConfig.getRouteProcessId())
                    .useType(flowConfigType.getType())
                    .batchRecordReportId(null)
                    .batchRecordDefinitionId(null)
                    .batchRecordVersionId(null)
                    .formSlotType(formSlotType)
                    .formBindingKey(resolveFormBindingKey(processConfig.getRouteProcessId(), binding, index + 1))
                    .globalSyncKey(binding.getGlobalSyncKey())
                    .formTemplateId(binding.getFormTemplateId())
                    .formTemplateNameSnapshot(StrUtil.trim(binding.getFormTemplateName()))
                    .lastPublishedTemplateVersionId(binding.getLastPublishedTemplateVersionId())
                    .lastPublishedTemplateVersionNo(StrUtil.trim(binding.getLastPublishedTemplateVersionNo()))
                    .instanceScope(resolveInstanceScope(binding.getInstanceScope()))
                    .sharedFormKey(StrUtil.blankToDefault(StrUtil.trim(binding.getSharedFormKey()), null))
                    .fillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(binding.getFillableScopeJson()), null))
                    .recordCategory(recordCategory)
                    .validationProfile(validationProfile)
                    .recordbookEnabled(recordbookEnabled)
                    .permissionScopeId(binding.getPermissionScopeId())
                    .recordCategorySnapshotHash(binding.getRecordCategorySnapshotHash())
                    .requiredPolicy(requiredPolicy)
                    .requiredConditionJson(StrUtil.blankToDefault(StrUtil.trim(binding.getRequiredConditionJson()), null))
                    .ownerRoleKey(ownerRoleKey)
                    .archiveVisibility(archiveVisibility)
                    .slotConfigSnapshotHash(binding.getSlotConfigSnapshotHash())
                    .candidateSourceType(binding.getCandidateSourceType())
                    .candidateSourceIds(joinCandidateSourceIds(binding.getCandidateSourceIds()))
                    .candidateSourceNames(JSON.toJSONString(normalizeCandidateSourceNames(binding.getCandidateSourceNames())))
                    .reportSort(binding.getReportSort())
                    .remark(binding.getRemark())
                    .build());
        }
    }

    private String joinCandidateSourceIds(List<Long> candidateSourceIds) {
        if (CollUtil.isEmpty(candidateSourceIds)) {
            return null;
        }
        return candidateSourceIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private Map<String, Long> loadExistingPermissionScopeIds(
            MesProRouteFlowProcessConfigDO processConfig,
            MesProRouteFlowConfigTypeEnum flowConfigType) {
        if (flowConfigType != MesProRouteFlowConfigTypeEnum.BATCH || processConfig == null
                || processConfig.getRouteProcessId() == null) {
            return Collections.emptyMap();
        }
        return routeFlowProcessBatchRecordMapper.selectListByRouteProcessIdsAndUseType(
                        List.of(processConfig.getRouteProcessId()), flowConfigType.getType())
                .stream()
                .filter(record -> isOwnedByProcessConfig(record, processConfig,
                        processConfig.getRouteId(), flowConfigType.getType()))
                .filter(record -> StrUtil.isNotBlank(record.getBatchRecordReportId())
                        && record.getPermissionScopeId() != null)
                .collect(Collectors.toMap(record -> StrUtil.trim(record.getBatchRecordReportId()),
                        MesProRouteFlowProcessBatchRecordDO::getPermissionScopeId, (left, right) -> left,
                        LinkedHashMap::new));
    }

    private boolean isOwnedByProcessConfig(MesProRouteFlowProcessBatchRecordDO record,
                                           MesProRouteFlowProcessConfigDO processConfig,
                                           Long routeId,
                                           String useType) {
        return record != null && processConfig != null
                && Objects.equals(record.getRouteFlowProcessConfigId(), processConfig.getId())
                && Objects.equals(record.getRouteId(), routeId)
                && Objects.equals(processConfig.getRouteId(), routeId)
                && Objects.equals(record.getRouteProcessId(), processConfig.getRouteProcessId())
                && Objects.equals(record.getUseType(), useType)
                && Objects.equals(processConfig.getUseType(), useType);
    }

    private Long resolvePermissionScopeId(MesProRouteFlowBatchRecordSaveReqVO report,
                                          Map<String, Long> existingPermissionScopeIds) {
        if (report.getPermissionScopeId() != null) {
            return report.getPermissionScopeId();
        }
        return existingPermissionScopeIds.get(StrUtil.trim(report.getBatchRecordReportId()));
    }

    private List<MesProRouteFlowBatchRecordSaveReqVO> normalizeBatchRecordReports(
            MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        if (CollUtil.isEmpty(saveConfig.getBatchRecordReports())) {
            return Collections.emptyList();
        }
        return saveConfig.getBatchRecordReports().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(MesProRouteFlowBatchRecordSaveReqVO::getReportSort,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
    }

    private List<MesProRouteFlowFormBindingSaveReqVO> normalizeFormBindings(
            MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        if (saveConfig == null || CollUtil.isEmpty(saveConfig.getFormBindings())) {
            return Collections.emptyList();
        }
        return saveConfig.getFormBindings().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(MesProRouteFlowFormBindingSaveReqVO::getReportSort,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
    }

    private List<MesProRouteFlowBatchRecordSaveReqVO> resolveAndNormalizeBatchRecordReports(
            MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        List<MesProRouteFlowBatchRecordSaveReqVO> reports = normalizeBatchRecordReports(saveConfig);
        if (reports.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> reportIds = new LinkedHashSet<>();
        for (MesProRouteFlowBatchRecordSaveReqVO report : reports) {
            String reportId = StrUtil.trim(report.getBatchRecordReportId());
            if (StrUtil.isBlank(reportId)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_NOT_EXISTS);
            }
            if (!reportIds.add(reportId)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_DUPLICATE);
            }
        }
        Map<String, MesProBatchRecordReportDO> reportMap = loadReportMap(reportIds);
        if (reportMap.size() != reportIds.size()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_REPORT_NOT_EXISTS);
        }
        List<MesProRouteFlowBatchRecordSaveReqVO> normalized = new ArrayList<>(reports.size());
        for (MesProRouteFlowBatchRecordSaveReqVO report : reports) {
            String reportId = StrUtil.trim(report.getBatchRecordReportId());
            String formSlotType = resolveConfiguredFormSlotType(report, reportMap.get(reportId));
            String instanceScope = resolveInstanceScope(report.getInstanceScope());
            validateSharedFormBinding(instanceScope, report);
            String recordCategory = resolveRecordCategory(report.getRecordCategory(), formSlotType);
            String validationProfile = resolveValidationProfile(recordCategory, report.getValidationProfile());
            String requiredPolicy = resolveRequiredPolicy(report.getRequiredPolicy());
            if (REQUIRED_POLICY_CONDITIONAL_REQUIRED.equals(requiredPolicy)
                    && StrUtil.isBlank(report.getRequiredConditionJson())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING);
            }
            normalized.add(new MesProRouteFlowBatchRecordSaveReqVO()
                    .setBatchRecordReportId(reportId)
                    .setFormSlotType(formSlotType)
                    .setInstanceScope(instanceScope)
                    .setSharedFormKey(StrUtil.blankToDefault(StrUtil.trim(report.getSharedFormKey()), null))
                    .setFillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(report.getFillableScopeJson()), null))
                    .setRecordCategory(recordCategory)
                    .setValidationProfile(validationProfile)
                    .setRecordbookEnabled(resolveRecordbookEnabled(report.getRecordbookEnabled(), recordCategory))
                    .setPermissionScopeId(report.getPermissionScopeId())
                    .setRequiredPolicy(requiredPolicy)
                    .setRequiredConditionJson(StrUtil.blankToDefault(
                            StrUtil.trim(report.getRequiredConditionJson()), null))
                    .setOwnerRoleKey(resolveOwnerRoleKey(report.getOwnerRoleKey(), formSlotType))
                    .setArchiveVisibility(resolveArchiveVisibility(report.getArchiveVisibility()))
                    .setSlotConfigSnapshotHash(report.getSlotConfigSnapshotHash())
                    .setReportSort(report.getReportSort())
                    .setRemark(report.getRemark()));
        }
        return normalized;
    }

    private List<MesProRouteFlowFormBindingSaveReqVO> resolveAndNormalizeFormBindings(
            Long routeId,
            MesProRouteFlowProcessConfigSaveReqVO saveConfig) {
        List<MesProRouteFlowFormBindingSaveReqVO> bindings = normalizeFormBindings(saveConfig);
        if (bindings.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> templateIds = new LinkedHashSet<>();
        List<MesProRouteFlowFormBindingSaveReqVO> normalized = new ArrayList<>(bindings.size());
        for (int index = 0; index < bindings.size(); index++) {
            MesProRouteFlowFormBindingSaveReqVO binding = bindings.get(index);
            if (binding.getFormTemplateId() == null
                    || binding.getReportSort() == null || binding.getReportSort() <= 0) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_REQUIRED);
            }
            if (!templateIds.add(binding.getFormTemplateId())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_DUPLICATE);
            }
            FormTemplateVersionDO publishedVersion = resolveLatestPublishedTemplateVersion(binding.getFormTemplateId());
            String formSlotType = resolveConfiguredFormSlotType(binding);
            String instanceScope = resolveInstanceScope(binding.getInstanceScope());
            validateSharedFormBinding(instanceScope, binding);
            String recordCategory = resolveRecordCategory(binding.getRecordCategory(), formSlotType);
            String validationProfile = resolveValidationProfile(recordCategory, binding.getValidationProfile());
            Boolean recordbookEnabled = resolveRecordbookEnabled(binding.getRecordbookEnabled(), recordCategory);
            String requiredPolicy = resolveRequiredPolicy(binding.getRequiredPolicy());
            if (REQUIRED_POLICY_CONDITIONAL_REQUIRED.equals(requiredPolicy)
                    && StrUtil.isBlank(binding.getRequiredConditionJson())) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING);
            }
            String candidateSourceType = resolveCandidateSourceType(binding);
            List<Long> candidateSourceIds = normalizeCandidateSourceIds(binding);
            validateFormBindingCandidateSource(binding, candidateSourceType, candidateSourceIds);
            String archiveVisibility = resolveArchiveVisibility(binding.getArchiveVisibility());
            MesProRouteFlowFormBindingSaveReqVO normalizedBinding = new MesProRouteFlowFormBindingSaveReqVO()
                    .setFormBindingKey(resolveFormBindingKey(saveConfig.getRouteProcessId(), binding, index + 1))
                    .setGlobalSyncKey(binding.getGlobalSyncKey())
                    .setFormTemplateId(binding.getFormTemplateId())
                    .setFormTemplateName(StrUtil.trim(publishedVersion.getTemplateName()))
                    .setFormSlotType(formSlotType)
                    .setLastPublishedTemplateVersionId(publishedVersion.getId())
                    .setLastPublishedTemplateVersionNo(StrUtil.trim(publishedVersion.getVersionNo()))
                    .setInstanceScope(instanceScope)
                    .setSharedFormKey(StrUtil.blankToDefault(StrUtil.trim(binding.getSharedFormKey()), null))
                    .setFillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(binding.getFillableScopeJson()), null))
                    .setRecordCategory(recordCategory)
                    .setValidationProfile(validationProfile)
                    .setRecordbookEnabled(recordbookEnabled)
                    .setPermissionScopeId(binding.getPermissionScopeId())
                    .setRequiredPolicy(requiredPolicy)
                    .setRequiredConditionJson(StrUtil.blankToDefault(StrUtil.trim(binding.getRequiredConditionJson()), null))
                    .setOwnerRoleKey(resolveOwnerRoleKey(binding.getOwnerRoleKey(), formSlotType))
                    .setArchiveVisibility(archiveVisibility)
                    .setCandidateSourceType(candidateSourceType)
                    .setCandidateSourceIds(candidateSourceIds)
                    .setCandidateSourceNames(normalizeCandidateSourceNames(binding.getCandidateSourceNames()))
                    .setReportSort(binding.getReportSort())
                    .setRemark(binding.getRemark());
            normalizedBinding.setRecordCategorySnapshotHash(buildRecordCategorySnapshotHash(
                    routeId, saveConfig.getRouteProcessId(), normalizedBinding));
            normalizedBinding.setSlotConfigSnapshotHash(buildSlotConfigSnapshotHash(
                    routeId, saveConfig.getRouteProcessId(), normalizedBinding));
            normalized.add(normalizedBinding);
        }
        return normalized;
    }

    private FormTemplateVersionDO resolveLatestPublishedTemplateVersion(Long templateId) {
        FormTemplateVersionDO publishedVersion = formTemplateVersionMapper.selectLatestPublishedByTemplateId(
                TenantContextHolder.getRequiredTenantId(), templateId);
        if (publishedVersion == null || publishedVersion.getId() == null) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_PUBLISHED_VERSION_NOT_EXISTS, templateId);
        }
        return publishedVersion;
    }

    private String resolveFormBindingKey(Long routeProcessId, MesProRouteFlowFormBindingSaveReqVO binding,
                                          int defaultSort) {
        String configuredKey = StrUtil.trim(binding.getFormBindingKey());
        if (StrUtil.isNotBlank(configuredKey)) {
            return configuredKey;
        }
        Long templateId = binding.getFormTemplateId();
        if (routeProcessId == null || templateId == null) {
            return "FB_" + defaultSort;
        }
        return "FB_" + routeProcessId + "_" + templateId;
    }

    private String resolveCandidateSourceType(MesProRouteFlowFormBindingSaveReqVO binding) {
        return normalizeCandidateSourceTypeOptional(binding.getCandidateSourceType(),
                binding.getFormBindingKey());
    }

    private String normalizeCandidateSourceTypeOptional(String candidateSourceType) {
        return normalizeCandidateSourceTypeOptional(candidateSourceType, "unknown");
    }

    private String normalizeCandidateSourceTypeOptional(String candidateSourceType, String formBindingKey) {
        String normalized = StrUtil.trim(candidateSourceType);
        if (StrUtil.isBlank(normalized)) {
            return null;
        }
        if (CANDIDATE_SOURCE_TYPE_USER.equals(normalized)
                || CANDIDATE_SOURCE_TYPE_USERS.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_USERS;
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE.equals(normalized)) {
            return CANDIDATE_SOURCE_TYPE_ROLE;
        }
        throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_FILLER_SOURCE_INVALID, formBindingKey, normalized);
    }

    private List<Long> normalizeCandidateSourceIds(MesProRouteFlowFormBindingSaveReqVO binding) {
        List<Long> ids = binding.getCandidateSourceIds() == null
                ? Collections.emptyList() : binding.getCandidateSourceIds();
        List<Long> normalized = ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
        return normalized;
    }

    private List<String> normalizeCandidateSourceNames(List<String> names) {
        if (CollUtil.isEmpty(names)) {
            return Collections.emptyList();
        }
        return names.stream()
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .distinct()
                .toList();
    }

    private void validateFormBindingCandidateSource(MesProRouteFlowFormBindingSaveReqVO binding,
                                                    String candidateSourceType,
                                                    List<Long> candidateSourceIds) {
        if (StrUtil.isBlank(candidateSourceType) || candidateSourceIds.size() != 1) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_FILLER_REQUIRED, binding.getFormBindingKey());
        }
        if (CANDIDATE_SOURCE_TYPE_USERS.equals(candidateSourceType)) {
            adminUserApi.validateUserList(candidateSourceIds);
            return;
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE.equals(candidateSourceType)) {
            roleApi.validRoleList(candidateSourceIds);
            return;
        }
        throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_FILLER_SOURCE_INVALID,
                binding.getFormBindingKey(), candidateSourceType);
    }

    private List<Long> parseCandidateSourceIds(Object rawValue) {
        if (rawValue == null) {
            return Collections.emptyList();
        }
        if (rawValue instanceof JSONArray array) {
            return array.stream()
                    .map(value -> value == null ? null : Long.valueOf(String.valueOf(value)))
                    .filter(Objects::nonNull)
                    .toList();
        }
        if (rawValue instanceof List<?> list) {
            return list.stream()
                    .map(value -> value == null ? null : Long.valueOf(String.valueOf(value)))
                    .filter(Objects::nonNull)
                    .toList();
        }
        String text = StrUtil.trim(String.valueOf(rawValue));
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        return java.util.Arrays.stream(text.split(","))
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .map(Long::valueOf)
                .toList();
    }

    private List<String> parseCandidateSourceNames(Object rawValue) {
        if (rawValue == null) {
            return Collections.emptyList();
        }
        if (rawValue instanceof JSONArray array) {
            return array.stream().map(String::valueOf).toList();
        }
        if (rawValue instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        String text = StrUtil.trim(String.valueOf(rawValue));
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        return JSON.parseArray(text, String.class);
    }

    private List<Long> parseCandidateSourceIdSnapshot(String rawValue) {
        return parseCandidateSourceIds(rawValue);
    }

    private List<String> parseCandidateSourceNameSnapshot(String rawValue) {
        return parseCandidateSourceNames(rawValue);
    }

    private Map<String, MesProBatchRecordReportDO> loadReportMap(Set<String> reportIds) {
        if (CollUtil.isEmpty(reportIds)) {
            return Collections.emptyMap();
        }
        return convertMap(batchRecordReportMapper.selectListByReportIds(reportIds), MesProBatchRecordReportDO::getReportId);
    }

    private List<MesProRouteFlowBatchRecordRespVO> toBatchRecordRespList(
            List<MesProRouteFlowProcessBatchRecordDO> records,
            Map<String, MesProBatchRecordReportDO> reportMap) {
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        return records.stream()
                .filter(record -> StrUtil.isNotBlank(record.getBatchRecordReportId()))
                .sorted(Comparator.comparing(MesProRouteFlowProcessBatchRecordDO::getReportSort,
                        Comparator.nullsLast(Integer::compareTo)))
                .map(record -> {
                    MesProBatchRecordReportDO report = reportMap.get(record.getBatchRecordReportId());
                    MesProRouteFlowBatchRecordRespVO vo = new MesProRouteFlowBatchRecordRespVO();
                    vo.setBatchRecordReportId(record.getBatchRecordReportId());
                    vo.setBatchRecordReportCode(report == null ? null : report.getReportCode());
                    vo.setBatchRecordReportName(report == null ? null : report.getReportName());
                    vo.setBatchRecordDefinitionId(record.getBatchRecordDefinitionId());
                    vo.setBatchRecordVersionId(record.getBatchRecordVersionId());
                    vo.setFormSlotType(resolveFormSlotType(record, report));
                    vo.setInstanceScope(resolveExistingInstanceScope(record));
                    vo.setSharedFormKey(record.getSharedFormKey());
                    vo.setFillableScopeJson(record.getFillableScopeJson());
                    vo.setRecordCategory(resolveExistingRecordCategory(record));
                    vo.setValidationProfile(resolveExistingValidationProfile(record));
                    vo.setRecordbookEnabled(resolveRecordbookEnabled(record.getRecordbookEnabled(), vo.getRecordCategory()));
                    vo.setPermissionScopeId(record.getPermissionScopeId());
                    vo.setRequiredPolicy(resolveExistingRequiredPolicy(record));
                    vo.setRequiredConditionJson(record.getRequiredConditionJson());
                    vo.setOwnerRoleKey(record.getOwnerRoleKey());
                    vo.setArchiveVisibility(resolveExistingArchiveVisibility(record));
                    vo.setSlotConfigSnapshotHash(record.getSlotConfigSnapshotHash());
                    vo.setReportSort(record.getReportSort());
                    vo.setRemark(record.getRemark());
                    return vo;
                })
                .toList();
    }

    private List<MesProRouteFlowFormBindingRespVO> toFormBindingRespList(
            List<MesProRouteFlowProcessBatchRecordDO> records) {
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        return records.stream()
                .filter(this::isDynamicFormBindingRecord)
                .sorted(Comparator.comparing(MesProRouteFlowProcessBatchRecordDO::getReportSort,
                        Comparator.nullsLast(Integer::compareTo)))
                .map(record -> {
                    MesProRouteFlowFormBindingRespVO vo = new MesProRouteFlowFormBindingRespVO();
                    vo.setFormBindingKey(record.getFormBindingKey());
                    vo.setGlobalSyncKey(record.getGlobalSyncKey());
                    String formSlotType = resolveFormSlotType(record, null);
                    vo.setFormSlotType(formSlotType);
                    vo.setFormTemplateId(record.getFormTemplateId());
                    vo.setFormTemplateName(record.getFormTemplateNameSnapshot());
                    vo.setLastPublishedTemplateVersionId(record.getLastPublishedTemplateVersionId());
                    vo.setLastPublishedTemplateVersionNo(record.getLastPublishedTemplateVersionNo());
                    vo.setInstanceScope(resolveExistingInstanceScope(record));
                    vo.setSharedFormKey(record.getSharedFormKey());
                    vo.setFillableScopeJson(record.getFillableScopeJson());
                    vo.setRecordCategory(resolveRecordCategory(record.getRecordCategory(), formSlotType));
                    vo.setValidationProfile(resolveValidationProfile(vo.getRecordCategory(), record.getValidationProfile()));
                    vo.setRecordbookEnabled(resolveRecordbookEnabled(record.getRecordbookEnabled(), vo.getRecordCategory()));
                    vo.setPermissionScopeId(record.getPermissionScopeId());
                    vo.setRequiredPolicy(resolveExistingRequiredPolicy(record));
                    vo.setRequiredConditionJson(record.getRequiredConditionJson());
                    vo.setOwnerRoleKey(resolveOwnerRoleKey(record.getOwnerRoleKey(), formSlotType));
                    vo.setArchiveVisibility(resolveExistingArchiveVisibility(record));
                    vo.setSlotConfigSnapshotHash(record.getSlotConfigSnapshotHash());
                    vo.setCandidateSourceType(normalizeCandidateSourceTypeOptional(record.getCandidateSourceType()));
                    vo.setCandidateSourceIds(parseCandidateSourceIdSnapshot(record.getCandidateSourceIds()));
                    vo.setCandidateSourceNames(parseCandidateSourceNameSnapshot(record.getCandidateSourceNames()));
                    vo.setReportSort(record.getReportSort());
                    vo.setRemark(record.getRemark());
                    return vo;
                })
                .toList();
    }

    private boolean isDynamicFormBindingRecord(MesProRouteFlowProcessBatchRecordDO record) {
        return record != null
                && StrUtil.isBlank(record.getBatchRecordReportId())
                && record.getFormTemplateId() != null;
    }

    private MesProRouteFlowConfigTypeEnum validateUseType(String useType) {
        MesProRouteFlowConfigTypeEnum flowConfigType = MesProRouteFlowConfigTypeEnum.valueOfType(useType);
        if (flowConfigType == null) {
            throw exception(PRO_ROUTE_FLOW_TYPE_INVALID);
        }
        return flowConfigType;
    }

    private void validateRecordCategory(String recordCategory, String formSlotType) {
        String category = StrUtil.blankToDefault(StrUtil.trim(recordCategory), defaultRecordCategory(formSlotType));
        if (!RECORD_CATEGORY_BATCH.equals(category) && !RECORD_CATEGORY_INTERNAL.equals(category)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_RECORD_CATEGORY_INVALID);
        }
    }

    private String resolveRecordCategory(String recordCategory, String formSlotType) {
        validateRecordCategory(recordCategory, formSlotType);
        return StrUtil.blankToDefault(StrUtil.trim(recordCategory), defaultRecordCategory(formSlotType));
    }

    private String defaultRecordCategory(String formSlotType) {
        return SLOT_TYPE_MAIN.equals(MesProBatchRecordFormSlotType.normalize(formSlotType))
                ? RECORD_CATEGORY_BATCH : RECORD_CATEGORY_INTERNAL;
    }

    private void validateValidationProfile(String recordCategory, String validationProfile) {
        String category = StrUtil.trim(recordCategory);
        String expectedProfile = RECORD_CATEGORY_INTERNAL.equals(category)
                ? VALIDATION_PROFILE_INTERNAL : VALIDATION_PROFILE_BATCH;
        String profile = StrUtil.blankToDefault(StrUtil.trim(validationProfile), expectedProfile);
        if (!expectedProfile.equals(profile)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_VALIDATION_PROFILE_MISMATCH);
        }
    }

    private String resolveValidationProfile(String recordCategory, String validationProfile) {
        validateValidationProfile(recordCategory, validationProfile);
        String expectedProfile = RECORD_CATEGORY_INTERNAL.equals(StrUtil.trim(recordCategory))
                ? VALIDATION_PROFILE_INTERNAL : VALIDATION_PROFILE_BATCH;
        return StrUtil.blankToDefault(StrUtil.trim(validationProfile), expectedProfile);
    }

    private Boolean resolveRecordbookEnabled(Boolean recordbookEnabled, String recordCategory) {
        if (RECORD_CATEGORY_INTERNAL.equals(StrUtil.trim(recordCategory))) {
            return Boolean.FALSE;
        }
        return recordbookEnabled == null ? Boolean.TRUE : recordbookEnabled;
    }

    private String resolveExistingRecordCategory(MesProRouteFlowProcessBatchRecordDO record) {
        String formSlotType = MesProBatchRecordFormSlotType.normalize(record.getFormSlotType());
        return resolveRecordCategory(record.getRecordCategory(), formSlotType);
    }

    private String resolveExistingValidationProfile(MesProRouteFlowProcessBatchRecordDO record) {
        String formSlotType = MesProBatchRecordFormSlotType.normalize(record.getFormSlotType());
        String recordCategory = resolveRecordCategory(record.getRecordCategory(), formSlotType);
        return resolveValidationProfile(recordCategory, record.getValidationProfile());
    }

    private String resolveFormSlotType(MesProBatchRecordReportDO report) {
        return MesProBatchRecordFormSlotType.normalize(report == null ? null : report.getFormSlotType());
    }

    private String resolveFormSlotType(MesProRouteFlowProcessBatchRecordDO record, MesProBatchRecordReportDO report) {
        String rawRecordFormSlotType = StrUtil.trim(record == null ? null : record.getFormSlotType());
        if (StrUtil.isNotBlank(rawRecordFormSlotType)) {
            String normalized = MesProBatchRecordFormSlotType.normalize(rawRecordFormSlotType);
            if (StrUtil.isNotBlank(normalized)) {
                return normalized;
            }
        }
        return MesProBatchRecordFormSlotType.normalize(report == null ? null : report.getFormSlotType());
    }

    private String resolveConfiguredFormSlotType(MesProRouteFlowBatchRecordSaveReqVO report) {
        return resolveConfiguredFormSlotType(report, null);
    }

    private String resolveConfiguredFormSlotType(MesProRouteFlowFormBindingSaveReqVO binding) {
        String normalized = MesProBatchRecordFormSlotType.normalize(binding == null ? null : binding.getFormSlotType());
        if (StrUtil.isBlank(normalized)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_SLOT_TYPE_INVALID);
        }
        return normalized;
    }

    private String resolveConfiguredFormSlotType(MesProRouteFlowBatchRecordSaveReqVO report,
                                                 MesProBatchRecordReportDO metadata) {
        String raw = StrUtil.blankToDefault(StrUtil.trim(report.getFormSlotType()),
                metadata == null ? null : StrUtil.trim(metadata.getFormSlotType()));
        String normalized = MesProBatchRecordFormSlotType.normalize(raw);
        if (StrUtil.isBlank(normalized)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_SLOT_TYPE_INVALID);
        }
        return normalized;
    }

    private void validateSlotPolicy(MesProRouteFlowBatchRecordSaveReqVO report, String formSlotType) {
        String requiredPolicy = resolveRequiredPolicy(report.getRequiredPolicy());
        if (REQUIRED_POLICY_CONDITIONAL_REQUIRED.equals(requiredPolicy)
                && StrUtil.isBlank(report.getRequiredConditionJson())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING);
        }
        resolveArchiveVisibility(report.getArchiveVisibility());
    }

    private String resolveOwnerRoleKey(String ownerRoleKey, String formSlotType) {
        String configured = StrUtil.trim(ownerRoleKey);
        if (StrUtil.isNotBlank(configured)) {
            return configured;
        }
        String normalizedFormSlotType = MesProBatchRecordFormSlotType.normalize(formSlotType);
        if (SLOT_TYPE_PROCESS_INSPECTION.equals(normalizedFormSlotType)) {
            return OWNER_ROLE_QUALITY;
        }
        if (SLOT_TYPE_PARAMETER_RECORD.equals(normalizedFormSlotType)) {
            return OWNER_ROLE_EQUIPMENT;
        }
        return OWNER_ROLE_PRODUCTION;
    }

    private String resolveRequiredPolicy(String requiredPolicy) {
        String policy = StrUtil.blankToDefault(StrUtil.trim(requiredPolicy), REQUIRED_POLICY_REQUIRED);
        if (!REQUIRED_POLICY_REQUIRED.equals(policy)
                && !REQUIRED_POLICY_CONDITIONAL_REQUIRED.equals(policy)
                && !REQUIRED_POLICY_OPTIONAL.equals(policy)
                && !REQUIRED_POLICY_SKIPPABLE_CONTROLLED.equals(policy)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_REQUIRED_POLICY_INVALID);
        }
        return policy;
    }

    private String resolveExistingRequiredPolicy(MesProRouteFlowProcessBatchRecordDO record) {
        return resolveRequiredPolicy(record.getRequiredPolicy());
    }

    private String resolveArchiveVisibility(String archiveVisibility) {
        String visibility = StrUtil.blankToDefault(StrUtil.trim(archiveVisibility), ARCHIVE_VISIBILITY_FINAL_DHR);
        if (!ARCHIVE_VISIBILITY_FINAL_DHR.equals(visibility)
                && !ARCHIVE_VISIBILITY_INTERNAL_REVIEW.equals(visibility)
                && !ARCHIVE_VISIBILITY_AUDIT_ONLY.equals(visibility)
                && !ARCHIVE_VISIBILITY_ATTACHMENT_REFERENCE.equals(visibility)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_REQUIRED_POLICY_INVALID);
        }
        return visibility;
    }

    private String resolveExistingArchiveVisibility(MesProRouteFlowProcessBatchRecordDO record) {
        return resolveArchiveVisibility(record.getArchiveVisibility());
    }

    private String buildRecordCategorySnapshotHash(Long routeId, Long routeProcessId,
                                                   MesProRouteFlowBatchRecordSaveReqVO report,
                                                   Long permissionScopeId,
                                                   String recordCategory,
                                                   String validationProfile) {
        return DigestUtil.sha256Hex(String.join("|",
                nullToEmpty(routeId),
                nullToEmpty(routeProcessId),
                StrUtil.nullToEmpty(report.getBatchRecordReportId()),
                StrUtil.nullToEmpty(recordCategory),
                StrUtil.nullToEmpty(validationProfile),
                nullToEmpty(resolveRecordbookEnabled(report.getRecordbookEnabled(), recordCategory)),
                nullToEmpty(permissionScopeId),
                nullToEmpty(report.getReportSort())));
    }

    private String buildRecordCategorySnapshotHash(Long routeId, Long routeProcessId,
                                                   MesProRouteFlowFormBindingSaveReqVO binding) {
        return DigestUtil.sha256Hex(String.join("|",
                nullToEmpty(routeId),
                nullToEmpty(routeProcessId),
                StrUtil.nullToEmpty(binding.getFormBindingKey()),
                nullToEmpty(binding.getFormTemplateId()),
                nullToEmpty(binding.getLastPublishedTemplateVersionId()),
                StrUtil.nullToEmpty(binding.getFormSlotType()),
                StrUtil.nullToEmpty(binding.getRecordCategory()),
                StrUtil.nullToEmpty(binding.getValidationProfile()),
                nullToEmpty(binding.getRecordbookEnabled()),
                nullToEmpty(binding.getPermissionScopeId()),
                nullToEmpty(binding.getReportSort())));
    }

    private String buildSlotConfigSnapshotHash(Long routeId, Long routeProcessId,
                                               MesProRouteFlowBatchRecordSaveReqVO report,
                                                Long permissionScopeId, String formSlotType,
                                                String requiredPolicy, String archiveVisibility,
                                                String recordCategory, String validationProfile) {
        return DigestUtil.sha256Hex(String.join("|",
                nullToEmpty(routeId),
                nullToEmpty(routeProcessId),
                StrUtil.nullToEmpty(report.getBatchRecordReportId()),
                StrUtil.nullToEmpty(formSlotType),
                StrUtil.nullToEmpty(recordCategory),
                StrUtil.nullToEmpty(validationProfile),
                nullToEmpty(resolveRecordbookEnabled(report.getRecordbookEnabled(), recordCategory)),
                nullToEmpty(permissionScopeId),
                StrUtil.nullToEmpty(requiredPolicy),
                StrUtil.nullToEmpty(report.getRequiredConditionJson()),
                StrUtil.nullToEmpty(report.getOwnerRoleKey()),
                StrUtil.nullToEmpty(archiveVisibility),
                nullToEmpty(report.getReportSort()),
                StrUtil.nullToEmpty(resolveInstanceScope(report.getInstanceScope())),
                StrUtil.nullToEmpty(report.getSharedFormKey()),
                StrUtil.nullToEmpty(report.getFillableScopeJson())));
    }

    private String buildSlotConfigSnapshotHash(Long routeId, Long routeProcessId,
                                               MesProRouteFlowFormBindingSaveReqVO binding) {
        return DigestUtil.sha256Hex(String.join("|",
                nullToEmpty(routeId),
                nullToEmpty(routeProcessId),
                StrUtil.nullToEmpty(binding.getFormBindingKey()),
                nullToEmpty(binding.getFormTemplateId()),
                nullToEmpty(binding.getLastPublishedTemplateVersionId()),
                StrUtil.nullToEmpty(binding.getFormSlotType()),
                StrUtil.nullToEmpty(binding.getRecordCategory()),
                StrUtil.nullToEmpty(binding.getValidationProfile()),
                nullToEmpty(binding.getRecordbookEnabled()),
                nullToEmpty(binding.getPermissionScopeId()),
                StrUtil.nullToEmpty(binding.getRequiredPolicy()),
                StrUtil.nullToEmpty(binding.getRequiredConditionJson()),
                StrUtil.nullToEmpty(binding.getOwnerRoleKey()),
                StrUtil.nullToEmpty(binding.getArchiveVisibility()),
                nullToEmpty(binding.getReportSort()),
                StrUtil.nullToEmpty(binding.getInstanceScope()),
                StrUtil.nullToEmpty(binding.getSharedFormKey()),
                StrUtil.nullToEmpty(binding.getFillableScopeJson()),
                StrUtil.nullToEmpty(binding.getCandidateSourceType()),
                binding.getCandidateSourceIds() == null ? "" : binding.getCandidateSourceIds().stream()
                        .map(String::valueOf).collect(Collectors.joining(","))));
    }

    private String resolveInstanceScope(String instanceScope) {
        String scope = StrUtil.blankToDefault(StrUtil.trim(instanceScope), "PROCESS");
        if (!"PROCESS".equals(scope) && !"BATCH_SHARED".equals(scope)) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_REQUIRED_POLICY_INVALID);
        }
        return scope;
    }

    private String resolveExistingInstanceScope(MesProRouteFlowProcessBatchRecordDO record) {
        return resolveInstanceScope(record.getInstanceScope());
    }

    private void validateSharedFormBinding(String instanceScope, MesProRouteFlowBatchRecordSaveReqVO report) {
        if (!"BATCH_SHARED".equals(instanceScope)) {
            return;
        }
        if (StrUtil.isBlank(report.getSharedFormKey()) || StrUtil.isBlank(report.getFillableScopeJson())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING);
        }
    }

    private void validateSharedFormBinding(String instanceScope, MesProRouteFlowFormBindingSaveReqVO binding) {
        if (!"BATCH_SHARED".equals(instanceScope)) {
            return;
        }
        if (StrUtil.isBlank(binding.getSharedFormKey()) || StrUtil.isBlank(binding.getFillableScopeJson())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_CONDITION_CONFIG_MISSING);
        }
    }

    private RouteProductionConfigContext requireRouteProductionConfigContext(
            Long routeVersionId, Long routeProcessId) {
        if (routeVersionId == null || routeProcessId == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        MesProRouteVersionDO version = routeVersionMapper.selectById(routeVersionId);
        if (version == null || StrUtil.isBlank(version.getRouteSnapshotJson())
                || StrUtil.isBlank(version.getRouteSnapshotSha256())) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        JSONObject snapshot = JSON.parseObject(version.getRouteSnapshotJson());
        JSONObject configSnapshots = snapshot == null ? null : snapshot.getJSONObject("configSnapshots");
        if (configSnapshots == null
                || !Objects.equals(1, configSnapshots.getInteger("productionProcessConfigSchemaVersion"))) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        JSONArray productionConfigs = configSnapshots.getJSONArray("productionProcessConfigs");
        if (productionConfigs == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        JSONObject processConfig = null;
        for (Object raw : productionConfigs) {
            JSONObject candidate = requireProductionConfigObject(raw, "productionProcessConfigs[]");
            if (Objects.equals(routeProcessId, candidate.getLong("routeProcessId"))) {
                if (processConfig != null) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
                processConfig = candidate;
            }
        }
        if (processConfig == null || processConfig.getLong("processId") == null
                || processConfig.getJSONArray("lossReasons") == null
                || processConfig.getJSONArray("deviceSelectionGroups") == null
                || processConfig.getJSONArray("parameterRules") == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        JSONObject flowGraph = configSnapshots.getJSONObject("flowGraph");
        JSONArray nodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        Long configuredProcessId = processConfig.getLong("processId");
        boolean matchingNode = nodes != null && nodes.stream()
                .map(raw -> requireProductionConfigObject(raw, "flowGraph.nodes[]"))
                .anyMatch(node -> Objects.equals(routeProcessId, node.getLong("routeProcessId"))
                        && Objects.equals(configuredProcessId, node.getLong("processId")));
        if (!matchingNode) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        return new RouteProductionConfigContext(version, productionConfigs, processConfig);
    }

    private static JSONObject requireProductionConfigObject(Object raw, String field) {
        if (!(raw instanceof JSONObject object)) {
            throw new IllegalArgumentException(field + " must be an object");
        }
        return object;
    }

    private static Set<Long> collectProductionConfigDeviceIds(JSONObject processConfig) {
        Set<Long> deviceIds = new LinkedHashSet<>();
        Set<String> groupKeys = new LinkedHashSet<>();
        for (Object raw : processConfig.getJSONArray("deviceSelectionGroups")) {
            JSONObject group = requireProductionConfigObject(raw, "deviceSelectionGroups[]");
            String groupKey = group.getString("deviceGroupKey");
            String selectionMode = group.getString("selectionMode");
            JSONArray ids = group.getJSONArray("deviceIds");
            if (StrUtil.isBlank(groupKey) || !groupKeys.add(groupKey)
                    || (!"SINGLE".equals(selectionMode) && !"MULTIPLE".equals(selectionMode))
                    || ids == null || ids.isEmpty()) {
                throw new IllegalArgumentException("设备选择组配置不完整：" + groupKey);
            }
            for (Object rawId : ids) {
                Long deviceId = rawId == null ? null : Long.valueOf(String.valueOf(rawId));
                if (deviceId == null || deviceId <= 0 || !deviceIds.add(deviceId)) {
                    throw new IllegalArgumentException("设备选择组设备身份缺失或重复：" + deviceId);
                }
            }
        }
        return deviceIds;
    }

    private static Map<Long, List<JSONObject>> productionParameterRulesByDeviceId(
            JSONObject processConfig, Set<Long> deviceIds) {
        Map<Long, List<JSONObject>> result = new LinkedHashMap<>();
        Set<String> keys = new LinkedHashSet<>();
        for (Object raw : processConfig.getJSONArray("parameterRules")) {
            JSONObject rule = requireProductionConfigObject(raw, "parameterRules[]");
            Long deviceId = rule.getLong("deviceId");
            String parameterCode = requireNormalizedParameterCode(rule.getString("parameterCode"));
            if (!deviceIds.contains(deviceId) || !keys.add(deviceId + "|" + parameterCode)) {
                throw new IllegalArgumentException("设备参数身份不存在或重复：" + deviceId + "|" + parameterCode);
            }
            result.computeIfAbsent(deviceId, ignored -> new ArrayList<>()).add(rule);
        }
        result.values().forEach(rules -> rules.sort(Comparator
                .comparing(rule -> requireNormalizedParameterCode(rule.getString("parameterCode")))));
        return result;
    }

    private static String requireNormalizedParameterCode(String parameterCode) {
        String normalized = cn.iocoder.yudao.module.mes.service.pro.processpool.team
                .MesDeviceParameterSnapshotCodec.normalizeCode(parameterCode);
        if (normalized == null) {
            throw new IllegalArgumentException("设备参数编码不能为空");
        }
        return normalized;
    }

    private void assertDeviceMappedToProductionConfig(JSONObject processConfig, Long deviceId) {
        if (!collectProductionConfigDeviceIds(processConfig).contains(deviceId)) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED,
                    "routeProductionConfig.deviceId=" + deviceId);
        }
    }

    private void saveProductionProcessConfigs(RouteProductionConfigContext context, String expectedSnapshotSha256) {
        routeCandidateConfigService.saveConfigSnapshots(context.version().getId(), expectedSnapshotSha256, Map.of(
                "productionProcessConfigSchemaVersion", 1,
                "productionProcessConfigs", context.productionConfigs()));
    }

    private MesProRouteProcessDeviceParameterDeviceRespVO toRouteDeviceParameterDeviceRespFromSnapshot(
            MesProcessPoolTeamDeviceDO device, List<JSONObject> rules) {
        return new MesProRouteProcessDeviceParameterDeviceRespVO()
                .setDeviceId(device.getId())
                .setDeviceCode(device.getDeviceCode())
                .setDeviceName(device.getDeviceName())
                .setDeviceStatus(device.getDeviceStatus())
                .setParameters(rules == null ? Collections.emptyList() : rules.stream()
                        .map(this::toRouteDeviceParameterRespFromSnapshot)
                        .toList());
    }

    private MesProRouteDeviceParameterRespVO toRouteDeviceParameterRespFromSnapshot(JSONObject rule) {
        return new MesProRouteDeviceParameterRespVO()
                .setRuleId(null)
                .setParameterCode(requireNormalizedParameterCode(rule.getString("parameterCode")))
                .setParameterName(rule.getString("parameterName"))
                .setUnit(rule.getString("unit"))
                .setValueType(rule.getString("valueType"))
                .setStandardText(rule.getString("standardText"))
                .setValidationMode(rule.getString("validationMode"))
                .setRanges(rule.getJSONArray("ranges") == null ? null : rule.getJSONArray("ranges")
                        .toJavaList(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange.class))
                .setLowerLimit(rule.getBigDecimal("lowerLimit"))
                .setTargetValue(rule.getBigDecimal("defaultValue"))
                .setUpperLimit(rule.getBigDecimal("upperLimit"))
                .setOptionValues(parseRouteDeviceParameterOptionValues(rule.getString("optionValuesJson")))
                .setDefaultText(rule.getString("defaultText"))
                .setDecimalScale(rule.getInteger("decimalScale"));
    }

    private record RouteProductionConfigContext(
            MesProRouteVersionDO version, JSONArray productionConfigs, JSONObject processConfig) {
    }

    private MesProRouteProcessDO requireRouteProcessForDeviceParameter(Long routeProcessId) {
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectById(routeProcessId);
        if (routeProcess == null || routeProcess.getProcessId() == null) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_PROCESS_REQUIRED);
        }
        return routeProcess;
    }

    private List<MesProcessPoolTeamProcessDeviceDO> selectEnabledProcessDeviceBindings(Long processId) {
        if (processId == null) {
            return Collections.emptyList();
        }
        return processDeviceMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolTeamProcessDeviceDO>()
                .eq(MesProcessPoolTeamProcessDeviceDO::getProcessId, processId)
                .eq(MesProcessPoolTeamProcessDeviceDO::getEnabled, Boolean.TRUE)
                .orderByAsc(MesProcessPoolTeamProcessDeviceDO::getId));
    }

    private Map<Long, List<MesProcessPoolDeviceParameterRuleDO>> selectRouteDeviceParameterRules(
            MesProRouteProcessDO routeProcess, Set<Long> deviceIds) {
        if (deviceIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return deviceParameterRuleMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolDeviceParameterRuleDO>()
                        .eq(MesProcessPoolDeviceParameterRuleDO::getRouteProcessId, routeProcess.getId())
                        .eq(MesProcessPoolDeviceParameterRuleDO::getProcessId, routeProcess.getProcessId())
                        .in(MesProcessPoolDeviceParameterRuleDO::getDeviceId, deviceIds)
                        .eq(MesProcessPoolDeviceParameterRuleDO::getEnabled, Boolean.TRUE)
                        .orderByAsc(MesProcessPoolDeviceParameterRuleDO::getDeviceId)
                        .orderByAsc(MesProcessPoolDeviceParameterRuleDO::getParameterCode)
                        .orderByAsc(MesProcessPoolDeviceParameterRuleDO::getId))
                .stream()
                .collect(Collectors.groupingBy(MesProcessPoolDeviceParameterRuleDO::getDeviceId,
                        LinkedHashMap::new, Collectors.toList()));
    }

    private MesProRouteProcessDeviceParameterDeviceRespVO toRouteDeviceParameterDeviceResp(
            MesProcessPoolTeamDeviceDO device, List<MesProcessPoolDeviceParameterRuleDO> rules) {
        return new MesProRouteProcessDeviceParameterDeviceRespVO()
                .setDeviceId(device.getId())
                .setDeviceCode(device.getDeviceCode())
                .setDeviceName(device.getDeviceName())
                .setDeviceStatus(device.getDeviceStatus())
                .setParameters(rules == null ? Collections.emptyList() : rules.stream()
                        .map(this::toRouteDeviceParameterResp)
                        .toList());
    }

    private MesProRouteDeviceParameterRespVO toRouteDeviceParameterResp(MesProcessPoolDeviceParameterRuleDO rule) {
        return new MesProRouteDeviceParameterRespVO()
                .setRuleId(rule.getId())
                .setParameterCode(rule.getParameterCode())
                .setParameterName(rule.getParameterName())
                .setUnit(rule.getUnit())
                .setValueType(rule.getValueType())
                .setStandardText(rule.getStandardText())
                .setLowerLimit(rule.getLowerLimit())
                .setTargetValue(rule.getDefaultValue())
                .setUpperLimit(rule.getUpperLimit())
                .setOptionValues(parseRouteDeviceParameterOptionValues(rule.getOptionValuesJson()))
                .setDefaultText(rule.getDefaultText())
                .setDecimalScale(rule.getDecimalScale());
    }

    @Override
    public List<MesProRouteProcessDeviceParameterDeviceRespVO> getRouteDeviceOptions() {
        return teamDeviceMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolTeamDeviceDO>()
                        .eq(MesProcessPoolTeamDeviceDO::getEnabled, Boolean.TRUE)
                        .eq(MesProcessPoolTeamDeviceDO::getDeviceStatus, DEVICE_STATUS_ENABLED)
                        .orderByAsc(MesProcessPoolTeamDeviceDO::getDeviceCode)
                        .orderByAsc(MesProcessPoolTeamDeviceDO::getId)).stream()
                .map(device -> toRouteDeviceParameterDeviceRespFromSnapshot(device, List.of()))
                .toList();
    }

    private MesProcessPoolTeamDeviceDO requireRouteDevice(Long deviceId) {
        MesProcessPoolTeamDeviceDO device = teamDeviceMapper.selectById(deviceId);
        if (device == null) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED, "deviceId=" + deviceId);
        }
        if (!Boolean.TRUE.equals(device.getEnabled()) || !DEVICE_STATUS_ENABLED.equals(device.getDeviceStatus())) {
            throw exception(PRO_PROCESS_POOL_TEAM_DEVICE_UNAVAILABLE, device.getId(), device.getDeviceStatus());
        }
        return device;
    }

    private void assertDeviceMappedToRouteProcess(MesProRouteProcessDO routeProcess, MesProcessPoolTeamDeviceDO device) {
        boolean mapped = selectEnabledProcessDeviceBindings(routeProcess.getProcessId()).stream()
                .anyMatch(binding -> Objects.equals(binding.getDeviceId(), device.getId())
                        && Objects.equals(binding.getLeaderUserId(), device.getLeaderUserId()));
        if (!mapped) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED, "processDeviceBinding");
        }
    }

    private void validateRouteDeviceParameterRule(MesProRouteDeviceParameterRuleSaveReqVO reqVO,
                                                  List<String> optionValues,
                                                  String defaultText) {
        if (reqVO == null || reqVO.getRouteProcessId() == null || reqVO.getDeviceId() == null
                || StrUtil.isBlank(reqVO.getParameterCode()) || StrUtil.isBlank(reqVO.getParameterName())
                || StrUtil.isBlank(reqVO.getValueType()) || StrUtil.isBlank(reqVO.getStandardText())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeDeviceParameterRule");
        }
        String valueType = reqVO.getValueType();
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_TEXT_STANDARD.equals(valueType)) {
            if (reqVO.getLowerLimit() != null || reqVO.getUpperLimit() != null || reqVO.getTargetValue() != null) {
                throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, reqVO.getParameterCode());
            }
            return;
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_SELECT.equals(valueType)) {
            if (reqVO.getLowerLimit() != null || reqVO.getUpperLimit() != null || reqVO.getTargetValue() != null
                    || optionValues.isEmpty() || defaultText == null || !optionValues.contains(defaultText)) {
                throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, reqVO.getParameterCode());
            }
            return;
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_BOOLEAN.equals(valueType)) {
            BigDecimal targetValue = reqVO.getTargetValue();
            boolean binaryDefault = targetValue != null && (BigDecimal.ZERO.compareTo(targetValue) == 0
                    || BigDecimal.ONE.compareTo(targetValue) == 0);
            if (reqVO.getLowerLimit() != null || reqVO.getUpperLimit() != null || !binaryDefault
                    || !optionValues.isEmpty() || defaultText != null || reqVO.getDecimalScale() != null) {
                throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, reqVO.getParameterCode());
            }
            return;
        }
        if (!DEVICE_PARAMETER_NUMERIC_VALUE_TYPES.contains(valueType)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeDeviceParameterRule.valueType");
        }
        if (reqVO.getDecimalScale() != null && (reqVO.getDecimalScale() < 0 || reqVO.getDecimalScale() > 6)) {
            throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, reqVO.getParameterCode());
        }
        validateRouteDeviceParameterRange(reqVO.getParameterCode(), reqVO.getLowerLimit(),
                reqVO.getUpperLimit(), reqVO.getTargetValue());
    }

    private void validateRouteDeviceParameterRange(String parameterCode, BigDecimal lowerLimit,
                                                   BigDecimal upperLimit, BigDecimal targetValue) {
        if (lowerLimit != null && upperLimit != null && lowerLimit.compareTo(upperLimit) > 0) {
            throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, parameterCode);
        }
        if (targetValue != null && lowerLimit != null && targetValue.compareTo(lowerLimit) < 0) {
            throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, parameterCode);
        }
        if (targetValue != null && upperLimit != null && targetValue.compareTo(upperLimit) > 0) {
            throw exception(PRO_PROCESS_POOL_DEVICE_PARAMETER_LIMIT_INVALID, parameterCode);
        }
    }

    private List<String> normalizeRouteDeviceParameterOptionValues(List<String> values) {
        if (values == null) {
            return Collections.emptyList();
        }
        return values.stream()
                .map(this::normalizeRouteDeviceParameterText)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream()
                .toList();
    }

    private List<String> parseRouteDeviceParameterOptionValues(String optionValuesJson) {
        if (StrUtil.isBlank(optionValuesJson)) {
            return Collections.emptyList();
        }
        return JSON.parseArray(optionValuesJson, String.class).stream()
                .map(this::normalizeRouteDeviceParameterText)
                .filter(Objects::nonNull)
                .toList();
    }

    private String normalizeRouteDeviceParameterText(String value) {
        String trimmed = StrUtil.trim(value);
        return StrUtil.isBlank(trimmed) ? null : trimmed;
    }

    private String nullToEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private MesProRouteDO validateRouteExists(Long routeId) {
        MesProRouteDO route = routeMapper.selectById(routeId);
        if (route == null) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_ROUTE_REQUIRED);
        }
        return route;
    }

}
