package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.certificate;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadCompanyRespVO;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodePageReqVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dcc/registration-certificates/attribute-modifications")
@PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:change:submit')")
public class DccRegistrationCertificateAttributeController {
    @Resource private DccRegistrationCertificateAttributeService attributes;
    @Resource private DccRegistrationCertificateApprovalService approvals;
    @Resource private DccRegistrationCertificateUploadService uploads;
    @Resource private DccProjectCodeService projects;

    @PostMapping("/{certificateId}")
    @Transactional(rollbackFor=Exception.class)
    public CommonResult<Long> submit(@PathVariable Long certificateId,@RequestHeader("Idempotency-Key") String key,
                                    @Valid @RequestBody DccRegistrationCertificateAttributeService.Input input) {
        Long tenant=TenantContextHolder.getRequiredTenantId(),actor=getLoginUserId();
        Long id=attributes.submit(tenant,actor,certificateId,key,input);
        approvals.startNativeApproval(tenant,actor,new DccRegistrationCertificateApprovalStartCommand(id));
        return success(id);
    }
    public record Withdrawal(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=1024) String reason) { }
    @PostMapping("/requests/{requestId}/withdraw")
    public CommonResult<?> withdraw(@PathVariable Long requestId,@Valid @RequestBody Withdrawal input) {
        attributes.requireOwnRequest(TenantContextHolder.getRequiredTenantId(),getLoginUserId(),requestId);
        return success(approvals.withdraw(TenantContextHolder.getRequiredTenantId(),getLoginUserId(),requestId,input.reason()));
    }
    @GetMapping("/companies")
    public CommonResult<?> companies(@RequestParam(required=false) String keyword) {
        return success(uploads.listOwnerCompanies(TenantContextHolder.getRequiredTenantId(),getLoginUserId(),keyword)
                .stream().map(DccRegistrationCertificateUploadCompanyRespVO::from).toList());
    }
    @GetMapping("/projects")
    public CommonResult<?> projects(@RequestParam(required=false) String keyword,@RequestParam(required=false) List<Long> ids) {
        if(ids!=null) return success(uploads.selectedProjectCandidates(TenantContextHolder.getRequiredTenantId(),getLoginUserId(),ids));
        var query=new DccProjectCodePageReqVO();query.setPageNo(1);query.setPageSize(PageParam.PAGE_SIZE_NONE);
        query.setKeyword(keyword);query.setStatus("ENABLE");
        return success(projects.getProjectCodePage(getLoginUserId(), query).getList().stream()
                .filter(item -> !item.isLibrary() && item.getProjectCode() != null && !item.getProjectCode().isBlank())
                .map(item->{
            Map<String,Object> row=new LinkedHashMap<>();row.put("id",item.getId());row.put("projectCode",item.getProjectCode());row.put("projectName",item.getProjectName());return row;
        }).toList());
    }
    @GetMapping("/project-product")
    public CommonResult<?> product(@RequestParam Long projectCodeId) {
        return success(uploads.getProjectProductIfBound(TenantContextHolder.getRequiredTenantId(),getLoginUserId(),projectCodeId));
    }
}
