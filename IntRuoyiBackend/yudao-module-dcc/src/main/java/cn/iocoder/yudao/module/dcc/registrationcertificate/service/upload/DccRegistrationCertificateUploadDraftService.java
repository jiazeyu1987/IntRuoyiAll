package cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadSubmitReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Incomplete new applications remain private until the existing, fully validated upload transaction succeeds. */
@Service
@RequiredArgsConstructor
public class DccRegistrationCertificateUploadDraftService {
    private final JdbcTemplate jdbc;
    private final DccRegistrationCertificateUploadService uploads;

    public record Form(Long companyId, String productName, Boolean entrustedProduction, Boolean selfProduction,
                       List<String> entrustedEnterpriseNames, Long handlingTaskId, DccRegistrationCertificateFacts facts) {}
    public record Material(Long id, String slot, String name, String type, long size) {}
    public record Summary(String id, int revision, long updatedAt, String certificateType, String classification,
                          String submissionType, String productName, String productNameEn, String number) {}
    public record Draft(String id, int revision, Form form, List<Material> files) {}
    private record Row(String id, int revision, long updatedAt, Form form, String saveKey, Long requestId, String submitKey) {}

    private static final String SELECT = """
            SELECT id, revision, UNIX_TIMESTAMP(update_time) AS updated_seconds, form_json, save_key, submitted_request_id, submit_key
            FROM dcc_registration_certificate_upload_draft WHERE tenant_id=? AND owner_user_id=?
            """;
    private static final Map<String, String> DOMESTIC = Map.of(
            "domesticModelFiles", "DOMESTIC_MODEL_SPECIFICATION", "domesticTechnicalFiles", "DOMESTIC_TECHNICAL_REQUIREMENTS",
            "domesticInstructionFiles", "DOMESTIC_INSTRUCTIONS", "domesticOtherFiles", "DOMESTIC_OTHER_FILE");
    private static final Map<String, String> CE = Map.of(
            "ceProductProofFiles", "CE_PRODUCT_PROOF_LETTER", "ceProductListProofFiles", "CE_PRODUCT_LIST_PROOF",
            "ceDocFiles", "CE_DOC", "ceIfuFiles", "CE_IFU", "ceOtherFiles", "CE_OTHER_FILE");
    private static final Map<String, String> FDA = Map.of(
            "fdaSummaryFiles", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "fdaIndicationsFiles", "FDA_INDICATIONS_FOR_USE",
            "fdaLabelingFiles", "FDA_PRODUCT_DESCRIPTION_LABELING", "fdaOtherFiles", "FDA_PRODUCT_DESCRIPTION_OTHER",
            "fdaListingFiles", "FDA_LISTING_SCREENSHOT");

    @Transactional(readOnly = true)
    public List<Summary> list(Long tenant, Long actor) {
        requireUser(tenant, actor);
        return jdbc.query(SELECT + " AND submitted_request_id IS NULL ORDER BY update_time DESC, id",
                (rs, n) -> row(rs), tenant, actor).stream().map(row -> {
            validateScope(tenant, actor, row.form());
            var facts = row.form().facts();
            String number = facts.isFdaExempt() ? facts.getListingNumber() : facts.isFda() ? facts.getKpNumber() : facts.getCertificateNo();
            if ("CE".equals(facts.getCertificateType()) && facts.getCeCertificates() != null && !facts.getCeCertificates().isEmpty())
                number = facts.getCeCertificates().get(0).getCertificateNo();
            return new Summary(row.id(), row.revision(), row.updatedAt(), facts.getCertificateType(), facts.getClassification(),
                    facts.getSubmissionType(), row.form().productName(), facts.getProductNameEn(), number);
        }).toList();
    }

    @Transactional(readOnly = true)
    public Draft get(Long tenant, Long actor, UUID id) {
        var row = active(tenant, actor, id);
        return new Draft(row.id(), row.revision(), row.form(), materials(tenant, row.id()));
    }

