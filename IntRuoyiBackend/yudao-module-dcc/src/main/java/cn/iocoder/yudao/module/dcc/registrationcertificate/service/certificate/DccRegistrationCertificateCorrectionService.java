package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateEntrustedEnterprise;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService.Input;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService.Selection;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateAttributeService.*;

/** The actor, selected version, revision and file owners are checked together under the certificate lock. */
@Service
public class DccRegistrationCertificateCorrectionService {
    @Resource private PermissionApi permissions;
    @Resource private DccRegistrationCertificateMapper certificates;
    @Resource private DccRegistrationCertificateVersionMapper versions;
    @Resource private DccRegistrationCertificateSnapshotMapper snapshots;
    @Resource private DccRegistrationCertificateSnapshotEntrustedMapper entrusted;
    @Resource private DccRegistrationCertificateAuditMapper audits;
    @Resource private DccRegistrationCertificateAccessPolicyService access;
    @Resource private DccRegistrationCertificateAttributeService attributes;
    @Resource private DccRegistrationCertificateCorrectionMaterials materials;
    @Resource private DccRegistrationCertificateBusinessClock clock;
    @Resource private DccRegistrationCertificateProjectCodeFileAssociationService associations;
    @Resource private DccProductCatalogRegistrationSyncService catalog;
    @Resource private JdbcTemplate jdbc;

    public record Result(Long versionId, Long snapshotId, LocalDate approvalDate, LocalDate effectiveDate,
                         LocalDate expiryDate, String impact) {}

