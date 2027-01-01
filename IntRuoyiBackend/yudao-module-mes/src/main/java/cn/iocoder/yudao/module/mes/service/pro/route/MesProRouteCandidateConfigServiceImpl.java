package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE;

/**
 * 工艺路线候选版本配置快照服务实现。
 */
@Service
@Validated
public class MesProRouteCandidateConfigServiceImpl implements MesProRouteCandidateConfigService {
    @jakarta.annotation.Resource private MesInternalReportingSettingService internalReporting;

    private static final String SNAPSHOT_CONFIGS_KEY = "configSnapshots";
    private static final String DEVICE_STATUS_ENABLED = "ENABLED";
    private static final Set<String> NUMERIC_PARAMETER_VALUE_TYPES = Set.of(
            MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER,
            MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_DECIMAL);

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService craftService;
    @Resource
    private MesProRouteVersionMapper routeVersionMapper;
    @Resource
    private MesProRouteDeviceIdentitySnapshotService deviceIdentitySnapshots;
    @Resource
    private MesProcessPoolTeamDeviceMapper teamDeviceMapper;
    @Resource
    private MesProRouteMapper routeMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.lossreason.MesProLossReasonService lossReasonService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RouteNameSaveReceipt saveRouteName(Long candidateRouteVersionId, String expectedRouteSnapshotSha256, String name) {
        if (StrUtil.isBlank(name)) {
            throw cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid("名称不能为空");
        }
        if (StrUtil.isBlank(expectedRouteSnapshotSha256)) {
            throw exception(PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, candidateRouteVersionId);
        }
        return saveConfigSnapshotsInternal(candidateRouteVersionId, expectedRouteSnapshotSha256, Map.of(), name.trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfigSnapshot(Long candidateRouteVersionId, String configKey, Object configSnapshot) {
        if (StrUtil.isBlank(configKey) || configSnapshot == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
        }
        saveConfigSnapshots(candidateRouteVersionId, Map.of(configKey, configSnapshot));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfigSnapshots(Long candidateRouteVersionId, Map<String, Object> incomingConfigSnapshots) {
        saveConfigSnapshotsInternal(candidateRouteVersionId, null, incomingConfigSnapshots);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfigSnapshots(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                    Map<String, Object> incomingConfigSnapshots) {
        if (StrUtil.isBlank(expectedRouteSnapshotSha256)) {
            throw exception(PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, candidateRouteVersionId);
        }
        saveConfigSnapshotsInternal(candidateRouteVersionId, expectedRouteSnapshotSha256, incomingConfigSnapshots);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void migrateProductionConfigSnapshots(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                                 Map<String, Object> configSnapshots) {
        if (StrUtil.isBlank(expectedRouteSnapshotSha256)) {
            throw exception(PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, candidateRouteVersionId);
        }
        if (configSnapshots == null || !configSnapshots.keySet().equals(Set.of(
                "productionProcessConfigSchemaVersion", "productionProcessConfigs"))) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
        }
        saveConfigSnapshotsInternal(candidateRouteVersionId, expectedRouteSnapshotSha256, configSnapshots, null, true);
    }

    private RouteNameSaveReceipt saveConfigSnapshotsInternal(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                             Map<String, Object> incomingConfigSnapshots) {
        return saveConfigSnapshotsInternal(candidateRouteVersionId, expectedRouteSnapshotSha256, incomingConfigSnapshots, null);
    }

    private RouteNameSaveReceipt saveConfigSnapshotsInternal(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                             Map<String, Object> incomingConfigSnapshots, String routeName) {
        return saveConfigSnapshotsInternal(candidateRouteVersionId, expectedRouteSnapshotSha256,
                incomingConfigSnapshots, routeName, false);
    }

    private RouteNameSaveReceipt saveConfigSnapshotsInternal(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                             Map<String, Object> incomingConfigSnapshots, String routeName,
                                             boolean migratingProductionConfig) {
        craftService.lockCatalog();
        MesProRouteVersionDO candidate = routeVersionMapper.selectById(candidateRouteVersionId);
        if (candidate == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, candidateRouteVersionId);
        }
        if (Boolean.TRUE.equals(candidate.getActive())
                || !MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT.equals(candidate.getLifecycleStatus())) {
            throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                    candidate.getId(), candidate.getLifecycleStatus());
        }
        craftService.assertEditable(candidate);
        validateSourceActiveVersionStillCurrent(candidate);
        if (expectedRouteSnapshotSha256 != null
                && !Objects.equals(expectedRouteSnapshotSha256, candidate.getRouteSnapshotSha256())) {
            throw exception(PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT, candidate.getId());
        }
        if (incomingConfigSnapshots == null || (incomingConfigSnapshots.isEmpty() && routeName == null)
                || StrUtil.isBlank(candidate.getRouteSnapshotJson())) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidate.getId());
        }

        JSONObject snapshot = JSON.parseObject(candidate.getRouteSnapshotJson());
        if (snapshot == null || snapshot.isEmpty()) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidate.getId());
        }
        if (routeName != null) {
            MesProRouteDO existing = routeMapper.selectByName(routeName);
            if (existing != null && !Objects.equals(existing.getId(), candidate.getRouteId())) {
                throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_NAME_DUPLICATE);
            }
            snapshot.put("routeName", routeName);
            snapshot.put("name", routeName);
            return persistDraftSnapshot(candidate, snapshot);
        }
        JSONObject configSnapshots = snapshot.getJSONObject(SNAPSHOT_CONFIGS_KEY);
        if (configSnapshots == null) {
            configSnapshots = new JSONObject(true);
            snapshot.put(SNAPSHOT_CONFIGS_KEY, configSnapshots);
        }
        JSONObject previousConfigs = JSON.parseObject(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(configSnapshots));
        if (migratingProductionConfig && (previousConfigs.containsKey("productionProcessConfigSchemaVersion")
                || previousConfigs.containsKey("productionProcessConfigs"))) {
            throw cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid(
                    "该版本已存在生产配置快照，不能重复迁移或覆盖已有配置");
        }
        if (incomingConfigSnapshots.containsKey("craftChangeId")) {
            throw cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid("工艺整批升级标识不可直接编辑");
        }
        for (Map.Entry<String, Object> entry : incomingConfigSnapshots.entrySet()) {
            if (StrUtil.isBlank(entry.getKey()) || entry.getValue() == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidate.getId());
            }
            Object jsonSnapshot = JSON.parse(MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(entry.getValue()));
            if (jsonSnapshot == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidate.getId());
            }
            configSnapshots.put(entry.getKey(), jsonSnapshot);
        }
        MesRouteLossCoefficient.read(configSnapshots);
        if (migratingProductionConfig) {
            lossReasonService.validateLegacyBindings(candidate.getRouteId(), configSnapshots);
        } else {
            lossReasonService.validateBindings(previousConfigs, configSnapshots);
        }
        craftService.validateBindingTransitions(previousConfigs, configSnapshots);
        craftService.validateBindings(configSnapshots);
        validateProductionProcessConfigs(candidate.getId(), configSnapshots);
        if (incomingConfigSnapshots.containsKey("productionProcessConfigs")) {
            checkInternalMappings(previousConfigs, configSnapshots);
        }
        validateProductionDevicesExist(candidate.getId(), configSnapshots);

        RouteNameSaveReceipt receipt = persistDraftSnapshot(candidate, snapshot);
        deviceIdentitySnapshots.captureDraft(candidate.getId());
        return receipt;
    }

    private RouteNameSaveReceipt persistDraftSnapshot(MesProRouteVersionDO candidate, JSONObject snapshot) {
        String snapshotJson = MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot);
        if (!new MesProRouteSnapshotCanonicalizer().validateExistingSopBindings(snapshotJson).ready()) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidate.getId());
        }
        MesProRouteVersionDO update = new MesProRouteVersionDO();
        update.setId(candidate.getId());
        update.setActive(Boolean.FALSE);
        update.setLifecycleStatus(candidate.getLifecycleStatus());
        update.setLastSavedBy(getLoginUserId());
        MesProRouteVersionSnapshotIdentityWriter.apply(update, snapshotJson);
        LambdaUpdateWrapper<MesProRouteVersionDO> updateWrapper = new LambdaUpdateWrapper<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getId, candidate.getId())
                .eq(MesProRouteVersionDO::getLifecycleStatus,
                        MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT)
                .eq(MesProRouteVersionDO::getActive, Boolean.FALSE);
        if (candidate.getRouteSnapshotSha256() == null) {
            updateWrapper.isNull(MesProRouteVersionDO::getRouteSnapshotSha256);
        } else {
            updateWrapper.eq(MesProRouteVersionDO::getRouteSnapshotSha256, candidate.getRouteSnapshotSha256());
        }
        if (routeVersionMapper.update(update, updateWrapper) != 1) {
            throw exception(PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT, candidate.getId());
        }
        return new RouteNameSaveReceipt(candidate.getRouteSnapshotSha256(), update.getRouteSnapshotSha256());
    }

    private void checkInternalMappings(JSONObject previous, JSONObject current) {
        var configs = current.getJSONArray("productionProcessConfigs");
        var original = previous.getJSONArray("productionProcessConfigs");
        if (configs == null || (configs.stream().noneMatch(row -> ((JSONObject) row).containsKey("internalProcessMapping"))
                && (original == null || original.stream().noneMatch(row -> ((JSONObject) row).containsKey("internalProcessMapping"))))) {
            return;
        }
        if (internalReporting.isEnabled()) return;
        Map<Long, JSONObject> byNode = new java.util.HashMap<>();
        if (original != null) {
            for (int i = 0; i < original.size(); i++) {
                var row = original.getJSONObject(i);
                byNode.put(row.getLong("routeProcessId"), row);
            }
        }
        for (int i = 0; i < configs.size(); i++) {
            JSONObject row = configs.getJSONObject(i);
            JSONObject before = byNode.get(row.getLong("routeProcessId"));
            Object mapping = before != null && Objects.equals(before.getLong("processId"), row.getLong("processId"))
                    ? before.get("internalProcessMapping") : null;
            if (!row.containsKey("internalProcessMapping") && mapping != null) {
                row.put("internalProcessMapping", mapping);
            } else if (!Objects.equals(mapping, row.get("internalProcessMapping"))) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "内部工序报工已关闭，请刷新工艺流程");
            }
        }
    }

    public static void validateProductionProcessConfigs(Long routeVersionId, JSONObject configSnapshots) {
        if (!configSnapshots.containsKey("productionProcessConfigSchemaVersion")
                && !configSnapshots.containsKey("productionProcessConfigs")) {
            return;
        }
        if (!Objects.equals(1, configSnapshots.getInteger("productionProcessConfigSchemaVersion"))) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        JSONObject flowGraph = configSnapshots.getJSONObject("flowGraph");
        JSONArray nodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        JSONArray configs = configSnapshots.getJSONArray("productionProcessConfigs");
        if (nodes == null || nodes.isEmpty() || configs == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        Map<Long, Long> expectedProcesses = new java.util.LinkedHashMap<>();
        for (Object rawNode : nodes) {
            JSONObject node = requireObject(rawNode, routeVersionId);
            Long routeProcessId = node.getLong("routeProcessId");
            // 新增候选工序通过明确的负数临时编号关联配置，发布投影后才有正式编号。
            if (routeProcessId == null) {
                Long clientRouteProcessId = node.getLong("clientRouteProcessId");
                if (clientRouteProcessId == null || clientRouteProcessId >= 0) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
                routeProcessId = clientRouteProcessId;
            }
            Long processId = node.getLong("processId");
            if (routeProcessId == null || processId == null
                    || expectedProcesses.putIfAbsent(routeProcessId, processId) != null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
            }
        }
        Set<Long> actualRouteProcessIds = new LinkedHashSet<>();
        for (Object rawConfig : configs) {
            JSONObject config = requireObject(rawConfig, routeVersionId);
            Long routeProcessId = config.getLong("routeProcessId");
            Long processId = config.getLong("processId");
            BigDecimal overagePercent = config.getBigDecimal("overagePercent");
            if (!Objects.equals(expectedProcesses.get(routeProcessId), processId)
                    || !actualRouteProcessIds.add(routeProcessId)
                    || overagePercent == null
                    || overagePercent.compareTo(BigDecimal.ZERO) < 0
                    || overagePercent.compareTo(BigDecimal.valueOf(100)) > 0
                    || config.getJSONArray("lossReasons") == null
                    || config.getJSONArray("deviceSelectionGroups") == null
                    || config.getJSONArray("parameterRules") == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
            }
            validateDeviceConfiguration(routeVersionId, config);
        }
        if (!actualRouteProcessIds.equals(expectedProcesses.keySet())) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
    }


    private static void validateDeviceConfiguration(Long routeVersionId, JSONObject config) {
        Set<Long> deviceIds = new LinkedHashSet<>();
        Set<String> groupKeys = new LinkedHashSet<>();
        for (Object rawGroup : config.getJSONArray("deviceSelectionGroups")) {
            JSONObject group = requireObject(rawGroup, routeVersionId);
            String groupKey = group.getString("deviceGroupKey");
            String selectionMode = group.getString("selectionMode");
            JSONArray groupDeviceIds = group.getJSONArray("deviceIds");
            if (StrUtil.isBlank(groupKey) || !groupKeys.add(groupKey)
                    || (!"SINGLE".equals(selectionMode) && !"MULTIPLE".equals(selectionMode))
                    || groupDeviceIds == null || groupDeviceIds.isEmpty()) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
            }
            for (Object rawDeviceId : groupDeviceIds) {
                Long deviceId;
                try {
                    deviceId = rawDeviceId == null ? null : Long.valueOf(String.valueOf(rawDeviceId));
                } catch (NumberFormatException ex) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
                if (deviceId == null || deviceId <= 0 || !deviceIds.add(deviceId)) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
            }
        }
        Set<String> parameterKeys = new LinkedHashSet<>();
        for (Object rawRule : config.getJSONArray("parameterRules")) {
            JSONObject rule = requireObject(rawRule, routeVersionId);
            Long deviceId = rule.getLong("deviceId");
            String parameterCode = cn.iocoder.yudao.module.mes.service.pro.processpool.team
                    .MesDeviceParameterSnapshotCodec.normalizeCode(rule.getString("parameterCode"));
            if (!deviceIds.contains(deviceId)) {
                throw cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid(
                        "工序“" + config.getString("processName") + "”（路线工序ID="
                                + config.getLong("routeProcessId") + "），参数“" + rule.getString("parameterName")
                                + "”（" + rule.getString("parameterCode") + "）：该参数引用的设备未加入本工序设备组"
                                + "（设备ID=" + deviceId + "）");
            }
            if (parameterCode == null || !parameterKeys.add(deviceId + "|" + parameterCode)) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
            }
            validateProductionParameterRule(routeVersionId, config, rule, deviceIds);
        }
    }

    private static void validateProductionParameterRule(Long routeVersionId, JSONObject config,
                                                        JSONObject rule, Set<Long> deviceIds) {
        Long deviceId = rule.getLong("deviceId");
        String valueType = rule.getString("valueType");
        BigDecimal lowerLimit = rule.getBigDecimal("lowerLimit");
        BigDecimal upperLimit = rule.getBigDecimal("upperLimit");
        BigDecimal defaultValue = rule.getBigDecimal("defaultValue");
        Integer decimalScale = rule.getInteger("decimalScale");
        String defaultText = StrUtil.trim(rule.getString("defaultText"));
        List<String> optionValues = parseParameterOptions(rule);
        cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRanges.validate(rule);
        if (!deviceIds.contains(deviceId)
                || !Objects.equals(config.getLong("routeProcessId"), rule.getLong("routeProcessId"))
                || !Objects.equals(config.getLong("processId"), rule.getLong("processId"))
                || StrUtil.isBlank(rule.getString("parameterName"))
                || StrUtil.isBlank(valueType)
                || StrUtil.isBlank(rule.getString("standardText"))) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_TEXT_STANDARD.equals(valueType)) {
            requireNoNumericContract(rule, lowerLimit, upperLimit, defaultValue, decimalScale, optionValues);
            return;
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_SELECT.equals(valueType)) {
            if (optionValues.isEmpty()) {
                throw invalidParameter(rule, "下拉选项", "至少填写一个有效选项");
            }
            if (StrUtil.isBlank(defaultText) || !optionValues.contains(defaultText)) {
                throw invalidParameter(rule, "默认值", "必须选择下拉选项中的值");
            }
            if (lowerLimit != null || upperLimit != null || defaultValue != null || decimalScale != null) {
                throw invalidParameter(rule, "类型配置", "下拉类型不能填写数值上下限、数值默认值或小数位数");
            }
            return;
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_BOOLEAN.equals(valueType)) {
            boolean validDefault = defaultValue != null
                    && (defaultValue.compareTo(BigDecimal.ZERO) == 0
                    || defaultValue.compareTo(BigDecimal.ONE) == 0);
            if (!validDefault) {
                throw invalidParameter(rule, "默认值", "是否类型必须选择“是”或“否”");
            }
            if (lowerLimit != null || upperLimit != null || decimalScale != null
                    || !optionValues.isEmpty() || StrUtil.isNotBlank(defaultText)) {
                throw invalidParameter(rule, "类型配置", "是否类型不能填写数值上下限、小数位数、下拉选项或文本默认值");
            }
            return;
        }
        if (lowerLimit != null && upperLimit != null && lowerLimit.compareTo(upperLimit) > 0) {
            throw invalidParameter(rule, "下限", "不能大于上限");
        }
        if (defaultValue != null && lowerLimit != null && defaultValue.compareTo(lowerLimit) < 0) {
            throw invalidParameter(rule, "目标值（默认值）", "不能小于下限");
        }
        if (defaultValue != null && upperLimit != null && defaultValue.compareTo(upperLimit) > 0) {
            throw invalidParameter(rule, "目标值（默认值）", "不能大于上限");
        }
        if (!NUMERIC_PARAMETER_VALUE_TYPES.contains(valueType)) {
            throw invalidParameter(rule, "类型", "不支持的参数类型");
        }
        if (!optionValues.isEmpty() || StrUtil.isNotBlank(defaultText)) {
            throw invalidParameter(rule, "类型配置", "数值类型不能填写下拉选项或文本默认值");
        }
        if (decimalScale != null && (decimalScale < 0 || decimalScale > 6)) {
            throw invalidParameter(rule, "小数位数", "必须在0到6之间");
        }
        if (MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER.equals(valueType)
                && decimalScale != null && decimalScale != 0) {
            throw invalidParameter(rule, "小数位数", "整数类型只能为0");
        }
    }

    private static cn.iocoder.yudao.framework.common.exception.ServiceException invalidParameter(
            JSONObject rule, String field, String reason) {
        return cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.invalid(
                "参数“" + rule.getString("parameterName") + "”（" + rule.getString("parameterCode")
                        + "）的" + field + "：" + reason);
    }

    private static void requireNoNumericContract(JSONObject rule, BigDecimal lowerLimit,
                                                 BigDecimal upperLimit, BigDecimal defaultValue,
                                                 Integer decimalScale, List<String> optionValues) {
        if (lowerLimit != null || upperLimit != null || defaultValue != null || decimalScale != null
                || !optionValues.isEmpty()) {
            throw invalidParameter(rule, "类型配置", "文本标准类型不能填写数值上下限、数值默认值、小数位数或下拉选项");
        }
    }

    private static List<String> parseParameterOptions(JSONObject rule) {
        String optionValuesJson = rule.getString("optionValuesJson");
        if (StrUtil.isBlank(optionValuesJson)) {
            return List.of();
        }
        List<String> values;
        try {
            values = JSON.parseArray(optionValuesJson, String.class);
        } catch (com.alibaba.fastjson.JSONException ex) {
            throw invalidParameter(rule, "下拉选项", "格式无效，必须为选项数组");
        }
        if (values == null || values.stream().anyMatch(StrUtil::isBlank)) {
            throw invalidParameter(rule, "下拉选项", "不能包含空选项");
        }
        List<String> normalized = values.stream().map(StrUtil::trim).toList();
        if (new LinkedHashSet<>(normalized).size() != normalized.size()) {
            throw invalidParameter(rule, "下拉选项", "不能重复");
        }
        return normalized;
    }

    /** Shared read-only checks for the formal route readiness inspection. */
    public void validateProductionReadiness(Long routeVersionId, JSONObject configSnapshots) {
        validateProductionProcessConfigs(routeVersionId, configSnapshots);
        validateProductionDevicesExist(routeVersionId, configSnapshots);
        craftService.validateBindings(configSnapshots);
    }

    private void validateProductionDevicesExist(Long routeVersionId, JSONObject configSnapshots) {
        JSONArray configs = configSnapshots.getJSONArray("productionProcessConfigs");
        if (configs == null) {
            return;
        }
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (Object rawConfig : configs) {
            JSONObject config = requireObject(rawConfig, routeVersionId);
            for (Object rawGroup : config.getJSONArray("deviceSelectionGroups")) {
                JSONObject group = requireObject(rawGroup, routeVersionId);
                for (Object rawDeviceId : group.getJSONArray("deviceIds")) {
                    deviceIds.add(Long.valueOf(String.valueOf(rawDeviceId)));
                }
            }
        }
        if (deviceIds.isEmpty()) {
            return;
        }
        Map<Long, MesProcessPoolTeamDeviceDO> devices = teamDeviceMapper.selectBatchIds(deviceIds).stream()
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toMap(MesProcessPoolTeamDeviceDO::getId, device -> device));
        boolean invalid = devices.size() != deviceIds.size() || deviceIds.stream().anyMatch(deviceId -> {
            MesProcessPoolTeamDeviceDO device = devices.get(deviceId);
            return device == null || !Boolean.TRUE.equals(device.getEnabled())
                    || !DEVICE_STATUS_ENABLED.equals(device.getDeviceStatus());
        });
        if (invalid) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        for (Object rawConfig : configs) {
            JSONObject config = requireObject(rawConfig, routeVersionId);
            Set<String> processDeviceCodes = new LinkedHashSet<>();
            for (Object rawGroup : config.getJSONArray("deviceSelectionGroups")) {
                JSONObject group = requireObject(rawGroup, routeVersionId);
                for (Object rawDeviceId : group.getJSONArray("deviceIds")) {
                    Long deviceId = Long.valueOf(String.valueOf(rawDeviceId));
                    MesProcessPoolTeamDeviceDO device = devices.get(deviceId);
                    String deviceCode = device == null || StrUtil.isBlank(device.getDeviceCode()) ? null
                            : StrUtil.trim(device.getDeviceCode()).toUpperCase(Locale.ROOT);
                    if (deviceCode == null || !processDeviceCodes.add(deviceCode)) {
                        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                    }
                }
            }
        }
    }

    private static JSONObject requireObject(Object raw, Long routeVersionId) {
        if (raw instanceof JSONObject object) {
            return object;
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
    }

    private void validateSourceActiveVersionStillCurrent(MesProRouteVersionDO candidate) {
        if (candidate.getSourceRouteVersionId() == null) {
            return;
        }
        MesProRouteVersionDO activeVersion = routeVersionMapper.selectActiveByRouteId(candidate.getRouteId());
        Long activeVersionId = activeVersion == null ? null : activeVersion.getId();
        if (!candidate.getSourceRouteVersionId().equals(activeVersionId)) {
            throw exception(PRO_ROUTE_VERSION_CONFLICT,
                    candidate.getRouteId(), candidate.getSourceRouteVersionId(), activeVersionId);
        }
    }
}
