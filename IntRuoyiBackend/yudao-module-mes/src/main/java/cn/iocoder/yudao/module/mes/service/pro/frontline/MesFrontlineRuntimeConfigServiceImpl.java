package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDefectReasonDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamProcessDeviceDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDefectReasonMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotRule;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceSelectionSnapshotCodec;
import cn.hutool.crypto.digest.DigestUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED;

@Service
public class MesFrontlineRuntimeConfigServiceImpl implements MesFrontlineRuntimeConfigService {
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.lossreason.MesProLossReasonBindingService directLossReasons;
    @jakarta.annotation.Resource
    private MesProRouteDeviceIdentitySnapshotService deviceIdentitySnapshots;

    private static final String DEVICE_STATUS_ENABLED = "ENABLED";
    private static final String PRODUCTION_CONTEXT_PREFIX = "productionSubmitContext.";

    private final MesFrontlineDeviceAccountContextService contextService;
    private final MesFrontlineTemplateResolver templateResolver;
    private final MesProcessPoolTeamEmployeeProfileMapper employeeProfileMapper;
    private final MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    private final MesProcessPoolTeamDeviceMapper deviceMapper;
    private final MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProcessPoolDefectReasonMapper defectReasonMapper;
    private final MesFrontlineSessionSnapshotService sessionSnapshotService;
    private final MesFrontlineActiveOrderProcessService activeOrderProcessService;
    private final MesFrontlineProcessMaterialService processMaterialService;

    public MesFrontlineRuntimeConfigServiceImpl(
            MesFrontlineDeviceAccountContextService contextService,
            MesFrontlineTemplateResolver templateResolver,
            MesProcessPoolTeamEmployeeProfileMapper employeeProfileMapper,
            MesProcessPoolTeamProcessDeviceMapper processDeviceMapper,
            MesProcessPoolTeamDeviceMapper deviceMapper,
            MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProcessPoolDefectReasonMapper defectReasonMapper,
            MesFrontlineSessionSnapshotService sessionSnapshotService,
            MesFrontlineActiveOrderProcessService activeOrderProcessService,
            MesFrontlineProcessMaterialService processMaterialService) {
        this.contextService = contextService;
        this.templateResolver = templateResolver;
        this.employeeProfileMapper = employeeProfileMapper;
        this.processDeviceMapper = processDeviceMapper;
        this.deviceMapper = deviceMapper;
        this.parameterRuleMapper = parameterRuleMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.defectReasonMapper = defectReasonMapper;
        this.sessionSnapshotService = sessionSnapshotService;
        this.activeOrderProcessService = activeOrderProcessService;
        this.processMaterialService = processMaterialService;
    }

