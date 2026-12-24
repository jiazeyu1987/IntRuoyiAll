package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateQueryMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.audit.DccRegistrationCertificateReadAuditCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.audit.DccRegistrationCertificateReadAuditService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.audit.DccRegistrationCertificateOperationAudit;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.audit.DccRegistrationCertificateOperationAuditService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reminder.DccRegistrationCertificateReminderEvaluation;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reminder.DccRegistrationCertificateReminderService;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateCatalogPage.Match;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateCatalogPage.Selection;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REMINDER_STATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_SORT_INVALID;

@Service
public class DccRegistrationCertificateQueryServiceImpl implements DccRegistrationCertificateQueryService {

    private static final Set<String> OWNED_COMPANY = Set.of("OWNED_COMPANY");
    private static final Set<String> SORT_ORDERS = Set.of("asc", "desc");
    private static final Set<String> CURRENT_SORT_FIELDS = Set.of(
            "certificateHolder", "registrationLink", "tradeName", "notifiedBodyCode", "regulationCode", "listingNumber", "customerHeld", "customerName", "ownProduct", "changeDescription", "firstObtainedDate", "ceRevision", "ceCertificateNo", "ceIssueDate", "registrantName", "modelSpecification", "structureComposition", "intendedUse", "technicalRequirements", "residenceAddress", "productionAddress", "entrustedProduction", "selfProduction", "entrustedEnterpriseName",
            "certificateType", "certificateStatus", "productNameEn", "productCode", "kpNumber", "submissionType", "approvalLetterStatus", "factoryRegistrationStatus", "listingDate",
            "certificateNo",
            "ownerCompanyName",
            "productName",
            "classification",
            "projectCode",
            "versionNo",
            "status",
            "hasProjectCode",
            "hasRegistrationFile",
            "approvalDate",
            "effectiveDate",
            "expiryDate",
            "reminder",
            "remark");
    private static final Set<String> OLD_INDEX_SORT_FIELDS = Set.of("projectCode",
            "certificateHolder", "registrationLink", "tradeName", "notifiedBodyCode", "regulationCode", "listingNumber", "customerHeld", "customerName", "ownProduct", "changeDescription", "firstObtainedDate", "approvalDate", "effectiveDate", "remark", "ceRevision", "ceCertificateNo", "ceIssueDate", "registrantName", "modelSpecification", "structureComposition", "intendedUse", "technicalRequirements", "residenceAddress", "productionAddress", "entrustedProduction", "selfProduction", "entrustedEnterpriseName",
            "certificateType", "certificateStatus", "productNameEn", "productCode", "kpNumber", "submissionType", "approvalLetterStatus", "factoryRegistrationStatus", "listingDate",
            "certificateNo",
            "ownerCompanyName",
            "productName",
            "classification",
            "versionNo",
            "status",
            "expiryDate");
    private static final Set<String> CURRENT_REMINDER_STATES = Set.of("EXPIRED",
            "NORMAL",
            "T_30",
            "T_8",
            "T_2",
            "T_1", "CE_T_18", "CE_T_12", "CE_T_3");

    @jakarta.annotation.Resource
    private DccProductCatalogDirectoryService directory;

    private final DccRegistrationCertificateQueryMapper queryMapper;
    private final MdmCompanyScopeApi companyScopeApi;
    private final MdmEnterpriseApi enterpriseApi;
    private final DccRegistrationCertificateReadAuditService readAuditService;
    private final DccRegistrationCertificateOperationAuditService operationAuditService;
    private final DccRegistrationCertificateAccessPolicyService accessPolicyService;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final DccRegistrationCertificateReminderService reminderService;

    public DccRegistrationCertificateQueryServiceImpl(
            DccRegistrationCertificateQueryMapper queryMapper,
            MdmCompanyScopeApi companyScopeApi,
            MdmEnterpriseApi enterpriseApi,
            DccRegistrationCertificateReadAuditService readAuditService,
            DccRegistrationCertificateOperationAuditService operationAuditService,
            DccRegistrationCertificateAccessPolicyService accessPolicyService,
            DccRegistrationCertificateBusinessClock businessClock,
            DccRegistrationCertificateReminderService reminderService) {
        this.queryMapper = require(queryMapper, "queryMapper");
        this.companyScopeApi = require(companyScopeApi, "companyScopeApi");
        this.enterpriseApi = require(enterpriseApi, "enterpriseApi");
        this.readAuditService = require(readAuditService, "readAuditService");
        this.operationAuditService = require(operationAuditService, "operationAuditService");
        this.accessPolicyService = require(accessPolicyService, "accessPolicyService");
        this.businessClock = require(businessClock, "businessClock");
        this.reminderService = require(reminderService, "reminderService");
    }

