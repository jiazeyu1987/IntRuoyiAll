package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadDraftService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadDraftService.Draft;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadDraftService.Summary;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dcc/registration-certificates/uploads/drafts")
@PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create')")
@RequiredArgsConstructor
public class DccRegistrationCertificateUploadDraftController {
    private final DccRegistrationCertificateUploadDraftService drafts;

    @GetMapping
    public CommonResult<List<Summary>> list() {
        return success(drafts.list(TenantContextHolder.getRequiredTenantId(), getLoginUserId()));
    }

    @GetMapping("/{id}")
    public CommonResult<Draft> get(@PathVariable("id") UUID id) {
        return success(drafts.get(TenantContextHolder.getRequiredTenantId(), getLoginUserId(), id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CommonResult<Draft> save(@RequestParam("id") UUID id, @RequestParam("revision") int revision,
                                    @RequestParam("saveKey") UUID saveKey, @RequestParam("formJson") String form,
                                    @RequestParam(value = "draftFileIds", required = false) List<Long> retained,
                                    @RequestParam MultiValueMap<String, MultipartFile> files) {
        return success(drafts.save(TenantContextHolder.getRequiredTenantId(), getLoginUserId(), id, revision,
                saveKey, form, retained, files));
    }

    @GetMapping("/{id}/files/{fileId}")
    public ResponseEntity<byte[]> file(@PathVariable("id") UUID id, @PathVariable("fileId") Long fileId) {
        var file = drafts.file(TenantContextHolder.getRequiredTenantId(), getLoginUserId(), id, fileId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.getOriginalFilename(), StandardCharsets.UTF_8).build().toString())
                .body(file.getBytes());
    }
}
