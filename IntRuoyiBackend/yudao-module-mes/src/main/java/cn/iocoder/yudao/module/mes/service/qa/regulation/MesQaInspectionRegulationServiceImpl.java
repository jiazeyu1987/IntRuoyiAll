package cn.iocoder.yudao.module.mes.service.qa.regulation;

import cn.iocoder.yudao.module.mes.service.audit.MesVersionOperateLogService;

import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationBindReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationBindingListSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationBindingRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetItemsUpgradeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetVersionOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetVersionSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationVersionOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationContent;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationMissingFieldVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationProjectStatusRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationResetRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationVersionOptionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationProductBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionMemberDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationProductBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMemberMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemEquipmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_COMMON_REGULATION_BINDING_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_COMMON_REGULATION_SET_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_DCC_PROJECT_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_ITEM_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_RESET_REFERENCED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_IMMUTABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED;

@Service
@Validated
public class MesQaInspectionRegulationServiceImpl implements MesQaInspectionRegulationService {
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService versionFiles;


    @jakarta.annotation.Resource
    private MesVersionOperateLogService versionOperateLogService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService equipmentConfigService;

    @jakarta.annotation.Resource
    private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_RETIRED = "RETIRED";
    private static final Set<String> ALLOWED_INSPECTION_TYPES = Set.of(
            "FIRST", "PATROL", "FINAL");
    private static final Set<String> ALLOWED_RESULT_TYPES = Set.of("BOOLEAN", "NUMERIC", "TEXT");
    private static final Map<String, Integer> INSPECTION_TYPE_ORDER = Map.of(
            "FIRST", 1, "PATROL", 2, "FINAL", 3);

    private final DccProjectCodeMapper dccProjectCodeMapper;
    private final MesQaInspectionRegulationMapper regulationMapper;
    private final MesQaInspectionRegulationVersionMapper versionMapper;
    private final MesQaInspectionRegulationProcessMapper processMapper;
    private final MesQaInspectionRegulationItemMapper itemMapper;
    private final MesQaInspectionRegulationItemEquipmentMapper itemEquipmentMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    private final MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper;
    private final MesQaCommonRegulationSetMapper commonRegulationSetMapper;
    private final MesQaCommonRegulationSetVersionMapper commonRegulationSetVersionMapper;
    private final MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper;