    @Transactional(rollbackFor = Exception.class)
    public Result save(Long tenant, Long actor, Long certificateId, Long versionId, Long snapshotId, String key,
                       Input input, Map<String, List<MultipartFile>> uploads) {
        if (actor == null || !permissions.hasAnyRoles(actor, "super_admin", "tenant_admin"))
            throw new ServiceException(FORBIDDEN);
        if (key == null || key.isBlank() || key.length() > 100) throw invalidParamException("修改标识无效");
        if (input == null || input.reason() == null || input.reason().isBlank() || input.reason().length() > 1024)
            throw invalidParamException("请填写修改原因");
        if (input.expectedRowVersion() == null || input.ownerCompanyId() == null || input.ownProduct() == null
                || versionId == null || snapshotId == null) throw invalidParamException("请核实来源版本、公司和产品归属");
        if (input.sourceRequestId() != null) throw invalidParamException("不能通过直接修改重提或批准历史申请");
        var certificate = certificates.selectByIdForUpdate(certificateId);
        if (certificate == null || !Objects.equals(tenant, certificate.getTenantId()))
            throw invalidParamException("注册证不存在");
        var version = versions.selectById(versionId);
        boolean pending = requireSelectedVersion(certificate, version, versionId);
        access.assertFilePreviewAllowed(tenant, actor, certificateId, versionId, clock.now());

        var uploadFiles = DccRegistrationCertificateCorrectionMaterials.readFiles(uploads);
        String hash = DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(certificateId, versionId, snapshotId, input))
                + DccRegistrationCertificateCorrectionMaterials.fingerprint(uploadFiles));
        String eventKey = "DIRECT_CORRECTION:" + actor + ":" + key;
        var prior = audits.selectByTenantIdAndEventKey(tenant, eventKey);
        if (prior != null) {
            Map<?, ?> saved = JsonUtils.parseObject(prior.getDetailJson(), Map.class);
            if (!Objects.equals(actor, prior.getActorId()) || !Objects.equals(hash, saved.get("payloadHash")))
                throw invalidParamException("修改标识已用于其他内容");
            return JsonUtils.parseObject(JsonUtils.toJsonString(saved.get("result")), Result.class);
        }
        if (!Objects.equals(certificate.getRowVersion(), input.expectedRowVersion()))
            throw invalidParamException("证件已被更新，请刷新后再修改");
        var original = selectSnapshot(certificate, versionId, snapshotId, pending);
        var current = DccRegistrationCertificateFacts.parse(original.getFactsJson());
        // 510(k) 的批准信函可单独撤销，不改变整证的有效状态。
        boolean revokedPma = current.isFda() && "PMA".equals(current.getSubmissionType())
                && "REVOKED".equals(current.getApprovalLetterStatus());
        if (current.isExpired(clock.businessDate()) || "REVOKED".equals(current.getCertificateStatus())
                || "SUSPENDED".equals(current.getCertificateStatus()) || revokedPma)
            throw invalidParamException("已失效的注册证不能直接修改");

        Long companyId = pending ? pendingCompany(tenant, version, certificate.getOwnerCompanyId()) : certificate.getOwnerCompanyId();
        var before = new Selection(companyId, attributes.company(tenant, companyId), current.getOwnProduct(),
                current.boundProjectCodeIds(), current.getProjectCode(), current.getProjectProducts(),
                attributes.projectCodes(tenant, current.boundProjectCodeIds()));
        var merged = mergeProjects(input, before);
        var after = attributes.resolve(tenant, actor, certificateId, merged, before, true);
        Long projectId = after.projectCodeIds().isEmpty() ? null : after.projectCodeIds().get(0);
        var changes = attributes.withProductCompany(tenant, current, input, correctionFields(current, input, version));
        var snapshotChanges = new LinkedHashMap<>(normalizeSnapshotChanges(input.snapshotChanges(), current));
        var existing = snapshotValues(original);
        snapshotChanges.entrySet().removeIf(entry -> Objects.equals(existing.get(entry.getKey()), entry.getValue())
                || (existing.get(entry.getKey()) == null && "".equals(entry.getValue())));
        if (sameAssignment(before, merged) && changes.isEmpty() && snapshotChanges.isEmpty() && uploadFiles.isEmpty())
            throw invalidParamException("请至少修改一项内容");

        Map<String, Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(original.getFactsJson(), Map.class));
        facts.putAll(changes);
        facts.put("ownProduct", after.ownProduct());
        facts.put("projectCodeIds", after.projectCodeIds());
        facts.put("projectCode", after.projectCode());
        var target = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(facts));
        target.validate();
        if (!pending && changes.containsKey("effectiveDate") && target.getEffectiveDate() != null
                && target.getEffectiveDate().isAfter(clock.businessDate()))
            throw invalidParamException("现行证件不能改为未来生效，请核对所选版本");
        if (!"DOMESTIC".equals(target.getCertificateType()) && snapshotChanges.containsKey("productName")
                && String.valueOf(snapshotChanges.get("productName")).isBlank()
                && (target.displayName("") == null || target.displayName("").isBlank()))
            throw invalidParamException("请输入产品英文名称或保留产品名称备注");
        normalizeComputedValues(target, facts);
        var groups = DccRegistrationCertificateCorrectionMaterials.byKind(current, target, uploadFiles);
        var next = correctedSnapshot(original, actor, snapshotChanges);
        var replacements = materials.replace(tenant, actor, versionId, current, facts, groups);
        next.setFactsJson(JsonUtils.toJsonString(facts));
        requireOne(snapshots.insert(next));
        saveEntrusted(tenant, next);

        String impact = pending ? "已更新待生效版本，现行版本和附件未变" : "已更新现行版本";
        if (target.isExpired(clock.businessDate())) impact += "，该证已过有效期";
        if (target.getExpiryDate() != null) impact += "，有效期至 " + target.getExpiryDate();
        if (!sameAssignment(before, merged) || changes.containsKey("productCompanyId")) {
            String productOwner = Boolean.FALSE.equals(target.getOwnProduct()) ? "其他" : target.getProductCompanyName();
            impact += "，产品归属 " + (productOwner == null || productOwner.isBlank() ? "待确认" : productOwner)
                    + "，数据所属公司 " + after.ownerCompanyName()
                    + "，系统项目 " + (after.projectCodes().isEmpty() ? "未绑定" : String.join("、", after.projectCodes()));
        }
        if (pending && target.getEffectiveDate() != null) impact += "，生效日期 " + target.getEffectiveDate();
        if (pending && target.getApprovalDate() != null && "DOMESTIC".equals(target.getCertificateType())
                && "RENEWAL_CERTIFICATE".equals(version.getVersionType()))
            impact += "，切换时早于 " + target.getApprovalDate() + " 获批的历史批件失效";
        var result = new Result(versionId, next.getId(), target.getApprovalDate(), target.getEffectiveDate(),
                target.getExpiryDate(), impact);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("mode", "DIRECT");
        detail.put("operation", OPERATION);
        detail.put("input", input);
        detail.put("before", before);
        detail.put("after", after);
        detail.put("actorId", actor);
        detail.put("versionStatus", version.getStatus());
        detail.put("snapshotId", original.getId());
        detail.put("snapshotBefore", existing);
        detail.put("snapshotAfter", snapshotValues(next));
        detail.put("factsAfter", facts);
        detail.put("factsJson", original.getFactsJson());
        detail.put("payloadHash", hash);
        detail.put("fileChanges", replacements);
        detail.put("result", result);
        var audit = DccRegistrationCertificateAuditDO.builder().tenantId(tenant).ownerCompanyId(after.ownerCompanyId())
                .certificateId(certificateId).versionId(versionId).snapshotId(next.getId())
                .eventKey(eventKey).eventType(OPERATION).actorId(actor).result("SUCCESS").resultCode("0")
                .creator(actor.toString()).requestTraceId(key).detailJson(JsonUtils.toJsonString(detail)).occurredAt(clock.now()).build();
        requireOne(audits.insert(audit));

        // The database checks the matching audit and snapshot before allowing changes to the version or master.
        requireOne(jdbc.update("""
                UPDATE dcc_registration_certificate_version
                   SET certificate_no=?,classification=?,approval_date=?,effective_date=?,expiry_date=?,remark=?,
                       updater=?,update_time=CURRENT_TIMESTAMP
                 WHERE tenant_id=? AND certificate_id=? AND id=? AND status=? AND deleted=0
                """, target.getCertificateNo(), target.getClassification(), target.getApprovalDate(),
                target.getEffectiveDate(), target.getExpiryDate(), target.getRemark(), actor.toString(),
                tenant, certificateId, versionId, version.getStatus()));
        if (pending) {
            requireOne(jdbc.update("""
                    UPDATE dcc_registration_certificate SET row_version=row_version+1,updater=?,update_time=CURRENT_TIMESTAMP
                     WHERE tenant_id=? AND id=? AND pending_version_id=? AND row_version=? AND deleted=0
                    """, actor.toString(), tenant, certificateId, versionId, input.expectedRowVersion()));
        } else {
            requireOne(jdbc.update("""
                    UPDATE dcc_registration_certificate SET owner_company_id=?,project_code_id=?,first_obtained_date=?,current_snapshot_id=?,
                           row_version=row_version+1,updater=?,update_time=CURRENT_TIMESTAMP
                     WHERE tenant_id=? AND id=? AND status='ACTIVE' AND current_version_id=? AND current_snapshot_id=?
                       AND row_version=? AND deleted=0
                    """, after.ownerCompanyId(), projectId,
                    target.getFirstObtainedDate(), next.getId(), actor.toString(),
                    tenant, certificateId, versionId, snapshotId, input.expectedRowVersion()));
            catalog.syncByRegistrationCertificateId(certificateId);
        }
        if (projectId != null && (!replacements.isEmpty() || !sameAssignment(before, merged)))
            associations.bindCorrectedVersionMaterials(tenant, versionId, projectId);
        return result;
    }

    static boolean requireSelectedVersion(DccRegistrationCertificateDO certificate,
                                          DccRegistrationCertificateVersionDO version, Long versionId) {
        if (version == null || !Objects.equals(version.getTenantId(), certificate.getTenantId())
                || !Objects.equals(version.getCertificateId(), certificate.getId()) || versionId == null
                || !versionId.equals(version.getId()))
            throw invalidParamException("所选版本不属于该注册证");
        if ("CURRENT".equals(version.getStatus()) && "ACTIVE".equals(certificate.getStatus())
                && versionId.equals(certificate.getCurrentVersionId())) return false;
        if ("PENDING_EFFECTIVE".equals(version.getStatus())
                && ("ACTIVE".equals(certificate.getStatus()) || "PENDING_FIRST_EFFECTIVE".equals(certificate.getStatus()))
                && versionId.equals(certificate.getPendingVersionId())) return true;
        throw invalidParamException("只能修正当前生效或待生效的版本");
    }

    private DccRegistrationCertificateSnapshotDO selectSnapshot(DccRegistrationCertificateDO certificate,
            Long versionId, Long snapshotId, boolean pending) {
        DccRegistrationCertificateSnapshotDO row;
        if (pending) {
            var rows = snapshots.selectListByVersionId(versionId);
            row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
        } else row = snapshots.selectById(certificate.getCurrentSnapshotId());
        if (row == null || !Objects.equals(row.getTenantId(), certificate.getTenantId())
                || !versionId.equals(row.getVersionId()) || !Objects.equals(row.getId(), snapshotId))
            throw invalidParamException("来源版本或快照已更新，请刷新后再修改");
        return row;
    }

    private Long pendingCompany(Long tenant, DccRegistrationCertificateVersionDO version, Long owner) {
        var companies = jdbc.queryForList("""
                SELECT owner_company_id FROM dcc_registration_certificate_audit
                 WHERE tenant_id=? AND certificate_id=? AND version_id=? AND event_type='MODIFY_CERTIFICATE_ATTRIBUTES'
                   AND result='SUCCESS' AND JSON_UNQUOTE(JSON_EXTRACT(detail_json,'$.mode'))='DIRECT'
                 ORDER BY id DESC LIMIT 1
                """, Long.class, tenant, version.getCertificateId(), version.getId());
        return companies.isEmpty() ? owner : companies.get(0);
    }

    private Map<String, Object> correctionFields(DccRegistrationCertificateFacts current, Input input,
                                                  DccRegistrationCertificateVersionDO version) {
        var fields = new LinkedHashMap<String, Object>();
        if (input.factsChanges() != null) fields.putAll(input.factsChanges());
        fields.remove("productCompanyId");
        fields.remove("productCompanyName");
        if (fields.containsKey("catalogDetailIds") || fields.containsKey("certificateStatus")
                && !Objects.equals(fields.get("certificateStatus"), current.getCertificateStatus()))
            throw invalidParamException("目录关联、证件生效和撤销不能通过直接修改办理");
        Set<String> editable = new HashSet<>(List.of("classification", "certificateHolder", "registrationLink",
                "tradeName", "remark", "changeDescription", "otherContentDescription", "approvalDate"));
        switch (current.getCertificateType()) {
            case "DOMESTIC" -> editable.addAll(Set.of("certificateStatus", "certificateNo", "firstObtainedDate",
                    "effectiveDate", "expiryDate"));
            case "CE" -> editable.addAll(Set.of("certificateStatus", "firstObtainedDate", "effectiveDate", "expiryDate",
                    "productNameEn", "notifiedBodyCode", "ceCertificates", "modelSpecifications"));
            case "FDA" -> editable.addAll(Set.of("productNameEn", "productCode", "submissionType", "kpNumber",
                    "customerTradeName", "customerName", "customerHeld", "regulationCode", "listingNumber", "listingDate",
                    "approvalLetterStatus", "approvalLetterRevocationDate", "factoryRegistrationStatus"));
            default -> throw invalidParamException("请选择有效的注册证类型");
        }
        if (!editable.containsAll(fields.keySet())) throw invalidParamException("提交的修改字段不适用于当前注册证类型");
        boolean domestic = "DOMESTIC".equals(current.getCertificateType()) && !current.isFiling();
        boolean dateChange = fields.keySet().stream().anyMatch(Set.of("approvalDate","effectiveDate","expiryDate")::contains);
        if (domestic && dateChange) {
            var merged = new LinkedHashMap<String, Object>(JsonUtils.parseObject(current.toJson(), Map.class));
            merged.putAll(fields);
            var proposed = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(merged));
            if (proposed.getApprovalDate() == null || proposed.getApprovalDate().isAfter(clock.businessDate()))
                throw invalidParamException("请填写本次获批日期，不能晚于当前日期");
            LocalDate expiry;
            if ("INITIAL_CERTIFICATE".equals(version.getVersionType())) {
                if (!DccRegistrationCertificateClassification.isDomesticRegistration(current.getCertificateType(), current.getClassification())
                        || Objects.equals(current.getEffectiveDate(), proposed.getEffectiveDate())) {
                    fields.remove("expiryDate");
                    return attributes.normalizeFactsChanges(current, fields, true);
                }
                expiry = DccRegistrationCertificateFacts.initialExpiry(proposed.getEffectiveDate());
            } else {
                var base = version.getBaseSnapshotId() == null ? null : snapshots.selectById(version.getBaseSnapshotId());
                if (base == null || !Objects.equals(base.getTenantId(), version.getTenantId()))
                    throw invalidParamException("缺少原证快照，无法计算延续有效期");
                var previous = versions.selectById(base.getVersionId());
                var previousFacts = DccRegistrationCertificateFacts.parse(base.getFactsJson());
                if (previous == null || !Objects.equals(previous.getCertificateId(), version.getCertificateId())
                        || !Objects.equals(previous.getTenantId(), version.getTenantId()) || previousFacts.getExpiryDate() == null)
                    throw invalidParamException("缺少同一证件的原有效期，无法修正延续日期");
                expiry = previousFacts.getExpiryDate().plusYears(5);
            }
            fields.put("expiryDate", expiry.toString());
        }
        if ("CE".equals(current.getCertificateType()) && fields.containsKey("approvalDate"))
            fields.put("effectiveDate", fields.get("approvalDate"));
        return attributes.normalizeFactsChanges(current, fields, true);
    }

    private void normalizeComputedValues(DccRegistrationCertificateFacts target, Map<String, Object> facts) {
        if (target.isFda()) {
            target.hiddenFdaFields().forEach(facts::remove);
            if (!target.is510k()) facts.remove("fdaFileReferences");
        } else if (!target.isFiling()) {
            facts.put("certificateStatus", target.statusOn(clock.businessDate()));
            if ("CE".equals(target.getCertificateType()) && target.getCeCertificates() != null && !target.getCeCertificates().isEmpty()) {
                target.setCertificateNo(target.getCeCertificates().get(target.getCeCertificates().size() - 1).getCertificateNo());
                facts.put("certificateNo", target.getCertificateNo());
            }
        }
    }

    private DccRegistrationCertificateSnapshotDO correctedSnapshot(DccRegistrationCertificateSnapshotDO source,
            Long actor, Map<String, Object> changes) {
        var next = new DccRegistrationCertificateSnapshotDO();
        BeanUtils.copyProperties(source, next);
        applySnapshotChanges(next, changes);
        if (!Boolean.TRUE.equals(next.getEntrustedProduction())) next.setEntrustedEnterprisesJson("[]");
        try {
            DccRegistrationCertificateEntrustedNameService.validateJson(Boolean.TRUE.equals(next.getEntrustedProduction()),
                    Boolean.TRUE.equals(next.getSelfProduction()), next.getEntrustedEnterprisesJson());
            if (changes.containsKey("entrustedEnterprisesJson"))
                DccRegistrationCertificateEntrustedNameService.validateEnterpriseIds(jdbc, source.getTenantId(), next.getEntrustedEnterprisesJson());
        } catch (IllegalArgumentException ex) {
            throw invalidParamException("请核实受托企业及生产方式：" + ex.getMessage());
        }
        next.setId(null);
        next.setSourceChangeId(null);
        next.setRevisionNo(source.getRevisionNo() + 1);
        next.setCreateTime(null);
        next.setUpdateTime(null);
        next.setCreator(actor.toString());
        next.setUpdater(actor.toString());
        next.setEffectiveAt(clock.now());
        return next;
    }

    private void saveEntrusted(Long tenant, DccRegistrationCertificateSnapshotDO next) {
        int order = 0;
        for (var company : JsonUtils.parseArray(next.getEntrustedEnterprisesJson(), DccRegistrationCertificateEntrustedEnterprise.class)) {
            var row = DccRegistrationCertificateSnapshotEntrustedDO.builder().snapshotId(next.getId())
                    .enterpriseId(company.enterpriseId()).enterpriseNameSnapshot(company.enterpriseName())
                    .sortOrder(++order).build();
            row.setTenantId(tenant);
            requireOne(entrusted.insert(row));
        }
    }

    private static void requireOne(int affected) {
        if (affected != 1) throw invalidParamException("注册证修改未保存，请刷新核对版本");
    }
}
