package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Historical approval records and shared validation for administrator corrections. */
@Service
public class DccRegistrationCertificateAttributeService {
    public static final String OPERATION = "MODIFY_CERTIFICATE_ATTRIBUTES";
    @Resource private DccRegistrationCertificateMapper certificates;
    @Resource private DccRegistrationCertificateSnapshotMapper snapshots;
    @Resource private DccRegistrationCertificateSnapshotEntrustedMapper entrusted;
    @Resource private DccRegistrationCertificateAccessRequestMapper requests;
    @Resource private DccRegistrationCertificateAuditMapper audits;
    @Resource private DccRegistrationCertificatePrerequisiteValidator validator;
    @Resource private DccRegistrationCertificateAccessPolicyService access;
    @Resource private DccRegistrationCertificateBusinessClock clock;
    @Resource private MdmEnterpriseApi enterprises;
    @Resource private JdbcTemplate jdbc;
    @Resource private DccRegistrationCertificateCatalogSelectionService catalogSelections;

    public record Input(@NotNull @Positive Integer expectedRowVersion, @NotNull @Positive Long ownerCompanyId,
                        @NotNull Boolean ownProduct, List<@Positive Long> projectCodeIds,
                        @Size(max=128) String projectCode, @NotBlank @Size(max=1024) String reason,
                        Long sourceRequestId, Map<String, Object> factsChanges, Map<String, Object> snapshotChanges) {
        public Input(Integer expectedRowVersion, Long ownerCompanyId, Boolean ownProduct, List<Long> projectCodeIds,
                     String projectCode, String reason, Long sourceRequestId, Map<String, Object> factsChanges) {
            this(expectedRowVersion, ownerCompanyId, ownProduct, projectCodeIds, projectCode, reason, sourceRequestId, factsChanges, Map.of());
        }
        public Input(Integer expectedRowVersion, Long ownerCompanyId, Boolean ownProduct, List<Long> projectCodeIds,
                     String projectCode, String reason, Long sourceRequestId) {
            this(expectedRowVersion, ownerCompanyId, ownProduct, projectCodeIds, projectCode, reason, sourceRequestId, Map.of(), Map.of());
        }
    }
    public record Selection(Long ownerCompanyId, String ownerCompanyName, Boolean ownProduct,
                            List<Long> projectCodeIds, String projectCode,
                            List<DccRegistrationCertificateProjectProduct> products, List<String> projectCodes) { }
    public record Submission(String operation, Input input, Selection before, Selection after,
                             String factsJson, String productName, String classification,
                             String certificateNo, String ownerCompanyName, Long snapshotId, String payloadHash,
                             Map<String, Object> snapshotBefore) { }

    static Map<String, Object> snapshotValues(DccRegistrationCertificateSnapshotDO row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("productName", row.getProductName()); values.put("registrantName", row.getRegistrantName());
        values.put("modelSpecification", row.getModelSpecification()); values.put("structureComposition", row.getStructureComposition());
        values.put("intendedUse", row.getIntendedUse()); values.put("technicalRequirements", row.getTechnicalRequirements());
        values.put("residenceAddress", row.getResidenceAddress()); values.put("productionAddress", row.getProductionAddress());
        values.put("entrustedProduction", row.getEntrustedProduction()); values.put("selfProduction", row.getSelfProduction());
        values.put("entrustedEnterprisesJson", row.getEntrustedEnterprisesJson());
        return Collections.unmodifiableMap(values);
    }

