package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.*;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFilePreviewKindEnum;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.service.file.*;
import cn.iocoder.yudao.module.dcc.service.preview.*;
import cn.iocoder.yudao.module.dcc.service.token.*;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.access.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.*;

/** A preview capability belongs to one frozen application, never to ordinary certificate viewing. */
@lombok.extern.slf4j.Slf4j
@Service
public class DccRegistrationCertificateApprovalPreviewService {
    static final String PURPOSE="REGISTRATION_APPROVAL_PREVIEW";
    static final String OFFICE_AUDIENCE="REGISTRATION_APPROVAL_PREVIEW_CALLBACK";
    static final long TTL=900;
    @Resource private DccRegistrationCertificateApprovalService approvals;
    @Resource private DccRegistrationCertificateAccessRequestFileMapper requestFiles;
    @Resource private DccRegistrationCertificateFileMapper businessFiles;
    @Resource private DccRegistrationCertificateVersionMapper versions;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private FileMapper files;
    @Resource private FileService fileService;
    @Resource private DccControlledPreviewAccessService access;
    @Resource private DccViewerTokenService tokens;
    @Resource private DccControlledPreviewWatermarkService watermarks;
    @Resource private DccControlledFileAccessEventMapper events;
    @Resource private DccControlledFileWatermarkTraceMapper traces;
    @Resource private DccOnlyOfficePreviewProperties officeProperties;
    @Resource private DccOnlyOfficePreviewTokenService officeTokens;
    private record Material(DccRegistrationCertificateAccessRequestDO request,DccRegistrationCertificateFileDO business,FileDO source,String version) {}

