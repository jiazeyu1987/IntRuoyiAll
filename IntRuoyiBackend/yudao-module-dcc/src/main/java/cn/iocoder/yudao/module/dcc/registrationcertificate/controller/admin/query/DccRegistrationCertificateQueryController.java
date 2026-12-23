package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.vo.DccRegistrationCertificatePageReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCatalogSelectionService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.history.DccRegistrationCertificateHistoryItem;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.history.DccRegistrationCertificateHistoryService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateDetail;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateArchiveService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateOldIndexItem;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageItem;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateCatalogPage;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateQueryService;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 国内注册证查询")
@RestController
@RequestMapping("/dcc/registration-certificates")
@Validated
public class DccRegistrationCertificateQueryController {

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateEvidenceService evidenceService;
    @jakarta.annotation.Resource
    private DccRegistrationCertificateArchiveService archiveService;
    @jakarta.annotation.Resource
    private DccRegistrationCertificateCatalogSelectionService catalogSelections;
    private final DccRegistrationCertificateQueryService queryService;
    private final DccRegistrationCertificateHistoryService historyService;

    public DccRegistrationCertificateQueryController(
            DccRegistrationCertificateQueryService queryService,
            DccRegistrationCertificateHistoryService historyService) {
        this.queryService = queryService;
        this.historyService = historyService;
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi enterpriseApi;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateQueryMapper queryMapper;

    @GetMapping("/filter-companies")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<?> filterCompanies(@RequestParam(value = "keyword", required = false) String keyword) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var companies = enterpriseApi.listEnabledEnterprises(java.util.Set.of("OWNED_COMPANY"), keyword == null ? null : keyword.trim(), 100);
        if (companies == null) throw new IllegalStateException("公司候选数据不可用");
        for (var company : companies) {
            if (!tenantId.equals(company.getTenantId()) || !"OWNED_COMPANY".equals(company.getType()))
                throw new IllegalStateException("公司候选数据超出当前租户或公司类型");
        }
        return success(companies.stream().map(company -> java.util.Map.of("id", company.getId(), "name", company.getName())).toList());
    }

    @GetMapping("/filter-classifications")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<?> filterClassifications() {
        return success(queryMapper.selectClassifications(TenantContextHolder.getRequiredTenantId(),
            cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageQuery.builder().build()));
    }

    @GetMapping("/catalog-page")
    @Operation(summary = "按产品目录查询当前注册证明细、树计数及去重证件数")
    @PreAuthorize(DccRegistrationCertificateQueryService.DIRECTORY_READ)
    public CommonResult<DccRegistrationCertificateCatalogPage> getCatalogPage(
            @Valid DccRegistrationCertificatePageReqVO reqVO, HttpServletRequest request) {
        return success(queryService.getCatalogPage(TenantContextHolder.getRequiredTenantId(), getLoginUserId(),
                reqVO.toQuery(), DccRequestAuditContext.from(request, null)));
    }

    @GetMapping("/page")
    @Operation(summary = "获取当前注册证分页")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<PageResult<DccRegistrationCertificatePageItem>> getPage(
            @Valid DccRegistrationCertificatePageReqVO reqVO,
            HttpServletRequest request) {
        return success(queryService.getPage(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), reqVO.toQuery(),
                DccRequestAuditContext.from(request, null)));
    }

    @GetMapping("/old-index/page")
    @Operation(summary = "获取旧注册证索引分页")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<PageResult<DccRegistrationCertificateOldIndexItem>> getOldIndexPage(
            @Valid DccRegistrationCertificatePageReqVO reqVO,
            HttpServletRequest request) {
        return success(queryService.getOldIndexPage(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), reqVO.toQuery(),
                DccRequestAuditContext.from(request, null)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取注册证详情")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<DccRegistrationCertificateDetail> getDetail(
            @PathVariable("id") @Positive Long id,
            @RequestParam(value = "versionId", required = false) @Positive Long versionId,
            HttpServletRequest request) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Long actor = getLoginUserId();
        var detail = queryService.getDetail(tenant, actor, id, versionId, DccRequestAuditContext.from(request, null));
        if (catalogSelections.canRead(actor)) {
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                    .parse(detail.getFactsJson());
            var ids = facts.getCatalogDetailIds();
            if (ids == null && "CURRENT".equals(detail.getStatus())) ids = catalogSelections.boundIds(tenant, id);
            detail.setCatalogDetailIds(ids);
            if (ids != null && !ids.isEmpty()) {
                detail.setCatalogDetails(catalogSelections.details(tenant, ids));
            }
        }
        return success(detail);
    }

    @GetMapping("/{id}/evidence")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<java.util.Map<String,Object>> getEvidence(@PathVariable("id") @Positive Long id,
            @RequestParam(value="versionId",required=false) @Positive Long versionId,HttpServletRequest request) {
        Long tenantId=TenantContextHolder.getRequiredTenantId();
        var detail=queryService.getDetail(tenantId,getLoginUserId(),id,versionId,DccRequestAuditContext.from(request,null));
        return success(evidenceService.getEvidence(tenantId,id,detail.getVersionId()));
    }

    @GetMapping("/{id}/archive")
    @Operation(summary = "读取授权版本的注册证材料、变更、延续与快照关联")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<DccRegistrationCertificateArchiveService.Archive> getArchive(
            @PathVariable("id") @Positive Long id, @RequestParam("versionId") @Positive Long versionId,
            HttpServletRequest request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long userId = getLoginUserId();
        var detail = queryService.getDetail(tenantId, userId, id, versionId, DccRequestAuditContext.from(request, null));
        return success(archiveService.load(tenantId, userId, detail));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "获取注册证履历")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<List<DccRegistrationCertificateHistoryItem>> getHistory(
            @PathVariable("id") @Positive Long id,
            @RequestParam(value="versionId",required=false) @Positive Long versionId,
            HttpServletRequest request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actorId = getLoginUserId();
        var detail=queryService.getDetail(tenantId, actorId, id, versionId, DccRequestAuditContext.from(request, null));
        return success(historyService.listHistory(tenantId, id).stream()
                .filter(item->java.util.Objects.equals(item.targetVersionId(),detail.getVersionId())).toList());
    }
}
