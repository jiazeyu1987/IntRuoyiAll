package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@lombok.RequiredArgsConstructor
public class DccRegistrationCertificateArchiveService {
    private final JdbcTemplate jdbc;
    private final DccRegistrationCertificateEvidenceService evidence;
    private final DccRegistrationCertificateAccessPolicyService policy;
    private final DccRegistrationCertificateBusinessClock clock;

    public record Version(Long id, String versionType, String status, Long baseSnapshotId, Boolean categoryChanged,
                          LocalDate approvalDate, LocalDate effectiveDate, LocalDate expiryDate,
                          LocalDateTime formalizedAt) {}
    public record Change(Long id, Long sourceSnapshotId, Long resultingSnapshotId, Long requestId,
                         LocalDate approvalDate, LocalDateTime appliedAt, String status,
                         String sourceKpNumber, String targetKpNumber, Map<String, List<Long>> references,
                         boolean historicalSupplement, String otherDescription, boolean instructionsOnly, Long sourceVersionId) {}
    public record Renewal(Long sourceVersionId, Long sourceSnapshotId, Long targetSnapshotId,
                          LocalDateTime submittedAt, Boolean voidOriginalCertificate, List<Long> voidChangeIds,
                          String sourceStatus, Long activatedSnapshotId, LocalDateTime activatedAt) {}
    public record DomesticDecision(Long changeId, Long sourceVersionId, LocalDate approvalDate,
                                   String status, boolean replayed) {}
    public record Archive(Version version, Long snapshotId, List<Long> relatedVersionIds,
                          List<Map<String, Object>> snapshots, List<Map<String, Object>> files,
                          List<Map<String, Object>> applications, List<Change> changes, List<Change> unapprovedChanges,
                          List<Map<String, Object>> changeItems, List<Map<String, Object>> modifications,
                          Renewal renewal, List<DomesticDecision> domesticDecisions,
                          List<DccRegistrationCertificateFdaMaterials.Selection> fdaSelections) {}

