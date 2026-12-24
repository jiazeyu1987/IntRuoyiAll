package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** A correction replaces the submitted categories of a single version. File identities never move. */
@Component
public class DccRegistrationCertificateCorrectionMaterials {
    private static final String PRIMARY = "REGISTRATION_CERTIFICATE";
    private static final String LETTER = "FDA_SE_LETTER";
    private static final Map<String, String> DOMESTIC = Map.of(
            "domesticModelFiles", "DOMESTIC_MODEL_SPECIFICATION",
            "domesticTechnicalFiles", "DOMESTIC_TECHNICAL_REQUIREMENTS",
            "domesticInstructionFiles", "DOMESTIC_INSTRUCTIONS",
            "domesticOtherFiles", "DOMESTIC_OTHER_FILE");
    private static final Map<String, String> CE = Map.of(
            "ceProductListProofFiles", "CE_PRODUCT_LIST_PROOF",
            "ceProductProofFiles", "CE_PRODUCT_PROOF_LETTER",
            "ceDocFiles", "CE_DOC", "ceIfuFiles", "CE_IFU", "ceOtherFiles", "CE_OTHER_FILE");
    private static final Map<String, String> FDA = Map.of(
            "fdaListingFiles", "FDA_LISTING_SCREENSHOT",
            "fdaSummaryFiles", "FDA_PRODUCT_DESCRIPTION_SUMMARY",
            "fdaLabelingFiles", "FDA_PRODUCT_DESCRIPTION_LABELING",
            "fdaIndicationsFiles", "FDA_INDICATIONS_FOR_USE", "fdaOtherFiles", "FDA_PRODUCT_DESCRIPTION_OTHER");

    @Resource private FileService fileService;
    @Resource private DccRegistrationCertificateFileMapper files;
    @Resource private JdbcTemplate jdbc;
    @Resource private DccRegistrationCertificateBusinessClock clock;

    record Upload(String name, String mime, String sha256, byte[] bytes) {}
    record FileIdentity(Long id, String name) {}
    record Replacement(String kind, List<FileIdentity> previous, List<FileIdentity> replacement) {}

    static Map<String, List<Upload>> readFiles(Map<String, List<MultipartFile>> input) {
        var result = new TreeMap<String, List<Upload>>();
        for (var entry : input.entrySet()) {
            List<Upload> values = new ArrayList<>();
            for (var file : entry.getValue()) {
                String name = file.getOriginalFilename();
                if (name == null || name.isBlank() || name.length() > 512 || file.isEmpty()
                        || file.getContentType() == null || file.getContentType().isBlank())
                    throw invalidParamException("修正材料缺少文件名、内容或类型");
                try {
                    var bytes = file.getBytes();
                    if (file.getSize() != bytes.length) throw invalidParamException("材料大小与实际内容不一致");
                    DccRegistrationCertificateMaterialValidator.validate(name, bytes);
                    values.add(new Upload(name, file.getContentType(), DigestUtil.sha256Hex(bytes), bytes));
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException("读取修正材料失败", e);
                }
            }
            if (!values.isEmpty()) result.put(entry.getKey(), values);
        }
        return result;
    }

    static String fingerprint(Map<String, List<Upload>> uploads) {
        var contents = new TreeMap<String, List<List<String>>>();
        uploads.forEach((key, values) -> contents.put(key,
                values.stream().map(f -> List.of(f.name(), f.mime(), f.sha256())).toList()));
        return JsonUtils.toJsonString(contents);
    }

    static Map<String, List<Upload>> byKind(DccRegistrationCertificateFacts original,
            DccRegistrationCertificateFacts target, Map<String, List<Upload>> uploads) {
        var allowed = switch (target.getCertificateType()) {
            case "DOMESTIC" -> DOMESTIC;
            case "CE" -> CE;
            case "FDA" -> FDA;
            default -> throw invalidParamException("未知注册证类型");
        };
        if (target.isFiling() && !uploads.isEmpty()) throw invalidParamException("第一类备案不接受新附件");
        var categories = new LinkedHashMap<String, List<Upload>>();
        for (var entry : uploads.entrySet()) {
            String key = entry.getKey();
            String kind = "file".equals(key) || "additionalPrimaryFiles".equals(key) ? PRIMARY : allowed.get(key);
            if (kind == null || (target.isFdaExempt() != "fdaListingFiles".equals(key))
                    || ("fdaLabelingFiles".equals(key) && target.is510k())
                    || ("fdaIndicationsFiles".equals(key) && !target.is510k()))
                throw invalidParamException("当前注册证不支持该附件分类：" + key);
            for (Upload file : entry.getValue()) {
                DccRegistrationCertificateMaterialValidator.validateCategory(kind, file.name());
                categories.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(file);
            }
        }
        if (target.is510k()) {
            for (String kind : List.of(PRIMARY, "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_INDICATIONS_FOR_USE")) {
                var values = categories.getOrDefault(kind, List.of());
                if (values.size() > 1) throw invalidParamException("510(k) 每项正式材料应只有一个可用文件");
                if (values.isEmpty() && (!original.is510k() || !Objects.equals(original.getKpNumber(), target.getKpNumber())))
                    throw invalidParamException("修正 K 号须重新提供 SE Letter、510(k) Summary 和 Indications for Use");
            }
        } else if (target.isFda() && !target.isFdaExempt() && (!Objects.equals(original.getSubmissionType(), target.getSubmissionType())
                || !Objects.equals(original.getKpNumber(), target.getKpNumber()))) {
            if (!categories.containsKey(PRIMARY) || "PMA".equals(target.getSubmissionType())
                    && !categories.keySet().containsAll(Set.of("FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_PRODUCT_DESCRIPTION_LABELING")))
                throw invalidParamException("修正 FDA 提交类型或编号须提供对应的全套必传材料");
        }
        if (target.isFda() && (original.isFdaExempt() != target.isFdaExempt()
                || original.is510k() != target.is510k() || !Objects.equals(original.getKpNumber(), target.getKpNumber()))) {
            // Leaving a submission removes its active attachments, preserving every old business file in the audit.
            categories.putIfAbsent(PRIMARY, List.of());
            for (var kind : FDA.values()) categories.putIfAbsent(kind, List.of());
        }
        return categories;
    }

