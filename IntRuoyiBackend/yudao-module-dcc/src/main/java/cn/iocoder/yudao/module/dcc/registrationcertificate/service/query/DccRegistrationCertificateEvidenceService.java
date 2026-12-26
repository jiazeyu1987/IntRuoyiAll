package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.List;

/** Read only after the caller has passed the selected version's detail authorization. */
@Service
public class DccRegistrationCertificateEvidenceService {
    @jakarta.annotation.Resource
    private org.flowable.engine.HistoryService historyService;
    private final JdbcTemplate jdbc;
    public DccRegistrationCertificateEvidenceService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public Map<String,Object> getEvidence(Long tenantId,Long certificateId,Long versionId) {
        return Map.of("snapshots", snapshots(tenantId, versionId), "files", files(tenantId, certificateId, versionId),
                "applications", applications(tenantId, certificateId, versionId));
    }

    List<Map<String,Object>> snapshots(Long tenantId, Long versionId) {
        // Database creation metadata uses the database session clock, not the business datetime zone.
        return jdbc.queryForList("""
            SELECT id,version_id AS versionId,revision_no AS revisionNo,facts_json AS factsJson,product_name AS productName,
                   registrant_name AS registrantName,model_specification AS modelSpecification,
                   structure_composition AS structureComposition,intended_use AS intendedUse,
                   technical_requirements AS technicalRequirements,residence_address AS residenceAddress,
                   production_address AS productionAddress,entrusted_production AS entrustedProduction,
                   self_production AS selfProduction,entrusted_enterprises_json AS entrustedEnterprisesJson,
                   effective_at AS effectiveAt,UNIX_TIMESTAMP(create_time) * 1000.0 AS recordedAt,
                   EXISTS(SELECT 1 FROM dcc_registration_certificate_audit a
                     WHERE a.tenant_id=s.tenant_id AND a.snapshot_id=s.id
                       AND a.event_type='HISTORICAL_IMPORT' AND a.result='SUCCESS') AS historicalImport
              FROM dcc_registration_certificate_snapshot s WHERE tenant_id=? AND version_id=? AND deleted=0
             ORDER BY revision_no DESC,id DESC
            """,tenantId,versionId);
    }

    List<Map<String,Object>> files(Long tenantId, Long certificateId, Long versionId) {
        var result = jdbc.queryForList("""
            SELECT f.id,f.file_kind AS fileKind,f.original_name AS originalName,f.bound_at AS boundAt,
                   f.owner_type AS ownerType, f.owner_id AS ownerId, f.status AS fileStatus
              FROM dcc_registration_certificate_file f
             WHERE f.tenant_id=? AND f.deleted=0 AND f.status='BOUND'
               AND ((f.owner_type='VERSION' AND f.owner_id=?) OR
                    (f.owner_type='CHANGE' AND EXISTS(SELECT 1 FROM dcc_registration_certificate_change ch
                     JOIN dcc_registration_certificate_snapshot applied
                       ON applied.tenant_id=ch.tenant_id AND applied.id=ch.resulting_snapshot_id AND applied.deleted=0
                     WHERE ch.tenant_id=f.tenant_id AND ch.id=f.owner_id AND applied.version_id=?
                       AND ch.certificate_id=? AND ch.status='APPLIED' AND ch.deleted=0)) OR
                    (f.owner_type='SUPPORTING_DOCUMENT' AND EXISTS(SELECT 1 FROM dcc_registration_certificate_supporting_document sd
                     WHERE sd.id=f.owner_id AND sd.tenant_id=f.tenant_id AND sd.business_file_id=f.id
                       AND sd.version_id=? AND sd.certificate_id=? AND sd.document_type=f.file_kind
                       AND EXISTS(SELECT 1 FROM dcc_registration_certificate_version sv
                         WHERE sv.id=sd.version_id AND sv.tenant_id=sd.tenant_id AND sv.certificate_id=sd.certificate_id AND sv.deleted=0)
                       AND sd.status='EFFECTIVE' AND sd.deleted=0)))
             ORDER BY f.bound_at,f.id
            """,tenantId,versionId,versionId,certificateId,versionId,certificateId);
        var origins = DccRegistrationCertificateCorrectionOrigins.read(jdbc, tenantId, certificateId, versionId);
        for (var row : result) {
            if (!"VERSION".equals(row.get("ownerType"))) continue;
            var snapshot = origins.snapshot(((Number) row.get("id")).longValue(), (String) row.get("fileKind"));
            if (snapshot != null) row.put("sourceSnapshotId", snapshot);
        }
        return result;
    }