    @Override
    public PageResult<DccRegistrationCertificatePageItem> getPage(
            Long tenantId, Long actorId, DccRegistrationCertificatePageQuery query,
            DccRequestAuditContext auditContext) {
        DccRegistrationCertificatePageQuery normalized = normalizeWithoutDirectory(query);
        normalized.setBusinessDate(businessClock.businessDate());
        validateSort(normalized, CURRENT_SORT_FIELDS);
        validateCurrentReminderState(normalized);
        normalized.setListFilterWrapper(DccRegistrationCertificateQueryMapper.SqlProvider.listFilterWrapper(normalized, false));
        List<Long> scopedCompanyIds = scopedCompanyIds(actorId);
        long total = queryMapper.countPage(tenantId, scopedCompanyIds, normalized);
        List<DccRegistrationCertificateQueryRecord> rows = total == 0 ? List.of()
                : queryMapper.selectPage(tenantId, scopedCompanyIds, normalized,
                normalized.getPageSize(), offset(normalized));
        Map<Long, String> companyNames = companyNames(tenantId, rows);
        rows.forEach(row -> readAuditService.recordRepeatableListRead(successAudit(
                tenantId, actorId, row, "PAGE", auditContext, "page")));
        return new PageResult<>(rows.stream()
                .map(row -> pageItem(tenantId, row, companyNames.get(row.getOwnerCompanyId())))
                .toList(), total);
    }