    public MesQaInspectionRegulationServiceImpl(
            DccProjectCodeMapper dccProjectCodeMapper,
            MesQaInspectionRegulationMapper regulationMapper,
            MesQaInspectionRegulationVersionMapper versionMapper,
            MesQaInspectionRegulationProcessMapper processMapper,
            MesQaInspectionRegulationItemMapper itemMapper,
            MesQaInspectionRegulationItemEquipmentMapper itemEquipmentMapper,
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesPqcInspectionTaskMapper pqcInspectionTaskMapper,
            MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper,
            MesQaCommonRegulationSetMapper commonRegulationSetMapper,
            MesQaCommonRegulationSetVersionMapper commonRegulationSetVersionMapper,
            MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper) {
        this.dccProjectCodeMapper = dccProjectCodeMapper;
        this.regulationMapper = regulationMapper;
        this.versionMapper = versionMapper;
        this.processMapper = processMapper;
        this.itemMapper = itemMapper;
        this.itemEquipmentMapper = itemEquipmentMapper;
        this.activeOrderMapper = activeOrderMapper;
        this.pqcInspectionTaskMapper = pqcInspectionTaskMapper;
        this.commonRegulationProductBindingMapper = commonRegulationProductBindingMapper;
        this.commonRegulationSetMapper = commonRegulationSetMapper;
        this.commonRegulationSetVersionMapper = commonRegulationSetVersionMapper;
        this.commonRegulationSetVersionMemberMapper = commonRegulationSetVersionMemberMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaInspectionRegulationSaveRespVO saveDraft(MesQaInspectionRegulationSaveReqVO reqVO) {
        var validated = validateRequest(reqVO, true);
        // Snapshot consumers (including route comparison) read the type list directly. An empty
        // selection must round-trip as [] in both the snapshot and the editor, never a guessed stage.
        reqVO.getProcesses().forEach(process -> process.getItems().forEach(item -> {
            if (item.getApplicableInspectionTypes() == null) item.setApplicableInspectionTypes(List.of());
        }));
        // Keep association edits in the draft snapshot; only publication changes effective bindings.
        DraftContext context = saveDraftInternal(reqVO, validated.project());
        return MesQaInspectionRegulationSaveRespVO.builder()
                .dccProjectCodeId(context.regulation().getDccProjectCodeId())
                .regulationId(context.regulation().getId())
                .draftVersionId(context.version().getId())
                .missingFields(validated.missingFields())
                .versionNo(context.version().getVersionNo())
                .draftRevision(context.version().getDraftRevision())
                .lifecycleStatus(context.version().getLifecycleStatus())
                .immutable(false)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaInspectionRegulationResetRespVO resetForTesting(Long dccProjectCodeId) {
        DccProjectCodeDO dccProjectCode = requireEnabledDccProjectCode(dccProjectCodeId);
        MesQaInspectionRegulationDO regulation =
                regulationMapper.selectByDccProjectCodeId(dccProjectCode.getId());
        if (regulation == null) {
            return MesQaInspectionRegulationResetRespVO.builder()
                    .dccProjectCodeId(dccProjectCode.getId())
                    .versionCount(0)
                    .processCount(0)
                    .itemCount(0)
                    .itemEquipmentCount(0)
                    .build();
        }

        regulation = regulationMapper.selectByIdForUpdate(regulation.getId());
        if (regulation == null) throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, dccProjectCodeId);
        List<Long> versionIds = versionMapper.selectListByRegulationId(regulation.getId()).stream()
                .map(MesQaInspectionRegulationVersionDO::getId)
                .filter(Objects::nonNull)
                .toList();
        Long activeOrderReferenceCount =
                activeOrderMapper.selectCountByQaRegulationOrVersionIds(regulation.getId(), versionIds);
        Long pqcTaskReferenceCount =
                pqcInspectionTaskMapper.selectCountByRegulationVersionIds(versionIds);
        if (positiveCount(activeOrderReferenceCount) || positiveCount(pqcTaskReferenceCount)) {
            throw exception(QA_INSPECTION_REGULATION_RESET_REFERENCED,
                    "生产订单引用 " + activeOrderReferenceCount + " 条，PQC 任务引用 " + pqcTaskReferenceCount
                            + " 条。本次未删除任何规程或版本，请先核对引用记录");
        }

        int versionCount = versionIds.size();
        int processCount = toIntCount(processMapper.selectCountByVersionIds(versionIds));
        int itemCount = toIntCount(itemMapper.selectCountByVersionIds(versionIds));
        int itemEquipmentCount = toIntCount(itemEquipmentMapper.selectCountByVersionIds(versionIds));
        List<String> itemCodes = itemMapper.selectListByVersionIds(versionIds).stream()
                .map(MesQaInspectionRegulationItemDO::getItemCode)
                .filter(StrUtil::isNotBlank).distinct().toList();
        itemEquipmentMapper.deleteByVersionIds(versionIds);
        itemMapper.deleteByVersionIds(versionIds);
        equipmentConfigService.deleteUnusedItemConfigs(itemCodes);
        processMapper.deleteByVersionIds(versionIds);
        versionMapper.deleteByRegulationId(regulation.getId());
        regulationMapper.deleteById(regulation.getId());

        return MesQaInspectionRegulationResetRespVO.builder()
                .dccProjectCodeId(dccProjectCode.getId())
                .regulationId(regulation.getId())
                .versionCount(versionCount)
                .processCount(processCount)
                .itemCount(itemCount)
                .itemEquipmentCount(itemEquipmentCount)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaInspectionRegulationPublishedVersionRespVO publish(MesQaInspectionRegulationSaveReqVO reqVO) {
        // All publication paths (including imports) check the actual submitted content before any write.
        DccProjectCodeDO dccProjectCode = validateRequest(reqVO, false).project();
        boolean productQa = dccProjectCode != null;
        DraftContext context = saveDraftInternal(reqVO, dccProjectCode);
        if (productQa) {
            // Freeze the effective equipment configuration with the published version.
            // Later edits to the shared configuration must not rewrite historical evidence.
            List<String> itemCodes = reqVO.getProcesses().stream()
                    .flatMap(process -> process.getItems().stream())
                    .map(item -> StrUtil.trim(item.getItemCode())).distinct().toList();
            var equipmentByItemCode = equipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                    dccProjectCode.getId(), context.version().getId(), itemCodes);
            reqVO.getProcesses().forEach(process -> process.getItems().forEach(item -> {
                var equipmentOptions = equipmentByItemCode.getOrDefault(StrUtil.trim(item.getItemCode()), List.of());
                // Configuration order may start at zero; snapshots use a one-based rank.
                item.setEquipmentOptions(java.util.stream.IntStream.range(0, equipmentOptions.size())
                        .mapToObj(index -> {
                            var equipment = equipmentOptions.get(index);
                            return new MesQaInspectionRegulationSaveReqVO.EquipmentOption()
                                .setEquipmentId(equipment.equipmentId())
                                .setEquipmentCode(equipment.equipmentCode())
                                .setEquipmentName(equipment.equipmentName())
                                .setEquipmentNumber(equipment.equipmentNumber())
                                .setDefaultFlag(equipment.defaultFlag())
                                .setSort(index + 1);
                        }).toList());
                if (!item.getEquipmentOptions().isEmpty()) {
                    item.setEquipmentUnboundReason(null);
                }
                validateItemEquipmentOptions(item);
            }));
            context.version().setSnapshotJson(JSON.toJSONString(reqVO));
            MesQaCommonRegulationBindingListSaveReqVO bindingReq = new MesQaCommonRegulationBindingListSaveReqVO();
            bindingReq.setDccProjectCodeId(dccProjectCode.getId());
            bindingReq.setCommonRegulationVersionIds(reqVO.getCommonRegulationVersionIds());
            bindingReq.setChangeReason("QA 规程发布 " + context.version().getVersionNo());
            saveCommonRegulationBindingList(bindingReq);
        }
        LocalDateTime publishedAt = LocalDateTime.now();

        List<MesQaInspectionRegulationVersionDO> publishedVersions = versionMapper
                .selectListByRegulationId(context.regulation().getId()).stream()
                .filter(version -> version != null && version.getId() != null
                        && Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus()))
                .toList();
        for (MesQaInspectionRegulationVersionDO currentPublished : publishedVersions) {
            versionMapper.updateById(new MesQaInspectionRegulationVersionDO()
                    .setId(currentPublished.getId())
                    .setLifecycleStatus(STATUS_RETIRED)
                    .setRetiredAt(publishedAt));
        }

        versionMapper.updateById(new MesQaInspectionRegulationVersionDO()
                .setId(context.version().getId())
                .setSnapshotJson(context.version().getSnapshotJson())
                .setLifecycleStatus(STATUS_PUBLISHED)
                .setPublishedAt(publishedAt));
        context.version().setLifecycleStatus(STATUS_PUBLISHED).setPublishedAt(publishedAt);

        regulationMapper.updateById(new MesQaInspectionRegulationDO()
                .setId(context.regulation().getId())
                .setLifecycleStatus(STATUS_PUBLISHED)
                .setCurrentVersionId(context.version().getId())
                .setRegulationCode(StrUtil.trim(reqVO.getRegulationCode()))
                .setRegulationName(StrUtil.trim(reqVO.getRegulationName())));
        context.regulation()
                .setLifecycleStatus(STATUS_PUBLISHED)
                .setCurrentVersionId(context.version().getId())
                .setRegulationCode(StrUtil.trim(reqVO.getRegulationCode()))
                .setRegulationName(StrUtil.trim(reqVO.getRegulationName()));

        versionOperateLogService.qa("发布", context.regulation(),
                publishedVersions.isEmpty() ? null : publishedVersions.get(0), context.version());
        return buildVersionResp(context.regulation(), context.version());
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getPublishedVersion(
            Long dccProjectCodeId, Long versionId) {
        requireEnabledDccProjectCode(dccProjectCodeId);
        MesQaInspectionRegulationDO regulation = requireRegulation(dccProjectCodeId);
        MesQaInspectionRegulationVersionDO version = versionId == null
                ? versionMapper.selectLatestPublishedByRegulationId(regulation.getId())
                : versionMapper.selectById(versionId);
        if (version == null || !Objects.equals(version.getRegulationId(), regulation.getId())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, versionId);
        }
        boolean productionCurrent = versionId == null;
        boolean allowed = productionCurrent
                ? Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus())
                : Set.of(STATUS_DRAFT, STATUS_PUBLISHED, STATUS_RETIRED).contains(version.getLifecycleStatus());
        if (!allowed) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED, version.getId());
        }
        var result = buildVersionResp(regulation, version);
        return productionCurrent ? requireProductionItems(result) : result;
    }

    @Override
    public List<MesQaInspectionRegulationVersionOptionRespVO> listVersions(Long dccProjectCodeId, String ownerModule) {
        requireEnabledDccProjectCode(dccProjectCodeId);
        MesQaInspectionRegulationDO regulation = regulationMapper.selectByDccProjectCodeId(
                dccProjectCodeId, resolveOwnerModule(ownerModule));
        if (regulation == null) {
            return List.of();
        }
        Long currentVersionId = regulation.getCurrentVersionId();
        return versionMapper.selectListByRegulationId(regulation.getId()).stream()
                .map(version -> MesQaInspectionRegulationVersionOptionRespVO.builder()
                        .dccProjectCodeId(dccProjectCodeId)
                        .regulationId(regulation.getId())
                        .versionId(version.getId())
                        .versionNo(version.getVersionNo())
                        .lifecycleStatus(version.getLifecycleStatus())
                        .effectiveDate(version.getEffectiveDate())
                        .publishedAt(version.getPublishedAt())
                        .retiredAt(version.getRetiredAt())
                        .currentPublished(Objects.equals(currentVersionId, version.getId())
                                && Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus()))
                        .build())
                .toList();
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getCurrent(Long dccProjectCodeId) {
        requireEnabledDccProjectCode(dccProjectCodeId);
        MesQaInspectionRegulationDO regulation = regulationMapper.selectByDccProjectCodeId(dccProjectCodeId);
        if (regulation == null) {
            return null;
        }
        MesQaInspectionRegulationVersionDO latestDraft =
                versionMapper.selectLatestDraftByRegulationId(regulation.getId());
        MesQaInspectionRegulationVersionDO version = latestDraft != null
                ? latestDraft
                : versionMapper.selectLatestPublishedByRegulationId(regulation.getId());
        if (version == null) {
            return null;
        }
        if (version == null || !Objects.equals(version.getRegulationId(), regulation.getId())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, version.getId());
        }
        if (!Set.of(STATUS_DRAFT, STATUS_PUBLISHED).contains(version.getLifecycleStatus())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED, version.getId());
        }
        return buildVersionResp(regulation, version);
    }

    @Override
    public MesQaCommonRegulationBindingRespVO getCurrentCommonRegulationBinding(Long dccProjectCodeId) {
        DccProjectCodeDO productProjectCode = requireEnabledDccProjectCode(dccProjectCodeId);
        Long projectId = productProjectCode.getId();
        MesQaCommonRegulationProductBindingDO binding =
                commonRegulationProductBindingMapper.selectEnabledByProjectId(projectId);
        if (binding == null) {
            return null;
        }
        return buildCommonBindingResp(productProjectCode.getId(), binding);
    }

    @Override
    public List<MesQaCommonRegulationVersionOptionRespVO> listCommonRegulationPublishedVersions() {
        return listCommonRegulationReleasedVersions().stream()
                .filter(version -> Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus()))
                .toList();
    }

    @Override
    public List<MesQaCommonRegulationVersionOptionRespVO> listCommonRegulationReleasedVersions() {
        return regulationMapper.selectCommonList().stream()
                .flatMap(regulation -> versionMapper.selectListByRegulationId(regulation.getId()).stream()
                        .filter(version -> Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus())
                                || Objects.equals(STATUS_RETIRED, version.getLifecycleStatus()))
                        .map(version -> MesQaCommonRegulationVersionOptionRespVO.builder()
                                .commonDccProjectCodeId(regulation.getDccProjectCodeId())
                                .commonRegulationId(regulation.getId())
                                .commonRegulationVersionId(version.getId())
                                .commonRegulationCode(regulation.getRegulationCode())
                                .commonRegulationName(requireSnapshotRegulationName(version))
                                .versionNo(version.getVersionNo())
                                .lifecycleStatus(version.getLifecycleStatus())
                                .effectiveDate(version.getEffectiveDate())
                                .publishedAt(version.getPublishedAt())
                                .build()))
                .toList();
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getCommonRegulationPublishedVersion(Long versionId) {
        CommonPublishedVersion snapshot = requireCommonVersionSnapshot(versionId);
        return buildVersionResp(snapshot.regulation(), snapshot.version());
    }

    @Override
    public List<MesQaInspectionRegulationVersionOptionRespVO> listCommonRegulationVersions(Long regulationId) {
        MesQaInspectionRegulationDO regulation = requireCommonEditorRegulation(regulationId);
        return versionMapper.selectListByRegulationId(regulationId).stream()
                .map(version -> MesQaInspectionRegulationVersionOptionRespVO.builder()
                        .regulationId(regulationId)
                        .versionId(version.getId())
                        .versionNo(version.getVersionNo())
                        .lifecycleStatus(version.getLifecycleStatus())
                        .effectiveDate(version.getEffectiveDate())
                        .publishedAt(version.getPublishedAt())
                        .retiredAt(version.getRetiredAt())
                        .currentPublished(Objects.equals(regulation.getCurrentVersionId(), version.getId())
                                && Objects.equals(STATUS_PUBLISHED, version.getLifecycleStatus()))
                        .build())
                .toList();
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getCommonRegulationEditorVersion(
            Long regulationId, Long versionId) {
        MesQaInspectionRegulationDO regulation = requireCommonEditorRegulation(regulationId);
        MesQaInspectionRegulationVersionDO version;
        if (versionId != null) {
            version = versionMapper.selectById(versionId);
        } else {
            version = versionMapper.selectLatestDraftByRegulationId(regulationId);
            if (version == null) version = versionMapper.selectLatestPublishedByRegulationId(regulationId);
        }
        if (version == null || !Objects.equals(version.getRegulationId(), regulationId)) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, versionId);
        }
        if (!Set.of(STATUS_DRAFT, STATUS_PUBLISHED, STATUS_RETIRED).contains(version.getLifecycleStatus())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED, version.getId());
        }
        return buildVersionResp(regulation, version);
    }

    private MesQaInspectionRegulationDO requireCommonEditorRegulation(Long regulationId) {
        MesQaInspectionRegulationDO regulation = regulationMapper.selectById(regulationId);
        if (regulation == null) throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, regulationId);
        if (!Objects.equals(regulation.getOwnerModule(), MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "只能编辑通用检验规程");
        }
        return regulation;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void deleteCommonRegulationVersion(Long versionId) {
        CommonPublishedVersion selected = requireCommonVersionSnapshot(versionId);
        MesQaInspectionRegulationDO regulation = regulationMapper.selectByIdForUpdate(selected.regulation().getId());
        if (regulation == null) throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, selected.regulation().getId());
        // Reference writers lock the same version before adding set members.
        // Read committed makes references committed while this lock waited visible.
        MesQaInspectionRegulationVersionDO version = versionMapper.selectByIdForUpdate(versionId);
        if (version == null) throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, versionId);
        if (!Objects.equals(version.getRegulationId(), regulation.getId())
                || !Objects.equals(regulation.getOwnerModule(), MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "只能删除通用规程版本");
        }
        Long setReferences = commonRegulationSetVersionMemberMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MesQaCommonRegulationSetVersionMemberDO>()
                        .eq(MesQaCommonRegulationSetVersionMemberDO::getRegulationVersionId, versionId));
        if (positiveCount(setReferences)) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "该版本已被规程套引用，不能删除");
        }
        Long productReferences = commonRegulationProductBindingMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MesQaCommonRegulationProductBindingDO>()
                        .eq(MesQaCommonRegulationProductBindingDO::getRegulationVersionId, versionId));
        if (positiveCount(productReferences)) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "该版本存在产品绑定记录，不能删除");
        }
        if (positiveCount(activeOrderMapper.selectCountByQaRegulationOrVersionIds(regulation.getId(), List.of(versionId)))
                || positiveCount(pqcInspectionTaskMapper.selectCountByRegulationVersionIds(List.of(versionId)))
                || positiveCount(aggregateDetailMapper.selectCount(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MesPqcProcessInspectionAggregateDetailDO>()
                                .eq(MesPqcProcessInspectionAggregateDetailDO::getRegulationVersionId, versionId)))) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "该版本已被订单、检验任务或检验汇总记录引用，不能删除");
        }
        // MyBatis logical deletion preserves the published snapshot for audit.
        itemEquipmentMapper.deleteByVersionIds(List.of(versionId));
        itemMapper.deleteByVersionIds(List.of(versionId));
        processMapper.deleteByVersionIds(List.of(versionId));
        versionMapper.deleteById(versionId);
        List<MesQaInspectionRegulationVersionDO> remaining = versionMapper.selectListByRegulationId(regulation.getId());
        if (remaining.isEmpty()) {
            regulationMapper.deleteById(regulation.getId());
        } else if (Objects.equals(regulation.getCurrentVersionId(), versionId)) {
            // Do not republish an obsolete historical version implicitly.
            String status = remaining.stream().anyMatch(v -> Objects.equals(STATUS_DRAFT, v.getLifecycleStatus()))
                    ? STATUS_DRAFT : STATUS_RETIRED;
            regulationMapper.update(null,
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MesQaInspectionRegulationDO>()
                            .eq(MesQaInspectionRegulationDO::getId, regulation.getId())
                            .set(MesQaInspectionRegulationDO::getCurrentVersionId, null)
                            .set(MesQaInspectionRegulationDO::getLifecycleStatus, status));
        }
    }

    @Override
    public List<MesQaCommonRegulationSetRespVO> listCommonRegulationSets() {
        return commonRegulationSetMapper.selectListOrderByCode().stream()
                .map(this::buildCommonRegulationSetResp)
                .toList();
    }

    @Override
    public MesQaCommonRegulationSetRespVO getCommonRegulationSet(Long setId) {
        return buildCommonRegulationSetResp(requireCommonRegulationSet(setId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationSetRespVO saveCommonRegulationSet(MesQaCommonRegulationSetSaveReqVO reqVO) {
        String setCode = requireText(reqVO.getSetCode(), "通用检验规程套编号");
        String setName = requireText(reqVO.getSetName(), "通用检验规程套名称");
        String setStatus = StrUtil.blankToDefault(reqVO.getSetStatus(),
                MesQaCommonRegulationSetDO.STATUS_ENABLED);
        if (!Set.of(MesQaCommonRegulationSetDO.STATUS_ENABLED,
                MesQaCommonRegulationSetDO.STATUS_DISABLED).contains(setStatus)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "setStatus=" + setStatus);
        }
        MesQaCommonRegulationSetDO exists = commonRegulationSetMapper.selectBySetCode(setCode);
        if (reqVO.getId() == null) {
            if (exists != null) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID, "套编号已存在：" + setCode);
            }
            MesQaCommonRegulationSetDO set = MesQaCommonRegulationSetDO.builder()
                    .setCode(setCode)
                    .setName(setName)
                    .setStatus(setStatus)
                    .remark(StrUtil.trimToNull(reqVO.getRemark()))
                    .build();
            commonRegulationSetMapper.insert(set);
            return buildCommonRegulationSetResp(set);
        }
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(reqVO.getId());
        if (exists != null && !Objects.equals(exists.getId(), set.getId())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套编号已存在：" + setCode);
        }
        commonRegulationSetMapper.updateById(new MesQaCommonRegulationSetDO()
                .setId(set.getId())
                .setSetCode(setCode)
                .setSetName(setName)
                .setSetStatus(setStatus)
                .setRemark(StrUtil.trimToNull(reqVO.getRemark())));
        set.setSetCode(setCode).setSetName(setName).setSetStatus(setStatus)
                .setRemark(StrUtil.trimToNull(reqVO.getRemark()));
        return buildCommonRegulationSetResp(set);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCommonRegulationSet(Long setId) {
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(setId);
        List<MesQaCommonRegulationSetVersionDO> versions =
                commonRegulationSetVersionMapper.selectListBySetId(set.getId());
        if (!versions.isEmpty()) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "存在套版本，不能删除套：" + setId);
        }
        commonRegulationSetMapper.deleteById(set.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationSetRespVO.Version saveCommonRegulationSetVersion(
            MesQaCommonRegulationSetVersionSaveReqVO reqVO) {
        return saveCommonRegulationSetVersion(reqVO, List.of());
    }

    MesQaCommonRegulationSetRespVO.Version saveCommonRegulationSetVersion(
            MesQaCommonRegulationSetVersionSaveReqVO reqVO, List<Long> retainedVersionIds) {
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(reqVO.getSetId());
        String versionNo = requireText(reqVO.getVersionNo(), "通用检验规程套版本");
        String lifecycleStatus = StrUtil.blankToDefault(reqVO.getLifecycleStatus(),
                MesQaCommonRegulationSetVersionDO.STATUS_DRAFT);
        if (!Set.of(MesQaCommonRegulationSetVersionDO.STATUS_DRAFT,
                MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED).contains(lifecycleStatus)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "lifecycleStatus=" + lifecycleStatus);
        }
        if (CollUtil.isEmpty(reqVO.getMembers())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本成员不能为空");
        }
        MesQaCommonRegulationSetVersionDO duplicate =
                commonRegulationSetVersionMapper.selectBySetIdAndVersionNo(set.getId(), versionNo);
        MesQaCommonRegulationSetVersionDO version;
        if (reqVO.getId() == null) {
            if (duplicate != null) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本已存在：" + versionNo);
            }
            version = MesQaCommonRegulationSetVersionDO.builder()
                    .setId(set.getId())
                    .versionNo(versionNo)
                    .lifecycleStatus(lifecycleStatus)
                    .effectiveDate(reqVO.getEffectiveDate())
                    .publishedAt(Objects.equals(lifecycleStatus, MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                            ? LocalDateTime.now() : null)
                    .remark(StrUtil.trimToNull(reqVO.getRemark()))
                    .build();
            commonRegulationSetVersionMapper.insert(version);
        } else {
            version = requireCommonRegulationSetVersion(reqVO.getId());
            assertCommonRegulationSetVersionMutable(version);
            if (!Objects.equals(version.getSetId(), set.getId())) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本不属于指定套：" + reqVO.getId());
            }
            if (duplicate != null && !Objects.equals(duplicate.getId(), version.getId())) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本已存在：" + versionNo);
            }
            commonRegulationSetVersionMapper.updateById(new MesQaCommonRegulationSetVersionDO()
                    .setId(version.getId())
                    .setVersionNo(versionNo)
                    .setLifecycleStatus(lifecycleStatus)
                    .setEffectiveDate(reqVO.getEffectiveDate())
                    .setPublishedAt(Objects.equals(lifecycleStatus, MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                            && version.getPublishedAt() == null ? LocalDateTime.now() : version.getPublishedAt())
                    .setRemark(StrUtil.trimToNull(reqVO.getRemark())));
            version.setVersionNo(versionNo).setLifecycleStatus(lifecycleStatus)
                    .setEffectiveDate(reqVO.getEffectiveDate())
                    .setPublishedAt(Objects.equals(lifecycleStatus, MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                            && version.getPublishedAt() == null ? LocalDateTime.now() : version.getPublishedAt())
                    .setRemark(StrUtil.trimToNull(reqVO.getRemark()));
        }
        replaceCommonRegulationSetVersionMembers(version.getId(), reqVO.getMembers(), retainedVersionIds);
        if (Objects.equals(version.getLifecycleStatus(), MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)) {
            commonRegulationSetMapper.updateById(new MesQaCommonRegulationSetDO()
                    .setId(set.getId())
                    .setCurrentVersionId(version.getId()));
            set.setCurrentVersionId(version.getId());
        }
        return buildCommonRegulationSetVersionResp(set, version,
                commonRegulationSetVersionMemberMapper.selectListBySetVersionId(version.getId()));
    }

    private void assertCommonRegulationSetVersionMutable(MesQaCommonRegulationSetVersionDO version) {
        if (version != null && !Objects.equals(version.getLifecycleStatus(),
                MesQaCommonRegulationSetVersionDO.STATUS_DRAFT)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID,
                    "非草稿通用规程套版本不可原地修改：" + version.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCommonRegulationSetVersion(Long setVersionId) {
        MesQaCommonRegulationSetVersionDO version = requireCommonRegulationSetVersion(setVersionId);
        assertCommonRegulationSetVersionMutable(version);
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(version.getSetId());
        if (Objects.equals(set.getCurrentVersionId(), version.getId())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID,
                    "当前发布套版本不能删除：" + setVersionId);
        }
        Long enabledBindingCount = commonRegulationProductBindingMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MesQaCommonRegulationProductBindingDO>()
                        .eq(MesQaCommonRegulationProductBindingDO::getCommonRegulationSetVersionId, version.getId())
                        .eq(MesQaCommonRegulationProductBindingDO::getBindingStatus,
                                MesQaCommonRegulationProductBindingDO.STATUS_ENABLED));
        if (enabledBindingCount != null && enabledBindingCount > 0) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本已被产品绑定，不能删除：" + setVersionId);
        }
        commonRegulationSetVersionMemberMapper.deleteBySetVersionId(version.getId());
        commonRegulationSetVersionMapper.deleteById(version.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationSetRespVO.Version upgradeCommonRegulationSetItems(
            MesQaCommonRegulationSetItemsUpgradeReqVO reqVO) {
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(reqVO.getSetId());
        MesQaCommonRegulationSetVersionDO sourceVersion =
                requireCommonRegulationSetVersion(reqVO.getSourceSetVersionId());
        if (!Objects.equals(sourceVersion.getSetId(), set.getId())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID,
                    "来源套版本不属于指定套：" + reqVO.getSourceSetVersionId());
        }
        String nextSetVersionNo = requireText(reqVO.getVersionNo(), "通用检验规程套版本");
        MesQaCommonRegulationSetVersionDO duplicate =
                commonRegulationSetVersionMapper.selectBySetIdAndVersionNo(set.getId(), nextSetVersionNo);
        if (duplicate != null) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本已存在：" + nextSetVersionNo);
        }
        if (CollUtil.isEmpty(reqVO.getMembers())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本成员不能为空");
        }
        List<MesQaCommonRegulationSetVersionMemberDO> sourceMembers =
                commonRegulationSetVersionMemberMapper.selectListBySetVersionId(sourceVersion.getId());
        Set<Long> sourceMemberVersionIds = sourceMembers.stream()
                .map(MesQaCommonRegulationSetVersionMemberDO::getRegulationVersionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> requestSourceVersionIds = reqVO.getMembers().stream()
                .map(MesQaCommonRegulationSetItemsUpgradeReqVO.Member::getSourceCommonRegulationVersionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (requestSourceVersionIds.size() != reqVO.getMembers().size()) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本成员来源重复");
        }
        if (!Objects.equals(sourceMemberVersionIds, requestSourceVersionIds)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "检验项目升版成员必须与来源套版本一致");
        }
        Map<Long, CommonPublishedVersion> sourceMemberSnapshots = sourceMemberVersionIds.stream()
                .collect(Collectors.toMap(Function.identity(), this::requireCommonVersionSnapshot,
                        (left, right) -> left, LinkedHashMap::new));

        List<MesQaCommonRegulationSetVersionSaveReqVO.Member> upgradedMembers = new ArrayList<>();
        int index = 0;
        for (MesQaCommonRegulationSetItemsUpgradeReqVO.Member memberReq : reqVO.getMembers()) {
            CommonPublishedVersion sourceSnapshot =
                    sourceMemberSnapshots.get(memberReq.getSourceCommonRegulationVersionId());
            if (sourceSnapshot == null) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID,
                        "来源通用检验规程版本不存在：" + memberReq.getSourceCommonRegulationVersionId());
            }
            if (!Objects.equals(sourceSnapshot.regulation().getId(), memberReq.getCommonRegulationId())) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID,
                        "检验项目升版成员与来源通用规程不一致：" + memberReq.getSourceCommonRegulationVersionId());
            }
            MesQaInspectionRegulationSaveReqVO saveReq = new MesQaInspectionRegulationSaveReqVO();
            saveReq.setRegulationId(memberReq.getCommonRegulationId());
            saveReq.setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON);
            saveReq.setRegulationCode(memberReq.getCommonRegulationCode());
            saveReq.setRegulationName(memberReq.getCommonRegulationName());
            saveReq.setVersionNo(memberReq.getVersionNo());
            // A set upgrade starts a new member version and supplies its creation baseline.
            saveReq.setExpectedDraftRevision(0L);
            saveReq.setEffectiveDate(reqVO.getEffectiveDate());
            saveReq.setFinalInspectionApplicable(memberReq.getFinalInspectionApplicable());
            saveReq.setFinalInspectionNotApplicableReason(memberReq.getFinalInspectionNotApplicableReason());
            saveReq.setInspectionTypeRules(memberReq.getInspectionTypeRules());
            saveReq.setProcesses(memberReq.getProcesses());

            MesQaInspectionRegulationPublishedVersionRespVO published = publish(saveReq);
            MesQaCommonRegulationSetVersionSaveReqVO.Member upgraded =
                    new MesQaCommonRegulationSetVersionSaveReqVO.Member();
            upgraded.setCommonRegulationVersionId(published.getPublishedVersionId());
            upgraded.setSort(memberReq.getSort() == null ? (++index * 10) : memberReq.getSort());
            upgraded.setMemberRole(memberReq.getMemberRole());
            upgraded.setRemark(memberReq.getRemark());
            upgradedMembers.add(upgraded);
        }

        MesQaCommonRegulationSetVersionSaveReqVO setVersionReq = new MesQaCommonRegulationSetVersionSaveReqVO();
        setVersionReq.setSetId(set.getId());
        setVersionReq.setVersionNo(nextSetVersionNo);
        setVersionReq.setLifecycleStatus(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED);
        setVersionReq.setEffectiveDate(reqVO.getEffectiveDate());
        setVersionReq.setRemark(StrUtil.blankToDefault(StrUtil.trim(reqVO.getRemark()),
                "检验项目编辑升版自 " + sourceVersion.getVersionNo()));
        setVersionReq.setMembers(upgradedMembers);
        return saveCommonRegulationSetVersion(setVersionReq);
    }

    @Override
    public List<MesQaCommonRegulationSetVersionOptionRespVO> listCommonRegulationPublishedSetVersions() {
        List<MesQaCommonRegulationSetDO> sets = commonRegulationSetMapper.selectListOrderByCode();
        Map<Long, MesQaCommonRegulationSetDO> setMap = sets.stream()
                .collect(Collectors.toMap(MesQaCommonRegulationSetDO::getId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new));
        List<Long> setIds = new ArrayList<>(setMap.keySet());
        List<MesQaCommonRegulationSetVersionDO> versions =
                commonRegulationSetVersionMapper.selectListBySetIds(setIds);
        Map<Long, List<MesQaCommonRegulationSetVersionMemberDO>> membersByVersionId =
                commonRegulationSetVersionMemberMapper.selectListBySetVersionIds(
                                versions.stream().map(MesQaCommonRegulationSetVersionDO::getId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(
                                MesQaCommonRegulationSetVersionMemberDO::getSetVersionId,
                                LinkedHashMap::new, Collectors.toList()));
        return versions.stream()
                .filter(version -> Objects.equals(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED,
                        version.getLifecycleStatus()))
                .map(version -> {
                    MesQaCommonRegulationSetDO set = setMap.get(version.getSetId());
                    if (set == null) {
                        throw exception(QA_COMMON_REGULATION_SET_INVALID,
                                "套版本引用的套不存在：" + version.getId());
                    }
                    return MesQaCommonRegulationSetVersionOptionRespVO.builder()
                            .commonRegulationSetId(set.getId())
                            .commonRegulationSetVersionId(version.getId())
                            .commonRegulationSetCode(set.getSetCode())
                            .commonRegulationSetName(set.getSetName())
                            .versionNo(version.getVersionNo())
                            .lifecycleStatus(version.getLifecycleStatus())
                            .effectiveDate(version.getEffectiveDate())
                            .publishedAt(version.getPublishedAt())
                            .memberCount(membersByVersionId.getOrDefault(version.getId(), List.of()).size())
                            .build();
                })
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationBindingRespVO bindCommonRegulationVersion(MesQaCommonRegulationBindReqVO reqVO) {
        DccProjectCodeDO productProjectCode = requireEnabledDccProjectCode(reqVO.getDccProjectCodeId());
        Long projectId = productProjectCode.getId();
        CommonPublishedSetVersion setVersion =
                requireCommonPublishedSetVersion(reqVO.getCommonRegulationSetVersionId());
        MesQaCommonRegulationSetVersionMemberDO firstMember = setVersion.members().get(0);
        CommonPublishedVersion firstCommonVersion =
                requireCommonVersionSnapshot(firstMember.getRegulationVersionId());
        disableEnabledCommonRegulationBinding(projectId);
        MesQaCommonRegulationProductBindingDO binding = MesQaCommonRegulationProductBindingDO.builder()
                .productDccProjectCodeId(projectId)
                .commonRegulationSetId(setVersion.set().getId())
                .commonRegulationSetVersionId(setVersion.version().getId())
                .regulationId(firstCommonVersion.regulation().getId())
                .regulationVersionId(firstCommonVersion.version().getId())
                .scopeCode(MesQaCommonRegulationProductBindingDO.SCOPE_COMMON_PACKAGING)
                .bindingStatus(MesQaCommonRegulationProductBindingDO.STATUS_ENABLED)
                .changeReason(StrUtil.trimToNull(reqVO.getChangeReason()))
                .build();
        commonRegulationProductBindingMapper.insert(binding);
        return buildCommonBindingResp(productProjectCode.getId(), binding,
                firstCommonVersion.regulation(), firstCommonVersion.version());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationBindingRespVO saveCommonRegulationBindingList(
            MesQaCommonRegulationBindingListSaveReqVO reqVO) {
        DccProjectCodeDO project = requireEnabledDccProjectCode(reqVO.getDccProjectCodeId());
        Long projectId = project.getId();
        List<Long> versionIds = reqVO.getCommonRegulationVersionIds();
        if (versionIds == null) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "通用规程绑定列表不能为空");
        }
        if (versionIds.isEmpty()) {
            return unbindCommonRegulation(project.getId());
        }
        MesQaCommonRegulationProductBindingDO current =
                commonRegulationProductBindingMapper.selectEnabledByProjectId(projectId);
        List<Long> currentVersionIds = currentCommonVersionIds(current);
        if (current != null) {
            if (currentVersionIds.equals(versionIds)) {
                return buildCommonBindingResp(project.getId(), current);
            }
        }
        Set<Long> seenRegulationIds = new LinkedHashSet<>();
        for (Long versionId : versionIds) {
            CommonPublishedVersion snapshot = currentVersionIds.contains(versionId)
                    ? requireCommonVersionSnapshot(versionId) : requireCommonCurrentPublishedVersion(versionId);
            if (!seenRegulationIds.add(snapshot.regulation().getId())) {
                throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "同一通用规程不能重复绑定");
            }
        }

        // Publish a separate product composition; never edit a shared published set version.
        String setCode = "QA-COMMON-PROJECT-" + projectId;
        MesQaCommonRegulationSetDO set = commonRegulationSetMapper.selectBySetCode(setCode);
        if (set == null) {
            set = MesQaCommonRegulationSetDO.builder()
                    .setCode(setCode)
                    .setName(project.getProjectCode() + " 通用规程组合")
                    .setStatus(MesQaCommonRegulationSetDO.STATUS_ENABLED)
                    .build();
            commonRegulationSetMapper.insert(set);
        }
        int nextNumber = commonRegulationSetVersionMapper.selectListBySetId(set.getId()).size() + 1;
        while (commonRegulationSetVersionMapper.selectBySetIdAndVersionNo(set.getId(), "A/" + nextNumber) != null) {
            nextNumber++;
        }
        MesQaCommonRegulationSetVersionSaveReqVO versionReq = new MesQaCommonRegulationSetVersionSaveReqVO();
        versionReq.setSetId(set.getId());
        versionReq.setVersionNo("A/" + nextNumber);
        versionReq.setLifecycleStatus(STATUS_PUBLISHED);
        versionReq.setRemark(reqVO.getChangeReason());
        List<MesQaCommonRegulationSetVersionSaveReqVO.Member> members = new ArrayList<>();
        for (int index = 0; index < versionIds.size(); index++) {
            MesQaCommonRegulationSetVersionSaveReqVO.Member member =
                    new MesQaCommonRegulationSetVersionSaveReqVO.Member();
            member.setCommonRegulationVersionId(versionIds.get(index));
            member.setSort((index + 1) * 10);
            members.add(member);
        }
        versionReq.setMembers(members);
        MesQaCommonRegulationSetRespVO.Version saved = saveCommonRegulationSetVersion(versionReq, currentVersionIds);
        MesQaCommonRegulationBindReqVO bindReq = new MesQaCommonRegulationBindReqVO();
        bindReq.setDccProjectCodeId(project.getId());
        bindReq.setCommonRegulationSetVersionId(saved.getId());
        bindReq.setChangeReason(reqVO.getChangeReason());
        return bindCommonRegulationVersion(bindReq);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesQaCommonRegulationBindingRespVO unbindCommonRegulation(Long dccProjectCodeId) {
        DccProjectCodeDO productProjectCode = requireEnabledDccProjectCode(dccProjectCodeId);
        Long projectId = productProjectCode.getId();
        MesQaCommonRegulationProductBindingDO previous =
                commonRegulationProductBindingMapper.selectEnabledByProjectId(projectId);
        disableEnabledCommonRegulationBinding(projectId);
        if (previous == null) {
            return null;
        }
        previous.setBindingStatus(MesQaCommonRegulationProductBindingDO.STATUS_DISABLED);
        return buildCommonBindingResp(productProjectCode.getId(), previous);
    }

    private List<Long> currentCommonVersionIds(MesQaCommonRegulationProductBindingDO binding) {
        if (binding == null) return List.of();
        if (binding.getCommonRegulationSetVersionId() == null) return List.of(binding.getRegulationVersionId());
        return requireCommonPublishedSetVersion(binding.getCommonRegulationSetVersionId()).members().stream()
                .map(MesQaCommonRegulationSetVersionMemberDO::getRegulationVersionId).toList();
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getLockedVersionForOrder(
            Long dccProjectCodeId, Long qaRegulationId, Long qaRegulationVersionId) {
        MesQaInspectionRegulationDO regulation = requireLockedRegulation(dccProjectCodeId, qaRegulationId);
        MesQaInspectionRegulationVersionDO version =
                requireLockedVersion(regulation.getId(), qaRegulationVersionId);
        return requireProductionItems(buildVersionResp(regulation, version));
    }

    // Validate the actual frozen rows for execution, not the latest editable draft. Historical
    // detail lookups remain readable and do not re-run today's stage rules on old versions.
    private static MesQaInspectionRegulationPublishedVersionRespVO requireProductionItems(
            MesQaInspectionRegulationPublishedVersionRespVO version) {
        var missing = missingFields(version);
        if (!missing.isEmpty()) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID,
                    "不能用于生产检验，请补齐：" + describeMissingFields(missing));
        }
        return version;
    }

    @Override
    public MesQaInspectionRegulationPublishedVersionRespVO getLockedCommonVersionForOrder(
            Long qaRegulationId, Long qaRegulationVersionId) {
        if (qaRegulationId == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, null);
        }
        MesQaInspectionRegulationDO regulation = regulationMapper.selectById(qaRegulationId);
        if (regulation == null || !Objects.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON,
                regulation.getOwnerModule())) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID,
                    "通用规程不存在，regulationId=" + qaRegulationId);
        }
        MesQaInspectionRegulationVersionDO version =
                requireLockedVersion(regulation.getId(), qaRegulationVersionId);
        return buildVersionResp(regulation, version);
    }

    @Override
    public List<MesQaInspectionRegulationProjectStatusRespVO> getProjectStatuses(
            Collection<Long> dccProjectCodeIds) {
        List<Long> requestedIds = dccProjectCodeIds == null ? List.of() : dccProjectCodeIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (requestedIds.isEmpty()) {
            return List.of();
        }
        Map<Long, MesQaInspectionRegulationDO> regulationByDccProject = regulationMapper
                .selectListByDccProjectCodeIds(requestedIds).stream()
                .collect(Collectors.toMap(MesQaInspectionRegulationDO::getDccProjectCodeId,
                        Function.identity(), (left, right) -> left, LinkedHashMap::new));
        return requestedIds.stream()
                .map(dccProjectCodeId -> {
                    MesQaInspectionRegulationDO regulation = regulationByDccProject.get(dccProjectCodeId);
                    MesQaInspectionRegulationVersionDO latestDraft = regulation == null ? null
                            : versionMapper.selectLatestDraftByRegulationId(regulation.getId());
                    MesQaInspectionRegulationVersionDO published = regulation == null
                            ? null : versionMapper.selectLatestPublishedByRegulationId(regulation.getId());
                    return buildProjectStatus(dccProjectCodeId, regulation, latestDraft, published);
                })
                .toList();
    }

    private DraftContext saveDraftInternal(MesQaInspectionRegulationSaveReqVO reqVO,
                                           DccProjectCodeDO dccProjectCode) {
        MesQaInspectionRegulationDO regulation = resolveRegulation(reqVO, dccProjectCode);
        MesQaInspectionRegulationVersionDO version = versionMapper.selectByRegulationIdAndVersionNoForUpdate(regulation.getId(), StrUtil.trim(reqVO.getVersionNo()));
        if (version == null && Objects.equals(regulation.getOwnerModule(), MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                && versionMapper.selectUsedVersionNos(regulation.getId()).contains(StrUtil.trim(reqVO.getVersionNo()))) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_CONFLICT, "版本号已使用（含已删除版本），请选择新版本：" + reqVO.getVersionNo());
        }
        if (version != null && Objects.equals(version.getLifecycleStatus(), STATUS_PUBLISHED)) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_IMMUTABLE, version.getId());
        }
        if (version != null && !Objects.equals(version.getLifecycleStatus(), STATUS_DRAFT)) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_CONFLICT, version.getId());
        }

        if (reqVO.getExpectedDraftRevision() == null || reqVO.getExpectedDraftRevision() < 0
                || !Objects.equals(reqVO.getExpectedDraftRevision(), version == null ? 0L : version.getDraftRevision())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_CONFLICT, reqVO.getVersionNo());
        }
        MesQaInspectionRegulationVersionDO previous = version != null ? version
                : versionMapper.selectLatestPublishedByRegulationId(regulation.getId());
        var source = previous == null ? null : parseSnapshotRequest(previous);
        Long currentVersionId = regulation.getCurrentVersionId() == null ? 0L : regulation.getCurrentVersionId();
        // 先锁定规程再比较来源，避免旧草稿覆盖后来发布的版本（包括主动清空的状态）。
        if ((version != null && source.getFileSourceVersionId() != null
                && !Objects.equals(source.getFileSourceVersionId(), currentVersionId))
                || (reqVO.getFileSourceVersionId() != null
                && !Objects.equals(reqVO.getFileSourceVersionId(), currentVersionId))) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_CONFLICT, reqVO.getVersionNo());
        }
        reqVO.setFileSourceVersionId(currentVersionId);
        var inherited = source == null ? null : source.getRegulationFile();
        if (reqVO.getRegulationFile() == null) {
            reqVO.setRegulationFile(inherited);
        } else {
            reqVO.setRegulationFile(versionFiles.bind(dccProjectCode == null ? "common" : "inspection",
                    reqVO.getRegulationFile(), inherited));
        }
        if (!Objects.equals(regulation.getOwnerModule(), MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)) {
            // Omitted means retain the version's selection; [] explicitly clears it.
            if (reqVO.getCommonRegulationVersionIds() == null && previous != null) {
                reqVO.setCommonRegulationVersionIds(source.getCommonRegulationVersionIds());
            }
            List<Long> effectiveIds = currentCommonVersionIds(
                    commonRegulationProductBindingMapper.selectEnabledByProjectId(dccProjectCode.getId()));
            if (reqVO.getCommonRegulationVersionIds() == null) {
                // A version without an association snapshot inherits the product's effective binding.
                reqVO.setCommonRegulationVersionIds(effectiveIds);
            }
            Set<Long> seenRegulations = new LinkedHashSet<>();
            for (Long id : reqVO.getCommonRegulationVersionIds()) {
                CommonPublishedVersion common = effectiveIds.contains(id)
                        ? requireCommonVersionSnapshot(id) : requireCommonCurrentPublishedVersion(id);
                if (!seenRegulations.add(common.regulation().getId())) {
                    throw exception(QA_COMMON_REGULATION_BINDING_INVALID, "同一通用规程不能重复绑定");
                }
            }
        }
        if (previous != null) {
            var previousRequest = source;
            if (reqVO.getBatchRanges() == null && CollUtil.isNotEmpty(previousRequest.getBatchRanges())) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "已有检验范围，请在产品 QA 规程中确认分段或明确清空");
            }
            var previousItems = indexSnapshotItemsByCode(previousRequest);
            for (var process : reqVO.getProcesses()) {
                for (var item : process.getItems()) {
                    var old = previousItems.get(StrUtil.trim(item.getItemCode()));
                    if (old != null && StrUtil.isNotBlank(old.getEquipmentUnboundReason())
                            && StrUtil.isBlank(item.getEquipmentUnboundReason())
                            && !Boolean.FALSE.equals(item.getEquipmentRequired())
                            && (dccProjectCode == null ? CollUtil.isEmpty(item.getEquipmentOptions())
                                : equipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                                    dccProjectCode.getId(), previous.getId(), List.of(item.getItemCode()))
                                    .getOrDefault(item.getItemCode(), List.of()).isEmpty())) {
                        throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID,
                                "不得丢弃已记录的器具未绑定原因：" + item.getItemName());
                    }
                }
            }
        }
        String inspectionTypeRulesJson = JSON.toJSONString(reqVO.getInspectionTypeRules());
        if (CollUtil.isNotEmpty(reqVO.getBatchRanges())) {
            if (Objects.equals(regulation.getOwnerModule(), MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "检验范围只能设置在产品 QA 规程上");
            }
            QaBatchRanges.validateDraft(reqVO, processMapper.selectListByVersionIds(reqVO.getCommonRegulationVersionIds()));
        }
        String snapshotJson = JSON.toJSONString(reqVO);
        if (version == null) {
            version = MesQaInspectionRegulationVersionDO.builder()
                    .regulationId(regulation.getId())
                    .versionNo(StrUtil.trim(reqVO.getVersionNo()))
                    .lifecycleStatus(STATUS_DRAFT)
                    .draftRevision(1L)
                    .effectiveDate(reqVO.getEffectiveDate())
                    .inspectionTypeRulesJson(inspectionTypeRulesJson)
                    .finalInspectionApplicable(reqVO.getFinalInspectionApplicable())
                    .finalInspectionNotApplicableReason(normalizeFinalInspectionReason(reqVO))
                    .snapshotJson(snapshotJson)
                    .build();
            versionMapper.insert(version);
            versionOperateLogService.qa(previous == null ? "创建" : "升版", regulation, previous, version);
        } else {
            int updated = versionMapper.update(new MesQaInspectionRegulationVersionDO()
                    .setDraftRevision(version.getDraftRevision() + 1)
                    .setEffectiveDate(reqVO.getEffectiveDate())
                    .setInspectionTypeRulesJson(inspectionTypeRulesJson)
                    .setFinalInspectionApplicable(reqVO.getFinalInspectionApplicable())
                    .setFinalInspectionNotApplicableReason(normalizeFinalInspectionReason(reqVO))
                    .setSnapshotJson(snapshotJson),
                    new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<MesQaInspectionRegulationVersionDO>()
                            // Null entity fields are skipped by MyBatis. Clearing a draft must also clear its old evidence.
                            .set(reqVO.getEffectiveDate() == null, "effective_date", null)
                            .set(normalizeFinalInspectionReason(reqVO) == null, "final_inspection_not_applicable_reason", null)
                            .lambda()
                            .eq(MesQaInspectionRegulationVersionDO::getId, version.getId())
                            .eq(MesQaInspectionRegulationVersionDO::getLifecycleStatus, STATUS_DRAFT)
                            .eq(MesQaInspectionRegulationVersionDO::getDraftRevision, reqVO.getExpectedDraftRevision()));
            if (updated != 1) throw exception(QA_INSPECTION_REGULATION_VERSION_CONFLICT, version.getId());
            version.setDraftRevision(version.getDraftRevision() + 1);
            version.setEffectiveDate(reqVO.getEffectiveDate())
                    .setInspectionTypeRulesJson(inspectionTypeRulesJson)
                    .setFinalInspectionApplicable(reqVO.getFinalInspectionApplicable())
                    .setFinalInspectionNotApplicableReason(normalizeFinalInspectionReason(reqVO))
                    .setSnapshotJson(snapshotJson);
            itemMapper.deletePhysicallyByVersionId(version.getId());
            processMapper.deletePhysicallyByVersionId(version.getId());
        }

        for (MesQaInspectionRegulationSaveReqVO.InspectionProcess processReq : reqVO.getProcesses()) {
            MesQaInspectionRegulationProcessDO process = MesQaInspectionRegulationProcessDO.builder()
                    .regulationVersionId(version.getId())
                    .processCode(StrUtil.trim(processReq.getProcessCode()))
                    .processName(StrUtil.trim(processReq.getProcessName()))
                    .sort(processReq.getSort())
                    .build();
            processMapper.insert(process);
            for (MesQaInspectionRegulationSaveReqVO.InspectionItem itemReq : processReq.getItems()) {
                Set<String> types = normalizedInspectionTypes(itemReq.getApplicableInspectionTypes());
                if (types.isEmpty()) {
                    // Keep the draft item's identity and equipment links without inventing a stage.
                    itemMapper.insert(toItemDO(version.getId(), process.getId(), itemReq, null));
                }
                for (String inspectionType : types) {
                    itemMapper.insert(toItemDO(version.getId(), process.getId(), itemReq,
                            inspectionType));
                }
            }
        }
        return new DraftContext(regulation, version);
    }

    private MesQaInspectionRegulationDO resolveRegulation(MesQaInspectionRegulationSaveReqVO reqVO,
                                                          DccProjectCodeDO dccProjectCode) {
        String ownerModule = resolveOwnerModule(reqVO.getOwnerModule());
        boolean common = Objects.equals(ownerModule, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON);
        MesQaInspectionRegulationDO regulation = reqVO.getRegulationId() == null
                ? (common ? regulationMapper.selectCommonByCode(StrUtil.trim(reqVO.getRegulationCode()))
                    : regulationMapper.selectByDccProjectCodeId(dccProjectCode.getId(), ownerModule))
                : regulationMapper.selectById(reqVO.getRegulationId());
        if (reqVO.getRegulationId() != null && regulation == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, reqVO.getRegulationId());
        }
        if (regulation != null) {
            regulation = regulationMapper.selectByIdForUpdate(regulation.getId());
            if (regulation == null) throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, reqVO.getRegulationId());
        }
        if (!common && regulation != null
                && !Objects.equals(regulation.getDccProjectCodeId(), dccProjectCode.getId())) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, dccProjectCode.getId());
        }
        if (regulation != null && !Objects.equals(regulation.getOwnerModule(), ownerModule)) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID,
                    "ownerModule=" + ownerModule + ", regulationId=" + regulation.getId());
        }
        if (common && regulation != null
                && !Objects.equals(regulation.getRegulationCode(), StrUtil.trim(reqVO.getRegulationCode()))) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_COMMON_REGULATION_CODE_IMMUTABLE,
                    "与既有规程不一致，请恢复原编号或重新导入");
        }
        if (regulation != null) {
            if (!Objects.equals(regulation.getLifecycleStatus(), STATUS_PUBLISHED)) {
                regulationMapper.updateById(new MesQaInspectionRegulationDO()
                        .setId(regulation.getId())
                        .setLifecycleStatus(STATUS_DRAFT)
                        .setRegulationCode(StrUtil.trim(reqVO.getRegulationCode()))
                        .setRegulationName(StrUtil.trim(reqVO.getRegulationName())));
                regulation.setLifecycleStatus(STATUS_DRAFT)
                        .setRegulationCode(StrUtil.trim(reqVO.getRegulationCode()))
                        .setRegulationName(StrUtil.trim(reqVO.getRegulationName()));
            }
            return regulation;
        }
        regulation = MesQaInspectionRegulationDO.builder()
                .dccProjectCodeId(common ? null : dccProjectCode.getId())
                .ownerModule(ownerModule)
                .regulationCode(StrUtil.trim(reqVO.getRegulationCode()))
                .regulationName(StrUtil.trim(reqVO.getRegulationName()))
                .lifecycleStatus(STATUS_DRAFT)
                .build();
        try {
            regulationMapper.insert(regulation);
        } catch (DuplicateKeyException ex) {
            if (!common && hasConstraint(ex, "uk_mes_qa_regulation_active_dcc")) {
                throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_DUPLICATE, dccProjectCode.getId());
            }
            throw ex;
        }
        return regulation;
    }

    private String resolveOwnerModule(String ownerModule) {
        if (StrUtil.isBlank(ownerModule)) {
            return MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA;
        }
        String normalized = StrUtil.trim(ownerModule);
        if (Objects.equals(normalized, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)
                || Objects.equals(normalized, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)) {
            return normalized;
        }
        throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, "ownerModule=" + ownerModule);
    }

    private MesQaInspectionRegulationPublishedVersionRespVO buildVersionResp(
            MesQaInspectionRegulationDO regulation, MesQaInspectionRegulationVersionDO version) {
        JSONObject snapshot = parseSnapshot(version);
        MesQaInspectionRegulationSaveReqVO snapshotReq = parseSnapshotRequest(version);
        Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> snapshotItemsByCode =
                indexSnapshotItemsByCode(snapshotReq);
        List<MesQaInspectionRegulationProcessDO> processes = processMapper.selectListByVersionId(version.getId());
        if (processes.isEmpty()) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
        List<MesQaInspectionRegulationItemDO> items = itemMapper.selectListByVersionId(version.getId());
        var result = MesQaInspectionRegulationPublishedVersionRespVO.builder()
                .dccProjectCodeId(regulation.getDccProjectCodeId())
                .regulationId(regulation.getId())
                .publishedVersionId(version.getId())
                .versionNo(version.getVersionNo())
                .regulationFile(snapshotReq.getRegulationFile())
                .fileSourceVersionId(STATUS_DRAFT.equals(version.getLifecycleStatus())
                        ? snapshotReq.getFileSourceVersionId() : version.getId())
                .draftRevision(version.getDraftRevision())
                .effectiveDate(version.getEffectiveDate())
                .publishedAt(version.getPublishedAt())
                .immutable(!Objects.equals(version.getLifecycleStatus(), STATUS_DRAFT))
                .lifecycleStatus(version.getLifecycleStatus())
                .regulationCode(firstNonBlank(snapshot.getString("regulationCode"), regulation.getRegulationCode()))
                .regulationName(firstNonBlank(snapshot.getString("regulationName"), regulation.getRegulationName()))
                .finalInspectionApplicable(version.getFinalInspectionApplicable())
                .finalInspectionNotApplicableReason(version.getFinalInspectionNotApplicableReason())
                .batchRanges(snapshotReq.getBatchRanges())
                .inspectionTypeRules(parseInspectionTypeRules(version))
                .processes(buildProcessResponses(processes, items, version.getId(), snapshotItemsByCode))
                .commonRegulationVersions(snapshotReq.getCommonRegulationVersionIds() == null ? null
                        : snapshotReq.getCommonRegulationVersionIds().stream().map(id -> {
                            CommonPublishedVersion common = requireCommonVersionSnapshot(id);
                            return MesQaCommonRegulationVersionOptionRespVO.builder()
                                    .commonRegulationId(common.regulation().getId())
                                    .commonRegulationVersionId(common.version().getId())
                                    .commonRegulationCode(common.regulation().getRegulationCode())
                                    .commonRegulationName(requireSnapshotRegulationName(common.version()))
                                    .versionNo(common.version().getVersionNo())
                                    .lifecycleStatus(common.version().getLifecycleStatus()).build();
                        }).toList())
                .build();
        result.setMissingFields(STATUS_DRAFT.equals(version.getLifecycleStatus())
                ? missingFields(result) : List.of());
        return result;
    }

    private static List<MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess> buildProcessResponses(
            List<MesQaInspectionRegulationProcessDO> processes,
            List<MesQaInspectionRegulationItemDO> items,
            Long versionId,
            Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> snapshotItemsByCode) {
        Map<Long, List<MesQaInspectionRegulationItemDO>> itemsByProcess = items.stream()
                .collect(Collectors.groupingBy(MesQaInspectionRegulationItemDO::getQaProcessId));
        Set<Long> processIds = processes.stream().map(MesQaInspectionRegulationProcessDO::getId).collect(Collectors.toSet());
        if (items.stream().anyMatch(item -> item.getQaProcessId() == null || !processIds.contains(item.getQaProcessId()))) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, versionId);
        }
        return processes.stream()
                .map(process -> MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess.builder()
                        .qaProcessId(process.getId())
                        .processCode(process.getProcessCode())
                        .processName(process.getProcessName())
                        .sort(process.getSort())
                        .items(buildItemResponses(itemsByProcess.get(process.getId()),
                                snapshotItemsByCode, versionId))
                        .build())
                .toList();
    }

    private static List<MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem> buildItemResponses(
            List<MesQaInspectionRegulationItemDO> processItems,
            Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> snapshotItemsByCode,
            Long versionId) {
        if (CollUtil.isEmpty(processItems)) {
            return List.of();
        }
        Map<String, List<MesQaInspectionRegulationItemDO>> rowsByItemCode = processItems.stream()
                .sorted(Comparator.comparing(MesQaInspectionRegulationItemDO::getItemSort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesQaInspectionRegulationItemDO::getItemCode)
                        .thenComparing(MesQaInspectionRegulationItemDO::getInspectionType,
                                Comparator.nullsLast(String::compareTo)))
                .collect(Collectors.groupingBy(MesQaInspectionRegulationItemDO::getItemCode,
                        LinkedHashMap::new, Collectors.toList()));
        return rowsByItemCode.values().stream()
                .map(rows -> buildItemResponse(rows, snapshotItemsByCode, versionId))
                .toList();
    }

    private static MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem buildItemResponse(
            List<MesQaInspectionRegulationItemDO> rows,
            Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> snapshotItemsByCode,
            Long versionId) {
        MesQaInspectionRegulationItemDO source = rows.get(0);
        MesQaInspectionRegulationSaveReqVO.InspectionItem snapshotItem =
                snapshotItemsByCode.get(StrUtil.trim(source.getItemCode()));
        List<String> applicableTypes = rows.stream()
                .map(MesQaInspectionRegulationItemDO::getInspectionType)
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparingInt(type -> INSPECTION_TYPE_ORDER.getOrDefault(type, 99)))
                .toList();
        Integer firstQuantity = rows.stream()
                .filter(item -> Objects.equals(item.getInspectionType(), "FIRST"))
                .map(MesQaInspectionRegulationItemDO::getFirstInspectionQuantity)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
        String inspectionLevel = rows.stream()
                .filter(item -> isPatrolInspectionType(item.getInspectionType()))
                .map(MesQaInspectionRegulationItemDO::getInspectionLevel)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
        return MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem.builder()
                .itemSort(source.getItemSort())
                .itemCode(source.getItemCode())
                .itemName(source.getItemName())
                .inspectionMethod(source.getInspectionMethod())
                .inspectionTool(source.getInspectionTool())
                .equipmentUnboundReason(snapshotItem == null ? null : snapshotItem.getEquipmentUnboundReason())
                .equipmentRequired(snapshotItem == null ? null : snapshotItem.getEquipmentRequired())
                .samplingPlanText(source.getSamplingPlanText())
                .standardText(source.getStandardText())
                .standardLowerLimit(source.getStandardLowerLimit())
                .standardUpperLimit(source.getStandardUpperLimit())
                .standardUnit(source.getStandardUnit())
                .standardPrecision(source.getStandardPrecision())
                .resultType(source.getResultType())
                .applicableInspectionTypes(applicableTypes)
                .firstInspectionQuantity(firstQuantity)
                .finalInspectionQuantity(rows.stream().filter(item -> "FINAL".equals(item.getInspectionType()))
                        .map(MesQaInspectionRegulationItemDO::getFirstInspectionQuantity).filter(Objects::nonNull).findFirst().orElse(null))
                .inspectionLevel(inspectionLevel)
                .aql(rows.stream().map(MesQaInspectionRegulationItemDO::getAql)
                        .filter(Objects::nonNull).findFirst().orElse(null))
                .critical(source.getCritical())
                .failureRule(source.getFailureRule())
                .sourceNote(source.getSourceNote())
                .sourceOriginalPage(source.getSourceOriginalPage())
                .sourceOriginalItem(source.getSourceOriginalItem())
                .sourceOriginalExcerpt(source.getSourceOriginalExcerpt())
                .sourceOriginalMethod(source.getSourceOriginalMethod())
                .equipmentOptions(normalizeInspectionItemEquipmentOptions(snapshotItem, versionId))
                .build();
    }

    private static List<MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule>
    parseInspectionTypeRules(MesQaInspectionRegulationVersionDO version) {
        if (StrUtil.isBlank(version.getInspectionTypeRulesJson())) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
        try {
            List<MesQaInspectionRegulationSaveReqVO.InspectionTypeRule> sourceRules = JSON.parseArray(
                    version.getInspectionTypeRulesJson(), MesQaInspectionRegulationSaveReqVO.InspectionTypeRule.class);
            return sourceRules.stream()
                    .map(rule -> MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule.builder()
                            .key(rule.getKey())
                            .inspectionType(rule.getInspectionType())
                            .label(rule.getLabel())
                            .roundLabel(rule.getRoundLabel())
                            .required(rule.getRequired())
                            .fixedQuantity(rule.getFixedQuantity())
                            .notApplicableReason(rule.getNotApplicableReason())
                            .taskRule(rule.getTaskRule())
                            .releaseGate(rule.getReleaseGate())
                            .build())
                    .toList();
        } catch (RuntimeException ex) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
    }

    private record ValidatedRequest(DccProjectCodeDO project,
                                    List<MesQaInspectionRegulationMissingFieldVO> missingFields) {
    }

    private ValidatedRequest validateRequest(MesQaInspectionRegulationSaveReqVO reqVO, boolean draft) {
        boolean common = Objects.equals(resolveOwnerModule(reqVO.getOwnerModule()),
                MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON);
        DccProjectCodeDO dccProjectCode = common ? null : requireEnabledDccProjectCode(reqVO.getDccProjectCodeId());
        if (common) reqVO.setDccProjectCodeId(null);
        if (StrUtil.isBlank(reqVO.getRegulationCode()) || StrUtil.isBlank(reqVO.getRegulationName())
                || StrUtil.isBlank(reqVO.getVersionNo())) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "regulation header");
        }
        boolean allowMissing = draft && !common;
        validateProcesses(reqVO);
        validateFinalInspectionApplicability(reqVO, allowMissing);
        if (allowMissing && Boolean.FALSE.equals(reqVO.getFinalInspectionApplicable())
                && StrUtil.isBlank(reqVO.getFinalInspectionNotApplicableReason())) {
            // Production rule validation requires evidence; a draft still needs an unambiguous stage structure.
            validateDraftStageStructure(reqVO);
        } else {
            validateInspectionTypeRules(reqVO);
        }
        var missing = missingFields(reqVO);
        if (!allowMissing && !missing.isEmpty()) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "请补齐：" + describeMissingFields(missing));
        }
        if (!draft && !common) {
            validateEnabledInspectionCoverage(reqVO);
        }
        return new ValidatedRequest(dccProjectCode, missing);
    }

    private DccProjectCodeDO requireEnabledDccProjectCode(Long dccProjectCodeId) {
        if (dccProjectCodeId == null) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, "未选择项目代码");
        }
        DccProjectCodeDO projectCode = dccProjectCodeMapper.selectById(dccProjectCodeId);
        if (projectCode == null || !Objects.equals(projectCode.getStatus(), DccProjectCodeStatusConstants.ENABLE)) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, dccProjectCodeId);
        }
        return projectCode;
    }

    private String requireText(String value, String label) {
        String text = StrUtil.trim(value);
        if (StrUtil.isBlank(text)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, label + "不能为空");
        }
        return text;
    }

    private MesQaCommonRegulationSetDO requireCommonRegulationSet(Long setId) {
        if (setId == null) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, null);
        }
        MesQaCommonRegulationSetDO set = commonRegulationSetMapper.selectById(setId);
        if (set == null) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, setId);
        }
        return set;
    }

    private MesQaCommonRegulationSetVersionDO requireCommonRegulationSetVersion(Long setVersionId) {
        if (setVersionId == null) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本不能为空");
        }
        MesQaCommonRegulationSetVersionDO version = commonRegulationSetVersionMapper.selectById(setVersionId);
        if (version == null) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, setVersionId);
        }
        return version;
    }

    private CommonPublishedSetVersion requireCommonPublishedSetVersion(Long setVersionId) {
        MesQaCommonRegulationSetVersionDO version = requireCommonRegulationSetVersion(setVersionId);
        if (!Objects.equals(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED, version.getLifecycleStatus())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "只能绑定已发布套版本：" + setVersionId);
        }
        MesQaCommonRegulationSetDO set = requireCommonRegulationSet(version.getSetId());
        if (!Objects.equals(MesQaCommonRegulationSetDO.STATUS_ENABLED, set.getSetStatus())) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套已停用：" + set.getId());
        }
        List<MesQaCommonRegulationSetVersionMemberDO> members =
                commonRegulationSetVersionMemberMapper.selectListBySetVersionId(version.getId());
        if (CollUtil.isEmpty(members)) {
            throw exception(QA_COMMON_REGULATION_SET_INVALID, "套版本成员为空：" + setVersionId);
        }
        for (MesQaCommonRegulationSetVersionMemberDO member : members) {
            requireCommonVersionSnapshot(member.getRegulationVersionId());
        }
        return new CommonPublishedSetVersion(set, version, members);
    }

    private void replaceCommonRegulationSetVersionMembers(Long setVersionId,
            List<MesQaCommonRegulationSetVersionSaveReqVO.Member> memberReqs, List<Long> retainedVersionIds) {
        commonRegulationSetVersionMemberMapper.deleteBySetVersionId(setVersionId);
        Set<Long> seenVersionIds = new LinkedHashSet<>();
        int index = 0;
        for (MesQaCommonRegulationSetVersionSaveReqVO.Member memberReq : memberReqs) {
            CommonPublishedVersion publishedVersion =
                    retainedVersionIds.contains(memberReq.getCommonRegulationVersionId())
                            ? requireCommonVersionSnapshot(memberReq.getCommonRegulationVersionId(), true)
                            : requireCommonCurrentPublishedVersion(memberReq.getCommonRegulationVersionId());
            if (!seenVersionIds.add(publishedVersion.version().getId())) {
                throw exception(QA_COMMON_REGULATION_SET_INVALID,
                        "套版本成员重复：" + publishedVersion.version().getId());
            }
            Integer sort = memberReq.getSort() == null ? (++index * 10) : memberReq.getSort();
            commonRegulationSetVersionMemberMapper.insert(MesQaCommonRegulationSetVersionMemberDO.builder()
                    .setVersionId(setVersionId)
                    .regulationId(publishedVersion.regulation().getId())
                    .regulationVersionId(publishedVersion.version().getId())
                    .sort(sort)
                    .memberRole(StrUtil.trimToNull(memberReq.getMemberRole()))
                    .remark(StrUtil.trimToNull(memberReq.getRemark()))
                    .build());
        }
    }

    private MesQaCommonRegulationSetRespVO buildCommonRegulationSetResp(
            MesQaCommonRegulationSetDO set) {
        List<MesQaCommonRegulationSetVersionDO> versions =
                commonRegulationSetVersionMapper.selectListBySetId(set.getId());
        Map<Long, List<MesQaCommonRegulationSetVersionMemberDO>> membersByVersionId =
                commonRegulationSetVersionMemberMapper.selectListBySetVersionIds(
                                versions.stream().map(MesQaCommonRegulationSetVersionDO::getId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(
                                MesQaCommonRegulationSetVersionMemberDO::getSetVersionId,
                                LinkedHashMap::new, Collectors.toList()));
        return MesQaCommonRegulationSetRespVO.builder()
                .id(set.getId())
                .setCode(set.getSetCode())
                .setName(set.getSetName())
                .setStatus(set.getSetStatus())
                .currentVersionId(set.getCurrentVersionId())
                .remark(set.getRemark())
                .versions(versions.stream()
                        .map(version -> buildCommonRegulationSetVersionResp(
                                set, version, membersByVersionId.getOrDefault(version.getId(), List.of())))
                        .toList())
                .build();
    }

    private MesQaCommonRegulationSetRespVO.Version buildCommonRegulationSetVersionResp(
            MesQaCommonRegulationSetDO set,
            MesQaCommonRegulationSetVersionDO version,
            List<MesQaCommonRegulationSetVersionMemberDO> members) {
        return MesQaCommonRegulationSetRespVO.Version.builder()
                .id(version.getId())
                .setId(version.getSetId())
                .versionNo(version.getVersionNo())
                .lifecycleStatus(version.getLifecycleStatus())
                .effectiveDate(version.getEffectiveDate())
                .publishedAt(version.getPublishedAt())
                .retiredAt(version.getRetiredAt())
                .remark(version.getRemark())
                .currentPublished(Objects.equals(set.getCurrentVersionId(), version.getId())
                        && Objects.equals(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED,
                        version.getLifecycleStatus()))
                .members(members.stream()
                        .map(this::buildCommonRegulationSetMemberResp)
                        .toList())
                .build();
    }

    private MesQaCommonRegulationSetRespVO.Member buildCommonRegulationSetMemberResp(
            MesQaCommonRegulationSetVersionMemberDO member) {
        CommonPublishedVersion commonVersion = requireCommonVersionSnapshot(member.getRegulationVersionId());
        MesQaInspectionRegulationPublishedVersionRespVO published =
                buildVersionResp(commonVersion.regulation(), commonVersion.version());
        return MesQaCommonRegulationSetRespVO.Member.builder()
                .id(member.getId())
                .commonDccProjectCodeId(commonVersion.regulation().getDccProjectCodeId())
                .commonRegulationId(commonVersion.regulation().getId())
                .commonRegulationVersionId(commonVersion.version().getId())
                .commonRegulationCode(commonVersion.regulation().getRegulationCode())
                .commonRegulationName(requireSnapshotRegulationName(commonVersion.version()))
                .versionNo(commonVersion.version().getVersionNo())
                .lifecycleStatus(commonVersion.version().getLifecycleStatus())
                .effectiveDate(commonVersion.version().getEffectiveDate())
                .publishedAt(commonVersion.version().getPublishedAt())
                .sort(member.getSort())
                .memberRole(member.getMemberRole())
                .remark(member.getRemark())
                .finalInspectionApplicable(published.getFinalInspectionApplicable())
                .finalInspectionNotApplicableReason(published.getFinalInspectionNotApplicableReason())
                .inspectionTypeRules(published.getInspectionTypeRules())
                .processes(published.getProcesses())
                .build();
    }

    private CommonPublishedVersion requireCommonCurrentPublishedVersion(Long commonRegulationVersionId) {
        CommonPublishedVersion snapshot = requireCommonVersionSnapshot(commonRegulationVersionId, true);
        if (!Objects.equals(STATUS_PUBLISHED, snapshot.version().getLifecycleStatus())
                || !Objects.equals(snapshot.regulation().getCurrentVersionId(), snapshot.version().getId())) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID,
                    "只能引用当前已发布通用检验规程版本，versionId=" + snapshot.version().getId());
        }
        return snapshot;
    }

    private CommonPublishedVersion requireCommonVersionSnapshot(Long commonRegulationVersionId) {
        return requireCommonVersionSnapshot(commonRegulationVersionId, false);
    }

    private CommonPublishedVersion requireCommonVersionSnapshot(Long commonRegulationVersionId, boolean lock) {
        if (commonRegulationVersionId == null) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, null);
        }
        MesQaInspectionRegulationVersionDO version = lock ? versionMapper.selectByIdForUpdate(commonRegulationVersionId)
                : versionMapper.selectById(commonRegulationVersionId);
        if (version == null) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, commonRegulationVersionId);
        }
        if (!Set.of(STATUS_PUBLISHED, STATUS_RETIRED).contains(version.getLifecycleStatus())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED, version.getId());
        }
        MesQaInspectionRegulationDO regulation = regulationMapper.selectById(version.getRegulationId());
        if (regulation == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, version.getRegulationId());
        }
        if (!Objects.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON,
                regulation.getOwnerModule())) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID,
                    "只能绑定通用检验规程版本，regulationId=" + regulation.getId());
        }
        return new CommonPublishedVersion(regulation, version);
    }

    private void disableEnabledCommonRegulationBinding(Long projectId) {
        commonRegulationProductBindingMapper.updateEnabledStatusByProjectId(
                projectId, MesQaCommonRegulationProductBindingDO.STATUS_DISABLED);
    }

    private MesQaCommonRegulationBindingRespVO buildCommonBindingResp(
            Long productDccProjectCodeId, MesQaCommonRegulationProductBindingDO binding) {
        MesQaInspectionRegulationDO regulation = regulationMapper.selectById(binding.getRegulationId());
        MesQaInspectionRegulationVersionDO version = versionMapper.selectById(binding.getRegulationVersionId());
        if (regulation == null || version == null
                || !Objects.equals(version.getRegulationId(), regulation.getId())) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID,
                    "绑定引用的通用规程版本不存在，bindingId=" + binding.getId());
        }
        return buildCommonBindingResp(productDccProjectCodeId, binding, regulation, version);
    }

    private MesQaCommonRegulationBindingRespVO buildCommonBindingResp(
            Long productDccProjectCodeId, MesQaCommonRegulationProductBindingDO binding,
            MesQaInspectionRegulationDO regulation, MesQaInspectionRegulationVersionDO version) {
        MesQaCommonRegulationSetDO set = binding.getCommonRegulationSetId() == null
                ? null : commonRegulationSetMapper.selectById(binding.getCommonRegulationSetId());
        MesQaCommonRegulationSetVersionDO setVersion = binding.getCommonRegulationSetVersionId() == null
                ? null : commonRegulationSetVersionMapper.selectById(binding.getCommonRegulationSetVersionId());
        if ((binding.getCommonRegulationSetId() != null && set == null)
                || (binding.getCommonRegulationSetVersionId() != null && setVersion == null)) {
            throw exception(QA_COMMON_REGULATION_BINDING_INVALID,
                    "绑定引用的通用规程套不存在，bindingId=" + binding.getId());
        }
        return MesQaCommonRegulationBindingRespVO.builder()
                .bindingId(binding.getId())
                .productDccProjectCodeId(productDccProjectCodeId)
                .commonRegulationSetId(set == null ? null : set.getId())
                .commonRegulationSetVersionId(setVersion == null ? null : setVersion.getId())
                .commonRegulationSetCode(set == null ? null : set.getSetCode())
                .commonRegulationSetName(set == null ? null : set.getSetName())
                .commonRegulationSetVersionNo(setVersion == null ? null : setVersion.getVersionNo())
                .commonDccProjectCodeId(regulation.getDccProjectCodeId())
                .commonRegulationId(regulation.getId())
                .commonRegulationVersionId(version.getId())
                .commonRegulationCode(regulation.getRegulationCode())
                .commonRegulationName(requireSnapshotRegulationName(version))
                .versionNo(version.getVersionNo())
                .lifecycleStatus(version.getLifecycleStatus())
                .effectiveDate(version.getEffectiveDate())
                .publishedAt(version.getPublishedAt())
                .scopeCode(binding.getScopeCode())
                .bindingStatus(binding.getBindingStatus())
                .build();
    }

    private MesQaInspectionRegulationDO requireLockedRegulation(Long dccProjectCodeId, Long qaRegulationId) {
        if (dccProjectCodeId == null || dccProjectCodeMapper.selectById(dccProjectCodeId) == null) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, dccProjectCodeId);
        }
        if (qaRegulationId == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, null);
        }
        MesQaInspectionRegulationDO regulation = regulationMapper.selectById(qaRegulationId);
        if (regulation == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, qaRegulationId);
        }
        if (!Objects.equals(regulation.getDccProjectCodeId(), dccProjectCodeId)) {
            throw exception(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID, dccProjectCodeId);
        }
        return regulation;
    }

    private MesQaInspectionRegulationVersionDO requireLockedVersion(Long qaRegulationId, Long qaRegulationVersionId) {
        if (qaRegulationVersionId == null) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, null);
        }
        MesQaInspectionRegulationVersionDO version = versionMapper.selectById(qaRegulationVersionId);
        if (version == null || !Objects.equals(version.getRegulationId(), qaRegulationId)) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS, qaRegulationVersionId);
        }
        if (!Set.of(STATUS_PUBLISHED, STATUS_RETIRED).contains(version.getLifecycleStatus())) {
            throw exception(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED, version.getId());
        }
        return version;
    }

    private MesQaInspectionRegulationDO requireRegulation(Long dccProjectCodeId) {
        MesQaInspectionRegulationDO regulation = regulationMapper.selectByDccProjectCodeId(dccProjectCodeId);
        if (regulation == null) {
            throw exception(QA_INSPECTION_REGULATION_NOT_EXISTS, dccProjectCodeId);
        }
        return regulation;
    }

    private static void validateFinalInspectionApplicability(MesQaInspectionRegulationSaveReqVO reqVO,
                                                             boolean allowMissing) {
        if (reqVO.getFinalInspectionApplicable() == null) {
            throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID, "末检适用性未显式配置");
        }
        for (var process : CollUtil.emptyIfNull(reqVO.getProcesses())) {
            if (process == null || CollUtil.isEmpty(process.getItems())) continue;
            long finalCount = process.getItems().stream().filter(item -> item != null
                    && normalizedInspectionTypes(item.getApplicableInspectionTypes()).contains("FINAL")).count();
            if (finalCount > 0 && process.getItems().stream().anyMatch(item -> item.getFinalInspectionQuantity() == null
                    ? !allowMissing : item.getFinalInspectionQuantity() <= 0)) {
                throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID, process.getProcessName() + "缺少有效末检数量");
            }
            if (finalCount > 0 && process.getItems().stream().map(item -> item.getFinalInspectionQuantity())
                    .filter(Objects::nonNull).distinct().count() > 1) {
                throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID, process.getProcessName() + "末检数量必须按工序统一设置");
            }
            if (!allowMissing && finalCount > 0 && finalCount != process.getItems().size()) {
                throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID,
                        process.getProcessName() + "的末检必须按工序统一开启或关闭");
            }
        }
        Set<String> actualTypes = actualInspectionTypes(reqVO);
        String requiredType = CollUtil.emptyIfNull(reqVO.getInspectionTypeRules()).stream()
                .filter(Objects::nonNull)
                .filter(rule -> Boolean.TRUE.equals(rule.getRequired()))
                .map(MesQaInspectionRegulationSaveReqVO.InspectionTypeRule::getInspectionType)
                .map(MesQaInspectionRegulationServiceImpl::normalizeInspectionType)
                .filter(type -> Objects.equals(type, "FINAL"))
                .findFirst()
                .orElse(null);
        if (Boolean.TRUE.equals(reqVO.getFinalInspectionApplicable())
                && (!actualTypes.contains("FINAL") || !Objects.equals(requiredType, "FINAL"))) {
            throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID,
                    "末检适用时必须配置 FINAL 检验规则和检验项目");
        }
        if (!allowMissing && Boolean.FALSE.equals(reqVO.getFinalInspectionApplicable())
                && StrUtil.isBlank(reqVO.getFinalInspectionNotApplicableReason())) {
            throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID, "末检不适用依据不能为空");
        }
        if (Boolean.FALSE.equals(reqVO.getFinalInspectionApplicable())
                && (actualTypes.contains("FINAL") || Objects.equals(requiredType, "FINAL"))) {
            throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID,
                    "末检不适用时不得配置 FINAL 检验项目");
        }
        if (Boolean.TRUE.equals(reqVO.getFinalInspectionApplicable())
                && StrUtil.isNotBlank(reqVO.getFinalInspectionNotApplicableReason())) {
            throw exception(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID, "末检适用时不得填写不适用依据");
        }
    }

    private static Set<String> actualInspectionTypes(MesQaInspectionRegulationSaveReqVO reqVO) {
        if (reqVO == null || CollUtil.isEmpty(reqVO.getProcesses())) {
            return Set.of();
        }
        LinkedHashSet<String> actualTypes = new LinkedHashSet<>();
        for (MesQaInspectionRegulationSaveReqVO.InspectionProcess process : reqVO.getProcesses()) {
            if (process == null || CollUtil.isEmpty(process.getItems())) {
                continue;
            }
            for (MesQaInspectionRegulationSaveReqVO.InspectionItem item : process.getItems()) {
                if (item != null) {
                    actualTypes.addAll(normalizedInspectionTypes(item.getApplicableInspectionTypes()));
                }
            }
        }
        return actualTypes;
    }

    private static void validateInspectionTypeRules(MesQaInspectionRegulationSaveReqVO reqVO) {
        // Publication and order activation must accept exactly the same frozen stage rules.
        var version = new MesQaInspectionRegulationVersionDO()
                .setInspectionTypeRulesJson(JSON.toJSONString(reqVO.getInspectionTypeRules()))
                .setFinalInspectionApplicable(reqVO.getFinalInspectionApplicable())
                .setFinalInspectionNotApplicableReason(reqVO.getFinalInspectionNotApplicableReason());
        try {
            cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.require(version);
        } catch (IllegalArgumentException ex) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, ex.getMessage());
        }
    }

    private static void validateEnabledInspectionCoverage(MesQaInspectionRegulationSaveReqVO reqVO) {
        Map<String, String> typeNames = Map.of("FIRST", "首检", "PATROL", "巡检", "FINAL", "末检");
        Set<String> enabledTypes = reqVO.getInspectionTypeRules().stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getRequired()))
                .map(rule -> normalizeInspectionType(rule.getInspectionType()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> problems = new ArrayList<>();
        String processNames = reqVO.getProcesses().stream()
                .map(process -> process.getProcessName() + "（" + process.getProcessCode() + "）")
                .collect(Collectors.joining("、"));
        Set<String> actualTypes = actualInspectionTypes(reqVO);
        for (String type : List.of("FIRST", "PATROL", "FINAL")) {
            String typeLabel = typeNames.get(type) + "（" + type + "）";
            if (enabledTypes.contains(type) && !actualTypes.contains(type)) {
                problems.add("规程内未找到" + typeLabel + "检验项目，当前工序为" + processNames);
            }
            if (!enabledTypes.contains(type) && actualTypes.contains(type)) {
                String affectedProcesses = reqVO.getProcesses().stream()
                        .filter(process -> process.getItems().stream().anyMatch(item ->
                                normalizedInspectionTypes(item.getApplicableInspectionTypes()).contains(type)))
                        .map(process -> process.getProcessName() + "（" + process.getProcessCode() + "）")
                        .collect(Collectors.joining("、"));
                problems.add("工序" + affectedProcesses + "已配置" + typeLabel + "检验项目，但对应检验规则未启用");
            }
        }
        if (!problems.isEmpty()) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, String.join("；", problems));
        }
    }

    private static void validateProcesses(MesQaInspectionRegulationSaveReqVO reqVO) {
        if (CollUtil.isEmpty(reqVO.getProcesses())) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "processes");
        }
        Set<String> processCodes = new LinkedHashSet<>();
        Set<Integer> processSorts = new LinkedHashSet<>();
        Set<String> itemCodes = new LinkedHashSet<>();
        for (MesQaInspectionRegulationSaveReqVO.InspectionProcess process : reqVO.getProcesses()) {
            if (process == null || StrUtil.isBlank(process.getProcessCode()) || StrUtil.isBlank(process.getProcessName())
                    || process.getSort() == null || process.getSort() <= 0
                    || !processCodes.add(StrUtil.trim(process.getProcessCode()))
                    || !processSorts.add(process.getSort()) || CollUtil.isEmpty(process.getItems())) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "processes");
            }
            Set<Integer> itemSorts = new LinkedHashSet<>();
            for (MesQaInspectionRegulationSaveReqVO.InspectionItem item : process.getItems()) {
                validateItem(item, itemCodes, itemSorts);
            }
        }
    }

    private static void validateDraftStageStructure(MesQaInspectionRegulationSaveReqVO request) {
        Set<String> keys = new LinkedHashSet<>();
        for (var rule : CollUtil.emptyIfNull(request.getInspectionTypeRules())) {
            if (rule == null || rule.getRequired() == null || StrUtil.isBlank(rule.getKey())
                    || !Objects.equals(rule.getKey(), rule.getInspectionType()) || !keys.add(rule.getKey())) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "检验类型规则无效");
            }
        }
        if (!keys.equals(ALLOWED_INSPECTION_TYPES)) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "必须配置首检、巡检、末检三项规则");
        }
    }

    // Missing content is editable; invalid supplied values, duplicate identities and broken references are not.
    private static void validateItem(MesQaInspectionRegulationSaveReqVO.InspectionItem item,
                                     Set<String> itemCodes, Set<Integer> itemSorts) {
        if (item == null || item.getItemSort() == null || item.getItemSort() <= 0
                || !itemSorts.add(item.getItemSort()) || StrUtil.isBlank(item.getItemCode())
                || !itemCodes.add(StrUtil.trim(item.getItemCode())) || StrUtil.isBlank(item.getItemName())) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item == null ? "item" : item.getItemCode());
        }
        String resultType = StrUtil.trim(item.getResultType());
        if (StrUtil.isNotBlank(resultType) && !ALLOWED_RESULT_TYPES.contains(resultType)) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item.getItemCode() + ".resultType");
        }
        Set<String> applicableTypes = normalizedInspectionTypes(item.getApplicableInspectionTypes());
        if (applicableTypes.contains("FIRST") && item.getFirstInspectionQuantity() != null
                && item.getFirstInspectionQuantity() <= 0) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item.getItemCode() + ".firstInspectionQuantity");
        }
        if (applicableTypes.contains("PATROL")) {
            try {
                if (StrUtil.isNotBlank(item.getInspectionLevel())) MesQcSamplingPlan.requireLevel(item.getInspectionLevel());
                if (item.getAql() != null) {
                    cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcAqlAdjustmentTable.requireAql(item.getAql());
                }
            } catch (IllegalArgumentException ex) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item.getItemCode() + ".inspectionLevel/aql: " + ex.getMessage());
            }
        }
        if (item.getAql() != null && item.getAql().signum() <= 0) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item.getItemCode() + ".aql");
        }
        validateItemEquipmentOptions(item);
    }

    private static String describeMissingFields(List<MesQaInspectionRegulationMissingFieldVO> missing) {
        return missing.stream().map(field -> field.processCode() == null ? field.label()
                : field.processCode() + (field.itemCode() == null ? "" : "/" + field.itemCode()) + " · " + field.label())
                .collect(Collectors.joining("；"));
    }

    private static List<MesQaInspectionRegulationMissingFieldVO> missingFields(MesQaInspectionRegulationContent request) {
        List<MesQaInspectionRegulationMissingFieldVO> missing = new ArrayList<>();
        if (Boolean.FALSE.equals(request.getFinalInspectionApplicable())
                && StrUtil.isBlank(request.getFinalInspectionNotApplicableReason())) {
            missing.add(new MesQaInspectionRegulationMissingFieldVO(null, null,
                    "finalInspectionNotApplicableReason", "末检不适用依据"));
        }
        for (var process : CollUtil.emptyIfNull(request.getProcesses())) {
            var items = CollUtil.emptyIfNull(process.getItems());
            if (items.isEmpty()) {
                missing.add(new MesQaInspectionRegulationMissingFieldVO(process.getProcessCode(), null, "items", "检验项目"));
            }
            boolean finalEnabled = items.stream().anyMatch(item ->
                    normalizedInspectionTypes(item.getApplicableInspectionTypes()).contains("FINAL"));
            for (var item : items) {
                var types = normalizedInspectionTypes(item.getApplicableInspectionTypes());
                java.util.function.BiConsumer<String, String> add = (field, label) -> missing.add(
                        new MesQaInspectionRegulationMissingFieldVO(StrUtil.trim(process.getProcessCode()),
                                StrUtil.trim(item.getItemCode()), field, label));
                if (StrUtil.isBlank(item.getStandardText())) add.accept("standardText", "接受标准");
                if (StrUtil.isBlank(item.getSamplingPlanText())) add.accept("samplingPlanText", "抽样方案原文");
                if (StrUtil.isBlank(item.getInspectionMethod())) add.accept("inspectionMethod", "检验方法");
                if (StrUtil.isBlank(item.getInspectionTool())) add.accept("inspectionTool", "检验器具及设备");
                if (StrUtil.isBlank(item.getResultType())) add.accept("resultType", "结果类型");
                if (item.getCritical() == null) add.accept("critical", "是否关键项");
                if ("NUMERIC".equals(StrUtil.trim(item.getResultType()))) {
                    if (item.getStandardLowerLimit() == null) add.accept("standardLowerLimit", "数值下限");
                    if (item.getStandardUpperLimit() == null) add.accept("standardUpperLimit", "数值上限");
                }
                if (finalEnabled && !types.contains("FINAL")) add.accept("applicableInspectionTypes", "工序末检");
                else if (types.isEmpty()) add.accept("applicableInspectionTypes", "适用检验类型");
                if (types.contains("FIRST") && item.getFirstInspectionQuantity() == null) {
                    add.accept("firstInspectionQuantity", "首检数量");
                }
                if (types.contains("PATROL")) {
                    if (StrUtil.isBlank(item.getInspectionLevel())) add.accept("inspectionLevel", "巡检检验水平");
                    if (item.getAql() == null) add.accept("aql", "巡检 AQL");
                }
                if (finalEnabled && (!types.contains("FINAL") || item.getFinalInspectionQuantity() == null)) {
                    add.accept("finalInspectionQuantity", "末检数量");
                }
            }
        }
        return missing;
    }

    private static void validateItemEquipmentOptions(MesQaInspectionRegulationSaveReqVO.InspectionItem item) {
        if (Boolean.FALSE.equals(item.getEquipmentRequired())
                && (CollUtil.isNotEmpty(item.getEquipmentOptions()) || StrUtil.isNotBlank(item.getEquipmentUnboundReason()))) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, item.getItemCode() + ".无需设备时不得保留设备绑定或待绑定原因");
        }
        if (CollUtil.isEmpty(item.getEquipmentOptions())) {
            return;
        }
        Set<String> equipmentKeys = new LinkedHashSet<>();
        int index = 0;
        for (MesQaInspectionRegulationSaveReqVO.EquipmentOption equipment : item.getEquipmentOptions()) {
            index++;
            if (equipment == null || equipment.getEquipmentId() == null || equipment.getEquipmentId() <= 0
                    || StrUtil.isBlank(equipment.getEquipmentNumber())) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID,
                        item.getItemCode() + ".equipmentOptions[" + index + "]");
            }
            String equipmentKey = equipment.getEquipmentId() + "::" + StrUtil.trim(equipment.getEquipmentNumber());
            if (!equipmentKeys.add(equipmentKey)) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID,
                        item.getItemCode() + ".duplicateEquipment");
            }
            if (equipment.getSort() != null && equipment.getSort() <= 0) {
                throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID,
                        item.getItemCode() + ".equipmentSort");
            }
        }
    }

    private static Set<String> normalizedInspectionTypes(List<String> inspectionTypes) {
        if (CollUtil.isEmpty(inspectionTypes)) {
            return Set.of();
        }
        LinkedHashSet<String> normalized = inspectionTypes.stream()
                .map(MesQaInspectionRegulationServiceImpl::normalizeInspectionType)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (normalized.stream().anyMatch(type -> type == null || !ALLOWED_INSPECTION_TYPES.contains(type))) {
            throw exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "applicableInspectionTypes");
        }
        return normalized;
    }

    private static String normalizeInspectionType(String inspectionType) {
        return StrUtil.trim(inspectionType);
    }

    private static boolean isPatrolInspectionType(String inspectionType) {
        return Objects.equals(inspectionType, "PATROL");
    }

    private static MesQaInspectionRegulationItemDO toItemDO(
            Long versionId, Long qaProcessId, MesQaInspectionRegulationSaveReqVO.InspectionItem item,
            String inspectionType) {
        Integer fixedQuantity = Objects.equals(inspectionType, "FIRST")
                ? item.getFirstInspectionQuantity()
                : Objects.equals(inspectionType, "FINAL") ? item.getFinalInspectionQuantity() : null;
        return MesQaInspectionRegulationItemDO.builder()
                .regulationVersionId(versionId)
                .qaProcessId(qaProcessId)
                .itemSort(item.getItemSort())
                .inspectionType(inspectionType)
                .itemCode(StrUtil.trim(item.getItemCode()))
                .itemName(StrUtil.trim(item.getItemName()))
                .inspectionMethod(StrUtil.trim(item.getInspectionMethod()))
                .inspectionTool(StrUtil.trim(item.getInspectionTool()))
                .samplingPlanText(StrUtil.trim(item.getSamplingPlanText()))
                .standardText(StrUtil.trim(item.getStandardText()))
                .standardLowerLimit(item.getStandardLowerLimit())
                .standardUpperLimit(item.getStandardUpperLimit())
                .standardUnit(StrUtil.trim(item.getStandardUnit()))
                .standardPrecision(item.getStandardPrecision())
                .equipmentRequired(item.getEquipmentRequired())
                .resultType(StrUtil.trim(item.getResultType()))
                .firstInspectionQuantity(fixedQuantity)
                .inspectionLevel(isPatrolInspectionType(inspectionType)
                        ? item.getInspectionLevel() : null)
                .aql(item.getAql())
                .critical(item.getCritical())
                .failureRule(StrUtil.trim(item.getFailureRule()))
                .sourceNote(StrUtil.trim(item.getSourceNote()))
                .sourceOriginalPage(item.getSourceOriginalPage())
                .sourceOriginalItem(StrUtil.trim(item.getSourceOriginalItem()))
                .sourceOriginalExcerpt(StrUtil.trim(item.getSourceOriginalExcerpt()))
                .sourceOriginalMethod(StrUtil.trim(item.getSourceOriginalMethod()))
                .build();
    }

    private static MesQaInspectionRegulationProjectStatusRespVO buildProjectStatus(
            Long dccProjectCodeId, MesQaInspectionRegulationDO regulation,
            MesQaInspectionRegulationVersionDO latestDraft,
            MesQaInspectionRegulationVersionDO published) {
        MesQaInspectionRegulationProjectStatusRespVO status = new MesQaInspectionRegulationProjectStatusRespVO();
        status.setDccProjectCodeId(dccProjectCodeId);
        if (regulation == null) {
            status.setConfigured(false);
            status.setRegulationCount(0);
            status.setProductionReady(false);
            return status;
        }
        status.setConfigured(true);
        status.setRegulationCount(1);
        status.setRegulationId(regulation.getId());
        status.setCurrentVersionId(published == null ? null : published.getId());
        status.setRegulationCode(regulation.getRegulationCode());
        status.setRegulationName(regulation.getRegulationName());
        MesQaInspectionRegulationVersionDO editVersion = latestDraft != null ? latestDraft : published;
        status.setLifecycleStatus(editVersion == null ? regulation.getLifecycleStatus()
                : editVersion.getLifecycleStatus());
        status.setEditRegulationId(regulation.getId());
        status.setEditVersionId(editVersion == null ? null : editVersion.getId());
        boolean productionReady = published != null
                && Objects.equals(published.getRegulationId(), regulation.getId())
                && Objects.equals(published.getLifecycleStatus(), STATUS_PUBLISHED);
        status.setProductionReady(productionReady);
        status.setPublishedRegulationId(productionReady ? regulation.getId() : null);
        status.setPublishedVersionId(productionReady ? published.getId() : null);
        status.setPublishedVersionNo(productionReady ? published.getVersionNo() : null);
        return status;
    }

    private static boolean hasConstraint(Throwable throwable, String constraintName) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().contains(constraintName)) {
                return true;
            }
        }
        return false;
    }

    private static JSONObject parseSnapshot(MesQaInspectionRegulationVersionDO version) {
        if (StrUtil.isBlank(version.getSnapshotJson())) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
        try {
            return JSON.parseObject(version.getSnapshotJson());
        } catch (RuntimeException ex) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
    }

    private static MesQaInspectionRegulationSaveReqVO parseSnapshotRequest(
            MesQaInspectionRegulationVersionDO version) {
        if (StrUtil.isBlank(version.getSnapshotJson())) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
        try {
            return JSON.parseObject(version.getSnapshotJson(), MesQaInspectionRegulationSaveReqVO.class);
        } catch (RuntimeException ex) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, version.getId());
        }
    }

    private static Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> indexSnapshotItemsByCode(
            MesQaInspectionRegulationSaveReqVO snapshot) {
        Map<String, MesQaInspectionRegulationSaveReqVO.InspectionItem> itemsByCode = new LinkedHashMap<>();
        for (MesQaInspectionRegulationSaveReqVO.InspectionProcess process :
                CollUtil.emptyIfNull(snapshot.getProcesses())) {
            if (process == null) {
                continue;
            }
            for (MesQaInspectionRegulationSaveReqVO.InspectionItem item :
                    CollUtil.emptyIfNull(process.getItems())) {
                if (item != null && StrUtil.isNotBlank(item.getItemCode())) {
                    itemsByCode.putIfAbsent(StrUtil.trim(item.getItemCode()), item);
                }
            }
        }
        return itemsByCode;
    }

    private static List<MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption>
    normalizeInspectionItemEquipmentOptions(
            MesQaInspectionRegulationSaveReqVO.InspectionItem item, Long versionId) {
        if (item == null || CollUtil.isEmpty(item.getEquipmentOptions())) {
            return List.of();
        }
        return item.getEquipmentOptions().stream()
                .map((equipment) -> {
                    if (equipment == null || equipment.getEquipmentId() == null
                            || equipment.getEquipmentId() <= 0
                            || StrUtil.isBlank(equipment.getEquipmentNumber())) {
                        throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID, versionId);
                    }
                    return MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption.builder()
                            .equipmentId(equipment.getEquipmentId())
                            .equipmentCode(StrUtil.trim(equipment.getEquipmentCode()))
                            .equipmentName(StrUtil.trim(equipment.getEquipmentName()))
                            .equipmentNumber(StrUtil.trim(equipment.getEquipmentNumber()))
                            .defaultFlag(equipment.getDefaultFlag())
                            .sort(equipment.getSort())
                            .build();
                })
                .toList();
    }

    private static String requireSnapshotRegulationName(MesQaInspectionRegulationVersionDO version) {
        String name = parseSnapshot(version).getString("regulationName");
        if (StrUtil.isBlank(name)) {
            throw exception(QA_INSPECTION_REGULATION_SNAPSHOT_INVALID,
                    "版本 " + version.getId() + " 缺少发布时的规程名称");
        }
        return name;
    }

    private static String firstNonBlank(String first, String second) {
        return StrUtil.isNotBlank(first) ? first : second;
    }

    private static String normalizeFinalInspectionReason(MesQaInspectionRegulationSaveReqVO reqVO) {
        return Boolean.FALSE.equals(reqVO.getFinalInspectionApplicable())
                ? StrUtil.trim(reqVO.getFinalInspectionNotApplicableReason()) : null;
    }

    private static boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private static boolean positiveCount(Long value) {
        return value != null && value > 0;
    }

    private static int toIntCount(Long value) {
        return Math.toIntExact(value == null ? 0L : value);
    }

    private record DraftContext(MesQaInspectionRegulationDO regulation,
                                MesQaInspectionRegulationVersionDO version) {
    }

    private record CommonPublishedVersion(MesQaInspectionRegulationDO regulation,
                                          MesQaInspectionRegulationVersionDO version) {
    }

    private record CommonPublishedSetVersion(MesQaCommonRegulationSetDO set,
                                             MesQaCommonRegulationSetVersionDO version,
                                             List<MesQaCommonRegulationSetVersionMemberDO> members) {
    }
}