    List<Map<String,Object>> applications(Long tenantId, Long certificateId, Long versionId) {
        var applications=jdbc.queryForList("""
            SELECT r.id,r.request_type AS requestType,r.status,r.requester_user_id AS requesterUserId,
                   u.nickname AS requesterName,r.requested_at AS requestedAt,r.completed_at AS completedAt,
                   r.reject_reason AS rejectReason,r.detail_json AS detailJson,b.detail_json AS approvalDetailJson,
                   COALESCE(b.bpm_process_instance_id,r.bpm_process_instance_id) AS bpmProcessInstanceId
              FROM dcc_registration_certificate_access_request r
              LEFT JOIN system_users u ON u.id=r.requester_user_id AND u.tenant_id=r.tenant_id AND u.deleted=0
              LEFT JOIN dcc_registration_certificate_bpm_binding b ON b.request_id=r.id AND b.tenant_id=r.tenant_id AND b.deleted=0
             WHERE r.tenant_id=? AND r.certificate_id=? AND r.request_type='UPLOAD_CERTIFICATE' AND r.deleted=0
               AND (EXISTS (SELECT 1 FROM dcc_registration_certificate_change ch
                      WHERE ch.tenant_id=r.tenant_id AND ch.certificate_id=r.certificate_id AND ch.deleted=0
                        AND ch.approval_request_id=r.id AND (ch.source_version_id=? OR EXISTS (
                            SELECT 1 FROM dcc_registration_certificate_snapshot applied WHERE applied.tenant_id=ch.tenant_id
                              AND applied.id=ch.resulting_snapshot_id AND applied.version_id=? AND applied.deleted=0)))
                 OR (JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.operation'))='UPLOAD_CERTIFICATE'
                     AND EXISTS (SELECT 1 FROM dcc_registration_certificate_version v
                         JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=v.tenant_id
                          AND s.version_id=v.id AND s.deleted=0
                        WHERE v.tenant_id=r.tenant_id AND v.certificate_id=r.certificate_id AND v.id=?
                          AND v.version_type='INITIAL_CERTIFICATE' AND v.deleted=0 AND %s))
                 OR (JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.operation'))='MODIFY_CERTIFICATE_ATTRIBUTES'
                     AND EXISTS (SELECT 1 FROM dcc_registration_certificate_snapshot s
                       WHERE s.tenant_id=r.tenant_id AND s.version_id=? AND s.deleted=0
                         AND TRIM(CAST(s.id AS CHAR(20)))=JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.snapshotId'))))
                 OR EXISTS (SELECT 1 FROM dcc_registration_certificate_access_request_file rf
                JOIN dcc_registration_certificate_file bf ON bf.id=rf.business_file_id AND bf.tenant_id=rf.tenant_id AND bf.deleted=0
                WHERE rf.tenant_id=r.tenant_id AND rf.request_id=r.id AND rf.deleted=0
                 AND ((bf.owner_type='VERSION' AND bf.owner_id=?) OR
                  (bf.owner_type='CHANGE' AND EXISTS(SELECT 1 FROM dcc_registration_certificate_change ch
                   WHERE ch.tenant_id=bf.tenant_id AND ch.id=bf.owner_id AND ch.source_version_id=? AND ch.certificate_id=r.certificate_id AND ch.deleted=0)))))
             ORDER BY r.requested_at DESC,r.id DESC
            """.formatted(DccRegistrationCertificateClassification.OPTIONAL_PRIMARY_SQL),
                tenantId,certificateId,versionId,versionId,versionId,versionId,versionId,versionId);
        for (var application : applications) {
            // Task-local opinions are the authoritative audit trail for both existing and new applications.
            Object processId = application.get("bpmProcessInstanceId");
            var reviews = new java.util.ArrayList<Map<String, Object>>();
            if (processId != null) {
                var tasks = historyService.createHistoricTaskInstanceQuery()
                        .processInstanceId(String.valueOf(processId)).taskTenantId(String.valueOf(tenantId))
                        .finished().includeTaskLocalVariables().orderByHistoricTaskInstanceEndTime().asc().list();
                for (var task : tasks) {
                    var variables = task.getTaskLocalVariables();
                    Object status = variables.get("TASK_STATUS");
                    if (!cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum.APPROVE.getStatus().equals(status) && !cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum.REJECT.getStatus().equals(status)) continue;
                    var review = new java.util.LinkedHashMap<String, Object>();
                    review.put("taskId", task.getId());
                    review.put("taskName", task.getName());
                    review.put("reviewerUserId", task.getAssignee());
                    if (task.getAssignee() != null) {
                        var reviewerNames = jdbc.queryForList("SELECT nickname FROM system_users WHERE tenant_id=? AND id=? AND deleted=0",
                                String.class, tenantId, task.getAssignee());
                        if (reviewerNames.size() == 1) review.put("reviewerName", reviewerNames.get(0));
                    }
                    review.put("completedAt", task.getEndTime());
                    review.put("status", status);
                    review.put("reason", variables.get("TASK_REASON"));
                    reviews.add(review);
                }
            }
            application.put("reviews", reviews);
            Object bindingJson=application.get("approvalDetailJson");
            if(bindingJson!=null) {
                var binding=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(String.valueOf(bindingJson),Map.class);
                Object reviewer=binding.get("reviewerUserId");
                if(reviewer!=null) {
                    Long userId=Long.valueOf(String.valueOf(reviewer));
                    application.put("reviewerUserId",userId);
                    var names=jdbc.queryForList("SELECT nickname FROM system_users WHERE tenant_id=? AND id=? AND deleted=0",String.class,tenantId,userId);
                    if(names.size()==1)application.put("reviewerName",names.get(0));
                }
            }
            application.put("files",jdbc.queryForList("""
                SELECT f.id,f.file_kind AS fileKind,f.original_name AS originalName,rf.status,
                       f.owner_type AS ownerType,f.owner_id AS ownerId,f.status AS fileStatus
                 FROM dcc_registration_certificate_access_request_file rf
                 JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id AND f.tenant_id=rf.tenant_id AND f.deleted=0
                 WHERE rf.tenant_id=? AND rf.request_id=? AND rf.deleted=0 ORDER BY rf.id
                """,tenantId,application.get("id")));
            application.put("changes",jdbc.queryForList("""
                SELECT i.item_type AS itemType,i.before_value_json AS beforeValueJson,i.after_value_json AS afterValueJson
                 FROM dcc_registration_certificate_change_item i
                 JOIN dcc_registration_certificate_change ch ON ch.id=i.change_id AND ch.tenant_id=i.tenant_id AND ch.deleted=0
                 WHERE i.tenant_id=? AND ch.approval_request_id=? ORDER BY i.id
                """,tenantId,application.get("id")));
        }
        return applications;
    }
}