    /** Each related version must be opened through its own authorized, audited detail request. */
    @Transactional(readOnly = true)
    public Archive load(Long tenantId, Long userId, DccRegistrationCertificateDetail detail) {
        var certificateId = detail.getCertificateId();
        var versionId = detail.getVersionId();
        var versions = jdbc.query("""
                SELECT v.id,v.version_type,v.status,v.base_snapshot_id,v.category_changed,v.approval_date,
                       v.effective_date,v.expiry_date,v.formalized_at
                  FROM dcc_registration_certificate_version v
                  JOIN dcc_registration_certificate c ON c.tenant_id=v.tenant_id AND c.id=v.certificate_id AND c.deleted=0
                 WHERE v.tenant_id=? AND v.certificate_id=? AND v.deleted=0
                   AND ((v.status='CURRENT' AND v.id=c.current_version_id)
                     OR (v.status='PENDING_EFFECTIVE' AND v.id=c.pending_version_id) OR v.status='OLD')
                 ORDER BY v.version_no DESC
                """, (rs, n) -> new Version(rs.getLong("id"), rs.getString("version_type"), rs.getString("status"),
                rs.getObject("base_snapshot_id", Long.class), rs.getObject("category_changed", Boolean.class),
                rs.getObject("approval_date", LocalDate.class), rs.getObject("effective_date", LocalDate.class),
                rs.getObject("expiry_date", LocalDate.class), rs.getObject("formalized_at", LocalDateTime.class)),
                tenantId, certificateId);
        var version = versions.stream().filter(v -> v.id().equals(versionId) && v.status().equals(detail.getStatus()))
                .findFirst().orElseThrow(() -> invalidParamException("注册证版本已变动，请刷新详情"));
        boolean oldVisible = versions.stream().anyMatch(v -> "OLD".equals(v.status()))
                && policy.hasOldViewAccess(tenantId, userId, certificateId, clock.now());
        var relatedIds = versions.stream().filter(v -> !versionId.equals(v.id()))
                .filter(v -> !"OLD".equals(v.status()) || oldVisible).map(Version::id).toList();
        var snapshots = evidence.snapshots(tenantId, versionId);
        if (snapshots.isEmpty() || !detail.getSnapshotId().equals(number(snapshots.get(0), "id"))) {
            throw invalidParamException("注册证快照已变动，请刷新详情");
        }
        var entrusted = jdbc.queryForList("""
                SELECT e.snapshot_id AS snapshotId,e.enterprise_name_snapshot AS name
                FROM dcc_registration_certificate_snapshot_entrusted e
                JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=e.tenant_id AND s.id=e.snapshot_id
                WHERE e.tenant_id=? AND s.version_id=? AND e.deleted=0 AND s.deleted=0 ORDER BY e.sort_order,e.id
                """, tenantId, versionId);
        for (var snapshot : snapshots) {
            snapshot.put("enterpriseNames", entrusted.stream()
                    .filter(e -> number(e, "snapshotId").equals(number(snapshot, "id"))).map(e -> e.get("name")).toList());
        }
        var files = evidence.files(tenantId, certificateId, versionId);
        // Pending and rejected changes have no resulting snapshot. Keep them out of all file selections.
        var grouped = changes(tenantId, certificateId, versionId).stream().collect(
                java.util.stream.Collectors.partitioningBy(c -> "APPLIED".equals(c.status()) || "VOIDED".equals(c.status())));
        var changes = grouped.get(true);
        var items = jdbc.queryForList("""
                SELECT i.change_id AS changeId,i.item_type AS itemType,i.before_value_json AS beforeValueJson,
                       i.after_value_json AS afterValueJson
                  FROM dcc_registration_certificate_change_item i
                  JOIN dcc_registration_certificate_change ch ON ch.tenant_id=i.tenant_id AND ch.id=i.change_id
                 LEFT JOIN dcc_registration_certificate_snapshot result_snapshot
                    ON result_snapshot.tenant_id=ch.tenant_id AND result_snapshot.id=ch.resulting_snapshot_id AND result_snapshot.deleted=0
                 WHERE ch.tenant_id=? AND ch.certificate_id=? AND ch.deleted=0
                   AND CASE WHEN ch.resulting_snapshot_id IS NULL THEN ch.source_version_id ELSE result_snapshot.version_id END=?
                   AND ch.status IN ('APPLIED','VOIDED','PENDING_APPROVAL','REJECTED','WITHDRAWN') ORDER BY i.change_id,i.sort_order,i.id
                """, tenantId, certificateId, versionId);
        var modifications = jdbc.queryForList("""
                SELECT a.snapshot_id AS snapshotId,a.event_type AS eventType,a.occurred_at AS occurredAt,
                       a.detail_json AS detailJson,r.id AS requestId
                  FROM dcc_registration_certificate_audit a
                  LEFT JOIN dcc_registration_certificate_access_request r ON r.tenant_id=a.tenant_id
                    AND r.certificate_id=a.certificate_id AND r.deleted=0 AND r.request_type='UPLOAD_CERTIFICATE'
                    AND a.event_key=CONCAT('ATTRIBUTE_APPROVED:',r.id)
                 WHERE a.tenant_id=? AND a.certificate_id=? AND a.version_id=? AND a.result='SUCCESS'
                   AND a.event_type IN ('MODIFY_CERTIFICATE_ATTRIBUTES','PRODUCT_BINDING_ADD') ORDER BY a.id
                """, tenantId, certificateId, versionId);
        var renewal = renewal(tenantId, certificateId, versionId);
        if ("CURRENT".equals(version.status()) && renewal != null && renewal.activatedSnapshotId() != null) {
            var localIds = files.stream().map(f -> number(f, "id")).collect(java.util.stream.Collectors.toSet());
            for (var retained : DccRegistrationCertificateRetainedApproval.files(jdbc, tenantId, certificateId, versionId)) {
                if (!localIds.contains(number(retained, "id"))) files.add(retained);
            }
        }
        return new Archive(version, detail.getSnapshotId(), relatedIds, snapshots, files,
                evidence.applications(tenantId, certificateId, versionId), changes, grouped.get(false), items, modifications,
                renewal, decisions(tenantId, certificateId, versionId, renewal, snapshots),
                selections(versionId, snapshots, files, changes));
    }