    @Transactional(rollbackFor=Exception.class)
    public Long submit(Long tenant, Long actor, Long id, String key, Input input) {
        if(key==null || key.isBlank() || key.length()>80) throw invalidParamException("申请标识无效");
        String hash=cn.hutool.crypto.digest.DigestUtil.sha256Hex(id+":"+JsonUtils.toJsonString(input));
        String requestKey="ATTRIBUTE:"+actor+":"+key;
        // Lock before replay lookup to serialize retries for this certificate.
        var certificate=certificates.selectByIdForUpdate(id);
        if(certificate==null || !Objects.equals(tenant,certificate.getTenantId())) throw invalidParamException("注册证不存在");
        var existing=requests.selectByTenantAndRequestKey(tenant,requestKey);
        if(existing!=null) {
            if(!Objects.equals(existing.getRequesterUserId(),actor) || !Objects.equals(read(existing).payloadHash(),hash))
                throw invalidParamException("申请标识已用于其他内容");
            return existing.getId();
        }
        access.assertCurrentPreviewAllowed(tenant,actor,id);
        requireEditable(tenant,certificate,input.expectedRowVersion());
        if(input.sourceRequestId()!=null) {
            var source=requests.selectById(input.sourceRequestId());
            if(source==null || !Objects.equals(source.getTenantId(),tenant) || !Objects.equals(source.getRequesterUserId(),actor)
                    || !Objects.equals(source.getCertificateId(),id) || !"REJECTED".equals(source.getStatus())
                    || !OPERATION.equals(read(source).operation())) throw invalidParamException("原申请不是可重提的驳回修改申请");
        }
        var snapshot=requireSnapshot(tenant,certificate);
        var facts=DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        if (input.factsChanges() != null && input.factsChanges().containsKey("catalogDetailIds"))
            throw invalidParamException("本表单不支持修改目录关联");
        Map<String, Object> factsChanges = withProductCompany(tenant, facts, input, normalizeFactsChanges(facts, input.factsChanges()));
        var snapshotChanges = new LinkedHashMap<>(normalizeSnapshotChanges(input.snapshotChanges(), facts));
        var previous = snapshotValues(snapshot);
        snapshotChanges.entrySet().removeIf(e -> Objects.equals(previous.get(e.getKey()), e.getValue())
                || (previous.get(e.getKey()) == null && "".equals(e.getValue())));
        Selection before=new Selection(certificate.getOwnerCompanyId(),company(tenant,certificate.getOwnerCompanyId()),facts.getOwnProduct(),
                facts.boundProjectCodeIds(),facts.getProjectCode(),facts.getProjectProducts(),projectCodes(tenant,facts.boundProjectCodeIds()));
        Selection after=resolve(tenant,actor,id,mergeProjects(input, before),before);
        if(Objects.equals(before.ownerCompanyId(),after.ownerCompanyId()) && Objects.equals(before.ownProduct(),after.ownProduct())
                && new HashSet<>(before.projectCodeIds()).equals(new HashSet<>(after.projectCodeIds()))
                && Objects.equals(normalize(before.projectCode()),after.projectCode()) && factsChanges.isEmpty() && snapshotChanges.isEmpty()) throw invalidParamException("请至少修改一项内容");
        var reviewed = new Input(input.expectedRowVersion(), input.ownerCompanyId(), input.ownProduct(),
                after.projectCodeIds(), after.projectCode(), input.reason(), input.sourceRequestId(), factsChanges, snapshotChanges);
        var detail=new Submission(OPERATION,reviewed,before,after,snapshot.getFactsJson(),snapshot.getProductName(),facts.getClassification(),
                facts.isFda()?facts.getKpNumber():facts.getCertificateNo(),before.ownerCompanyName(),snapshot.getId(),hash,snapshotValues(snapshot));
        var request=DccRegistrationCertificateAccessRequestDO.builder().ownerCompanyId(certificate.getOwnerCompanyId())
                .certificateId(id).requesterUserId(actor).requestType("UPLOAD_CERTIFICATE").requestKey(requestKey)
                .purpose(input.reason().trim()).projectCodeId(certificate.getProjectCodeId()).status("SUBMITTED")
                .requestedAt(clock.now()).detailJson(JsonUtils.toJsonString(detail)).build();
        request.setTenantId(tenant);
        requireOne(requests.insert(request));
        return request.getId();
    }