    private Material requireMaterial(Long tenant,Long actor,Long requestId,String processId,Long businessFileId){
        if(!Objects.equals(tenant,TenantContextHolder.getRequiredTenantId())||businessFileId==null||businessFileId<=0)throw denied(tenant,actor,requestId,businessFileId,"MATERIAL_SCOPE_INVALID");
        var request=approvals.requireApprovalDetailRequest(tenant,actor,requestId,processId);
        var links=requestFiles.selectByRequestId(tenant,requestId).stream().filter(link->Objects.equals(link.getBusinessFileId(),businessFileId)).toList();
        var business=businessFiles.selectById(businessFileId);
        log.debug("[dcc-cert-approval-material-link] tenantId={} userId={} requestId={} certificateId={} businessFileId={} matchingLinkCount={} businessPresent={}",tenant,actor,requestId,request.getCertificateId(),businessFileId,links.size(),business!=null);
        if(links.size()!=1||business==null||Boolean.TRUE.equals(business.getDeleted())||!Objects.equals(business.getTenantId(),tenant)
                ||!Objects.equals(links.get(0).getTenantId(),tenant)||!Objects.equals(links.get(0).getRequestId(),requestId)
                ||Boolean.TRUE.equals(links.get(0).getDeleted())||!Objects.equals(links.get(0).getFileKind(),business.getFileKind())
                ||business.getInfraFileId()==null||business.getFileSize()==null||business.getSha256()==null||!business.getSha256().matches("[a-f0-9]{64}")
                ||business.getOriginalName()==null||business.getOriginalName().isBlank()||business.getMimeType()==null||business.getMimeType().isBlank())throw denied(tenant,actor,requestId,businessFileId,"FILE_LINK_OR_METADATA_INVALID");
        log.debug("[dcc-cert-approval-material-mapping] tenantId={} userId={} requestId={} certificateId={} businessFileId={} infraFileId={} ownerType={} ownerId={} fileKind={} status={}",tenant,actor,requestId,request.getCertificateId(),businessFileId,business.getInfraFileId(),business.getOwnerType(),business.getOwnerId(),business.getFileKind(),business.getStatus());
        if("VERSION".equals(business.getOwnerType())){
            var version=versions.selectById(business.getOwnerId());
            log.debug("[dcc-cert-approval-material-version] tenantId={} userId={} requestId={} certificateId={} businessFileId={} versionId={} versionPresent={} certificateMatch={}",tenant,actor,requestId,request.getCertificateId(),businessFileId,business.getOwnerId(),version!=null,version!=null&&Objects.equals(version.getCertificateId(),request.getCertificateId()));
            if(version==null||Boolean.TRUE.equals(version.getDeleted())||!Objects.equals(version.getTenantId(),tenant)||!Objects.equals(version.getCertificateId(),request.getCertificateId()))throw denied(tenant,actor,requestId,businessFileId,"VERSION_CERTIFICATE_LINK_INVALID");
        }else if("CHANGE".equals(business.getOwnerType())){
            // Frozen request/file links above authorize only this file, after real task qualification.
            // A download request is distinct from the request that originally approved the change.
            var count="DOWNLOAD_FILE".equals(request.getRequestType())
                    ? jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE tenant_id=? AND id=? AND certificate_id=? AND status='APPLIED' AND deleted=0",Integer.class,tenant,business.getOwnerId(),request.getCertificateId())
                    : jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE tenant_id=? AND id=? AND certificate_id=? AND approval_request_id=? AND deleted=0",Integer.class,tenant,business.getOwnerId(),request.getCertificateId(),requestId);
            if(!Integer.valueOf(1).equals(count))throw denied(tenant,actor,requestId,businessFileId,"CHANGE_CERTIFICATE_LINK_INVALID");
        }else throw denied(tenant,actor,requestId,businessFileId,"OWNER_TYPE_UNSUPPORTED");
        var source=files.selectById(business.getInfraFileId());
        if(source==null||Boolean.TRUE.equals(source.getDeleted()))throw denied(tenant,actor,requestId,businessFileId,"INFRA_FILE_UNAVAILABLE");
        var identity=DccPreviewSourceIdentity.fromFile(source);
        if(!Objects.equals(source.getSize(),business.getFileSize()))throw denied(tenant,actor,requestId,businessFileId,"SOURCE_SIZE_MISMATCH");
        String version=DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(PURPOSE,tenant,requestId,processId,businessFileId,business.getSha256(),identity)));
        return new Material(request,business,source,version);
    }
    public DccControlledFilePreviewMetadataRespVO getPreviewMetadata(Long tenant,Long actor,Long requestId,String processId,Long businessFileId,DccRequestAuditContext audit){
        audit.requireRequestId("注册证审批材料预览");var material=requireMaterial(tenant,actor,requestId,processId,businessFileId);
        var previewKind=kind(material);
        log.debug("[dcc-cert-approval-preview-kind] tenantId={} userId={} requestId={} businessFileId={} infraFileId={} previewKind={} officeConfigured={}",tenant,actor,requestId,businessFileId,material.source().getId(),previewKind,officeProperties.isConfigured());
        if(previewKind==DccControlledFilePreviewKindEnum.DOWNLOAD_ONLY)throw denied(tenant,actor,requestId,businessFileId,"PREVIEW_KIND_DOWNLOAD_ONLY");
        var issued=access.prepareSourceBoundAccess(new DccPreviewAccessRequest(tenant,actor,material.source().getId(),material.version(),material.business().getOriginalName(),"PREVIEW",PURPOSE,TTL,actor.toString(),actor.toString(),null,null,tenant.toString(),"TRACE_CODE_ONLY",audit.sourceIp(),audit.userAgent(),audit.requestId(),processId),DccPreviewSourceIdentity.fromFile(material.source()));
        var metadata=new DccControlledFilePreviewMetadataRespVO();metadata.setPreviewKind(previewKind.getCode());metadata.setFileName(material.business().getOriginalName());metadata.setContentType(material.business().getMimeType());
        metadata.setViewerToken(issued.viewerToken());metadata.setViewerTokenId(issued.viewerTokenId());metadata.setViewerTokenNonce(issued.viewerTokenNonce());metadata.setAccessEventCode(issued.accessEventCode());metadata.setWatermarkTraceCode(issued.watermarkTraceCode());
        metadata.setPreviewRegisteredAt(issued.issuedAt().atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));metadata.setWatermark(watermarks.build(actor,"preview",material.business().getOriginalName()));
        if(previewKind==DccControlledFilePreviewKindEnum.OFFICE){
            if(!officeProperties.isConfigured())metadata.setPreviewUnavailableReason("审批材料Office预览配置缺失："+officeProperties.missingReason());
            else{
                var office=officeTokens.issueBusinessFile(OFFICE_AUDIENCE,BusinessFileAccessOperation.ONLYOFFICE_PREVIEW,material.source().getId(),tenant,actor,null,reference(material),officeProperties.getTokenExpireSeconds().longValue());
                metadata.setOnlyofficeBaseUrl(officeProperties.getBaseUrl().replaceAll("/+$",""));
                metadata.setOnlyofficeDocumentUrl(officeProperties.getPublicFileBaseUrl().replaceAll("/+$","")+"/admin-api/dcc/registration-certificates/approval-materials/"+requestId+"/"+processId+"/"+businessFileId+"/onlyoffice-file?infraFileId="+material.source().getId()+"&token="+office.token());
            }
        }
        return metadata;
    }
    public DccControlledFileBinary readPreview(Long tenant,Long actor,Long requestId,String processId,Long businessFileId,String token,String eventCode,String traceCode,String tokenId,String nonce,DccRequestAuditContext audit){
        audit.requireRequestId("注册证审批材料内容");var material=requireMaterial(tenant,actor,requestId,processId,businessFileId);
        if(kind(material)==DccControlledFilePreviewKindEnum.OFFICE||kind(material)==DccControlledFilePreviewKindEnum.DOWNLOAD_ONLY)throw denied(tenant,actor,requestId,businessFileId,"DIRECT_PREVIEW_KIND_UNSUPPORTED");
        if(eventCode==null||eventCode.isBlank()||traceCode==null||traceCode.isBlank())throw exception(CONTROLLED_FILE_VIEWER_TOKEN_INVALID);
        var event=events.selectOne(new LambdaQueryWrapper<DccControlledFileAccessEventDO>().eq(DccControlledFileAccessEventDO::getAccessEventCode,eventCode));
        var trace=traces.selectOne(new LambdaQueryWrapper<DccControlledFileWatermarkTraceDO>().eq(DccControlledFileWatermarkTraceDO::getTraceCode,traceCode));
        if(event==null||trace==null||!Objects.equals(event.getTenantId(),tenant)||!Objects.equals(event.getUserId(),actor)||!Objects.equals(event.getControlledFileId(),material.source().getId())
                ||!Objects.equals(event.getFileVersionNo(),material.version())||!Objects.equals(event.getProcessInstanceId(),processId)||!"PREVIEW".equals(event.getAccessType())||!PURPOSE.equals(event.getPurpose())||!"SUCCESS".equals(event.getResult())
                ||!Objects.equals(trace.getAccessEventId(),event.getId())||!Objects.equals(trace.getAccessEventCode(),eventCode)||!Objects.equals(trace.getUserId(),actor)||!Objects.equals(trace.getControlledFileId(),material.source().getId())||!Objects.equals(trace.getFileVersionNo(),material.version()))throw exception(CONTROLLED_FILE_VIEWER_TOKEN_INVALID);
        tokens.verifySourceBound(token,new DccViewerTokenExpectedContext(tenant,actor,material.source().getId(),material.version(),event.getId(),PURPOSE,TTL,nonce,tokenId),DccPreviewSourceIdentity.fromFile(material.source()));
        return binary(material,actor,true);
    }
    public DccControlledFileBinary readOnlyOffice(Long requestId,String processId,Long businessFileId,Long infraFileId,String token){
        var signed=officeTokens.verifyBusinessFile(token,OFFICE_AUDIENCE,BusinessFileAccessOperation.ONLYOFFICE_PREVIEW,infraFileId);
        Long oldTenant=TenantContextHolder.getTenantId();boolean oldIgnore=TenantContextHolder.isIgnore();
        if(oldTenant!=null&&!Objects.equals(oldTenant,signed.getTenantId()))throw exception(CONTROLLED_FILE_ACCESS_DENIED);
        try{
            TenantContextHolder.setTenantId(signed.getTenantId());TenantContextHolder.setIgnore(false);
            var material=requireMaterial(signed.getTenantId(),signed.getUserId(),requestId,processId,businessFileId);
            if(!Objects.equals(material.source().getId(),infraFileId)||!reference(material).equals(signed.toBusinessFileReference())||kind(material)!=DccControlledFilePreviewKindEnum.OFFICE)throw exception(CONTROLLED_FILE_ACCESS_DENIED);
            return binary(material,signed.getUserId(),false);
        }finally{TenantContextHolder.clear();if(oldTenant!=null)TenantContextHolder.setTenantId(oldTenant);TenantContextHolder.setIgnore(oldIgnore);}
    }
    private cn.iocoder.yudao.framework.common.exception.ServiceException denied(Long tenant,Long actor,Long requestId,Long businessFileId,String reason){
        log.warn("[dcc-cert-approval-material-denied] tenantId={} userId={} requestId={} businessFileId={} reasonCode={}",tenant,actor,requestId,businessFileId,reason);
        return exception(CONTROLLED_FILE_ACCESS_DENIED);
    }
    private BusinessFileAccessReference reference(Material material){return new BusinessFileAccessReference("dcc-registration-approval","DCC_REGISTRATION_APPROVAL_FILE",material.business().getId(),material.version(),material.request().getTenantId(),material.request().getOwnerCompanyId());}
    private DccControlledFilePreviewKindEnum kind(Material material){return DccControlledFilePreviewKindEnum.resolve(material.business().getOriginalName(),material.business().getMimeType());}
    private DccControlledFileBinary binary(Material material,Long actor,boolean watermark){
        byte[] content;
        try{content=fileService.getFileContent(material.source().getConfigId(),material.source().getPath());}
        catch(Exception ex){log.warn("[dcc-cert-approval-content-read-failed] tenantId={} userId={} requestId={} businessFileId={} infraFileId={} reasonCode=STORAGE_READ_FAILURE",material.request().getTenantId(),actor,material.request().getId(),material.business().getId(),material.source().getId());throw new IllegalStateException("审批材料存储读取失败",ex);}
        boolean sizeMatch=content!=null&&content.length==material.business().getFileSize();
        boolean hashMatch=sizeMatch&&DigestUtil.sha256Hex(content).equals(material.business().getSha256());
        log.debug("[dcc-cert-approval-content-check] tenantId={} userId={} requestId={} certificateId={} businessFileId={} infraFileId={} fileKind={} sizeMatch={} hashMatch={} watermark={}",material.request().getTenantId(),actor,material.request().getId(),material.request().getCertificateId(),material.business().getId(),material.source().getId(),material.business().getFileKind(),sizeMatch,hashMatch,watermark);
        if(!hashMatch)throw denied(material.request().getTenantId(),actor,material.request().getId(),material.business().getId(),sizeMatch?"CONTENT_HASH_MISMATCH":"CONTENT_SIZE_MISMATCH");
        return new DccControlledFileBinary(material.business().getOriginalName(),material.business().getMimeType(),content,watermark?watermarks.build(actor,"preview",material.business().getOriginalName()):null);
    }
}