    @Transactional(readOnly = true)
    public SavedFile file(Long tenant, Long actor, UUID id, Long fileId) {
        var row = active(tenant, actor, id);
        return loadFile(tenant, row.id(), fileId);
    }

    private Row active(Long tenant, Long actor, UUID id) {
        var row = owned(tenant, actor, id, false);
        if (row.requestId() != null) throw invalidParamException("该草稿已提交审批");
        validateScope(tenant, actor, row.form());
        return row;
    }

    @Transactional(rollbackFor = Exception.class)
    public Draft save(Long tenant, Long actor, UUID id, int revision, UUID saveKey, String formJson,
                      List<Long> retained, Map<String, List<MultipartFile>> files) {
        requireUser(tenant, actor);
        if (revision < 0 || id == null || saveKey == null || formJson == null || formJson.length() > 65535)
            throw invalidParamException("草稿编号、版本或表单长度无效");
        Form form = JsonUtils.parseObject(formJson, Form.class);
        validateScope(tenant, actor, form);
        var facts = form.facts();
        if (DccRegistrationCertificateClassification.isDomesticRegistration(facts.getCertificateType(), facts.getClassification())) {
            facts.setExpiryDate(facts.getEffectiveDate() == null ? null
                    : DccRegistrationCertificateFacts.initialExpiry(facts.getEffectiveDate()));
        }
        String key = id.toString();
        if (revision == 0) {
            try {
                jdbc.update("""
                        INSERT INTO dcc_registration_certificate_upload_draft
                        (id,tenant_id,owner_user_id,revision,save_key,form_json) VALUES(?,?,?,1,?,?)
                        """, key, tenant, actor, saveKey.toString(), JsonUtils.toJsonString(form));
            } catch (DuplicateKeyException duplicate) {
                var existing = owned(tenant, actor, id, true);
                if (existing.requestId() != null || !existing.saveKey().equals(saveKey.toString()))
                    throw invalidParamException("草稿已保存或已提交，请重新打开我的草稿");
                return get(tenant, actor, id);
            }
        } else {
            var previous = owned(tenant, actor, id, true);
            if (previous.requestId() != null) throw invalidParamException("该草稿已提交审批");
            validateScope(tenant, actor, previous.form());
            if (previous.saveKey().equals(saveKey.toString())) return get(tenant, actor, id);
            if (previous.revision() != revision) throw invalidParamException("草稿已在其他页面更新，请重新打开");
            validateContinuation(previous.form(), form.handlingTaskId(), form.facts(), retained);
            requireOne(jdbc.update("""
                    UPDATE dcc_registration_certificate_upload_draft SET form_json=?,revision=revision+1,save_key=?
                    WHERE tenant_id=? AND owner_user_id=? AND id=? AND revision=? AND submitted_request_id IS NULL
                    """, JsonUtils.toJsonString(form), saveKey.toString(), tenant, actor, key, revision));
        }
        var keep = distinctIds(retained);
        for (var file : materials(tenant, key)) {
            if (keep.remove(file.id())) {
                kind(form.facts(), file.slot());
            } else {
                requireOne(jdbc.update("""
                        DELETE FROM dcc_registration_certificate_upload_draft_file
                        WHERE tenant_id=? AND draft_id=? AND id=?
                        """, tenant, key, file.id()));
            }
        }
        if (!keep.isEmpty()) throw invalidParamException("文件不属于当前草稿");
        for (var entry : files.entrySet()) {
            String slot = entry.getKey();
            String category = kind(form.facts(), slot);
            for (var upload : entry.getValue()) {
                String name = upload.getOriginalFilename();
                String mime = upload.getContentType();
                if (upload.isEmpty() || name == null || name.isBlank() || name.length() > 512 || mime == null
                        || mime.isBlank() || mime.length() > 255) throw invalidParamException("请检查上传文件名、类型和内容");
                byte[] bytes;
                try {
                    bytes = upload.getBytes();
                } catch (IOException e) {
                    throw new UncheckedIOException("暂存文件读取失败，请重试", e);
                }
                if (bytes.length != upload.getSize()) throw invalidParamException("文件尚未上传完整，请重试");
                DccRegistrationCertificateMaterialValidator.validateCategory(category, name);
                DccRegistrationCertificateMaterialValidator.validate(name, bytes);
                requireOne(jdbc.update("""
                        INSERT INTO dcc_registration_certificate_upload_draft_file
                        (tenant_id,draft_id,slot_name,original_name,mime_type,file_size,content) VALUES(?,?,?,?,?,?,?)
                        """, tenant, key, slot, name, mime, bytes.length, bytes));
            }
        }
        return new Draft(key, revision + 1, form, materials(tenant, key));
    }

