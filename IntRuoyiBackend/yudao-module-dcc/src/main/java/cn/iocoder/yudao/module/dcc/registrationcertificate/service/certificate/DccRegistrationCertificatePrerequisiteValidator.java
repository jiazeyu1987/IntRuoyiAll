package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateEntrustedEnterprise;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProductionRelation;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.api.product.MdmProductApi;
import cn.iocoder.yudao.module.mdm.api.product.dto.MdmProductRespDTO;
import cn.iocoder.yudao.module.mdm.enums.MdmEnterpriseTypeEnum;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FIRST_OBTAINED_DATE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCT_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH;

@Component
public class DccRegistrationCertificatePrerequisiteValidator {

    @jakarta.annotation.Resource
    private DccRegistrationCertificateProjectProductService projectProductService;

    private static final Set<String> OWNED_COMPANY = Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType());
    private static final Set<String> ENTRUSTED_TYPES = Set.of(
            MdmEnterpriseTypeEnum.OWNED_COMPANY.getType(), MdmEnterpriseTypeEnum.ENTRUSTED_PARTY.getType());
    private static final int CERTIFICATE_NO_MAX_LENGTH = 128;
    private static final int PRODUCT_NAME_MAX_LENGTH = 255;
    private static final int CLASSIFICATION_MAX_LENGTH = 64;
    private static final int REGISTRANT_NAME_MAX_LENGTH = 255;

    private final MdmCompanyScopeApi companyScopeApi;
    private final MdmEnterpriseApi enterpriseApi;
    private final MdmProductApi productApi;
    private final DccProjectCodeService projectCodeService;
    private final DccRegistrationCertificateBusinessClock businessClock;

    public DccRegistrationCertificatePrerequisiteValidator(
            MdmCompanyScopeApi companyScopeApi,
            MdmEnterpriseApi enterpriseApi,
            MdmProductApi productApi,
            DccProjectCodeService projectCodeService,
            DccRegistrationCertificateBusinessClock businessClock) {
        this.companyScopeApi = require(companyScopeApi, "companyScopeApi");
        this.enterpriseApi = require(enterpriseApi, "enterpriseApi");
        this.productApi = require(productApi, "productApi");
        this.projectCodeService = require(projectCodeService, "projectCodeService");
        this.businessClock = require(businessClock, "businessClock");
    }

    public DccRegistrationCertificateResolvedDraft validate(
            Long tenantId, Long actorId, DccRegistrationCertificateDraftData draft) {
        return validate(tenantId, actorId, draft, false);
    }

    public DccRegistrationCertificateResolvedDraft validateSubmittedUpload(
            Long tenantId, Long actorId, DccRegistrationCertificateDraftData draft) {
        return validate(tenantId, actorId, draft, true);
    }

    private DccRegistrationCertificateResolvedDraft validate(
            Long tenantId, Long actorId, DccRegistrationCertificateDraftData draft, boolean submittedUpload) {
        requirePositive(tenantId, REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        requirePositive(actorId, REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        requirePositive(draft.ownerCompanyId(), REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED);
        var facts = DccRegistrationCertificateFacts.parse(draft.factsJson());
        facts.validate();
        if (!Objects.equals(trim(facts.getCertificateNo()), trim(draft.certificateNo()))
                || !Objects.equals(trim(facts.getClassification()), trim(draft.classification()))
                || !Objects.equals(facts.getApprovalDate(), draft.approvalDate())
                || !Objects.equals(facts.getFirstObtainedDate(), draft.firstObtainedDate())
                || !Objects.equals(facts.getEffectiveDate(), draft.effectiveDate())
                || !Objects.equals(facts.getExpiryDate(), draft.expiryDate())
                || !Objects.equals(trim(facts.getRemark()), trim(draft.remark()))) throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        if (!facts.isFda() && (draft.entrustedProduction() == null || draft.selfProduction() == null)) throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        validateRequiredText(draft);
        if (facts.isFiling()) {
            if (draft.firstObtainedDate() != null || draft.effectiveDate() != null || draft.expiryDate() != null)
                throw invalidParamException("备案凭证仅填写批准日期");
            if (draft.approvalDate().isAfter(businessClock.businessDate()))
                throw new ServiceException(REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID);
        } else if ("DOMESTIC".equals(facts.getCertificateType())) {
            validateDates(draft, submittedUpload);
        }
        var projectIds = facts.boundProjectCodeIds();
        if (projectIds.size() > 100 || projectIds.stream().anyMatch(Objects::isNull)
                || facts.getProjectCodeIds() != null && facts.getProjectCodeIds().size() != new HashSet<>(facts.getProjectCodeIds()).size())
            throw invalidParamException("请选择不重复的有效系统项目代码，最多100个");
        if (!Objects.equals(projectIds.isEmpty() ? null : projectIds.get(0), draft.projectCodeId()))
            throw invalidParamException("系统项目代码与所选项目不一致");
        for (Long projectId : projectIds) validateProjectCode(tenantId, actorId, projectId, null);
        if (facts.getProjectProducts() != null) {
            var productIds = new HashSet<Long>();
            for (var product : facts.getProjectProducts()) {
                if (product == null || !productIds.add(product.productCatalogId())
                        || !Objects.equals(product, resolveProjectProduct(validateProjectCode(tenantId, actorId, product.projectCodeId(), null))))
                    throw invalidParamException("产品关联无效，请重新核对后提交");
            }
        }
        DccRegistrationCertificateProjectProduct projectProduct = facts.getProjectProduct();
        String productName = resolveProductName(draft, "DOMESTIC".equals(facts.getCertificateType()));

        validateCompanyScope(actorId, draft.ownerCompanyId());
        List<MdmEnterpriseRespDTO> owners;
        try {
            owners = enterpriseApi.getEnabledEnterprises(List.of(draft.ownerCompanyId()), OWNED_COMPANY);
        } catch (RuntimeException exception) {
            throw dependencyFailure(REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED, exception);
        }
        requireExactEnterprises(owners, List.of(draft.ownerCompanyId()), tenantId,
                REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED);
        return new DccRegistrationCertificateResolvedDraft(productName,
                resolveProductionRelation(tenantId, draft), projectProduct, owners.get(0).getName());
    }

    private String resolveProductName(DccRegistrationCertificateDraftData draft, boolean domestic) {
        String draftProductName = draft.productName() == null ? "" : draft.productName().strip();
        if (draft.productMasterId() == null) {
            if (domestic && isBlank(draftProductName)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED);
            }
            return draftProductName;
        }
        requirePositive(draft.productMasterId(), REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED);
        MdmProductRespDTO product;
        try {
            product = productApi.getEnabledDccProduct(draft.productMasterId());
        } catch (RuntimeException exception) {
            throw dependencyFailure(REGISTRATION_CERTIFICATE_PRODUCT_INVALID, exception);
        }
        String masterProductName = product == null ? null : trim(product.getNameCn());
        if (product == null || !draft.productMasterId().equals(product.getId()) || isBlank(masterProductName)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_INVALID);
        }
        if (domestic && isBlank(draftProductName)) throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED);
        return draftProductName;
    }

    public void validateCompanyScope(Long actorId, Long ownerCompanyId) {
        requirePositive(actorId, REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        requirePositive(ownerCompanyId, REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED);
    }

    public DccRegistrationCertificateProjectProduct
            resolveProjectProduct(DccProjectCodeDO project) {
        return projectProductService.resolve(project);
    }

    public DccRegistrationCertificateProjectProduct resolveProjectProductIfBound(DccProjectCodeDO project) {
        return projectProductService.resolveIfBound(project);
    }

    /** Required by interactive submissions only. Historic drafts and imports have their own rules. */
    public DccProjectCodeDO validateSelectedProjectCode(Long tenantId, Long actorId, Long projectCodeId) {
        var project = validateProjectCode(tenantId, actorId, projectCodeId, null);
        if (project == null || isBlank(project.getProjectCode())) {
            throw invalidParamException("请选择系统项目代码");
        }
        return project;
    }

    public DccProjectCodeDO validateProjectCode(Long tenantId, Long actorId, Long projectCodeId, Long productMasterId) {
        if (projectCodeId == null) {
            return null;
        }
        requirePositive(projectCodeId, REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        DccProjectCodeDO projectCode;
        try {
            projectCode = projectCodeService.getProjectCode(actorId, projectCodeId);
        } catch (RuntimeException exception) {
            throw dependencyFailure(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID, exception);
        }
        if (projectCode == null || projectCode.isLibrary() || !projectCodeId.equals(projectCode.getId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        if (!tenantId.equals(projectCode.getTenantId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH);
        }
        if (!DccProjectCodeStatusConstants.ENABLE.equals(projectCode.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED);
        }
        if (productMasterId != null && projectCode.getProductMasterId() != null
                && !Objects.equals(productMasterId, projectCode.getProductMasterId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH);
        }
        return projectCode;
    }

    private void validateDates(DccRegistrationCertificateDraftData draft, boolean submittedUpload) {
        LocalDate first = draft.firstObtainedDate();
        LocalDate approval = draft.approvalDate();
        LocalDate effective = draft.effectiveDate();
        LocalDate expiry = draft.expiryDate();
        // 审批沿用提交时已校验并锁定的有效期，仍核对版本与快照一致性及日期顺序。
        if (approval == null || effective == null
                || (!submittedUpload && !DccRegistrationCertificateFacts.initialExpiry(effective).equals(expiry))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(),
                    "批准日期和生效日期必填，有效期至须为生效日期加五个自然年减一天");
        }

        if (first == null || expiry == null
                || first.isAfter(effective) || !effective.isBefore(expiry)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID);
        }
        if (first.isAfter(approval)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(), "批准日期不能早于首次获证日期");
        }
        if (approval.isAfter(effective)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_DATE_ORDER_INVALID.getCode(), "批准日期不能晚于生效日期");
        }
        LocalDate businessDate = businessClock.businessDate();
        if (first.isAfter(businessDate)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FIRST_OBTAINED_DATE_INVALID);
        }
        if (approval.isAfter(businessDate)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_APPROVAL_DATE_INVALID);
        }
    }

    private void validateRequiredText(DccRegistrationCertificateDraftData draft) {
        if (isBlank(draft.classification())) {
            throw invalidParamException("请填写产品分类");
        }
        validateTextLength(draft.certificateNo(), CERTIFICATE_NO_MAX_LENGTH, "注册证号");
        validateTextLength(draft.productName(), PRODUCT_NAME_MAX_LENGTH, "产品名称");
        validateTextLength(draft.classification(), CLASSIFICATION_MAX_LENGTH, "产品分类");
        validateTextLength(draft.registrantName(), REGISTRANT_NAME_MAX_LENGTH, "注册人名称");
        validateTextLength(draft.remark(), 1024, "备注");
    }

    private void validateTextLength(String value, int max, String label) {
        if (normalizedLengthExceeds(value, max)) {
            throw invalidParamException(label + "长度不能超过" + max + "个字符");
        }
    }

    private DccRegistrationCertificateProductionRelation resolveProductionRelation(
            Long tenantId, DccRegistrationCertificateDraftData draft) {
        boolean entrustedProduction = Boolean.TRUE.equals(draft.entrustedProduction());
        boolean selfProduction = Boolean.TRUE.equals(draft.selfProduction());
        if (draft.entrustedEnterpriseNames() != null && !draft.entrustedEnterpriseNames().isEmpty()) {
            if (draft.entrustedEnterpriseIds() != null && !draft.entrustedEnterpriseIds().isEmpty())
                throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
            var named = draft.entrustedEnterpriseNames().stream().map(name ->
                new DccRegistrationCertificateEntrustedEnterprise(null,
                    cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService.displayName(name))).toList();
            return new DccRegistrationCertificateProductionRelation(entrustedProduction, selfProduction, named);
        }
        List<Long> entrustedIds = draft.entrustedEnterpriseIds();
        if (entrustedIds == null || entrustedIds.isEmpty()) {
            if (entrustedProduction) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
            }
            return new DccRegistrationCertificateProductionRelation(false, selfProduction, List.of());
        }
        if (entrustedIds.stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(entrustedIds).size() != entrustedIds.size()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        if (!entrustedProduction) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        List<MdmEnterpriseRespDTO> enterprises;
        try {
            enterprises = enterpriseApi.getEnabledEnterprises(entrustedIds, ENTRUSTED_TYPES);
        } catch (RuntimeException exception) {
            throw dependencyFailure(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID, exception);
        }
        requireExactEnterprises(enterprises, entrustedIds, tenantId,
                REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        List<DccRegistrationCertificateEntrustedEnterprise> entrusted = enterprises.stream()
                .map(item -> new DccRegistrationCertificateEntrustedEnterprise(item.getId(), item.getName()))
                .toList();
        try {
            return new DccRegistrationCertificateProductionRelation(entrustedProduction, selfProduction, entrusted);
        } catch (IllegalArgumentException exception) {
            throw mapped(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID, exception);
        }
    }

    private static boolean normalizedLengthExceeds(String value, int maxLength) {
        return value != null && value.trim().length() > maxLength;
    }

    private static void requireExactEnterprises(List<MdmEnterpriseRespDTO> actual, List<Long> expectedIds,
                                                 Long tenantId,
                                                 cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        if (actual == null || actual.size() != expectedIds.size()) {
            throw new ServiceException(errorCode);
        }
        for (int index = 0; index < expectedIds.size(); index++) {
            MdmEnterpriseRespDTO item = actual.get(index);
            if (item == null || !expectedIds.get(index).equals(item.getId())
                    || !tenantId.equals(item.getTenantId()) || item.getName() == null || item.getName().isBlank()) {
                throw new ServiceException(errorCode);
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static void requirePositive(Long value, cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        if (value == null || value <= 0) {
            throw new ServiceException(errorCode);
        }
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    private static ServiceException mapped(cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode,
                                           RuntimeException cause) {
        ServiceException exception = new ServiceException(errorCode);
        exception.initCause(cause);
        return exception;
    }

    private static RuntimeException dependencyFailure(
            cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode, RuntimeException cause) {
        if (!(cause instanceof ServiceException)) {
            return cause;
        }
        return mapped(errorCode, cause);
    }
}
