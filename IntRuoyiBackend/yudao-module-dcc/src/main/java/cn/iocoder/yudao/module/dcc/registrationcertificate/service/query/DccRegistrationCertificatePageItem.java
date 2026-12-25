package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class DccRegistrationCertificatePageItem {

    private Long productCatalogId;
    private String catalogProductCode;
    private Long certificateId;
    private Integer rowVersion;
    private Long versionId;
    private Long snapshotId;
    private Long ownerCompanyId;
    private String ownerCompanyName;
    private Long productMasterId;
    private String factsJson;
    private Boolean historicalImport;
    private String productName;
    private Long projectCodeId;
    private String projectCode;
    private String certificateNo;
    private Integer versionNo;
    private String status;
    private String classification;
    private Boolean entrustedProduction;
    private Boolean selfProduction;
    private String remark;
    private Boolean hasPendingChange;
    private Boolean hasProjectCode;
    private Boolean hasRegistrationFile;
    private Boolean hasPendingRenewal;
    private String reminderColor;
    private String visualState;
    private LocalDate firstObtainedDate;
    private LocalDate approvalDate;
    private LocalDate effectiveDate;
    private LocalDate expiryDate;
    private Boolean expired;
}