    @Override
    public MesFrontlineRuntimeConfig getRuntimeConfig(Long loginUserId, Long activeOrderId, Long routeId,
                                                      Long routeProcessId, Long processId) {
        Long responsibleLeaderUserId;
        MesFrontlineRouteProcessCandidate process;
        if (activeOrderId != null) {
            responsibleLeaderUserId = contextService.resolveResponsibleLeaderUserId(loginUserId);
            process = activeOrderProcessService.requireProcess(responsibleLeaderUserId, activeOrderId, routeId,
                    routeProcessId, processId).toRouteProcessCandidate();
        } else {
            process = contextService.requireAuthorizedProcess(loginUserId, routeId, routeProcessId, processId);
            responsibleLeaderUserId = contextService.resolveResponsibleLeaderUserId(loginUserId);
        }
        ParameterRuntimeSnapshot parameterSnapshot = resolveParameterRuntimeSnapshot(process, activeOrderId);
        List<MesProcessPoolTeamProcessDeviceDO> processDeviceBindings;
        Set<Long> leaderUserIds;
        if (activeOrderId == null) {
            processDeviceBindings = listProcessDeviceBindings(process.processId());
            leaderUserIds = resolveLeaderUserIds(process, processDeviceBindings, responsibleLeaderUserId);
            processDeviceBindings = filterProcessDeviceBindingsByLeader(processDeviceBindings, leaderUserIds);
        } else {
            leaderUserIds = Set.of(responsibleLeaderUserId);
            processDeviceBindings = toFrozenProcessDeviceBindings(parameterSnapshot.selectionGroups(),
                    process.processId(), responsibleLeaderUserId);
        }

        List<MesFrontlineTeamEmployeeOption> employees = toEmployeeOptions(responsibleLeaderUserId);
        List<MesFrontlineTeamDeviceOption> devices = toDeviceOptions(processDeviceBindings, process, leaderUserIds,
                parameterSnapshot);
        List<MesFrontlineDefectReasonOption> defectReasons = new ArrayList<>(activeOrderId == null
                ? toDefectReasonOptions(process, leaderUserIds) : parameterSnapshot.lossReasons());
        // Live loss-only additions are included in this session's immutable submit evidence.
        var existingReasonIds = defectReasons.stream().map(MesFrontlineDefectReasonOption::reasonId)
                .collect(Collectors.toSet());
        directLossReasons.available(process.routeId(), process.routeProcessId(), process.processId()).stream()
                .filter(reason -> existingReasonIds.add(reason.reasonId())).forEach(defectReasons::add);
        defectReasons.add(MesFrontlineDefectReasonOption.OTHER_LOSS);
        List<MesFrontlineProcessMaterial> frozenMaterials = activeOrderId == null ? List.of()
                : processMaterialService.listFrozenMaterials(activeOrderId, process.routeId(),
                process.routeProcessId(), process.processId());
        List<MesFrontlineProcessMaterial> inputMaterials = frozenMaterials.stream()
                .filter(material -> MesFrontlineProcessMaterial.ROLE_INPUT.equals(material.materialRole())).toList();
        List<MesFrontlineProcessMaterial> materials = frozenMaterials.stream()
                .filter(material -> MesFrontlineProcessMaterial.ROLE_OUTPUT.equals(material.materialRole())).toList();
        MesFrontlineProductionSubmitContext productionSubmitContext =
                resolveProductionSubmitContext(process, responsibleLeaderUserId, parameterSnapshot);
        List<MesFrontlineEmployeeSwitchResult> employeeSwitchSnapshots =
                resolveEmployeeSwitchSnapshots(loginUserId, process, employees);
        MesFrontlineSessionSnapshotReference snapshotReference = sessionSnapshotService.issue(
                new MesFrontlineSessionSnapshotContent(TenantContextHolder.getTenantId(), loginUserId,
                        process.routeId(), process.routeProcessId(), process.processId(), process.workstationId(),
                        employeeSwitchSnapshots, devices, defectReasons, frozenMaterials, productionSubmitContext));
        return new MesFrontlineRuntimeConfig(process.routeId(), process.routeProcessId(), process.processId(),
                employees, devices, defectReasons, materials, productionSubmitContext, employeeSwitchSnapshots,
                snapshotReference.snapshotId(), snapshotReference.snapshotHash(), inputMaterials);
    }

    private List<MesFrontlineEmployeeSwitchResult> resolveEmployeeSwitchSnapshots(
            Long loginUserId, MesFrontlineRouteProcessCandidate process,
            List<MesFrontlineTeamEmployeeOption> employees) {
        if (employees == null || employees.isEmpty()) {
            return List.of();
        }
        return employees.stream().map(employee -> {
            Long actualEmployeeId = resolveActualEmployeeId(employee);
            MesFrontlineTemplateDescriptor template = templateResolver.resolve(new MesFrontlineTemplateRequest(
                    loginUserId, actualEmployeeId, process.routeId(), process.routeProcessId(), process.processId(),
                    process.checkFlag()));
            return new MesFrontlineEmployeeSwitchResult(loginUserId, actualEmployeeId,
                    process.routeId(), process.routeProcessId(), process.processId(), false, template, employee.systemUserId() == null ? "MES_EMPLOYEE_PROFILE" : "SYSTEM_USER");
        }).toList();
    }

    private static Long resolveActualEmployeeId(MesFrontlineTeamEmployeeOption employee) {
        return employee.systemUserId() != null ? employee.systemUserId() : employee.employeeProfileId();
    }

