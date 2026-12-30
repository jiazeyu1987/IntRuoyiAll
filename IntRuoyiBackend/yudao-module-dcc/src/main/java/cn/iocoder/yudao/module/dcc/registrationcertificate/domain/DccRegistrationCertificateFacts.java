package cn.iocoder.yudao.module.dcc.registrationcertificate.domain;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.Data;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** The certificate's stated facts, kept with each immutable approval snapshot. */
@Data
public class DccRegistrationCertificateFacts {
    private List<Long> projectCodeIds;
    private Boolean noProjectCode;
    private DccRegistrationCertificateProjectProduct projectProduct;
    private List<DccRegistrationCertificateProjectProduct> projectProducts;
    private String historicalSheet;
    private Integer historicalRow;
    private java.util.Map<String, String> historicalValues;
    private String certificateType;
    private List<Long> catalogDetailIds;
    private String certificateStatus;
    private String registrationLink;
    private String certificateHolder;
    private String productNameEn;
    private String productCode;
    private String projectCode;
    // tradeName is the original product trade name, also the internal name for customer-held 510(k).
    private String tradeName;
    private String customerTradeName;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate approvalLetterRevocationDate;
    private String notifiedBodyCode;
    private List<CeCertificate> ceCertificates;
    private List<String> modelSpecifications;
    private String submissionType;
    /** Server-owned complete material references in this immutable approval snapshot. */
    private java.util.Map<String, List<Long>> fdaFileReferences;
    private List<Long> domesticChangeIds;
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean is510k() {
        return isFda() && Set.of("TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K").contains(submissionType == null ? "" : submissionType);
    }
    private String kpNumber;
    private String regulationCode;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate approvalDate;
    private String listingNumber;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate listingDate;
    private Boolean customerHeld;
    private String customerName;
    private String approvalLetterStatus;
    private String factoryRegistrationStatus;
    private Boolean ownProduct;
    // 产品归属独立于数据所属公司，历史布尔值不能推断具体公司。
    private Long productCompanyId;
    private String productCompanyName;
    private String changeDescription;
    private String otherContentDescription;
    private String certificateNo;
    private String classification;
    private String remark;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate firstObtainedDate;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate effectiveDate;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate expiryDate;

    @Data
    public static class CeCertificate {
        private String certificateType;
        private String revision = "Rev.00";
        private String certificateNo;
        @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private LocalDate issueDate;
    }

    public static DccRegistrationCertificateFacts parse(String json) {
        if (json == null || json.isBlank()) throw invalidParamException("注册证完整信息缺失，请先执行注册证字段迁移");
        DccRegistrationCertificateFacts facts = JsonUtils.parseObject(json, DccRegistrationCertificateFacts.class);
        if (facts == null) throw invalidParamException("注册证完整信息格式无效");
        return facts;
    }

    public static LocalDate initialExpiry(LocalDate effectiveDate) {
        if (effectiveDate == null) throw invalidParamException("请填写生效日期");
        return effectiveDate.plusYears(5).minusDays(1);
    }

    public void validateCreation() {
        if (domesticChangeIds != null) throw invalidParamException("新建时不得指定历史变更批件关联");
        if (fdaFileReferences != null) throw invalidParamException("新建时不得指定历史FDA材料引用");
        if (certificateStatus != null && Set.of("VALID", "EXPIRED").contains(certificateStatus))
            throw invalidParamException("有效期状态由系统自动判断，请勿手动选择");
        if (DccRegistrationCertificateClassification.isDomesticRegistration(certificateType, classification)) {
            if (approvalDate == null) throw invalidParamException("国内首次获批日期必填");
            expiryDate = initialExpiry(effectiveDate);
        }
        if (changeDescription != null) throw invalidParamException("新建注册证不支持变更描述字段");
            if ("CE".equals(certificateType) && modelSpecifications != null)
            throw invalidParamException("CE新建注册证不支持型号规格字段");
        if ("CE".equals(certificateType)) {
            if (approvalDate == null) throw invalidParamException("CE注册证必须填写批准日期");
            if (effectiveDate != null && !effectiveDate.equals(approvalDate))
                throw invalidParamException("CE生效日期必须等于批准日期");
            effectiveDate = approvalDate;
        }
        if (isFiling()) {
            validateFilingInput(toJson());
        }
        validate();
        validateCeFields(null);
        DccRegistrationCertificateClassification.requireStandard(certificateType, classification);
        if ("CE".equals(certificateType) && !blank(productCode))
            throw invalidParamException("CE注册证不支持产品代码字段");
    }