    // Keep all disposition records, including voided changes. Only retained originals appear in files.
    private List<DomesticDecision> decisions(Long tenantId, Long certificateId, Long versionId,
                                            Renewal renewal, List<Map<String, Object>> snapshots) {
        if (renewal == null) return List.of();
        var ids = new java.util.LinkedHashSet<Long>();
        if (renewal.voidChangeIds() != null) ids.addAll(renewal.voidChangeIds());
        for (var row : snapshots) {
            if (renewal.activatedSnapshotId() == null) break;
            var facts = DccRegistrationCertificateFacts.parse((String) row.get("factsJson"));
            if (!"DOMESTIC".equals(facts.getCertificateType())) return List.of();
            if (facts.getDomesticChangeIds() != null) ids.addAll(facts.getDomesticChangeIds());
        }
        if (ids.isEmpty()) return List.of();
        var args = new java.util.ArrayList<Object>(List.of(versionId, tenantId, certificateId));
        args.addAll(ids);
        return jdbc.query("""
                SELECT c.id,c.source_version_id,c.approval_date,c.status,
                       EXISTS(SELECT 1 FROM dcc_registration_certificate_activation_replay p
                        JOIN dcc_registration_certificate_lifecycle_event e ON e.tenant_id=p.tenant_id
                          AND e.id=p.activation_event_id AND e.certificate_id=p.certificate_id
                        JOIN dcc_registration_certificate_lifecycle_event u ON u.tenant_id=e.tenant_id
                          AND u.certificate_id=e.certificate_id AND u.target_version_id=e.target_version_id
                          AND u.event_type='RENEWAL_UPLOADED'
                          AND p.source_sequence > u.event_sequence AND p.source_sequence < e.event_sequence
                        WHERE p.tenant_id=c.tenant_id AND p.certificate_id=c.certificate_id
                          AND e.target_version_id=? AND e.event_type='ACTIVATION_APPLIED'
                          AND p.source_event_id=c.event_id AND p.replay_result='APPLIED') AS replayed
                  FROM dcc_registration_certificate_change c
                 WHERE c.tenant_id=? AND c.certificate_id=? AND c.deleted=0 AND c.status IN ('APPLIED','VOIDED')
                   AND c.id IN (%s) ORDER BY c.approval_date,c.id
                """.formatted(String.join(",", java.util.Collections.nCopies(ids.size(), "?"))),
                (rs, n) -> new DomesticDecision(rs.getLong("id"), rs.getLong("source_version_id"),
                        rs.getObject("approval_date", LocalDate.class), rs.getString("status"), rs.getBoolean("replayed")),
                args.toArray());
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record ChangeDetails(String sourceKpNumber, String targetKpNumber, Map<String, List<Long>> fdaFileReferences,
                                 Boolean historicalApprovalDateSupplement, String otherDescription, Boolean instructionsOnly) {}

    private List<Change> changes(Long tenantId, Long certificateId, Long versionId) {
        return jdbc.query("""
                SELECT ch.id,ch.source_version_id,ch.source_snapshot_id,ch.resulting_snapshot_id,ch.approval_request_id,ch.approval_date,
                       ch.applied_at,ch.status,r.detail_json
                FROM dcc_registration_certificate_change ch
                LEFT JOIN dcc_registration_certificate_access_request r ON r.id=ch.approval_request_id
                  AND r.tenant_id=ch.tenant_id AND r.certificate_id=ch.certificate_id AND r.deleted=0
                  AND r.request_type='UPLOAD_CERTIFICATE' AND r.status='APPROVED'
                LEFT JOIN dcc_registration_certificate_snapshot result_snapshot
                    ON result_snapshot.tenant_id=ch.tenant_id AND result_snapshot.id=ch.resulting_snapshot_id AND result_snapshot.deleted=0
                 WHERE ch.tenant_id=? AND ch.certificate_id=? AND ch.deleted=0
                   AND CASE WHEN ch.resulting_snapshot_id IS NULL THEN ch.source_version_id ELSE result_snapshot.version_id END=?
                  AND ch.status IN ('APPLIED','VOIDED','PENDING_APPROVAL','REJECTED','WITHDRAWN') ORDER BY ch.applied_at,ch.id
                """, (rs, n) -> {
            var data = rs.getString("detail_json");
            var details = data == null ? null : JsonUtils.parseObject(data, ChangeDetails.class);
            return new Change(rs.getLong("id"), rs.getObject("source_snapshot_id", Long.class),
                    rs.getObject("resulting_snapshot_id", Long.class), rs.getObject("approval_request_id", Long.class),
                    rs.getObject("approval_date", LocalDate.class), rs.getObject("applied_at", LocalDateTime.class),
                    rs.getString("status"), details == null ? null : details.sourceKpNumber(),
                    details == null ? null : details.targetKpNumber(), details == null ? null : details.fdaFileReferences(),
                    details != null && Boolean.TRUE.equals(details.historicalApprovalDateSupplement()),
                    details == null ? null : details.otherDescription(),
                    details != null && Boolean.TRUE.equals(details.instructionsOnly()), rs.getLong("source_version_id"));
        }, tenantId, certificateId, versionId);
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record VoidSelection(Boolean voidOriginalCertificate, List<Long> voidChangeIds) {}

    private Renewal renewal(Long tenantId, Long certificateId, Long versionId) {
        var rows = jdbc.query("""
                SELECT e.source_version_id,e.source_snapshot_id,e.target_snapshot_id,e.occurred_at,e.detail_json,
                       v.status AS source_status,a.target_snapshot_id AS activated_snapshot_id,a.occurred_at AS activated_at,
                       a.detail_json AS activated_detail
                  FROM dcc_registration_certificate_lifecycle_event e
                  JOIN dcc_registration_certificate_version v ON e.source_version_id=v.id AND e.tenant_id=v.tenant_id
                       AND e.certificate_id=v.certificate_id AND v.deleted=0
                  LEFT JOIN dcc_registration_certificate_lifecycle_event a ON a.tenant_id=e.tenant_id
                       AND a.certificate_id=e.certificate_id AND a.source_version_id=e.source_version_id
                       AND a.target_version_id=e.target_version_id AND a.event_type='ACTIVATION_APPLIED'
                 WHERE e.tenant_id=? AND e.certificate_id=? AND e.target_version_id=? AND e.event_type='RENEWAL_UPLOADED'
                """, (rs, n) -> {
            var choice = JsonUtils.parseObject(rs.getString("detail_json"), VoidSelection.class);
            // Old completed renewals retain their submitted selection. New activations record the date-based result.
            if (rs.getString("activated_detail") != null) {
                var applied = JsonUtils.parseObject(rs.getString("activated_detail"), VoidSelection.class);
                if (applied.voidChangeIds() != null) choice = applied;
            }
            return new Renewal(rs.getLong("source_version_id"), rs.getObject("source_snapshot_id", Long.class),
                    rs.getObject("target_snapshot_id", Long.class), rs.getObject("occurred_at", LocalDateTime.class),
                    choice.voidOriginalCertificate(), choice.voidChangeIds(), rs.getString("source_status"),
                    rs.getObject("activated_snapshot_id", Long.class), rs.getObject("activated_at", LocalDateTime.class));
        }, tenantId, certificateId, versionId);
        if (rows.size() > 1) throw invalidParamException("延续版本关联了多条生效记录，不能确认原证与批件关系");
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static Long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static List<DccRegistrationCertificateFdaMaterials.Selection> selections(Long versionId,
            List<Map<String, Object>> snapshots, List<Map<String, Object>> files, List<Change> changes) {
        var inputs = snapshots.stream().map(s -> new DccRegistrationCertificateFdaMaterials.Snapshot(
                number(s, "id"), number(s, "revisionNo").intValue(),
                DccRegistrationCertificateFacts.parse((String) s.get("factsJson")))).toList();
        if (inputs.stream().noneMatch(s -> s.facts().is510k())) return List.of();
        return DccRegistrationCertificateFdaMaterials.resolve(versionId, inputs,
                changes.stream().filter(c -> "APPLIED".equals(c.status()) && !c.historicalSupplement())
                        .map(c -> new DccRegistrationCertificateFdaMaterials.Change(c.id(), c.sourceSnapshotId(),
                                c.resultingSnapshotId(), c.sourceKpNumber(), c.targetKpNumber(), c.references())).toList(),
                files.stream().map(f -> new DccRegistrationCertificateFdaMaterials.File(number(f, "id"),
                        (String) f.get("ownerType"), number(f, "ownerId"), (String) f.get("fileKind"),
                        "VERSION".equals(f.get("ownerType")) && f.get("sourceSnapshotId") != null
                                ? number(f, "sourceSnapshotId") : null)).toList());
    }

    /** No caller-provided file list, category, or K number is accepted for delivery. */
    public DccRegistrationCertificateFdaMaterials.Selection requireSelection(Long tenantId,
            DccRegistrationCertificateDetail detail, Long snapshotId, boolean historical) {
        var versionId = detail.getVersionId();
        var certificateId = detail.getCertificateId();
        if (!historical && (!"CURRENT".equals(detail.getStatus()) || !Objects.equals(snapshotId, detail.getSnapshotId()))) {
            throw invalidParamException("注册证已更新，请刷新后重新选择材料");
        }
        if ("PENDING_EFFECTIVE".equals(detail.getStatus())) throw invalidParamException("待生效的材料不可合并");
        var snapshots = evidence.snapshots(tenantId, versionId);
        var selection = selections(versionId, snapshots, evidence.files(tenantId, certificateId, versionId),
                changes(tenantId, certificateId, versionId)).stream().filter(s -> s.snapshotId().equals(snapshotId))
                .findFirst().orElseThrow(() -> invalidParamException("所选快照不属于该版本或不是 FDA 510(k)"));
        selection.requireComplete();
        return selection;
    }
}
