package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.RegistrationDashboardMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.RegistrationDashboardMapper.Source;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.RegistrationDashboardMapper.Company;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@RestController
@RequiredArgsConstructor
public class RegistrationDashboardController {
    private final RegistrationDashboardMapper mapper;
    private final DccRegistrationCertificateBusinessClock clock;

    public record Entry(String identity, String kind, String category, String product, String number,
                        String holder, String companyId, String company, String ownerId, String owner,
                        String state, String issued, String revoked, boolean wholeVoid,
                        Boolean ownProduct, Boolean customerHeld, boolean holderRequired) {}
    public record Dashboard(int year, List<Entry> entries, List<Company> companies) {}

    @GetMapping("/dcc/registration-certificates/dashboard")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current') and @ss.hasPermission('dcc:registration-certificate:dashboard')")
    public CommonResult<Dashboard> dashboard() {
        LocalDate today = clock.businessDate();
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var entries = mapper.selectDashboard(tenantId).stream()
                .map(row -> entry(row, today)).toList();
        return CommonResult.success(new Dashboard(today.getYear(), entries, mapper.selectCompanies(tenantId)));
    }

    private static String normalize(String s) {
        return s == null ? "" : s.strip().replaceAll("(?U)\\s+", " ").toUpperCase(Locale.ROOT);
    }

    static Entry entry(Source row, LocalDate today) {
        var f = DccRegistrationCertificateFacts.parse(row.factsJson());
        String kind = f.getCertificateType();
        String category = DccRegistrationCertificateClassification.label(kind, f.getClassification());
        String product = normalize(f.getProductNameEn()).isEmpty() ? row.productName() : f.getProductNameEn();
        String number = f.getCertificateNo();
        String key = "record:" + row.id();
        LocalDate issued = f.isFiling() ? f.getApprovalDate() : f.getFirstObtainedDate();
        if ("CE".equals(kind)) {
            var numbers = f.getCeCertificates() == null ? List.<String>of() : f.getCeCertificates().stream()
                    .map(item -> normalize(item.getCertificateNo())).filter(n -> !n.isEmpty()).distinct().sorted().toList();
            number = String.join("、", numbers);
            if (!normalize(product).isEmpty()) {
                key = JsonUtils.toJsonString(List.of(normalize(product), normalize(f.getTradeName()), numbers));
            }
        } else if ("FDA".equals(kind)) {
            if (f.isFdaExempt()) {
                category = "豁免";
                issued = f.getListingDate();
                number = f.getListingNumber();
                var parts = List.of(normalize(f.getProductNameEn()), normalize(f.getProductCode()), normalize(number));
                if (!parts.contains("")) key = JsonUtils.toJsonString(parts);
            } else {
                issued = f.getApprovalDate();
                number = normalize(f.getKpNumber());
                category = "PMA".equals(f.getSubmissionType()) || number.matches("P[0-9]+") ? "PMA"
                        : f.is510k() || number.matches("K[0-9]+") ? "510(k)" : "未分类";
                if (!number.isEmpty()) key = number;
            }
        }
        boolean wholeVoid = "VOIDED".equals(row.status());
        LocalDate revokedOn = wholeVoid && row.voidDetail() != null
                ? JsonUtils.parseObject(row.voidDetail(), "approvalDate", LocalDate.class) : null;
        String state = wholeVoid || "REVOKED".equals(f.getCertificateStatus()) || "REVOKED".equals(f.getApprovalLetterStatus())
                ? "撤销" : "SUSPENDED".equals(f.getCertificateStatus()) ? "暂停"
                : "EXPIRED".equals(f.getCertificateStatus()) || (f.getExpiryDate()!=null && f.getExpiryDate().isBefore(today))
                ? "失效" : "有效";
        String company = Boolean.FALSE.equals(f.getOwnProduct()) ? "其他" : f.getProductCompanyName();
        return new Entry(kind + ":" + key, kind, category, product, number, f.getCertificateHolder(),
                Objects.toString(f.getProductCompanyId(), null), company, Objects.toString(row.ownerId(), null), row.ownerName(),
                state, Objects.toString(issued, null), Objects.toString(revokedOn, null), wholeVoid,
                f.getOwnProduct(), f.getCustomerHeld(),
                !f.isFda() || !f.hiddenFdaFields().contains("certificateHolder"));
    }
}