    private MesFrontlineProductionSubmitContext resolveProductionSubmitContext(
            MesFrontlineRouteProcessCandidate process, Long responsibleLeaderUserId,
            ParameterRuntimeSnapshot parameterSnapshot) {
        requirePositive(responsibleLeaderUserId, "approveUserId");
        return new MesFrontlineProductionSubmitContext(
                null,
                null,
                null,
                null,
                process.routeId(),
                process.routeProcessId(),
                process.processId(),
                process.workstationId(),
                null,
                responsibleLeaderUserId,
                null,
                null,
                null,
                parameterSnapshot.snapshotId(),
                parameterSnapshot.sha256(),
                parameterSnapshot.state(),
                parameterSnapshot.deviceSelectionSnapshotJson(),
                parameterSnapshot.deviceSelectionSnapshotSha256(),
                parameterSnapshot.productionConfigSnapshotJson(),
                parameterSnapshot.productionConfigSnapshotSha256());
    }

    private ParameterRuntimeSnapshot resolveParameterRuntimeSnapshot(
            MesFrontlineRouteProcessCandidate process, Long activeOrderId) {
        if (activeOrderId == null) {
            return new ParameterRuntimeSnapshot(null, null,
                    MesDeviceParameterSnapshotCodec.SOURCE_CURRENT_ROUTE_PROCESS_AT_SUBMIT, null, null,
                    List.of(), null, null, null, null, Map.of());
        }
        MesProcessPoolActiveOrderProcessSnapshotDO snapshot = processSnapshotMapper.selectByActiveOrderAndProcess(
                activeOrderId, process.routeProcessId(), process.processId());
        if (snapshot == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "activeOrderProcessSnapshot");
        }
        validateProductionConfigEnvelopeIfPresent(snapshot, process);
        String state = snapshot.getParameterSnapshotState();
        if (state == null || state.isBlank()
                || MesDeviceParameterSnapshotCodec.STATE_MISSING_LEGACY.equals(state)) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "parameterSnapshotState");
        }
        if (!MesDeviceParameterSnapshotCodec.STATE_FROZEN.equals(state)) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "parameterSnapshotState=" + state);
        }
        List<MesDeviceParameterSnapshotRule> rules;
        List<MesFrontlineDeviceSelectionGroup> selectionGroups;
        try {
            rules = MesDeviceParameterSnapshotCodec.parse(snapshot.getParameterSnapshotJson());
            String selectionJson = snapshot.getDeviceSelectionSnapshotJson();
            if (selectionJson == null || !Objects.equals(snapshot.getDeviceSelectionSnapshotSha256(),
                    MesDeviceSelectionSnapshotCodec.sha256(selectionJson))) {
                throw new IllegalArgumentException("device selection snapshot hash mismatch");
            }
            selectionGroups = MesDeviceSelectionSnapshotCodec.parse(selectionJson);
        } catch (RuntimeException ex) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "deviceSelectionSnapshot");
        }
        return new ParameterRuntimeSnapshot(snapshot.getId(), snapshot.getParameterSnapshotSha256(), state, rules,
                selectionGroups, parseLossReasonSnapshot(snapshot), snapshot.getDeviceSelectionSnapshotJson(),
                snapshot.getDeviceSelectionSnapshotSha256(), snapshot.getProductionConfigSnapshotJson(),
                snapshot.getProductionConfigSnapshotSha256(), deviceIdentitySnapshots.require(snapshot.getRouteVersionId(),
                    selectionGroups.stream().flatMap(group -> group.deviceIds().stream()).collect(Collectors.toSet())));
    }

    private static List<MesProcessPoolTeamProcessDeviceDO> toFrozenProcessDeviceBindings(
            List<MesFrontlineDeviceSelectionGroup> selectionGroups, Long processId, Long leaderUserId) {
        if (selectionGroups == null || selectionGroups.isEmpty()) {
            return List.of();
        }
        List<MesProcessPoolTeamProcessDeviceDO> bindings = new ArrayList<>();
        for (MesFrontlineDeviceSelectionGroup group : selectionGroups) {
            if (group == null || group.deviceIds() == null) {
                continue;
            }
            for (Long deviceId : group.deviceIds()) {
                bindings.add(MesProcessPoolTeamProcessDeviceDO.builder()
                        .leaderUserId(leaderUserId)
                        .processId(processId)
                        .deviceId(deviceId)
                        .deviceGroupKey(group.deviceGroupKey())
                        .selectionMode(group.selectionMode())
                        .enabled(Boolean.TRUE)
                        .build());
            }
        }
        return bindings;
    }

    private static void validateProductionConfigEnvelopeIfPresent(
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            MesFrontlineRouteProcessCandidate process) {
        boolean envelopePresent = snapshot.getProductionConfigSnapshotJson() != null
                || snapshot.getProductionConfigSnapshotSha256() != null
                || snapshot.getProductionConfigMigrationSource() != null
                || snapshot.getProductionConfigMigratedAt() != null
                || snapshot.getOveragePercentSnapshot() != null;
        if (!envelopePresent) {
            return;
        }
        String envelopeJson = snapshot.getProductionConfigSnapshotJson();
        if (envelopeJson == null || envelopeJson.isBlank()
                || snapshot.getProductionConfigSnapshotSha256() == null
                || !Objects.equals(snapshot.getProductionConfigSnapshotSha256(),
                DigestUtil.sha256Hex(envelopeJson))
                || snapshot.getProductionConfigMigrationSource() == null
                || snapshot.getProductionConfigMigratedAt() == null
                || snapshot.getOveragePercentSnapshot() == null
                || snapshot.getLossReasonSnapshotJson() == null
                || snapshot.getLossReasonSnapshotSha256() == null
                || snapshot.getParameterSnapshotJson() == null
                || snapshot.getParameterSnapshotSha256() == null
                || snapshot.getDeviceSelectionSnapshotJson() == null
                || snapshot.getDeviceSelectionSnapshotSha256() == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "productionConfigSnapshot");
        }
        try {
            JSONObject envelope = JSON.parseObject(envelopeJson);
            JSONArray lossReasons = JSON.parseArray(snapshot.getLossReasonSnapshotJson());
            JSONArray deviceGroups = JSON.parseArray(snapshot.getDeviceSelectionSnapshotJson());
            if (envelope == null
                    || !Objects.equals(snapshot.publishedNodeId(), envelope.getLong("routeProcessId"))
                    || !Objects.equals(process.processId(), envelope.getLong("processId"))
                    || !compareProductionConfigOverage(snapshot.getOveragePercentSnapshot(),
                    envelope.getBigDecimal("overagePercent"))
                    || !Objects.equals(lossReasons, envelope.getJSONArray("lossReasons"))
                    || !productionParameterRulesMatch(snapshot.getParameterSnapshotJson(),
                    envelope.getJSONArray("parameterRules"), snapshot.publishedNodeId(), process.processId())
                    || !Objects.equals(deviceGroups, envelope.getJSONArray("deviceSelectionGroups"))
                    || !Objects.equals(snapshot.getLossReasonSnapshotSha256(),
                    DigestUtil.sha256Hex(snapshot.getLossReasonSnapshotJson()))
                    || !Objects.equals(snapshot.getParameterSnapshotSha256(),
                    MesDeviceParameterSnapshotCodec.sha256(snapshot.getParameterSnapshotJson()))
                    || !Objects.equals(snapshot.getDeviceSelectionSnapshotSha256(),
                    MesDeviceSelectionSnapshotCodec.sha256(snapshot.getDeviceSelectionSnapshotJson()))) {
                throw new IllegalArgumentException("production configuration snapshot mismatch");
            }
        } catch (RuntimeException ex) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "productionConfigSnapshot");
        }
    }

    private static boolean productionParameterRulesMatch(String parameterSnapshotJson, JSONArray envelopeParameterRules,
                                                         Long routeProcessId, Long processId) {
        if (parameterSnapshotJson == null || envelopeParameterRules == null) {
            return false;
        }
        return MesDeviceParameterSnapshotCodec.matchesCanonicalSnapshot(parameterSnapshotJson,
                envelopeParameterRules.toJSONString(), routeProcessId, processId);
    }

    private static boolean compareProductionConfigOverage(BigDecimal snapshotOverage, BigDecimal envelopeOverage) {
        return snapshotOverage != null && envelopeOverage != null
                && snapshotOverage.compareTo(envelopeOverage) == 0;
    }

    private static List<MesFrontlineDefectReasonOption> parseLossReasonSnapshot(
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        String lossReasonJson = snapshot.getLossReasonSnapshotJson();
        if (lossReasonJson == null || lossReasonJson.isBlank()) {
            return List.of();
        }
        if (!Objects.equals(snapshot.getLossReasonSnapshotSha256(), DigestUtil.sha256Hex(lossReasonJson))) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "lossReasonSnapshot");
        }
        try {
            List<JSONObject> rows = JsonUtils.parseArray(lossReasonJson, JSONObject.class);
            if (rows == null) {
                throw new IllegalArgumentException("loss reason snapshot JSON must be an array");
            }
            return rows.stream()
                    .filter(Objects::nonNull)
                    .filter(row -> row.getBooleanValue("enabled") || !row.containsKey("enabled"))
                    .map(row -> new MesFrontlineDefectReasonOption(
                            row.getLong("id") == null ? row.getLong("reasonId") : row.getLong("id"),
                            text(row, "reasonType", MesProcessPoolDefectReasonDO.REASON_TYPE_LOSS),
                            text(row, "reasonCode", null),
                            text(row, "reasonName", null)))
                    .toList();
        } catch (RuntimeException ex) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                    PRODUCTION_CONTEXT_PREFIX + "lossReasonSnapshot");
        }
    }

    private static String text(JSONObject row, String key, String defaultValue) {
        String value = row.getString(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static void requirePositive(Long value, String field) {
        if (value == null || value <= 0) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, PRODUCTION_CONTEXT_PREFIX + field);
        }
    }

    private List<MesProcessPoolTeamProcessDeviceDO> listProcessDeviceBindings(Long processId) {
        return processDeviceMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolTeamProcessDeviceDO>()
                .eq(MesProcessPoolTeamProcessDeviceDO::getProcessId, processId)
                .eq(MesProcessPoolTeamProcessDeviceDO::getEnabled, Boolean.TRUE));
    }

    private static Set<Long> resolveLeaderUserIds(MesFrontlineRouteProcessCandidate process,
                                                  List<MesProcessPoolTeamProcessDeviceDO> processDeviceBindings,
                                                  Long responsibleLeaderUserId) {
        Set<Long> leaderUserIds = new LinkedHashSet<>();
        if (isRouteStartProductionLeaderContext(process)) {
            if (responsibleLeaderUserId == null) {
                throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED,
                        "frontline runtime routeStartProductionLeader");
            }
            leaderUserIds.add(responsibleLeaderUserId);
            return leaderUserIds;
        }
        if (process.deviceId() != null) {
            processDeviceBindings.stream()
                    .filter(binding -> Objects.equals(binding.getDeviceId(), process.deviceId()))
                    .map(MesProcessPoolTeamProcessDeviceDO::getLeaderUserId)
                    .filter(Objects::nonNull)
                    .forEach(leaderUserIds::add);
            if (leaderUserIds.isEmpty()) {
                throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED,
                        "frontline runtime deviceId=" + process.deviceId());
            }
            return leaderUserIds;
        }
        processDeviceBindings.stream().map(MesProcessPoolTeamProcessDeviceDO::getLeaderUserId)
                .filter(Objects::nonNull).forEach(leaderUserIds::add);
        if (leaderUserIds.size() > 1) {
            throw exception(PRO_PROCESS_POOL_TEAM_SCOPE_REQUIRED,
                    "frontline runtime processId=" + process.processId());
        }
        if (leaderUserIds.isEmpty() && responsibleLeaderUserId != null) {
            leaderUserIds.add(responsibleLeaderUserId);
        }
        return leaderUserIds;
    }

    private static boolean isRouteStartProductionLeaderContext(MesFrontlineRouteProcessCandidate process) {
        return MesFrontlineRouteProcessCandidate.CONTEXT_SOURCE_ROUTE_START_PRODUCTION_LEADER.equals(
                process.contextSource());
    }

    private static List<MesProcessPoolTeamProcessDeviceDO> filterProcessDeviceBindingsByLeader(
            List<MesProcessPoolTeamProcessDeviceDO> processDeviceBindings, Set<Long> leaderUserIds) {
        if (leaderUserIds.isEmpty()) {
            return List.of();
        }
        return processDeviceBindings.stream()
                .filter(binding -> leaderUserIds.contains(binding.getLeaderUserId()))
                .toList();
    }

    private List<MesFrontlineTeamEmployeeOption> toEmployeeOptions(Long leaderUserId) {
        Objects.requireNonNull(leaderUserId, "leaderUserId");
        List<MesFrontlineTeamEmployeeOption> employees = new ArrayList<>();
        Set<Long> emittedProfileIds = new LinkedHashSet<>();
        List<MesProcessPoolTeamEmployeeProfileDO> profiles = employeeProfileMapper.selectList(
                new LambdaQueryWrapperX<MesProcessPoolTeamEmployeeProfileDO>()
                        .eq(MesProcessPoolTeamEmployeeProfileDO::getLeaderUserId, leaderUserId)
                        .eq(MesProcessPoolTeamEmployeeProfileDO::getEnabled, Boolean.TRUE));
        for (MesProcessPoolTeamEmployeeProfileDO profile : profiles) {
            if (profile == null || !Objects.equals(profile.getLeaderUserId(), leaderUserId)
                    || !Boolean.TRUE.equals(profile.getEnabled())
                    || profile.getDisabledAt() != null
                    || !emittedProfileIds.add(profile.getId())) {
                continue;
            }
            String displayName = resolveProfileDisplayName(profile);
            employees.add(new MesFrontlineTeamEmployeeOption(profile.getId(), profile.getSystemUserId(),
                    profile.getEmployeeCode(), displayName, displayName, profile.getEmployeeType()));
        }
        employees.sort(Comparator
                .comparing(MesFrontlineTeamEmployeeOption::employeeName, Comparator.nullsLast(String::compareTo))
                .thenComparing(MesFrontlineTeamEmployeeOption::employeeProfileId));
        return employees;
    }

    private List<MesFrontlineTeamDeviceOption> toDeviceOptions(
            List<MesProcessPoolTeamProcessDeviceDO> processDeviceBindings,
            MesFrontlineRouteProcessCandidate process,
            Set<Long> leaderUserIds,
            ParameterRuntimeSnapshot parameterSnapshot) {
        Set<Long> deviceIds = processDeviceBindings.stream()
                .map(MesProcessPoolTeamProcessDeviceDO::getDeviceId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (deviceIds.isEmpty()) {
            return List.of();
        }
        Map<Long, MesProcessPoolTeamDeviceDO> devices = deviceMapper.selectBatchIds(deviceIds).stream()
                .filter(device -> device != null
                        && Boolean.TRUE.equals(device.getEnabled())
                        && DEVICE_STATUS_ENABLED.equals(device.getDeviceStatus()))
                .collect(Collectors.toMap(MesProcessPoolTeamDeviceDO::getId, device -> device,
                        (left, ignored) -> left, LinkedHashMap::new));
        Map<Long, List<MesFrontlineDeviceParameterOption>> parametersByDevice =
                listParameterOptions(process, deviceIds, leaderUserIds, parameterSnapshot);
        Map<Long, MesFrontlineDeviceSelectionGroup> frozenGroupsByDevice = new LinkedHashMap<>();
        if (parameterSnapshot.selectionGroups() != null) {
            for (MesFrontlineDeviceSelectionGroup group : parameterSnapshot.selectionGroups()) {
                for (Long deviceId : group.deviceIds()) {
                    if (frozenGroupsByDevice.put(deviceId, group) != null) {
                        throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED,
                                PRODUCTION_CONTEXT_PREFIX + "duplicateDeviceSelection=" + deviceId);
                    }
                }
            }
        }
        List<MesFrontlineTeamDeviceOption> options = new ArrayList<>();
        Set<Long> emittedDeviceIds = new LinkedHashSet<>();
        for (MesProcessPoolTeamProcessDeviceDO binding : processDeviceBindings) {
            MesProcessPoolTeamDeviceDO device = devices.get(binding.getDeviceId());
            if (device == null || (!isFrozenSnapshot(parameterSnapshot)
                    && !Objects.equals(device.getLeaderUserId(), binding.getLeaderUserId()))
                    || !emittedDeviceIds.add(device.getId())) {
                continue;
            }
            MesFrontlineDeviceSelectionGroup frozenGroup = frozenGroupsByDevice.get(device.getId());
            if (parameterSnapshot.selectionGroups() != null && frozenGroup == null) {
                continue;
            }
            var identity = isFrozenSnapshot(parameterSnapshot) ? parameterSnapshot.deviceIdentities().get(device.getId())
                    : new MesProRouteDeviceIdentitySnapshotService.Identity(device.getId(), device.getDeviceCode(), device.getDeviceName());
            options.add(new MesFrontlineTeamDeviceOption(device.getId(), identity.deviceCode(),
                    identity.deviceName(), device.getDeviceStatus(),
                    frozenGroup == null ? binding.getDeviceGroupKey() : frozenGroup.deviceGroupKey(),
                    frozenGroup == null ? binding.getSelectionMode() : frozenGroup.selectionMode(),
                    parametersByDevice.getOrDefault(device.getId(), List.of())));
        }
        options.sort(Comparator
                .comparing(MesFrontlineTeamDeviceOption::deviceName, Comparator.nullsLast(String::compareTo))
                .thenComparing(MesFrontlineTeamDeviceOption::deviceId));
        return options;
    }

    private static boolean isFrozenSnapshot(ParameterRuntimeSnapshot parameterSnapshot) {
        return !MesDeviceParameterSnapshotCodec.SOURCE_CURRENT_ROUTE_PROCESS_AT_SUBMIT.equals(
                parameterSnapshot.state());
    }

    private Map<Long, List<MesFrontlineDeviceParameterOption>> listParameterOptions(
            MesFrontlineRouteProcessCandidate process, Set<Long> deviceIds, Set<Long> leaderUserIds,
            ParameterRuntimeSnapshot parameterSnapshot) {
        if (deviceIds.isEmpty()) {
            return Map.of();
        }
        if (!MesDeviceParameterSnapshotCodec.SOURCE_CURRENT_ROUTE_PROCESS_AT_SUBMIT.equals(
                parameterSnapshot.state())) {
            return snapshotParameterOptions(parameterSnapshot.rules(), deviceIds);
        }
        List<MesProcessPoolDeviceParameterRuleDO> rules = parameterRuleMapper.selectList(
                new LambdaQueryWrapperX<MesProcessPoolDeviceParameterRuleDO>()
                        .eq(MesProcessPoolDeviceParameterRuleDO::getProcessId, process.processId())
                        .in(MesProcessPoolDeviceParameterRuleDO::getDeviceId, deviceIds)
                        .eq(MesProcessPoolDeviceParameterRuleDO::getEnabled, Boolean.TRUE));
        return rules.stream()
                .filter(rule -> routeProcessMatches(rule.getRouteProcessId(), process.routeProcessId()))
                .sorted(Comparator
                        .comparing(MesProcessPoolDeviceParameterRuleDO::getParameterCode,
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(MesProcessPoolDeviceParameterRuleDO::getId))
                .collect(Collectors.groupingBy(MesProcessPoolDeviceParameterRuleDO::getDeviceId,
                        LinkedHashMap::new,
                        Collectors.mapping(rule -> new MesFrontlineDeviceParameterOption(rule.getParameterCode(),
                                 rule.getParameterName(), rule.getUnit(), rule.getLowerLimit(), rule.getUpperLimit(),
                                 resolveParameterDefaultValue(rule), rule.getValueType(), rule.getStandardText(),
                                 parseOptionValues(rule.getOptionValuesJson()), rule.getDefaultText(),
                                 rule.getDecimalScale()),
                                 Collectors.toList())));
    }

    private Map<Long, List<MesFrontlineDeviceParameterOption>> snapshotParameterOptions(
            List<MesDeviceParameterSnapshotRule> rules, Set<Long> deviceIds) {
        if (rules == null || rules.isEmpty()) {
            return Map.of();
        }
        return rules.stream()
                .filter(Objects::nonNull)
                .filter(rule -> deviceIds.contains(rule.getDeviceId()))
                .sorted(Comparator.comparing(MesDeviceParameterSnapshotRule::getParameterCode,
                        Comparator.nullsLast(String::compareTo)))
                .collect(Collectors.groupingBy(MesDeviceParameterSnapshotRule::getDeviceId,
                        LinkedHashMap::new,
                        Collectors.mapping(rule -> new MesFrontlineDeviceParameterOption(
                                        rule.getParameterCode(), rule.getParameterName(), rule.getUnit(),
                                        rule.getLowerLimit(), rule.getUpperLimit(),
                                        resolveParameterDefaultValue(rule), rule.getValueType(),
                                        rule.getStandardText(), parseOptionValues(rule.getOptionValuesJson()),
                                        rule.getDefaultText(), rule.getDecimalScale(),
                                        rule.getValidationMode(), rule.getRanges()),
                                Collectors.toList())));
    }

    private static List<String> parseOptionValues(String optionValuesJson) {
        if (optionValuesJson == null || optionValuesJson.trim().isEmpty()) {
            return List.of();
        }
        return JsonUtils.parseArray(optionValuesJson, String.class);
    }

    private static BigDecimal resolveParameterDefaultValue(MesProcessPoolDeviceParameterRuleDO rule) {
        if (rule.getDefaultValue() != null) {
            return rule.getDefaultValue();
        }
        if (!MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER.equals(rule.getValueType())
                && !MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_DECIMAL.equals(rule.getValueType())) {
            return null;
        }
        if (rule.getLowerLimit() == null || rule.getUpperLimit() == null) {
            return null;
        }
        return rule.getLowerLimit().add(rule.getUpperLimit()).divide(BigDecimal.valueOf(2));
    }

    private static BigDecimal resolveParameterDefaultValue(MesDeviceParameterSnapshotRule rule) {
        if (rule.getDefaultValue() != null) {
            return rule.getDefaultValue();
        }
        if (!MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER.equals(rule.getValueType())
                && !MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_DECIMAL.equals(rule.getValueType())) {
            return null;
        }
        if (rule.getLowerLimit() == null || rule.getUpperLimit() == null) {
            return null;
        }
        return rule.getLowerLimit().add(rule.getUpperLimit()).divide(BigDecimal.valueOf(2));
    }

    private List<MesFrontlineDefectReasonOption> toDefectReasonOptions(
            MesFrontlineRouteProcessCandidate process, Set<Long> leaderUserIds) {
        return defectReasonMapper.selectList(new LambdaQueryWrapperX<MesProcessPoolDefectReasonDO>()
                        .eq(MesProcessPoolDefectReasonDO::getRouteProcessId, process.routeProcessId())
                        .eq(MesProcessPoolDefectReasonDO::getReasonType,
                                MesProcessPoolDefectReasonDO.REASON_TYPE_LOSS)
                        .eq(MesProcessPoolDefectReasonDO::getEnabled, Boolean.TRUE))
                .stream()
                .filter(reason -> routeProcessMatches(reason.getRouteProcessId(), process.routeProcessId()))
                .filter(reason -> MesProcessPoolDefectReasonDO.REASON_TYPE_LOSS.equals(reason.getReasonType()))
                .filter(reason -> Boolean.TRUE.equals(reason.getEnabled()))
                .sorted(Comparator
                        .comparing(MesProcessPoolDefectReasonDO::getReasonCode,
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(MesProcessPoolDefectReasonDO::getId))
                .map(reason -> new MesFrontlineDefectReasonOption(reason.getId(), reason.getReasonType(),
                        reason.getReasonCode(), reason.getReasonName()))
                .toList();
    }

    private static boolean routeProcessMatches(Long configuredRouteProcessId, Long routeProcessId) {
        return configuredRouteProcessId != null && Objects.equals(configuredRouteProcessId, routeProcessId);
    }

    private static String resolveProfileDisplayName(MesProcessPoolTeamEmployeeProfileDO profile) {
        String displayName = normalizeText(profile.getDisplayName());
        return displayName != null ? displayName : normalizeText(profile.getEmployeeName());
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ParameterRuntimeSnapshot(Long snapshotId, String sha256, String state,
                                            List<MesDeviceParameterSnapshotRule> rules,
                                            List<MesFrontlineDeviceSelectionGroup> selectionGroups,
                                            List<MesFrontlineDefectReasonOption> lossReasons,
                                            String deviceSelectionSnapshotJson,
                                            String deviceSelectionSnapshotSha256,
                                            String productionConfigSnapshotJson,
                                            String productionConfigSnapshotSha256,
                                            Map<Long, MesProRouteDeviceIdentitySnapshotService.Identity> deviceIdentities) {
    }

}