    /** Lock through the controller's upload + BPM transaction. A retry can only observe its own receipt. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Long prepareSubmission(Long tenant, Long actor, DccRegistrationCertificateUploadSubmitReqVO input, String requestKey) {
        if (input.getSourceRequestId() != null || input.getRetainedFileIds() != null || requestKey == null
                || requestKey.isBlank() || requestKey.length() > 128) throw invalidParamException("新建草稿不能与驳回重提混用");
        var row = owned(tenant, actor, input.getDraftId(), true);
        if (!Objects.equals(row.revision(), input.getDraftRevision())) throw invalidParamException("草稿版本已更新，请重新打开");
        if (row.requestId() != null) {
            if (requestKey.equals(row.submitKey())) return row.requestId();
            throw invalidParamException("该草稿已提交审批，请查看我的上传申请");
        }
        validateScope(tenant, actor, row.form());
        var facts = DccRegistrationCertificateFacts.parse(input.getFactsJson());
        validateContinuation(row.form(), input.getHandlingTaskId(), facts, input.getDraftFileIds());
        var ids = distinctIds(input.getDraftFileIds());
        for (var material : materials(tenant, row.id())) {
            if (!ids.remove(material.id())) continue;
            kind(facts, material.slot());
            input.attachDraftFile(material.slot(), loadFile(tenant, row.id(), material.id()));
        }
        if (!ids.isEmpty()) throw invalidParamException("文件不属于当前草稿");
        return null;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void markSubmitted(Long tenant, Long actor, UUID id, int revision, String requestKey, Long requestId) {
        requireOne(jdbc.update("""
                UPDATE dcc_registration_certificate_upload_draft SET submitted_request_id=?, submit_key=?
                WHERE tenant_id=? AND owner_user_id=? AND id=? AND revision=? AND submitted_request_id IS NULL
                """, requestId, requestKey, tenant, actor, id.toString(), revision));
        // Only private temporary bytes are removed after the real material rows and BPM request exist in this transaction.
        jdbc.update("DELETE FROM dcc_registration_certificate_upload_draft_file WHERE tenant_id=? AND draft_id=?",
                tenant, id.toString());
    }

    private static void validateContinuation(Form previous, Long taskId, DccRegistrationCertificateFacts next, List<Long> ids) {
        if (!Objects.equals(previous.handlingTaskId(), taskId)) throw invalidParamException("草稿不能改变所属办理任务");
        if (ids == null || ids.isEmpty()) return;
        var before = previous.facts();
        if (!Objects.equals(before.getCertificateType(), next.getCertificateType()) || before.isFiling() != next.isFiling()
                || before.isFda() && !Objects.equals(before.getSubmissionType(), next.getSubmissionType()))
            throw invalidParamException("不能跨证件或提交类型沿用草稿附件");
    }

    private void validateScope(Long tenant, Long actor, Form form) {
        if (form == null || form.facts() == null || form.facts().getCertificateType() == null
                || !Set.of("DOMESTIC", "CE", "FDA").contains(form.facts().getCertificateType()))
            throw invalidParamException("请选择草稿证件类型");
        var facts = form.facts();
        if (facts.getProjectProduct() != null || facts.getProjectProducts() != null || facts.getCatalogDetailIds() != null
                || facts.getFdaFileReferences() != null || facts.getDomesticChangeIds() != null)
            throw invalidParamException("新建草稿不能指定历史材料或手工关联产品");
        uploads.validateDraftScope(tenant, actor, form.companyId(),
                facts.getProjectCodeIds() == null ? List.of() : facts.getProjectCodeIds(), form.handlingTaskId());
    }

    static String kind(DccRegistrationCertificateFacts facts, String slot) {
        String category = switch (facts.getCertificateType()) {
            case "DOMESTIC" -> DOMESTIC.get(slot);
            case "CE" -> CE.get(slot);
            case "FDA" -> FDA.get(slot);
            default -> null;
        };
        if ("file".equals(slot)) category = "REGISTRATION_CERTIFICATE";
        if (category == null || facts.isFiling() || facts.isFdaExempt() != "fdaListingFiles".equals(slot)
                || facts.is510k() && "fdaLabelingFiles".equals(slot)
                || !facts.is510k() && "fdaIndicationsFiles".equals(slot))
            throw invalidParamException("当前草稿不允许该材料分类：" + slot);
        return category;
    }

    private Row owned(Long tenant, Long actor, UUID id, boolean lock) {
        requireUser(tenant, actor);
        var rows = jdbc.query(SELECT + " AND id=?" + (lock ? " FOR UPDATE" : ""), (rs, n) -> row(rs), tenant, actor, id.toString());
        if (rows.size() != 1) throw invalidParamException("草稿不存在或无权访问");
        return rows.get(0);
    }

    private static Row row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Row(rs.getString("id"), rs.getInt("revision"), rs.getLong("updated_seconds") * 1000L,
                JsonUtils.parseObject(rs.getString("form_json"), Form.class), rs.getString("save_key"),
                rs.getObject("submitted_request_id", Long.class), rs.getString("submit_key"));
    }

    private List<Material> materials(Long tenant, String id) {
        return jdbc.query("""
                SELECT id,slot_name,original_name,mime_type,file_size FROM dcc_registration_certificate_upload_draft_file
                WHERE tenant_id=? AND draft_id=? ORDER BY id
                """, (rs,n) -> new Material(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getLong(5)), tenant, id);
    }

    private SavedFile loadFile(Long tenant, String id, Long fileId) {
        var rows = jdbc.query("""
                SELECT slot_name,original_name,mime_type,file_size,content FROM dcc_registration_certificate_upload_draft_file
                WHERE tenant_id=? AND draft_id=? AND id=?
                """, (rs,n) -> new SavedFile(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4), rs.getBytes(5)),
                tenant, id, fileId);
        if (rows.size() != 1 || rows.get(0).getSize() != rows.get(0).getBytes().length)
            throw invalidParamException("草稿文件不存在、已损坏或无权访问");
        return rows.get(0);
    }

    private static Set<Long> distinctIds(List<Long> ids) {
        if (ids == null) return new HashSet<>();
        var result = new HashSet<>(ids);
        if (result.size() != ids.size() || result.contains(null)) throw invalidParamException("草稿附件编号重复或无效");
        return result;
    }

    private static void requireUser(Long tenant, Long actor) {
        if (tenant == null || actor == null || tenant <= 0 || actor <= 0) throw invalidParamException("请先登录当前租户");
    }

    private static void requireOne(int affected) {
        if (affected != 1) throw invalidParamException("草稿已变化，请刷新后重试");
    }

    public record SavedFile(String slot, String name, String mime, long size, byte[] content) implements MultipartFile {
        @Override public String getName() { return slot; }
        @Override public String getOriginalFilename() { return name; }
        @Override public String getContentType() { return mime; }
        @Override public boolean isEmpty() { return size == 0; }
        @Override public long getSize() { return size; }
        @Override public byte[] getBytes() { return content; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(content); }
        @Override public void transferTo(File dest) throws IOException { Files.write(dest.toPath(), content); }
    }
}