    /** Historical CE records can lack fields. Validate edits without requiring unrelated backfills. */
    public void validateCeFields(DccRegistrationCertificateFacts before) {
        if (!"CE".equals(certificateType)) return;
        if ((before == null || !Objects.equals(productNameEn, before.productNameEn)) && blank(productNameEn))
            throw invalidParamException("请填写产品英文名");
        if ((before == null || !Objects.equals(notifiedBodyCode, before.notifiedBodyCode))
                && (notifiedBodyCode == null || !Set.of("0123", "2797", "2764").contains(notifiedBodyCode)))
            throw invalidParamException("请选择公告机构代码0123、2797或2764");

        String category = DccRegistrationCertificateClassification.label("CE", classification);
        boolean classThree = "Class III".equals(category);
        if (before != null) {
            String original = DccRegistrationCertificateClassification.label("CE", before.classification);
            if (!Objects.equals(category, original))
                DccRegistrationCertificateClassification.requireStandard("CE", classification);
            if (classThree == "Class III".equals(original)) {
                if (Objects.equals(ceCertificates, before.ceCertificates)) return;
                // Ambiguous historical classifications such as "II" have no prescribed row count.
                String key = "CE|" + category.replace(" ", "").toUpperCase(java.util.Locale.ROOT);
                if (!DccRegistrationCertificateClassification.LABELS.containsKey(key)) return;
            }
        }
        if (ceCertificates == null || ceCertificates.isEmpty())
            throw invalidParamException("请填写至少一条CE证书记录");

        // A certificate category has its own revision history. Existing duplicates in an
        // imported snapshot can be corrected, but may not be introduced or multiplied.
        var previous = new HashMap<String, Integer>();
        if (before != null && before.ceCertificates != null) {
            for (CeCertificate row : before.ceCertificates) {
                if (row != null && !blank(row.revision)) previous.merge(ceRevisionKey(row), 1, Integer::sum);
            }
        }
        var revisions = new HashMap<String, Integer>();
        Set<String> types = new java.util.HashSet<>();
        for (CeCertificate certificate : ceCertificates) {
            if (certificate == null || blank(certificate.revision) || blank(certificate.certificateNo))
                throw invalidParamException("CE证书版本和编号不能为空");
            if (classThree) {
                if (certificate.certificateType == null || !Set.of("EU_QMS", "EU_TD").contains(certificate.certificateType))
                    throw invalidParamException("Class III须分别填写EU QMS和EU TD证书");
                types.add(certificate.certificateType);
            } else if (!blank(certificate.certificateType)) {
                throw invalidParamException("单证分类不能沿用Class III证书类别");
            }
            String key = ceRevisionKey(certificate);
            if (revisions.merge(key, 1, Integer::sum) > previous.getOrDefault(key, 1))
                throw invalidParamException("同一类别的CE证书Rev.版本不能重复");
        }
        if (classThree && types.size() != 2)
            throw invalidParamException("Class III的EU QMS和EU TD证书各需至少一条记录");
    }

    private static String ceRevisionKey(CeCertificate row) {
        return (blank(row.certificateType) ? "" : row.certificateType) + ":" + row.revision.trim();
    }

