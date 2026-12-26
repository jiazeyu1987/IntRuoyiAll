package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

/** H2 fixture for the persisted side of the assignment signing port. The projection stays read-only. */
final class DccAssignmentSignatureFixture {
    static void insert(JdbcTemplate jdbc, DccControlledFileSignatureDO row) {
        var insert = new SimpleJdbcInsert(jdbc).withTableName("dcc_controlled_file_signature")
                .usingGeneratedKeyColumns("id").usingColumns("tenant_id", "controlled_file_id", "revision_id",
                        "version_no", "process_instance_id", "task_id", "actor_id", "action_type", "meaning_code",
                        "signature_mode", "signed_at", "comment", "assignment_payload_hash", "relation_payload_hash",
                        "evidence_payload_version", "evidence_status", "evidence_hash");
        var values = new MapSqlParameterSource()
                .addValue("tenant_id", 1L).addValue("controlled_file_id", row.getControlledFileId())
                .addValue("revision_id", row.getRevisionId()).addValue("version_no", row.getVersionNo())
                .addValue("process_instance_id", row.getProcessInstanceId()).addValue("task_id", row.getTaskId())
                .addValue("actor_id", row.getActorId()).addValue("action_type", row.getActionType())
                .addValue("meaning_code", row.getMeaningCode()).addValue("signature_mode", row.getSignatureMode())
                .addValue("signed_at", row.getSignedAt()).addValue("comment", row.getComment())
                .addValue("assignment_payload_hash", row.getAssignmentPayloadHash())
                .addValue("relation_payload_hash", row.getRelationPayloadHash())
                .addValue("evidence_payload_version", row.getEvidencePayloadVersion())
                .addValue("evidence_status", row.getEvidenceStatus()).addValue("evidence_hash", row.getEvidenceHash());
        row.setId(insert.executeAndReturnKey(values).longValue());
    }
}