    @Transactional(rollbackFor=Exception.class)
    public void approve(Long tenant,Long actor,Long requestId) {
        var request=requests.selectById(requestId);
        if(request==null || !Objects.equals(tenant,request.getTenantId()) || !"APPROVED".equals(request.getStatus()))
            throw invalidParamException("修改申请尚未批准");
        var detail=read(request);
        if(!OPERATION.equals(detail.operation())) throw invalidParamException("申请类型错误");
        var certificate=certificates.selectByIdForUpdate(request.getCertificateId());
        requireEditable(tenant,certificate,detail.input().expectedRowVersion());
        if(!Objects.equals(certificate.getCurrentSnapshotId(),detail.snapshotId())) throw invalidParamException("注册证已更新，请重新申请");
        var original=requireSnapshot(tenant,certificate);
        var current = DccRegistrationCertificateFacts.parse(original.getFactsJson());
        boolean reassigned = !sameAssignment(detail.before(), detail.input());
        // Historical in-flight applications can predate mandatory project selection.
        var after = detail.input().projectCodeIds() == null || detail.input().projectCodeIds().isEmpty()
                ? detail.after()
                : resolve(tenant, request.getRequesterUserId(), certificate.getId(), detail.input(), detail.before());
        if(!Objects.equals(after.ownerCompanyId(),detail.after().ownerCompanyId()) || !Objects.equals(after.ownProduct(),detail.after().ownProduct()) || !Objects.equals(after.projectCodeIds(),detail.after().projectCodeIds()) || !Objects.equals(after.projectCodes(),detail.after().projectCodes()) || !Objects.equals(after.projectCode(),detail.after().projectCode())) throw invalidParamException("公司或项目代码已变化，请重新申请");
        // Preserve all unrelated and historical fields, including fields unknown to the typed facts DTO.
        Map<String,Object> facts=new LinkedHashMap<>(JsonUtils.parseObject(original.getFactsJson(),Map.class));
        var corrections = withProductCompany(tenant, current, detail.input(), normalizeFactsChanges(current, detail.input().factsChanges()));
        if (corrections.containsKey("catalogDetailIds")) catalogSelections.validateForActor(tenant, request.getRequesterUserId(), corrections.get("catalogDetailIds"), false);
        facts.putAll(corrections);
        if (current.isFda() && Boolean.FALSE.equals(facts.get("customerHeld"))) {
            facts.remove("customerName");
            facts.remove("certificateHolder");
        }
        if (corrections.containsKey("ceCertificates")) {
            var records = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(facts)).getCeCertificates();
            if (records.isEmpty()) facts.remove("certificateNo");
            else facts.put("certificateNo", records.get(records.size() - 1).getCertificateNo());
        }
        if (reassigned) {
            facts.put("ownProduct",after.ownProduct()); facts.put("projectCodeIds",after.projectCodeIds());
            // Preserve original projectProducts/projectProduct and catalogDetailIds snapshots.
            facts.put("projectCode",after.projectCode());
        }
        var target = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(facts));
        target.validate();
        if (!target.isFda() && !target.isFiling())
            facts.put("certificateStatus", target.statusOn(clock.businessDate()));
        for(String field:List.of("ownerCompanyId","projectCodeId","productMasterId")) facts.remove(field);
        var next=new DccRegistrationCertificateSnapshotDO();
        org.springframework.beans.BeanUtils.copyProperties(original,next);
        applySnapshotChanges(next, normalizeSnapshotChanges(detail.input().snapshotChanges(), current));
        next.setId(null); next.setSourceChangeId(null); next.setRevisionNo(original.getRevisionNo()+1);
        next.setCreateTime(null);next.setUpdateTime(null);next.setCreator(actor.toString());next.setUpdater(actor.toString());
        next.setEffectiveAt(clock.now());next.setFactsJson(JsonUtils.toJsonString(facts));
        requireOne(snapshots.insert(next));
        for(var row:entrusted.selectListBySnapshotId(original.getId())) {
            var copy=new DccRegistrationCertificateSnapshotEntrustedDO();
            org.springframework.beans.BeanUtils.copyProperties(row,copy);copy.setId(null);copy.setSnapshotId(next.getId());
            copy.setCreateTime(null);copy.setUpdateTime(null);requireOne(entrusted.insert(copy));
        }
        Long project=certificate.getProjectCodeId(), productMaster=certificate.getProductMasterId();
        if (reassigned) {
            // Assignment changes do not rebuild or remove existing directory bindings.
            project=after.projectCodeIds().isEmpty()?null:after.projectCodeIds().get(0);
        }
        requireOne(jdbc.update("UPDATE dcc_registration_certificate SET owner_company_id=?,project_code_id=?,product_master_id=?,current_snapshot_id=?,row_version=row_version+1,updater=?,update_time=CURRENT_TIMESTAMP WHERE tenant_id=? AND id=? AND row_version=? AND deleted=0",
                after.ownerCompanyId(),project,productMaster,next.getId(),actor.toString(),tenant,certificate.getId(),detail.input().expectedRowVersion()));
        var audit=DccRegistrationCertificateAuditDO.builder().tenantId(tenant).ownerCompanyId(after.ownerCompanyId())
                .certificateId(certificate.getId()).versionId(certificate.getCurrentVersionId()).snapshotId(next.getId())
                .eventKey("ATTRIBUTE_APPROVED:"+requestId).eventType(OPERATION).actorId(actor).result("SUCCESS").resultCode("0")
                .creator(actor.toString()).requestTraceId("ATTRIBUTE:"+requestId).detailJson(request.getDetailJson()).occurredAt(clock.now()).build();
        requireOne(audits.insert(audit));
        // Directory associations remain unchanged for attribute approvals.
    }

    public void requireOwnRequest(Long tenant,Long actor,Long id) {
        var request=requests.selectById(id);
        if(request==null || !Objects.equals(tenant,request.getTenantId()) || !Objects.equals(actor,request.getRequesterUserId())
                || !OPERATION.equals(read(request).operation())) throw invalidParamException("无权操作此修改申请");
    }

    static Input mergeProjects(Input input, Selection before) {
        return new Input(input.expectedRowVersion(), input.ownerCompanyId(), input.ownProduct(),
                input.projectCodeIds()==null?before.projectCodeIds():input.projectCodeIds(),
                input.projectCode()==null?before.projectCode():input.projectCode(), input.reason(),
                input.sourceRequestId(),input.factsChanges(),input.snapshotChanges());
    }

    static boolean sameAssignment(Selection before, Input input) {
        return Objects.equals(before.ownerCompanyId(), input.ownerCompanyId())
                && Objects.equals(before.ownProduct(), input.ownProduct())
                && Objects.equals(normalize(before.projectCode()), normalize(input.projectCode()))
                && new HashSet<>(before.projectCodeIds()).equals(new HashSet<>(input.projectCodeIds() == null ? List.of() : input.projectCodeIds()));
    }

    Selection resolve(Long tenant,Long actor,Long id,Input input,Selection before) {
        return resolve(tenant, actor, id, input, before, false);
    }

    Selection resolve(Long tenant, Long actor, Long id, Input input, Selection before, boolean allowUnassigned) {
        String companyName=company(tenant,input.ownerCompanyId());
        List<Long> ids=input.projectCodeIds()==null?List.of():input.projectCodeIds();
        String code=normalize(input.projectCode());
        validator.validateCompanyScope(actor, input.ownerCompanyId());
        if(ids.isEmpty() && !allowUnassigned) throw invalidParamException("请选择系统项目代码");
        if(ids.size()>100 || ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size()!=ids.size())
            throw invalidParamException("请选择1至100个不重复的系统项目代码");
        if(Boolean.TRUE.equals(input.ownProduct()) && code!=null && !Objects.equals(normalize(before.projectCode()),code)) throw invalidParamException("瑛泰产品不填写实际项目代码");
        for(Long project:ids) {
            validator.validateSelectedProjectCode(tenant, actor, project);
            if(!before.projectCodeIds().contains(project) && jdbc.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_product WHERE tenant_id=? AND project_code_id=? AND certificate_id<>?",Long.class,tenant,project,id)>0)
                throw invalidParamException("所选项目已被其他注册证占用");
        }
        // Existing product associations are immutable in this form; no matching by project.

        return new Selection(input.ownerCompanyId(),companyName,input.ownProduct(),List.copyOf(ids),code,before.products(),projectCodes(tenant,ids));
    }
    List<String> projectCodes(Long tenant,List<Long> ids) {
        List<String> codes=new ArrayList<>();
        for(Long id:ids) {
            var rows=jdbc.queryForList("SELECT project_code FROM dcc_project_code WHERE tenant_id=? AND id=? AND deleted=0",String.class,tenant,id);
            // Explicitly identify a missing historical association; correction must remain possible.
            codes.add(rows.isEmpty()?"项目已删除（ID："+id+"）":rows.get(0));
        }
        return codes;
    }

    private Map<String, Object> normalizeFactsChanges(DccRegistrationCertificateFacts current, Map<String, Object> changes) {
        return normalizeFactsChanges(current, changes, false);
    }

    Map<String, Object> normalizeFactsChanges(DccRegistrationCertificateFacts current, Map<String, Object> changes,
                                               boolean administratorCorrection) {
        if (changes == null || changes.isEmpty()) {
            current.validateCustomerHolder();
            return Map.of();
        }
        if (!administratorCorrection && current.isFda() && changes.containsKey("submissionType")
                && !Objects.equals(current.getSubmissionType(), changes.get("submissionType")))
            throw invalidParamException("FDA注册提交类型变更须通过原注册证的变更流程提交");
        if (!administratorCorrection && "FDA".equals(current.getCertificateType()) && changes.containsKey("kpNumber"))
            throw invalidParamException("FDA K/P号变更须通过原注册证的变更流程提交");
        if ("CE".equals(current.getCertificateType()) && changes.containsKey("productCode"))
            throw invalidParamException("CE注册证不支持产品代码字段");
        Map<String, Object> source = new LinkedHashMap<>(JsonUtils.parseObject(current.toJson(), Map.class));
        Set<String> editable = new LinkedHashSet<>(List.of("certificateStatus", "registrationLink", "certificateHolder",
                "productNameEn", "productCode", "tradeName", "notifiedBodyCode", "ceCertificates", "modelSpecifications",
                "submissionType", "kpNumber", "regulationCode", "approvalDate", "listingNumber", "listingDate",
                "customerHeld", "customerName", "approvalLetterStatus", "factoryRegistrationStatus", "changeDescription", "otherContentDescription",
                "certificateNo", "classification", "remark", "firstObtainedDate", "effectiveDate", "expiryDate", "catalogDetailIds"));
        if (current.isFda()) editable.addAll(Set.of("customerTradeName", "approvalLetterRevocationDate"));
        if (!"CE".equals(current.getCertificateType())) editable.removeAll(Set.of("ceCertificates", "modelSpecifications"));
        if (current.isFiling()) editable = Set.of("certificateNo", "approvalDate", "catalogDetailIds");
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (var entry : changes.entrySet()) {
            String field = entry.getKey();
            if ("productCompanyId".equals(field) || "productCompanyName".equals(field)) continue;
            if (!editable.contains(field)) throw invalidParamException("修改字段不支持：" + field);
            Object updated = entry.getValue();
            if (("ceCertificates".equals(field) || "modelSpecifications".equals(field)) && !(updated instanceof List<?>))
                throw invalidParamException("CE证书记录和型号规格须按列表填写");
            if (current.isFiling() && updated instanceof String text) updated = text.trim();
            if ("catalogDetailIds".equals(field)) {
                if (!(updated instanceof List<?> list)) throw invalidParamException("关联产品必须为明细列表");
                try { updated = list.stream().map(v -> Long.valueOf(String.valueOf(v))).distinct().sorted().toList(); }
                catch (NumberFormatException ex) { throw invalidParamException("关联产品明细ID无效"); }
                var originalIds = current.getCatalogDetailIds();
                if (originalIds != null && new HashSet<>(originalIds).equals(new HashSet<>((List<?>) updated))) continue;
            }
            if (Objects.deepEquals(source.get(field), updated)) continue;
            if ("classification".equals(field)) {
                if (DccRegistrationCertificateClassification.isFiling(current.getCertificateType(), String.valueOf(updated)))
                    throw invalidParamException("已批准的注册证不能修改为备案凭证");
                DccRegistrationCertificateClassification.requireStandard(current.getCertificateType(),
                        entry.getValue() instanceof String value ? value : null);
            }
            source.put(field, updated);
            normalized.put(field, updated);
        }
        var target = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(source));
        target.validate();
        target.validateCeFields(current);
        if (normalized.containsKey("modelSpecifications")) {
            if (Objects.equals(current.getModelSpecifications(), target.getModelSpecifications())) normalized.remove("modelSpecifications");
            else normalized.put("modelSpecifications", target.getModelSpecifications());
        }
        if (normalized.containsKey("ceCertificates")) normalized.put("ceCertificates", target.getCeCertificates());
        if (target.isFda()) {
            for (String field : target.hiddenFdaFields()) {
                if (source.get(field) != null || normalized.containsKey(field)) normalized.put(field, null);
            }
            if (normalized.containsKey("customerName")) normalized.put("customerName", target.getCustomerName());
            if (normalized.containsKey("customerTradeName")) normalized.put("customerTradeName", target.getCustomerTradeName());
            if (normalized.containsKey("certificateHolder")) normalized.put("certificateHolder", target.getCertificateHolder());
        }
        if (target.isFiling() && target.getApprovalDate().isAfter(clock.businessDate()))
            throw invalidParamException("批准日期不能晚于当前日期");
        return Collections.unmodifiableMap(normalized);
    }

    static Map<String, Object> normalizeSnapshotChanges(Map<String, Object> changes, DccRegistrationCertificateFacts facts) {
        boolean filing = facts.isFiling();
        String nameLabel = "DOMESTIC".equals(facts.getCertificateType()) ? "产品中文名称" : "产品名称备注";
        if (changes == null || changes.isEmpty()) return Map.of();
        Set<String> editable = Set.of("productName", "registrantName", "modelSpecification", "structureComposition",
                "intendedUse", "technicalRequirements", "residenceAddress", "productionAddress", "entrustedProduction",
                "selfProduction", "entrustedEnterprisesJson");
        Map<String, Object> result = new LinkedHashMap<>();
        if (filing && !Set.of("productName", "entrustedProduction", "selfProduction", "entrustedEnterprisesJson").containsAll(changes.keySet()))
            throw invalidParamException("备案凭证只可修正产品名称、备案编号、批准日期、生产方式和归属信息");
        changes.forEach((field, value) -> {
            if (!editable.contains(field)) throw invalidParamException("修改字段不支持：" + field);
            if (Set.of("entrustedProduction", "selfProduction").contains(field)) {
                if (!(value instanceof Boolean)) throw invalidParamException("生产关系字段必须选择是或否");
                result.put(field, value);
            } else {
                String text = value == null ? "" : String.valueOf(value);
                if ("productName".equals(field) && text.trim().length() > 255) throw invalidParamException(nameLabel + "长度不能超过255个字符");
                if (text.length() > 4096) throw invalidParamException("修改内容过长：" + field);
                result.put(field, text.trim());
            }
        });
        if ("DOMESTIC".equals(facts.getCertificateType()) && result.containsKey("productName") && String.valueOf(result.get("productName")).isBlank()) throw invalidParamException(nameLabel + "不能为空");
        return Collections.unmodifiableMap(result);
    }
    static void applySnapshotChanges(DccRegistrationCertificateSnapshotDO snapshot, Map<String, Object> values) {
        values.forEach((field, value) -> {
            switch (field) {
                case "productName" -> snapshot.setProductName(String.valueOf(value));
                case "registrantName" -> snapshot.setRegistrantName(String.valueOf(value));
                case "modelSpecification" -> snapshot.setModelSpecification(String.valueOf(value));
                case "structureComposition" -> snapshot.setStructureComposition(String.valueOf(value));
                case "intendedUse" -> snapshot.setIntendedUse(String.valueOf(value));
                case "technicalRequirements" -> snapshot.setTechnicalRequirements(String.valueOf(value));
                case "residenceAddress" -> snapshot.setResidenceAddress(String.valueOf(value));
                case "productionAddress" -> snapshot.setProductionAddress(String.valueOf(value));
                case "entrustedProduction" -> snapshot.setEntrustedProduction((Boolean) value);
                case "selfProduction" -> snapshot.setSelfProduction((Boolean) value);
                case "entrustedEnterprisesJson" -> snapshot.setEntrustedEnterprisesJson(String.valueOf(value));
                default -> throw invalidParamException("修改字段不支持：" + field);
            }
        });
    }

    Map<String, Object> withProductCompany(Long tenant, DccRegistrationCertificateFacts current, Input input,
                                           Map<String, Object> changes) {
        var edits = input.factsChanges();
        boolean specified = edits != null && edits.containsKey("productCompanyId");
        if (!specified && Objects.equals(current.getOwnProduct(), input.ownProduct())) return changes;
        Long id = null;
        String name = null;
        if (Boolean.TRUE.equals(input.ownProduct())) {
            if (!specified || edits.get("productCompanyId") == null) throw invalidParamException("请选择产品归属公司");
            try {
                id = Long.valueOf(edits.get("productCompanyId").toString());
            } catch (NumberFormatException ex) {
                throw invalidParamException("产品归属公司编号无效");
            }
            name = company(tenant, id);
            if (edits.get("productCompanyName") != null && !name.equals(edits.get("productCompanyName")))
                throw invalidParamException("产品归属公司已变化，请重新选择");
        }
        if (Objects.equals(id, current.getProductCompanyId()) && Objects.equals(name, current.getProductCompanyName()))
            return changes;
        var result = new LinkedHashMap<>(changes);
        result.put("productCompanyId", id);
        result.put("productCompanyName", name);
        return result;
    }

    String company(Long tenant,Long id) {
        var rows=enterprises.getEnabledEnterprises(List.of(id),Set.of("OWNED_COMPANY"));
        if(rows==null || rows.size()!=1 || !Objects.equals(tenant,rows.get(0).getTenantId()) || !Objects.equals(id,rows.get(0).getId())
                || !"OWNED_COMPANY".equals(rows.get(0).getType())) throw invalidParamException("请选择当前租户内有效的自有公司");
        return rows.get(0).getName();
    }
    private void requireEditable(Long tenant,DccRegistrationCertificateDO certificate,Integer version) {
        if(certificate==null || !Objects.equals(tenant,certificate.getTenantId()) || !"ACTIVE".equals(certificate.getStatus())
                || certificate.getCurrentSnapshotId()==null || certificate.getCurrentVersionId()==null) throw invalidParamException("仅可修改现行注册证");
        if(!Objects.equals(version,certificate.getRowVersion())) throw invalidParamException("注册证已更新，请刷新后重新申请");
        if(certificate.getPendingVersionId()!=null || certificates.countPendingChanges(tenant,certificate.getId())>0
                || certificates.countPendingUploads(tenant,certificate.getId())>0) throw invalidParamException("注册证有待审批或待生效事项，不能修改");
    }
    private DccRegistrationCertificateSnapshotDO requireSnapshot(Long tenant,DccRegistrationCertificateDO certificate) {
        var row=snapshots.selectById(certificate.getCurrentSnapshotId());
        if(row==null || !Objects.equals(row.getTenantId(),tenant) || !Objects.equals(row.getVersionId(),certificate.getCurrentVersionId())) throw invalidParamException("现行快照不一致");
        return row;
    }
    private Submission read(DccRegistrationCertificateAccessRequestDO request) { return JsonUtils.parseObject(request.getDetailJson(),Submission.class); }
    private static String normalize(String value) { return value==null || value.isBlank()?null:value.trim(); }
    private static void requireOne(int count) { if(count!=1) throw invalidParamException("保存注册证修改失败"); }
}