    private Selection catalogSelection(Long tenantId, Long actorId, DccRegistrationCertificatePageQuery query,
                                       DccProductCatalogDirectoryService.Directory tree, List<Long> ancestors) {
        if (tenantId != DccProductCatalogDirectoryService.tenant()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        var matches = queryMapper.selectCatalogMatches(tenantId, scopedCompanyIds(actorId), query);
        return new Selection(tree, query.getDirectoryId(), ancestors, matches);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateCatalogPage getCatalogPage(
            Long tenantId, Long actorId, DccRegistrationCertificatePageQuery query, DccRequestAuditContext auditContext) {
        if (query.getDirectoryId() == null) query.setDirectoryId(0L);
        var normalized = normalize(query);
        normalized.setBusinessDate(businessClock.businessDate());
        validateSort(normalized, CURRENT_SORT_FIELDS);
        validateCurrentReminderState(normalized);
        normalized.setListFilterWrapper(DccRegistrationCertificateQueryMapper.SqlProvider.listFilterWrapper(normalized, false));
        var tree = directory.directory();
        var ancestors = normalized.getDirectoryAncestors() == null ? List.<Long>of() : normalized.getDirectoryAncestors();
        var selection = catalogSelection(tenantId, actorId, normalized, tree, ancestors);
        int size = normalized.getPageSize();
        int total = selection.rows.size();
        int pageNo = Math.min(normalized.getPageNo(), Math.max(1, (total + size - 1) / size));
        int start = (pageNo - 1) * size;
        var visible = selection.rows.subList(start, Math.min(total, start + size));
        List<DccRegistrationCertificatePageItem> items = List.of();
        boolean hasCertificates = total > 0;
        if (!visible.isEmpty()) {
            // Read facts, enforce company checks and audit once per visible version through the original list.
            var ids = visible.stream().map(Match::getVersionId).distinct().toList();
            var page = getPage(tenantId, actorId, DccRegistrationCertificatePageQuery.builder()
                    .exportVersionIds(ids).pageSize(ids.size()).build(), auditContext);
            var versions = page.getList().stream().collect(Collectors.toMap(
                    DccRegistrationCertificatePageItem::getVersionId, Function.identity()));
            items = visible.stream().map(match -> versions.get(match.getVersionId()).toBuilder()
                    .productCatalogId(match.getProductCatalogId()).catalogProductCode(match.getCatalogProductCode())
                    .build()).toList();
        } else {
            var unfiltered = DccRegistrationCertificatePageQuery.builder().businessDate(normalized.getBusinessDate())
                    .directoryId(selection.directoryId).build();
            hasCertificates = !catalogSelection(tenantId, actorId, unfiltered, tree, null).rows.isEmpty();
        }
        return new DccRegistrationCertificateCatalogPage(tree, selection.directoryId, selection.counts,
                selection.certificateTotal(), selection.versions().size(), total, pageNo, hasCertificates, items);
    }

    @Override
    @PreAuthorize("#p2 == null or #p2.directoryId == null or (" + DIRECTORY_READ + ")")
    public List<DccRegistrationCertificatePageItem> getExportRows(Long tenantId, Long actorId,
            DccRegistrationCertificatePageQuery query, List<Long> versionIds, int limit) {
        var normalized = normalize(query);
        normalized.setBusinessDate(businessClock.businessDate());
        validateSort(normalized, CURRENT_SORT_FIELDS);
        validateCurrentReminderState(normalized);
        normalized.setExportVersionIds(versionIds);
        normalized.setListFilterWrapper(DccRegistrationCertificateQueryMapper.SqlProvider.listFilterWrapper(normalized, false));
        if (normalized.getDirectoryId() != null) {
            var selection = catalogSelection(tenantId, actorId, normalized, directory.directory(), null);
            var ids = selection.versions();
            if (ids.size() > limit) throw new ExportLimitExceeded();
            if (ids.isEmpty()) return List.of();
            var versions = getExportRows(tenantId, actorId, DccRegistrationCertificatePageQuery.builder().build(),
                    ids, limit).stream().collect(Collectors.toMap(DccRegistrationCertificatePageItem::getVersionId,
                            Function.identity()));
            return ids.stream().map(id -> java.util.Objects.requireNonNull(versions.get(id),
                    "导出范围已变化，请刷新列表")).toList();
        }
        var rows = queryMapper.selectPage(tenantId, scopedCompanyIds(actorId), normalized, limit + 1, 0);
        if (rows.size() > limit) throw new ExportLimitExceeded();
        var names = companyNames(tenantId, rows);
        return rows.stream().map(row -> pageItem(tenantId, row, names.get(row.getOwnerCompanyId()))).toList();
    }

    @Override
    public DccRegistrationCertificatePageItem getExportRow(Long tenantId, Long actorId, Long versionId) {
        var rows = getExportRows(tenantId, actorId, DccRegistrationCertificatePageQuery.builder().build(), List.of(versionId), 1);
        if (rows.isEmpty()) return null;
        var row = rows.get(0);
        accessPolicyService.assertFilePreviewAllowed(tenantId, actorId, row.getCertificateId(), row.getVersionId(), businessClock.now());
        return row;
    }

    @Override
    public DccRegistrationCertificateDetail getDetail(
            Long tenantId, Long actorId, Long certificateId, Long versionId, DccRequestAuditContext auditContext) {
        List<Long> scopedCompanyIds = scopedCompanyIds(actorId);
        DccRegistrationCertificateQueryRecord row = queryMapper.selectDetail(
                tenantId, scopedCompanyIds, certificateId, versionId);
        if (row == null) {
            recordDetailFailure(tenantId, actorId, certificateId, auditContext,
                    String.valueOf(REGISTRATION_CERTIFICATE_NOT_EXISTS.getCode()), "not_found_or_out_of_scope");
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        accessPolicyService.assertFilePreviewAllowed(tenantId, actorId, certificateId, row.getVersionId(), businessClock.now());
        Map<Long, String> companyNames = companyNames(tenantId, List.of(row));
        readAuditService.record(successAudit(tenantId, actorId, row, "DETAIL", auditContext, "detail"));
        DccRegistrationCertificateOperationAudit initialAudit =
                operationAuditService.getInitialAudit(tenantId, certificateId);
        return detail(tenantId, row, companyNames.get(row.getOwnerCompanyId()), initialAudit);
    }

    @Override
    public PageResult<DccRegistrationCertificateOldIndexItem> getOldIndexPage(
            Long tenantId, Long actorId, DccRegistrationCertificatePageQuery query,
            DccRequestAuditContext auditContext) {
        DccRegistrationCertificatePageQuery normalized = normalizeWithoutDirectory(query);
        validateSort(normalized, OLD_INDEX_SORT_FIELDS);
        validateOldIndexReminderState(normalized);
        normalized.setListFilterWrapper(DccRegistrationCertificateQueryMapper.SqlProvider.listFilterWrapper(normalized, true));
        List<Long> scopedCompanyIds = scopedCompanyIds(actorId);
        long total = queryMapper.countOldIndex(tenantId, scopedCompanyIds, normalized);
        List<DccRegistrationCertificateQueryRecord> rows = total == 0 ? List.of()
                : queryMapper.selectOldIndexPage(tenantId, scopedCompanyIds, normalized,
                normalized.getPageSize(), offset(normalized));
        Map<Long, String> companyNames = companyNames(tenantId, rows);
        rows.forEach(row -> readAuditService.recordRepeatableListRead(successAudit(
                tenantId, actorId, row, "OLD_INDEX", auditContext, "old-index")));
        return new PageResult<>(rows.stream()
                .map(row -> oldIndexItem(row, companyNames.get(row.getOwnerCompanyId())))
                .toList(), total);
    }

    private List<Long> scopedCompanyIds(Long actorId) {
        return List.of();
    }

    private Map<Long, String> companyNames(Long tenantId, List<DccRegistrationCertificateQueryRecord> rows) {
        List<Long> companyIds = rows.stream()
                .map(DccRegistrationCertificateQueryRecord::getOwnerCompanyId)
                .distinct()
                .sorted()
                .toList();
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        List<MdmEnterpriseRespDTO> companies = enterpriseApi.getEnabledEnterprises(companyIds, OWNED_COMPANY);
        if (companies == null || companies.size() != companyIds.size()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        Map<Long, MdmEnterpriseRespDTO> byId = companies.stream()
                .collect(Collectors.toMap(MdmEnterpriseRespDTO::getId, Function.identity(), (a, b) -> b,
                        LinkedHashMap::new));
        Map<Long, String> names = new LinkedHashMap<>();
        for (Long companyId : companyIds) {
            MdmEnterpriseRespDTO company = byId.get(companyId);
            if (company == null || !tenantId.equals(company.getTenantId())
                    || !"OWNED_COMPANY".equals(company.getType())
                    || company.getName() == null || company.getName().isBlank()) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
            }
            names.put(companyId, company.getName());
        }
        return names;
    }

    private DccRegistrationCertificateReadAuditCommand successAudit(
            Long tenantId, Long actorId, DccRegistrationCertificateQueryRecord row,
            String operation, DccRequestAuditContext auditContext, String source) {
        return DccRegistrationCertificateReadAuditCommand.builder()
                .tenantId(tenantId)
                .ownerCompanyId(row.getOwnerCompanyId())
                .certificateId(row.getCertificateId())
                .versionId(row.getVersionId())
                .snapshotId(row.getSnapshotId())
                .businessFileId(row.getRegistrationFileId())
                .operation(operation)
                .actorId(actorId)
                .result("SUCCESS")
                .resultCode("OK")
                .requestTraceId(auditContext.requireRequestId("注册证读取：" + source))
                .detailJson(JsonUtils.toJsonString(Map.of("source", source)))
                .build();
    }

    private void recordDetailFailure(
            Long tenantId, Long actorId, Long certificateId, DccRequestAuditContext auditContext,
            String resultCode, String reason) {
        readAuditService.record(DccRegistrationCertificateReadAuditCommand.builder()
                .tenantId(tenantId)
                .requestedCertificateId(certificateId)
                .operation("DETAIL")
                .actorId(actorId)
                .result("FAILURE")
                .resultCode(resultCode)
                .requestTraceId(auditContext.requireRequestId("注册证详情"))
                .detailJson(JsonUtils.toJsonString(Map.of("reason", reason)))
                .build());
    }

    private DccRegistrationCertificatePageItem pageItem(
            Long tenantId, DccRegistrationCertificateQueryRecord row, String ownerCompanyName) {
        DccRegistrationCertificateReminderEvaluation reminder = reminderState(tenantId, row);
        return DccRegistrationCertificatePageItem.builder()
                .historicalImport(row.getHistoricalImport())
                .certificateId(row.getCertificateId())
                .rowVersion(row.getRowVersion())
                .versionId(row.getVersionId())
                .snapshotId(row.getSnapshotId())
                .ownerCompanyId(row.getOwnerCompanyId())
                .ownerCompanyName(ownerCompanyName)
                .productMasterId(row.getProductMasterId())
                .factsJson(displayFactsJson(row.getFactsJson()))
                .productName(row.getProductName())
                .projectCodeId(row.getProjectCodeId())
                .projectCode(row.getProjectCode())
                .certificateNo(row.getCertificateNo())
                .versionNo(row.getVersionNo())
                .status(row.getStatus())
                .classification(row.getClassification())
                .entrustedProduction(row.getEntrustedProduction())
                .selfProduction(row.getSelfProduction())
                .remark(row.getRemark())
                .hasPendingChange(Boolean.TRUE.equals(row.getHasPendingChange()))
                .hasProjectCode(row.getProjectCodeId() != null)
                .hasRegistrationFile(row.getRegistrationFileId() != null)
                .hasPendingRenewal(Boolean.TRUE.equals(row.getHasPendingRenewal()))
                .reminderColor(reminder.colorCode())
                .visualState(reminder.thresholdLevel())
                .firstObtainedDate(row.getFirstObtainedDate())
                .approvalDate(row.getApprovalDate())
                .effectiveDate(row.getEffectiveDate())
                .expiryDate(row.getExpiryDate())
                .expired(isExpiredFacts(row.getFactsJson()))
                .build();
    }

    private DccRegistrationCertificateDetail detail(
            Long tenantId, DccRegistrationCertificateQueryRecord row, String ownerCompanyName,
            DccRegistrationCertificateOperationAudit initialAudit) {
        DccRegistrationCertificateReminderEvaluation reminder = reminderState(tenantId, row);
        return DccRegistrationCertificateDetail.builder()
                .certificateId(row.getCertificateId())
                .currentVersionId(row.getCurrentVersionId())
                .pendingVersionId(row.getPendingVersionId())
                .rowVersion(row.getRowVersion())
                .hasPendingChange(Boolean.TRUE.equals(row.getHasPendingChange()))
                .hasPendingRenewal(Boolean.TRUE.equals(row.getHasPendingRenewal()))
                .versionId(row.getVersionId())
                .snapshotId(row.getSnapshotId())
                .snapshotRevision(row.getSnapshotRevision())
                .ownerCompanyId(row.getOwnerCompanyId())
                .ownerCompanyName(ownerCompanyName)
                .productMasterId(row.getProductMasterId())
                .factsJson(displayFactsJson(row.getFactsJson()))
                .productName(row.getProductName())
                .projectCodeId(row.getProjectCodeId())
                .projectCode(row.getProjectCode())
                .certificateNo(row.getCertificateNo())
                .versionNo(row.getVersionNo())
                .status(row.getStatus())
                .firstObtainedDate(row.getFirstObtainedDate())
                .approvalDate(row.getApprovalDate())
                .effectiveDate(row.getEffectiveDate())
                .expiryDate(row.getExpiryDate())
                .classification(row.getClassification())
                .remark(row.getRemark())
                .registrantName(row.getRegistrantName())
                .modelSpecification(row.getModelSpecification())
                .structureComposition(row.getStructureComposition())
                .intendedUse(row.getIntendedUse())
                .technicalRequirements(row.getTechnicalRequirements())
                .residenceAddress(row.getResidenceAddress())
                .productionAddress(row.getProductionAddress())
                .entrustedProduction(row.getEntrustedProduction())
                .selfProduction(row.getSelfProduction())
                .entrustedEnterprisesJson(row.getEntrustedEnterprisesJson())
                .registrationFileId(row.getRegistrationFileId())
                .registrationFileName(row.getRegistrationFileName())
                .uploadOperatorName(initialAudit.operatorName())
                .uploadedAt(initialAudit.operatedAt())
                .uploadApproverName(initialAudit.approverName())
                .uploadApprovedAt(initialAudit.approvedAt())
                .hasRegistrationFile(row.getRegistrationFileId() != null)
                .reminderColor(reminder.colorCode())
                .visualState(reminder.thresholdLevel())
                .build();
    }

    private boolean isExpiredFacts(String factsJson) {
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(factsJson);
        return facts.isExpired(businessClock.businessDate());
    }

    private String displayFactsJson(String factsJson) {
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(factsJson);
        if (facts.isFiling() || facts.isFda() || "REVOKED".equals(facts.getCertificateStatus())
                || "SUSPENDED".equals(facts.getCertificateStatus())) return factsJson;
        Map<String, Object> displayFacts = new LinkedHashMap<>(JsonUtils.parseObject(factsJson, Map.class));
        displayFacts.put("certificateStatus", facts.isExpired(businessClock.businessDate()) ? "EXPIRED" : "VALID");
        return JsonUtils.toJsonString(displayFacts);
    }

    private DccRegistrationCertificateReminderEvaluation reminderState(
            Long tenantId, DccRegistrationCertificateQueryRecord row) {
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                .parse(row.getFactsJson());
        String certificateType = facts.getCertificateType();
        if (facts.isFiling() || "FDA".equals(certificateType) || (facts.getHistoricalSheet() != null && row.getExpiryDate() == null)) {
            return new DccRegistrationCertificateReminderEvaluation("NONE", "NORMAL", 0);
        }
        DccRegistrationCertificateReminderEvaluation evaluation = reminderService.evaluateThreshold(
                certificateType, businessClock.businessDate(), row.getExpiryDate(), false);
        if (!"DOMESTIC".equals(certificateType) || !"LIGHT".equals(evaluation.colorCode())) {
            return evaluation;
        }
        boolean cleared = reminderService.isSupportingDocumentCleared(
                tenantId, row.getCertificateId(), row.getVersionId(), "RENEWAL_ACCEPTANCE_RECEIPT")
                || reminderService.isSupportingDocumentCleared(
                tenantId, row.getCertificateId(), row.getVersionId(), "RENEWAL_SUPPLEMENT_NOTICE");
        return cleared ? reminderService.evaluateThreshold(
                certificateType, businessClock.businessDate(), row.getExpiryDate(), true) : evaluation;
    }

    private static DccRegistrationCertificateOldIndexItem oldIndexItem(
            DccRegistrationCertificateQueryRecord row, String ownerCompanyName) {
        String certificateType = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                .parse(row.getFactsJson()).getCertificateType();
        if (certificateType == null || !Set.of("DOMESTIC", "CE", "FDA").contains(certificateType)) {
            throw new IllegalArgumentException("旧注册证快照的证件类型缺失或无效");
        }
        return DccRegistrationCertificateOldIndexItem.builder()
                .certificateId(row.getCertificateId())
                .versionId(row.getVersionId())
                .ownerCompanyId(row.getOwnerCompanyId())
                .ownerCompanyName(ownerCompanyName)
                .productMasterId(row.getProductMasterId())
                .productName(row.getProductName())
                .projectCodeId(row.getProjectCodeId())
                .projectCode(row.getProjectCode())
                .certificateNo(row.getCertificateNo())
                .certificateType(certificateType)
                .versionNo(row.getVersionNo())
                .classification(row.getClassification())
                .expiryDate(row.getExpiryDate())
                .status(row.getStatus())
                .build();
    }

    private static DccRegistrationCertificatePageQuery normalizeWithoutDirectory(DccRegistrationCertificatePageQuery query) {
        if (query != null && (query.getDirectoryId() != null || query.getDirectoryAncestors() != null)) {
            throw new ServiceException(400, "请使用目录查询入口选择产品目录");
        }
        return normalize(query);
    }

    private static DccRegistrationCertificatePageQuery normalize(DccRegistrationCertificatePageQuery query) {
        DccRegistrationCertificatePageQuery value = query == null
                ? DccRegistrationCertificatePageQuery.builder().build() : query;
        if (value.getPageNo() == null || value.getPageNo() <= 0) {
            value.setPageNo(1);
        }
        if (value.getPageSize() == null || value.getPageSize() <= 0) {
            value.setPageSize(10);
        }
        if (value.getPageSize() > 100) {
            value.setPageSize(100);
        }
        value.setKeyword(trimToNull(value.getKeyword()));
        if (value.getCombinedFilters() != null) {
            var expressions = DccRegistrationCertificateQueryMapper.SqlProvider.currentExpressions();
            if (value.getDirectoryId() != null) expressions.put("catalogProductCode", "product.product_code");
            value.setCombinedFilters(value.getCombinedFilters().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey, entry -> entry.getValue() == null ? List.of() : entry.getValue().stream().map(text -> text == null ? "" : text.trim()).filter(text -> !text.isEmpty()).toList())));
            value.getCombinedFilters().forEach((key, values) -> {
                String base = key.replaceFirst("(Start|End)$", "");
                if (!expressions.containsKey(base) || values == null || values.isEmpty() || values.size() > 500)
                    throw new IllegalArgumentException("注册证组合筛选字段或值无效：" + key);
                if (!base.equals(key)) {
                    if (!base.endsWith("Date") || values.size() != 1) throw new IllegalArgumentException("日期范围无效：" + key);
                    LocalDate.parse(values.get(0));
                    var end = value.getCombinedFilters().get(base + "End");
                    if (key.endsWith("Start") && end != null && LocalDate.parse(values.get(0)).isAfter(LocalDate.parse(end.get(0))))
                        throw new IllegalArgumentException("日期开始不能晚于结束：" + base);
                }
                if ("certificateType".equals(key) && !Set.of("DOMESTIC", "CE", "FDA").containsAll(values)) throw new IllegalArgumentException("注册证类型无效");
            });
        }
        if (value.getCertificateType() != null && !Set.of("DOMESTIC", "CE", "FDA").contains(value.getCertificateType())) throw new IllegalArgumentException("注册证类型无效");
        if ("CE".equals(value.getCertificateType()) && ("productCode".equals(value.getSortField())
                || value.getFieldFilters() != null && value.getFieldFilters().containsKey("productCode")))
            throw new IllegalArgumentException("CE注册证不支持按产品代码筛选或排序");
        if (value.getFieldFilters() != null && !Set.of("projectCode", "certificateHolder", "certificateStatus", "productNameEn", "productCode", "tradeName", "notifiedBodyCode", "submissionType", "kpNumber", "regulationCode", "listingNumber", "approvalLetterStatus", "factoryRegistrationStatus", "registrationLink", "remark", "customerHeld", "customerName", "ownProduct", "changeDescription", "structureComposition", "intendedUse", "technicalRequirements", "residenceAddress", "entrustedProduction", "selfProduction", "entrustedEnterpriseName").containsAll(value.getFieldFilters().keySet())) throw new IllegalArgumentException("注册证筛选字段无效");
        for(LocalDate[] range:new LocalDate[][]{{value.getCeIssueStart(),value.getCeIssueEnd()},{value.getListingStart(),value.getListingEnd()},{value.getFirstObtainedStart(),value.getFirstObtainedEnd()},{value.getApprovalStart(),value.getApprovalEnd()},{value.getEffectiveStart(),value.getEffectiveEnd()},{value.getExpiryStart(),value.getExpiryEnd()}})
            if(range[0]!=null&&range[1]!=null&&range[0].isAfter(range[1]))throw new ServiceException(400, "日期起始不能晚于截止");
        return value;
    }

    private static void validateSort(DccRegistrationCertificatePageQuery query, Set<String> allowedFields) {
        String sortField = trimToNull(query.getSortField());
        String sortOrder = trimToNull(query.getSortOrder());
        query.setSortField(sortField);
        query.setSortOrder(sortOrder == null ? null : sortOrder.toLowerCase(Locale.ROOT));
        if ("CE".equals(query.getCertificateType()) && "productCode".equals(sortField))
            throw new ServiceException(REGISTRATION_CERTIFICATE_SORT_INVALID);
        if (query.getSortField() == null && query.getSortOrder() == null) {
            return;
        }
        if (query.getSortField() == null || query.getSortOrder() == null
                || !(allowedFields.contains(query.getSortField()) || allowedFields == CURRENT_SORT_FIELDS
                && (DccRegistrationCertificateQueryMapper.SqlProvider.currentExpressions().containsKey(query.getSortField())
                || query.getDirectoryId() != null && "catalogProductCode".equals(query.getSortField())))
                || !SORT_ORDERS.contains(query.getSortOrder())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_SORT_INVALID);
        }
    }

    private static void validateCurrentReminderState(DccRegistrationCertificatePageQuery query) {
        String reminderState = trimToNull(query.getReminderState());
        query.setReminderState(reminderState);
        if (reminderState != null && !CURRENT_REMINDER_STATES.contains(reminderState)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REMINDER_STATE_INVALID);
        }
    }

    private static void validateOldIndexReminderState(DccRegistrationCertificatePageQuery query) {
        String reminderState = trimToNull(query.getReminderState());
        query.setReminderState(reminderState);
        if (reminderState != null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REMINDER_STATE_INVALID);
        }
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static int offset(DccRegistrationCertificatePageQuery query) {
        return (query.getPageNo() - 1) * query.getPageSize();
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }
}