    List<Replacement> replace(Long tenant, Long actor, Long versionId, DccRegistrationCertificateFacts original,
                              Map<String, Object> facts, Map<String, List<Upload>> categories) {
        if (categories.isEmpty()) return List.of();
        var target = DccRegistrationCertificateFacts.parse(JsonUtils.toJsonString(facts));
        var references = new LinkedHashMap<String, List<Long>>();
        if (target.is510k() && original.is510k() && Objects.equals(original.getKpNumber(), target.getKpNumber())) {
            if (original.getFdaFileReferences() != null) references.putAll(original.getFdaFileReferences());
            else for (var kind : DccRegistrationCertificateFdaMaterials.ORDER) {
                var ids = current(tenant, versionId, LETTER.equals(kind) ? PRIMARY : kind).stream()
                        .map(FileIdentity::id).toList();
                if (!ids.isEmpty()) references.put(kind, ids);
            }
        }
        var results = new ArrayList<Replacement>();
        for (var entry : categories.entrySet()) {
            var kind = entry.getKey();
            var previous = current(tenant, versionId, kind);
            if (!previous.isEmpty()) {
                int affected = jdbc.update("""
                        UPDATE dcc_registration_certificate_file SET status='VOIDED', updater=?,update_time=CURRENT_TIMESTAMP
                         WHERE tenant_id=? AND owner_type='VERSION' AND owner_id=? AND file_kind=? AND status='BOUND' AND deleted=0
                        """, actor.toString(), tenant, versionId, kind);
                if (affected != previous.size()) throw invalidParamException("原附件已被修改，请刷新后重试");
            }
            var replacement = entry.getValue().stream().map(f -> store(tenant, actor, versionId, kind, f)).toList();
            if (!previous.isEmpty() || !replacement.isEmpty()) results.add(new Replacement(kind, previous, replacement));
            String referenceKind = PRIMARY.equals(kind) ? LETTER : kind;
            if (target.is510k() && (DccRegistrationCertificateFdaMaterials.ORDER.contains(referenceKind)
                    || "FDA_PRODUCT_DESCRIPTION_OTHER".equals(referenceKind))) {
                if (replacement.isEmpty()) references.remove(referenceKind);
                else references.put(referenceKind, replacement.stream().map(FileIdentity::id).toList());
            }
        }
        if (target.is510k()) {
            for (String kind : DccRegistrationCertificateFdaMaterials.ORDER)
                if (references.getOrDefault(kind, List.of()).size() != 1)
                    throw invalidParamException("510(k) 材料不完整或存在多个有效文件，请核实后再保存");
            facts.put("fdaFileReferences", references);
        } else if (target.isFda()) facts.remove("fdaFileReferences");
        return List.copyOf(results);
    }

    private List<FileIdentity> current(Long tenant, Long version, String kind) {
        return jdbc.query("""
                SELECT id, original_name FROM dcc_registration_certificate_file
                WHERE tenant_id=? AND owner_type='VERSION' AND owner_id=? AND file_kind=? AND status='BOUND'
                  AND deleted=0 ORDER BY id FOR UPDATE
                """, (rs, i) -> new FileIdentity(rs.getLong(1), rs.getString(2)), tenant, version, kind);
    }

    private FileIdentity store(Long tenant, Long actor, Long versionId, String kind, Upload file) {
        Long infraId = fileService.createFileAndReturnId(file.bytes(), file.name(),
                "dcc/registration-certificate/correction/" + versionId + "/" + UUID.randomUUID(), file.mime());
        if (infraId == null || infraId <= 0) throw invalidParamException("修正材料未能保存");
        var row = DccRegistrationCertificateFileDO.builder().ownerType("VERSION").ownerId(versionId)
                .fileKind(kind).infraFileId(infraId).originalName(file.name()).mimeType(file.mime())
                .fileSize((long) file.bytes().length).sha256(file.sha256()).status("BOUND")
                .boundAt(clock.now()).boundBy(actor).build();
        row.setTenantId(tenant);
        row.setCreator(actor.toString());
        if (files.insert(row) != 1 || row.getId() == null) throw invalidParamException("修正材料未能绑定到选中版本");
        return new FileIdentity(row.getId(), file.name());
    }
}