    public void validateChangeFrom(DccRegistrationCertificateFacts before) {
        if (before.isFiling() != isFiling())
            throw invalidParamException("备案凭证与注册证不能通过变更互转");
        if ("CE".equals(certificateType) && !java.util.Objects.equals(before.productCode, productCode))
            throw invalidParamException("CE注册证不支持产品代码字段");
        if (!java.util.Objects.equals(before.fdaFileReferences, fdaFileReferences))
            throw invalidParamException("FDA材料引用由系统按变更申请维护");
        validate();
        validateCeFields(before);
        boolean modelsChanged = "CE".equals(certificateType) && !java.util.Objects.equals(before.modelSpecifications, modelSpecifications);
        boolean approvalChanged = isFda() && (!java.util.Objects.equals(before.submissionType, submissionType)
                || !java.util.Objects.equals(before.kpNumber, kpNumber) || !java.util.Objects.equals(before.regulationCode, regulationCode)
                || !java.util.Objects.equals(before.productCode, productCode) || !java.util.Objects.equals(before.approvalDate, approvalDate)
                || !java.util.Objects.equals(before.listingNumber, listingNumber) || !java.util.Objects.equals(before.listingDate, listingDate));
        if ((modelsChanged || approvalChanged) && (blank(changeDescription) || java.util.Objects.equals(before.changeDescription == null ? null : before.changeDescription.trim(), changeDescription == null ? null : changeDescription.trim())))
            throw invalidParamException(modelsChanged ? "CE型号调整必须填写本次调整说明" : "新增或替代FDA批准信息必须填写本次变更描述");
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isFdaExempt() {
        return isFda() && "EXEMPT".equals(submissionType);
    }

    /** Only the UI, notification and workflow title use this value. Never write it into either name field. */
    public String displayName(String productName) {
        if (!blank(productName) || "DOMESTIC".equals(certificateType)) return productName;
        if (!blank(productNameEn)) return productNameEn.strip();
        return isFda() && "PMA".equals(submissionType) ? kpNumber : productName;
    }

    /** Remove hidden values only from the current submission, never from a previously approved snapshot. */
    public Set<String> hiddenFdaFields() {
        if (!isFda()) return Set.of();
        var hidden = new java.util.LinkedHashSet<String>();
        if (isFdaExempt()) {
            hidden.addAll(Set.of("kpNumber", "approvalDate", "approvalLetterStatus", "customerHeld"));
        }
        if (!is510k() || !"REVOKED".equals(approvalLetterStatus)) hidden.add("approvalLetterRevocationDate");
        if (!is510k() || !Boolean.TRUE.equals(customerHeld)) hidden.add("customerTradeName");
        if (!"PMA".equals(submissionType) || !Boolean.TRUE.equals(customerHeld)) hidden.add("customerName");
        if (isFdaExempt() || !Boolean.TRUE.equals(customerHeld)) hidden.add("certificateHolder");
        return hidden;
    }

    public void validateCustomerHolder() {
        if (!isFda()) return;
        if (isFdaExempt()) {
            customerHeld = null;
            kpNumber = null;
            approvalDate = null;
            approvalLetterStatus = null;
        } else if (customerHeld == null) {
            throw invalidParamException("请选择是否客户持证");
        }
        if (!is510k() || !"REVOKED".equals(approvalLetterStatus)) approvalLetterRevocationDate = null;
        if (!is510k() || !Boolean.TRUE.equals(customerHeld)) customerTradeName = null;
        if (!"PMA".equals(submissionType)) customerName = null;
        if (Boolean.TRUE.equals(customerHeld)) {
            if (is510k()) {
                if (blank(customerTradeName)) throw invalidParamException("客户持证时请填写客户商品名");
                customerTradeName = customerTradeName.strip();
            } else {
                if (blank(customerName)) throw invalidParamException("客户持证时请填写客户名称");
                customerName = customerName.strip();
            }
            if (blank(certificateHolder)) throw invalidParamException("客户持证时请填写 510(k) / PMA Holder（持证主体）");
            certificateHolder = certificateHolder.strip();
        } else {
            customerName = null;
            certificateHolder = null;
        }
    }

    public void validate() {
        if (!Set.of("DOMESTIC", "CE", "FDA").contains(certificateType == null ? "" : certificateType))
            throw invalidParamException("请选择国内、CE或FDA注册证类型");
        if (ownProduct == null) throw invalidParamException("请选择是否为瑛泰产品");
        if (blank(classification)) throw invalidParamException("请填写产品分类");
        if (isFiling()) {
            if (blank(certificateNo)) throw invalidParamException("请填写备案编号");
            certificateNo = certificateNo.trim();
            validateLength(certificateNo, 128, "备案编号");
            if (approvalDate == null) throw invalidParamException("请填写批准日期");
            return;
        }
        validateLength(certificateNo, 128, "注册证号");
        validateLength(classification, 64, "产品分类");
        validateLength(remark, 1024, "备注");
        if ("FDA".equals(certificateType)) {
            if (certificateStatus != null || expiryDate != null || effectiveDate != null || firstObtainedDate != null)
                throw invalidParamException("FDA请使用批准信函及工厂登记状态，不得携带国内证件状态或有效期字段");
            if (!Set.of("EXEMPT", "PMA", "TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K").contains(submissionType == null ? "" : submissionType))
                throw invalidParamException("FDA注册提交类型无效");
            if (is510k() || isFdaExempt()) {
                if (blank(productNameEn)) throw invalidParamException("请填写产品英文名称");
                if (blank(productCode)) throw invalidParamException("请填写FDA产品代码");
            }
            validateCustomerHolder();
            if (!isFdaExempt()) {
                if (!(is510k() && Boolean.TRUE.equals(customerHeld)) && blank(tradeName))
                    throw invalidParamException("请填写FDA商品名；无商品名时填写“无”");
                if (blank(kpNumber)) throw invalidParamException("请填写K/P号");
                if (is510k() && approvalDate == null) throw invalidParamException("请填写批准日期");
                if (!"VALID".equals(approvalLetterStatus) && !"REVOKED".equals(approvalLetterStatus))
                    throw invalidParamException("请填写FDA批准信函状态");
                if (is510k() && "REVOKED".equals(approvalLetterStatus) && approvalLetterRevocationDate == null)
                    throw invalidParamException("请填写批准信函撤销日期");
            }
            if (blank(regulationCode) || blank(listingNumber) || listingDate == null)
                throw invalidParamException("请填写FDA法规监管代码、列名编号和列名日期");
            if (!"ACTIVE".equals(factoryRegistrationStatus) && !"INACTIVE".equals(factoryRegistrationStatus))
                throw invalidParamException("请填写FDA工厂登记状态");
        } else {
            Set<String> statuses = "CE".equals(certificateType) ? Set.of("SUSPENDED", "REVOKED") : Set.of("REVOKED");
            if (certificateStatus != null && !Set.of("VALID", "EXPIRED").contains(certificateStatus) && !statuses.contains(certificateStatus))
                throw invalidParamException("有效期状态由系统自动判断；仅允许按业务规则设置其他状态");
            if (expiryDate == null) throw invalidParamException("请填写有效期至");
            if ("DOMESTIC".equals(certificateType) && (blank(certificateNo) || firstObtainedDate == null || effectiveDate == null))
                throw invalidParamException("请填写国内注册证号、首次获证日期和生效日期");
        }
        if ("CE".equals(certificateType) && modelSpecifications != null) {
            Set<String> models = new java.util.HashSet<>();
            for (String model : modelSpecifications) {
                if (blank(model) || !models.add(model.trim()))
                    throw invalidParamException("型号规格须填写且不能重复");
            }
            modelSpecifications = modelSpecifications.stream().map(String::trim).toList();
        }
        if ("CE".equals(certificateType) && ceCertificates != null) {
            for (CeCertificate certificate : ceCertificates) {
                if (certificate == null || blank(certificate.revision))
                    throw invalidParamException("CE证书记录须填写Rev.版本");
                validateLength(certificate.certificateNo, 128, "CE证书编号");
            }
        }
        if (effectiveDate != null && expiryDate != null && !effectiveDate.isBefore(expiryDate)) throw invalidParamException("生效日期必须早于有效期至");
        if (firstObtainedDate != null && effectiveDate != null && firstObtainedDate.isAfter(effectiveDate)) throw invalidParamException("首次获证日期不能晚于生效日期");
        if (registrationLink != null && !registrationLink.isBlank()) {
            try {
                java.net.URI uri = java.net.URI.create(registrationLink);
                if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null)
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException error) { throw invalidParamException("注册证链接须为有效HTTP或HTTPS地址"); }
        }
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isFda() { return "FDA".equals(certificateType); }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isFiling() {
        return DccRegistrationCertificateClassification.isFiling(certificateType, classification);
    }

    // Only user-entered facts. Existing project bindings, import evidence and audit data stay server-owned.
    public static void validateFilingInput(String json) {
        Set<String> allowed = Set.of("certificateType", "classification", "ownProduct", "productCompanyId", "productCompanyName", "projectCodeIds", "noProjectCode",
                "certificateNo", "approvalDate", "catalogDetailIds");
        JsonUtils.parseObject(json, java.util.Map.class).forEach((key, value) -> {
            if (value != null && !allowed.contains(key))
                throw invalidParamException("备案凭证不支持字段：" + key);
        });
    }

    public boolean allowsOptionalDomesticFiles() {
        return "DOMESTIC".equals(certificateType) && !isFiling();
    }

    /** Automatic states describe the business date, not the date when the snapshot was saved. */
    public String statusOn(LocalDate date) {
        if (isFda() || isFiling() || "REVOKED".equals(certificateStatus) || "SUSPENDED".equals(certificateStatus))
            return certificateStatus;
        return isExpired(date) ? "EXPIRED" : "VALID";
    }

    public static String withStatusOn(String json, LocalDate date) {
        var facts = parse(json);
        String status = facts.statusOn(date);
        if (Objects.equals(status, facts.getCertificateStatus())) return json;
        // Keep fields from older snapshots that are not in the current DTO.
        java.util.Map<String, Object> values = JsonUtils.parseObject(json, java.util.Map.class);
        values.put("certificateStatus", status);
        return JsonUtils.toJsonString(values);
    }

    public boolean isExpired(LocalDate at) { return !isFda() && !isFiling() && expiryDate != null && expiryDate.isBefore(at); }
    public String toJson() { return JsonUtils.toJsonString(this); }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public List<Long> boundProjectCodeIds() {
        var ids = new java.util.LinkedHashSet<Long>();
        // Explicit project choices are independent of preserved catalog snapshots.
        if (projectCodeIds != null) return new java.util.ArrayList<>(new java.util.LinkedHashSet<>(projectCodeIds));
        if (projectProducts != null) {
            for (var product : projectProducts) {
                if (product == null) throw invalidParamException("产品关联不能为空");
                ids.add(product.projectCodeId());
            }
        }
        if (projectProduct != null) ids.add(projectProduct.projectCodeId());
        return new java.util.ArrayList<>(ids);
    }
    private static void validateLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw invalidParamException(label + "长度不能超过" + max + "个字符");
        }
    }
    private static boolean blank(String text) { return text == null || text.isBlank(); }
}
