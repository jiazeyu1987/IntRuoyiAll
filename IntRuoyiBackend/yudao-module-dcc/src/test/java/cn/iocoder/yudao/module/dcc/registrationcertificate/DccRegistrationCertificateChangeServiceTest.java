package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.mock.web.MockMultipartFile;

import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_TOP_LEVEL_VOID_REASON_REQUIRED;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Import({
        DccRegistrationCertificateChangeService.class,
        DccRegistrationCertificateChangeServiceTest.DbTestConfiguration.class
})
class DccRegistrationCertificateChangeServiceTest extends BaseDbUnitTest {

    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService historicalAccessPolicy;
    @Resource
    private DccRegistrationCertificateChangeService service;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private FileService fileService;
    @MockitoBean
    private DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;
    @MockitoBean
    private DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService;
    @MockitoBean
    private DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService;

    @org.junit.jupiter.api.AfterEach
    void cleanTaskOwnedEntrustedEnterprise() {
        jdbcTemplate.execute("DROP INDEX IF EXISTS historical_bound_infra_unique");
        jdbcTemplate.execute("ALTER TABLE dcc_registration_certificate_file DROP COLUMN IF EXISTS historical_bound_infra");
        jdbcTemplate.update("DELETE FROM mdm_enterprise WHERE id=30 AND tenant_id=1 AND enterprise_code='ENTRUST-30'");
    }

    @BeforeEach
    void setUpFileService() {
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn(9002L);
    }

    @Test
    void missingChangeConfirmationRecipientsRejectSubmissionBeforeAnyWrite() {
        seedCurrentCertificate();
        var required = cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants
                .REGISTRATION_CERTIFICATE_REMINDER_RECIPIENT_REQUIRED;
        var configJdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
        when(configJdbc.queryForList(anyString(), eq(String.class), eq(1L)))
                .thenReturn(java.util.List.of("{\"CHANGE_CONFIRMATION\":[]}"));
        var notificationConfig = new cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event
                .DccRegistrationCertificateBusinessEventNotificationConfigService(configJdbc);
        org.mockito.Mockito.doAnswer(invocation -> {
            notificationConfig.resolveChangeConfirmationRecipientUserIds(1L);
            return null;
        }).when(businessEventNotifier).validateChangeConfirmationRecipients(1L, "DOMESTIC");
        assertCode(required.getCode(), () -> service.submitChangeForApproval(command(
                "missing-confirmation", 3, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null)));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request"));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        org.mockito.Mockito.verifyNoInteractions(fileService, projectCodeFileAssociationService);
    }

    @Test
    void oversizedNamesAreRejectedBeforeSubmissionOrImmediateChangeWrites() {
        seedCurrentCertificate();
        for (var field : Map.of("PRODUCT_NAME", "产品名称", "REGISTRANT_NAME", "注册人名称").entrySet()) {
            var command = command("long-" + field.getKey(), 3,
                    Map.of(field.getKey(), "字".repeat(256)), null, null, null, null);
            var submitted = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command));
            assertEquals(400, submitted.getCode());
            assertEquals(field.getValue() + "长度不能超过255个字符", submitted.getMessage());
            var immediate = assertThrows(ServiceException.class, () -> service.applyChange(command));
            assertEquals(submitted.getMessage(), immediate.getMessage());
        }
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request"));
        org.mockito.Mockito.verifyNoInteractions(fileService, projectCodeFileAssociationService);
    }

    @Test
    void maximumLengthNamesCanBeSubmittedAndApproved() {
        seedCurrentCertificate();
        String value = "字".repeat(255);
        Long requestId = service.submitChangeForApproval(command("name-boundary", 3,
                Map.of("PRODUCT_NAME", value, "REGISTRANT_NAME", value), null, null, null, null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", requestId);
        service.approveChangeRequest(1L, 55L, requestId, "name-boundary-approval");
        Long snapshotId = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001");
        assertEquals(value, text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=?", snapshotId));
        assertEquals(value, text("SELECT registrant_name FROM dcc_registration_certificate_snapshot WHERE id=?", snapshotId));
    }

    @Test
    void historicalPendingOversizedNamesHaveSpecificErrorsInsteadOfSqlFailures() {
        seedCurrentCertificate();
        Long requestId = service.submitChangeForApproval(command("historical-long-name", 3,
                Map.of("PRODUCT_NAME", "Valid", "REGISTRANT_NAME", "Valid"), null, null, null, null));
        Long changeId = longValue("SELECT id FROM dcc_registration_certificate_change WHERE approval_request_id=?", requestId);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", requestId);
        for (var field : Map.of("PRODUCT_NAME", "产品名称", "REGISTRANT_NAME", "注册人名称").entrySet()) {
            jdbcTemplate.update("UPDATE dcc_registration_certificate_change_item SET after_value_json=? WHERE change_id=? AND item_type=?",
                    JsonUtils.toJsonString(Map.of("value", "字".repeat(256))), changeId, field.getKey());
            var error = assertThrows(ServiceException.class,
                    () -> service.approveChangeRequest(1L, 55L, requestId, "historical-approval"));
            assertEquals(field.getValue() + "长度不能超过255个字符", error.getMessage());
            assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
            assertEquals("PENDING_APPROVAL", text("SELECT status FROM dcc_registration_certificate_change WHERE id=?", changeId));
            jdbcTemplate.update("UPDATE dcc_registration_certificate_change_item SET after_value_json=? WHERE change_id=? AND item_type=?",
                    JsonUtils.toJsonString(Map.of("value", "Valid")), changeId, field.getKey());
        }
    }

    @Test
    void structuredChangeUpdatesOnlySelectedFieldsAndKeepsHistoryImmutable() {
        seedCurrentCertificate();

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.applyChange(command(
                "change-product", 3, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null)));

        assertEquals("APPLIED", result.status());
        assertEquals("Product A", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = 3001"));
        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?", result.resultingSnapshotId()));
        assertEquals("Registrant", text("SELECT registrant_name FROM dcc_registration_certificate_snapshot WHERE id = ?", result.resultingSnapshotId()));
        assertEquals(result.resultingSnapshotId(), longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item WHERE change_id = ? AND item_type = 'PRODUCT_NAME'", result.changeId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event WHERE event_type = 'CHANGE_APPLIED' AND certificate_id = 1001"));
        verify(businessEventNotifier).notifyChangeApprovalRecorded(
                eq(1L), eq(10L), eq(1001L), eq(2001L), eq(99L),
                eq("change-product"), eq("Product B"), eq("CERT-001"),
                eq(LocalDate.of(2021, 3, 1)), eq(LocalDate.of(2026, 8, 20)), eq("DOMESTIC"));
    }

    @Test
    void deletedCertificateCannotStartAnotherChange() {
        seedCurrentCertificate();
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET deleted=1 WHERE id=1001");
        assertCode(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS.getCode(),
                () -> service.applyChange(command("deleted-change", 3, Map.of("PRODUCT_NAME", "Product B"),
                        null, null, null, null)));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE certificate_id=1001"));
    }

    @Test
    void submittedChangeWaitsForApprovalBeforeUpdatingSelectedDisplayFields() {
        seedCurrentCertificate();

        Long requestId = assertDoesNotThrow(() -> service.submitChangeForApproval(command(
                "change-mvp-pending", 3, Map.of(
                        "PRODUCT_NAME", "Product B",
                        "REGISTRANT_NAME", "Registrant B"),
                null, null, null, null)));

        Long changeId = longValue("SELECT id FROM dcc_registration_certificate_change WHERE approval_request_id = ?", requestId);
        assertEquals("PENDING_APPROVAL", text("SELECT status FROM dcc_registration_certificate_change WHERE id = ?", changeId));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));

        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status = 'APPROVED' WHERE id = ?", requestId);
        assertDoesNotThrow(() -> service.approveChangeRequest(1L, 55L, requestId, "change-mvp-approval"));

        Long approvedSnapshotId = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001");
        assertEquals("APPLIED", text("SELECT status FROM dcc_registration_certificate_change WHERE id = ?", changeId));
        assertEquals(55L, longValue("SELECT reviewer_user_id FROM dcc_registration_certificate_change WHERE id = ?", changeId));
        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?", approvedSnapshotId));
        assertEquals("Registrant B", text("SELECT registrant_name FROM dcc_registration_certificate_snapshot WHERE id = ?", approvedSnapshotId));
    }

    @Test
    void submittedChangeApprovalRequestContainsRequiredBpmSummaryFields() {
        seedCurrentCertificate();

        Long requestId = assertDoesNotThrow(() -> service.submitChangeForApproval(command(
                "change-bpm-summary", 3, Map.of("PRODUCT_NAME", "Product B"),
                null, null, null, null)));

        String detailJson = text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id = ?",
                requestId);
        Map<?, ?> detail = JsonUtils.parseObject(detailJson, Map.class);
        assertEquals("CHANGE_CERTIFICATE", detail.get("operation"));
        assertEquals("CERT-001", detail.get("certificateNo"));
        assertEquals("II", detail.get("classification"));
        assertEquals("Product A", detail.get("productName"));
        assertEquals("Owner A", detail.get("ownerCompanyName"));
    }

    @Test
    void pendingChangeBlocksSecondSubmissionBeforeCreatingMoreFacts() {
        seedCurrentCertificate();

        assertDoesNotThrow(() -> service.submitChangeForApproval(command(
                "change-first-pending", 3, Map.of("PRODUCT_NAME", "Product B"),
                null, null, null, null)));
        int eventsBeforeSecondSubmit = count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event");
        int changesBeforeSecondSubmit = count("SELECT COUNT(*) FROM dcc_registration_certificate_change");
        int filesBeforeSecondSubmit = count("SELECT COUNT(*) FROM dcc_registration_certificate_file");
        int requestsBeforeSecondSubmit = count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request");

        ServiceException error = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command(
                "change-second-pending", 3, Map.of("PRODUCT_NAME", "Product C"),
                null, null, null, null)));

        assertEquals(REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT.getCode(), error.getCode());
        assertEquals(eventsBeforeSecondSubmit,
                count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event"));
        assertEquals(changesBeforeSecondSubmit,
                count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        assertEquals(filesBeforeSecondSubmit,
                count("SELECT COUNT(*) FROM dcc_registration_certificate_file"));
        assertEquals(requestsBeforeSecondSubmit,
                count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request"));
    }

    @Test
    void submitChangeGeneratedKeyExtractionDoesNotRequireIdColumnName() throws Exception {
        assertEquals(77L, extractGeneratedId(Map.of("GENERATED_KEY", 77L)));

        Map<String, Object> h2Keys = new LinkedHashMap<>();
        h2Keys.put("id", 88L);
        h2Keys.put("create_time", LocalDateTime.of(2026, 9, 2, 10, 0));
        h2Keys.put("update_time", LocalDateTime.of(2026, 9, 2, 10, 0));
        assertEquals(88L, extractGeneratedId(h2Keys));
    }

    @Test
    void submittedChangeApprovalUpdatesAllSelectedStructuredFieldsAndProductionRelation() {
        seedCurrentCertificate();

        Long requestId = assertDoesNotThrow(() -> service.submitChangeForApproval(command(
                "change-all-fields-pending", 3, Map.of(
                        "PRODUCT_NAME", "Product B",
                        "REGISTRANT_NAME", "Registrant B",
                        "MODEL_SPECIFICATION", "Model B",
                        "STRUCTURE_COMPOSITION", "Structure B",
                        "INTENDED_USE", "Use B",
                        "TECHNICAL_REQUIREMENTS", "Requirements B",
                        "RESIDENCE_ADDRESS", "Residence B",
                        "PRODUCTION_ADDRESS", "Production B"),
                null, true, "[{\"enterpriseId\":30,\"enterpriseName\":\"Entrusted B\"}]", null)));

        Long changeId = longValue("SELECT id FROM dcc_registration_certificate_change WHERE approval_request_id = ?", requestId);
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));

        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status = 'APPROVED' WHERE id = ?", requestId);
        assertDoesNotThrow(() -> service.approveChangeRequest(1L, 55L, requestId, "change-all-fields-approval"));

        Long snapshotId = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001");
        assertEquals("APPLIED", text("SELECT status FROM dcc_registration_certificate_change WHERE id = ?", changeId));
        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Registrant B", text("SELECT registrant_name FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Model B", text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Structure B", text("SELECT structure_composition FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Use B", text("SELECT intended_use FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Requirements B", text("SELECT technical_requirements FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Residence B", text("SELECT residence_address FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Production B", text("SELECT production_address FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT entrusted_production FROM dcc_registration_certificate_snapshot WHERE id = ?", Boolean.class, snapshotId));
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT self_production FROM dcc_registration_certificate_snapshot WHERE id = ?", Boolean.class, snapshotId));
        assertEquals("[{\"enterpriseId\":30,\"enterpriseName\":\"Entrusted B\"}]",
                text("SELECT entrusted_enterprises_json FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals(8, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item WHERE change_id = ?", changeId));
    }

    @Test
    void changeApprovalFileIsUploadedAndBoundToTheAppliedChange() {
        seedCurrentCertificate();

        DccRegistrationCertificateChangeCommand command = new DccRegistrationCertificateChangeCommand(
                1L, 99L, "change-with-file", "trace-change-with-file", 1001L, 3,
                LocalDate.of(2026, 8, 17), Map.of("PRODUCT_NAME", "Product B"), null,
                null, null, null, null, changeFile("change-with-file"));

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.applyChange(command));

        Long businessFileId = longValue("SELECT id FROM dcc_registration_certificate_file "
                + "WHERE owner_type = 'CHANGE' AND owner_id = ? AND file_kind = 'CHANGE_APPROVAL'",
                result.changeId());
        assertEquals(9002L, longValue("SELECT infra_file_id FROM dcc_registration_certificate_file WHERE id = ?",
                businessFileId));
        assertEquals("BOUND", text("SELECT status FROM dcc_registration_certificate_file WHERE id = ?",
                businessFileId));
        verify(projectCodeFileAssociationService).bindChangeApprovalFile(
                1L, null, result.changeId(), businessFileId, 99L);
    }

    @Test
    void multiStructuredChangeUpdatesEverySelectedFieldAndProductionRelation() {
        seedCurrentCertificate();

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.applyChange(command(
                "change-all-structured", 3, Map.of(
                        "PRODUCT_NAME", "Product B",
                        "REGISTRANT_NAME", "Registrant B",
                        "MODEL_SPECIFICATION", "Model B",
                        "STRUCTURE_COMPOSITION", "Structure B",
                        "INTENDED_USE", "Use B",
                        "TECHNICAL_REQUIREMENTS", "Requirements B",
                        "RESIDENCE_ADDRESS", "Residence B",
                        "PRODUCTION_ADDRESS", "Production B"),
                null, true, "[{\"enterpriseId\":30,\"enterpriseName\":\"Entrusted B\"}]", null)));

        Long snapshotId = result.resultingSnapshotId();
        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Registrant B", text("SELECT registrant_name FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Model B", text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Structure B", text("SELECT structure_composition FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Use B", text("SELECT intended_use FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Requirements B", text("SELECT technical_requirements FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Residence B", text("SELECT residence_address FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals("Production B", text("SELECT production_address FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT entrusted_production FROM dcc_registration_certificate_snapshot WHERE id = ?", Boolean.class, snapshotId));
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT self_production FROM dcc_registration_certificate_snapshot WHERE id = ?", Boolean.class, snapshotId));
        assertEquals("[{\"enterpriseId\":30,\"enterpriseName\":\"Entrusted B\"}]",
                text("SELECT entrusted_enterprises_json FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        assertEquals(8, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item WHERE change_id = ?", result.changeId()));
        assertEquals("Product A", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = 3001"));
    }

    @Test
    void invalidSelectionFailsAtomically() {
        seedCurrentCertificate();

        assertCode(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED.getCode(), () -> service.applyChange(command(
                "missing-product", 3, Map.of("PRODUCT_NAME", " "), null, null, null, null)));
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED.getCode(), () -> service.applyChange(command(
                "production-no-relation", 3, Map.of("PRODUCTION_ADDRESS", "New Production"), null, null, null, null)));

        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
    }

    @Test
    void otherContentCanBeSubmittedWithStructuredChangesInTheSameApproval() {
        seedCurrentCertificate();

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.applyChange(command(
                "other-and-structured", 3, Map.of("PRODUCT_NAME", "Product B"),
                "补充变更说明", null, null, null)));

        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?",
                result.resultingSnapshotId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item "
                + "WHERE change_id = ? AND item_type = 'PRODUCT_NAME'", result.changeId()));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item "
                + "WHERE change_id = ? AND item_type = 'OTHER_CONTENT'", result.changeId()));
    }

    @Test
    void otherContentRecordsHistoryWithoutChangingProjection() {
        seedCurrentCertificate();

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.applyChange(command(
                "other-only", 3, Map.of(), "包装标签说明更新", null, null, null)));
        DccRegistrationCertificateChangeResult replay = assertDoesNotThrow(() -> service.applyChange(command(
                "other-only", 3, Map.of(), "包装标签说明更新", null, null, null)));

        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));
        assertEquals(3001L, result.resultingSnapshotId());
        assertEquals(result.changeId(), replay.changeId());
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item WHERE change_id = ? AND item_type = 'OTHER_CONTENT'", result.changeId()));
        ServiceException conflict = assertThrows(ServiceException.class, () -> service.applyChange(command(
                "other-only", 3, Map.of(), "另一条说明", null, null, null)));
        assertEquals(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT.getCode(), conflict.getCode());
    }

    @Test
    void staleRevisionAndTopLevelVoidAreFailClosed() {
        seedCurrentCertificate();

        assertCode(REGISTRATION_CERTIFICATE_REVISION_CONFLICT.getCode(), () -> service.applyChange(command(
                "stale", 2, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null)));
        assertCode(REGISTRATION_CERTIFICATE_TOP_LEVEL_VOID_REASON_REQUIRED.getCode(), () -> service.voidCertificate(command(
                "void-no-reason", 3, Map.of(), null, null, null, " ")));

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.voidCertificate(command(
                "void-ok", 3, Map.of(), null, null, null, "证书已依法作废")));

        assertEquals("VOIDED", result.status());
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate WHERE id = 1001"));
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate_version WHERE id = 2001"));
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate_file WHERE id = 4001"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event WHERE event_type = 'CERTIFICATE_VOIDED' AND certificate_id = 1001"));
    }

    @Test
    void submissionReplaysOriginalRequestAfterEveryApprovalOutcome() {
        seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString())).thenReturn(9002L);
        var submitted = command("outcome-replay", 3, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null);
        Long requestId = service.submitChangeForApproval(submitted);
        for (String status : List.of("PENDING_APPROVAL", "APPLIED", "REJECTED", "VOIDED")) {
            jdbcTemplate.update("UPDATE dcc_registration_certificate_change SET status=? WHERE approval_request_id=?", status, requestId);
            assertEquals(requestId, service.submitChangeForApproval(submitted));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE id=?", requestId));
    }

    @Test
    void rejectedChangeResubmitsExactFilesWithSeparateHistoryAndIdempotentReplay() throws Exception {
        seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString())).thenReturn(9002L,9003L);
        Long source=service.submitChangeForApproval(command("rejected-source",3,Map.of("PRODUCT_NAME","Product B"),null,null,null,null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充材料',completed_at=TIMESTAMP '2026-08-17 10:00:00' WHERE id=?",source);
        service.rejectChangeRequest(1L,55L,source);
        Long sourceFile=longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?",source);
        var infra=new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();infra.setConfigId(1L);infra.setPath("rejected-source.pdf");
        when(fileService.getFile(9002L)).thenReturn(infra);
        when(fileService.getFileContent(1L,"rejected-source.pdf")).thenReturn(changeFile("rejected-source").getBytes());
        var retry=new DccRegistrationCertificateChangeCommand(1L,99L,"change-retry","trace-retry",1001L,3,
                LocalDate.of(2026,8,17),Map.of("PRODUCT_NAME","Product B"),null,null,null,null,null,null,
                null,java.util.List.of(),java.util.List.of(),source,java.util.List.of(sourceFile));
        Long resubmitted=service.submitChangeForApproval(retry);
        assertEquals(resubmitted,service.submitChangeForApproval(retry));
        assertEquals("REJECTED",text("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id=?",source));
        assertEquals("REQUESTED",text("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id=?",resubmitted));
        assertEquals(3001L,longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals(2,count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
        assertEquals(2,count("SELECT COUNT(DISTINCT business_file_id) FROM dcc_registration_certificate_access_request_file"));
        assertEquals("rejected-source.pdf",text("SELECT f.original_name FROM dcc_registration_certificate_access_request_file rf JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id WHERE rf.request_id=?",resubmitted));
    }

    @Test
    void multipleChangeFilesAndSupplementalNotesSurviveApprovalWithoutReplacingExistingInformation() {
        seedCurrentCertificate();
        Map<String,Object> facts=new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class));
        facts.put("otherContentDescription","本次补充说明");
        var c=new DccRegistrationCertificateChangeCommand(1L,99L,"multi-files-notes","trace-multi",1001L,3,LocalDate.of(2026,8,17),Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),"本次补充说明",null,null,null,null,changeFile("first"),null,java.util.List.of(),java.util.List.of(),null,java.util.List.of(),java.util.List.of(changeFile("second")));
        Long request=service.submitChangeForApproval(c);
        assertEquals(2,count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?",request));
        assertEquals(3001L,longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",request);
        var approved=service.approveChangeRequest(1L,55L,request,"multi-approved");
        var saved=JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",approved.resultingSnapshotId()),Map.class);
        assertEquals("本次补充说明",saved.get("otherContentDescription"));
        assertEquals("Product A",text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=?",approved.resultingSnapshotId()));
        assertEquals(2,count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND status='APPROVED'",request));
        assertEquals("BOUND",text("SELECT status FROM dcc_registration_certificate_file WHERE id=4001"));
    }

    @Test
    void fdaProductDescriptionUploadCannotReuseTheHistoricalChangeExplanation() {
        seedCurrentCertificate();
        var fda=new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();fda.setCertificateType("FDA");fda.setOwnProduct(false);fda.setClassification("II");fda.setTradeName("产品");fda.setSubmissionType("PMA");fda.setKpNumber("P123");fda.setRegulationCode("21 CFR 880.XXXX");fda.setListingNumber("L123");fda.setListingDate(LocalDate.of(2026,1,1));fda.setCustomerHeld(false);fda.setApprovalLetterStatus("VALID");fda.setFactoryRegistrationStatus("ACTIVE");fda.setChangeDescription("历史说明");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",fda.toJson());
        var c=new DccRegistrationCertificateChangeCommand(1L,99L,"fda-description","trace-fda",1001L,3,null,Map.of("CERTIFICATE_INFORMATION",fda.toJson()),null,null,null,null,null,changeFile("approval"),null,java.util.List.of(),java.util.List.of(changeFile("description")));
        assertThrows(ServiceException.class,()->service.submitChangeForApproval(c));
        assertEquals(0,count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        fda.setChangeDescription("新增规格沿用原P号");
        var updated=new DccRegistrationCertificateChangeCommand(1L,99L,"fda-description","trace-fda",1001L,3,null,Map.of("CERTIFICATE_INFORMATION",fda.toJson()),null,null,null,null,null,changeFile("approval"),null,java.util.List.of(),java.util.List.of(changeFile("description")));
        Long requestId = service.submitChangeForApproval(updated);
        org.junit.jupiter.api.Assertions.assertTrue(jdbcTemplate.queryForMap("SELECT approval_date FROM dcc_registration_certificate_change WHERE approval_request_id=?",requestId).get("approval_date") == null);
        String detail = text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?",requestId);
        org.junit.jupiter.api.Assertions.assertFalse(JsonUtils.parseObject(detail,Map.class).containsKey("approvalDate"));
    }

    @Test
    void rejectedChangeCannotBeResubmittedByAnotherActor() {
        seedCurrentCertificate();
        Long source=service.submitChangeForApproval(command("actor-source",3,Map.of("PRODUCT_NAME","Product B"),null,null,null,null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充材料',completed_at=TIMESTAMP '2026-08-17 10:00:00' WHERE id=?",source);
        service.rejectChangeRequest(1L,55L,source);
        var retry=new DccRegistrationCertificateChangeCommand(1L,66L,"actor-retry","trace",1001L,3,
                LocalDate.of(2026,8,17),Map.of("PRODUCT_NAME","Product B"),null,null,null,null,null,changeFile("new"),
                null,java.util.List.of(),java.util.List.of(),source,java.util.List.of());
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT.getCode(),()->service.submitChangeForApproval(retry));
        assertEquals(1,count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
    }

    @Test
    void ordinaryChangeRejectsCertificateIdentityDatesAndAssociationTampering() {
        seedCurrentCertificate();
        String original = text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001");
        for (String field : java.util.List.of("projectCodeId", "productMasterId", "ownerCompanyId")) {
            Map<String,Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(original, Map.class));
            facts.put(field, field.endsWith("Date") ? "2025-01-01" : "tampered");
            assertThrows(ServiceException.class, () -> service.applyChange(command("protect-"+field,3,
                    Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null)));
        }
        assertEquals(original,text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
    }

    @Test
    void missingImportedOwnershipCanBeExplicitlyCompletedAsOtherAfterApproval() {
        assertMissingOwnershipCompletion(false);
    }

    @Test
    void missingImportedOwnershipCanBeExplicitlyCompletedAsOwnAfterApproval() {
        assertMissingOwnershipCompletion(true);
    }

    private void assertMissingOwnershipCompletion(boolean ownProduct) {
        seedCurrentCertificate();
        Map<String, Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"), Map.class));
        facts.put("ownProduct", null);
        String original = JsonUtils.toJsonString(facts);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", original);
        facts.put("ownProduct", ownProduct);
        Long request = service.submitChangeForApproval(command("complete-ownership", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts), "PRODUCT_NAME", "Product B"),
                null, null, null, null));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals(original, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        service.approveChangeRequest(1L, 55L, request, "ownership-approved");
        Long snapshot = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001");
        Map<?, ?> approved = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=" + snapshot), Map.class);
        assertEquals(ownProduct, approved.get("ownProduct"));
        assertEquals("Product B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=" + snapshot));
        assertEquals(original, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
    }

    @Test
    void completedOwnershipAndExistingAssociationsCannotBeChanged() {
        seedCurrentCertificate();
        String original = text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001");
        Map<String, Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(original, Map.class));
        facts.put("ownProduct", !Boolean.TRUE.equals(facts.get("ownProduct")));
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command("change-ownership", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts)), null, null, null, null)));
        facts.put("ownProduct", null);
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command("clear-ownership", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts)), null, null, null, null)));
        assertEquals(original, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request"));
    }

    @Test
    void domesticProductionChangeRejectsUnidentifiedAndForeignEnterprise() {
        seedCurrentCertificate();
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED.getCode(), () -> service.applyChange(command(
                "unidentified-enterprise",3,Map.of("PRODUCTION_ADDRESS","New address"),null,true,
                "[{\"enterpriseName\":\"Invented\"}]",null)));
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED.getCode(), () -> service.applyChange(command(
                "foreign-enterprise",3,Map.of("PRODUCTION_ADDRESS","New address"),null,true,
                "[{\"enterpriseId\":99999,\"enterpriseName\":\"Other tenant\"}]",null)));
        assertEquals("Production",text("SELECT production_address FROM dcc_registration_certificate_snapshot WHERE id=3001"));
    }

    @Test
    void ceModelAdditionAndDeletionAreReadBackFromApprovedSnapshotAndHistory() {
        seedCurrentCertificate();
        Map<String,Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class));
        facts.put("certificateType","CE"); facts.put("modelSpecifications",java.util.List.of("SIM-CE-A"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",JsonUtils.toJsonString(facts));
        facts.put("modelSpecifications",java.util.List.of("SIM-CE-A","SIM-CE-B"));facts.put("changeDescription","本次增加B型号");
        Long request = service.submitChangeForApproval(command("ce-add-model",3,Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",request);
        service.approveChangeRequest(1L,55L,request,"ce-add-approved");
        Long snapshot = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001");
        assertEquals(java.util.List.of("SIM-CE-A","SIM-CE-B"),JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",snapshot),Map.class).get("modelSpecifications"));
        assertEquals("SIM-CE-A\nSIM-CE-B",text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id=?",snapshot));
        facts.put("modelSpecifications",java.util.List.of("SIM-CE-B"));facts.put("changeDescription","本次删除A型号");
        Integer revision = jdbcTemplate.queryForObject("SELECT row_version FROM dcc_registration_certificate WHERE id=1001",Integer.class);
        Long deletion = service.submitChangeForApproval(command("ce-delete-model",revision,Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",deletion);
        service.approveChangeRequest(1L,55L,deletion,"ce-delete-approved");
        Long finalSnapshot = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001");
        assertEquals(java.util.List.of("SIM-CE-B"),JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",finalSnapshot),Map.class).get("modelSpecifications"));
        assertEquals(java.util.List.of("SIM-CE-A","SIM-CE-B"),JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",snapshot),Map.class).get("modelSpecifications"));
        assertEquals("SIM-CE-B",text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id=?",finalSnapshot));
        assertEquals(2,count("SELECT COUNT(*) FROM dcc_registration_certificate_change_item WHERE item_type='CERTIFICATE_INFORMATION'"));
    }

    @Test
    void directlyEditedCertificateNumberKeepsClassificationAndUnchangedFacts() {
        seedCurrentCertificate();
        Map<String,Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class));
        Object expiry=facts.get("expiryDate"); Object classification=facts.get("classification");
        facts.put("certificateNo","NEW-NUMBER");
        var result=service.applyChange(command("direct-number",3,Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null));
        assertEquals("CERT-001",text("SELECT certificate_no FROM dcc_registration_certificate_version WHERE id=2001"));
        var saved=JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",result.resultingSnapshotId()),Map.class);
        assertEquals(classification,saved.get("classification")); assertEquals(expiry,saved.get("expiryDate"));
    }

    @Test
    void ceRevisionNumberEditProjectsNumberWithoutChangingClassificationOrMissingDates() {
        seedCurrentCertificate();
        Map<String,Object> facts=new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class));
        facts.put("certificateType","CE");facts.put("ceCertificates",java.util.List.of(Map.of("revision","1","certificateNo","CE-OLD")));
        facts.remove("firstObtainedDate");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",JsonUtils.toJsonString(facts));
        facts.put("ceCertificates",java.util.List.of(Map.of("revision","1","certificateNo","CE-NEW")));
        var result=service.applyChange(command("ce-rev-number",3,Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null));
        assertEquals("CERT-001",text("SELECT certificate_no FROM dcc_registration_certificate_version WHERE id=2001"));
        assertEquals("II",text("SELECT classification FROM dcc_registration_certificate_version WHERE id=2001"));
        assertEquals(LocalDate.of(2021,1,1),jdbcTemplate.queryForObject("SELECT first_obtained_date FROM dcc_registration_certificate WHERE id=1001",LocalDate.class));
        assertEquals("CE-NEW",JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",result.resultingSnapshotId()),Map.class).get("certificateNo"));
    }

    private DccRegistrationCertificateChangeCommand command(String key, Integer rowVersion,
                                                            Map<String, String> values, String other,
                                                            Boolean entrusted, String entrustedJson,
                                                            String voidReason) {
        return new DccRegistrationCertificateChangeCommand(1L, 99L, key, "trace-" + key, 1001L, rowVersion,
                LocalDate.of(2026, 8, 17), values, other, entrusted, entrusted == null ? null : !entrusted,
                entrustedJson, voidReason, changeFile(key));
    }

    private MockMultipartFile changeFile(String key) {
        return new MockMultipartFile("file", key + ".pdf", "application/pdf",
                RegistrationCertificateMaterialFixtures.pdf("change approval " + key));
    }

    @Test
    void historicalDateSupplementAppendsSnapshotWithoutChangingCurrentPointers() throws Exception {
        seedHistoricalCertificate();
        String before = text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001");
        Long request = service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "HIST-1", "TRACE-HIST", 2001L, 1,
                LocalDate.of(2021, 2, 1), "原始证件明确写明批准日期", 4001L);
        assertEquals(request, service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "HIST-1", "TRACE-HIST", 2001L, 1,
                LocalDate.of(2021, 2, 1), "原始证件明确写明批准日期", 4001L));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        assertThrows(ServiceException.class, () -> service.approveChangeRequest(1L, 99L, request, "SELF"));
        jdbcTemplate.execute("CREATE TRIGGER hist_no_snapshot_update BEFORE UPDATE ON dcc_registration_certificate_snapshot FOR EACH ROW CALL 'cn.iocoder.yudao.module.dcc.registrationcertificate.DccRegistrationCertificateChangeServiceTest$RejectSnapshotUpdate'");
        assertEquals(9001L, longValue("SELECT infra_file_id FROM dcc_registration_certificate_file WHERE id=4001"));
        assertEquals(9002L, longValue("SELECT f.infra_file_id FROM dcc_registration_certificate_access_request_file rf JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id WHERE rf.request_id=?", request));
        DccRegistrationCertificateChangeResult result;
        try { result = service.approveChangeRequest(1L, 88L, request, "APPROVE-HIST"); }
        finally { jdbcTemplate.execute("DROP TRIGGER hist_no_snapshot_update"); }
        assertEquals("APPLIED", result.status());
        assertEquals(before, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        assertEquals(2, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
        assertEquals(3002L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals("OLD", text("SELECT status FROM dcc_registration_certificate_version WHERE id=2001"));
        var expected = new LinkedHashMap<>(JsonUtils.parseObject(before, Map.class)); expected.put("approvalDate", "2021-02-01");
        assertEquals(expected, JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE version_id=2001 AND revision_no=2"), Map.class));
        assertEquals("Entrusted B", text("SELECT enterprise_name_snapshot FROM dcc_registration_certificate_snapshot_entrusted WHERE snapshot_id=?", result.resultingSnapshotId()));
        verify(historicalAccessPolicy, org.mockito.Mockito.never()).assertOldViewAllowed(eq(1L), eq(88L), eq(1001L), any());
        verify(historicalAccessPolicy, org.mockito.Mockito.atLeast(2)).assertOldViewAllowed(eq(1L), eq(99L), eq(1001L), any());
        org.mockito.Mockito.verifyNoInteractions(productCatalogRegistrationSyncService);
    }

    @Test
    void historicalDateSupplementRejectsCurrentWrongRevisionAndInvalidDate() throws Exception {
        seedHistoricalCertificate();
        assertThrows(ServiceException.class, () -> service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "BAD-REV", "T", 2001L, 2, LocalDate.of(2021,2,1), "依据", 4001L));
        assertThrows(ServiceException.class, () -> service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "BAD-DATE", "T", 2001L, 1, LocalDate.of(2021,4,1), "依据", 4001L));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET status='CURRENT' WHERE id=2001");
        assertThrows(ServiceException.class, () -> service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "BAD-STATE", "T", 2001L, 1, LocalDate.of(2021,2,1), "依据", 4001L));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
    }

    @Test
    void historicalDateSupplementRejectAndStaleApprovalKeepOriginalSnapshot() throws Exception {
        seedHistoricalCertificate();
        Long rejected = service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "HIST-REJECT", "T", 2001L, 1, LocalDate.of(2021,2,1), "依据", 4001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED', reject_reason='需核实依据' WHERE id=?", rejected);
        service.rejectChangeRequest(1L, 88L, rejected);
        Long next = service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "HIST-RETRY", "T", 2001L, 1, LocalDate.of(2021,2,1), "依据", 4001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", next);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET revision_no=2 WHERE id=3001");
        assertThrows(ServiceException.class, () -> service.approveChangeRequest(1L, 88L, next, "STALE"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
    }

    @Test
    void historicalDateSupplementRequiresStillValidRequesterAccessAtApproval() throws Exception {
        seedHistoricalCertificate();
        Long request = service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "HIST-EXPIRED", "T", 2001L, 1,
                LocalDate.of(2021,2,1), "依据", 4001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        org.mockito.Mockito.doThrow(new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT))
                .when(historicalAccessPolicy).assertOldViewAllowed(eq(1L), eq(99L), eq(1001L), any());
        assertThrows(ServiceException.class, () -> service.approveChangeRequest(1L, 88L, request, "EXPIRED"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
        assertEquals("PENDING_APPROVAL", text("SELECT status FROM dcc_registration_certificate_change WHERE approval_request_id=?", request));
    }

    public static class RejectSnapshotUpdate implements org.h2.api.Trigger {
        @Override public void fire(java.sql.Connection connection, Object[] oldRow, Object[] newRow) throws java.sql.SQLException {
            throw new java.sql.SQLException("Formal snapshots are append-only");
        }
    }

    private void seedHistoricalCertificate() throws Exception {
        seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString())).thenReturn(9002L, 9003L, 9004L);
        // Match MySQL's generated bound_file_unique_flag (the common H2 fixture uses a plain column).
        jdbcTemplate.execute("ALTER TABLE dcc_registration_certificate_file ADD COLUMN historical_bound_infra BIGINT GENERATED ALWAYS AS (CASE WHEN deleted=0 AND bound_at IS NOT NULL THEN infra_file_id ELSE NULL END)");
        jdbcTemplate.execute("CREATE UNIQUE INDEX historical_bound_infra_unique ON dcc_registration_certificate_file(tenant_id,historical_bound_infra)");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_version SET status='OLD' WHERE id=2001");
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET current_version_id=2002,current_snapshot_id=3002 WHERE id=1001");
        jdbcTemplate.update("INSERT INTO dcc_registration_certificate_snapshot_entrusted (tenant_id,snapshot_id,enterprise_id,enterprise_name_snapshot,sort_order) VALUES (1,3001,30,'Entrusted B',1)");
        var facts = new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"), Map.class));
        facts.put("approvalDate", null);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", JsonUtils.toJsonString(facts));
        byte[] bytes = RegistrationCertificateMaterialFixtures.pdf("original certificate approval 2021-02-01");
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET sha256=?,file_size=? WHERE id=4001", hash, bytes.length);
        var infra = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();
        infra.setId(9001L); infra.setConfigId(1L); infra.setPath("original.pdf");
        when(fileService.getFile(9001L)).thenReturn(infra);
        when(fileService.getFileContent(1L, "original.pdf")).thenReturn(bytes);
    }

    private void seedCurrentCertificate() {
        jdbcTemplate.update("INSERT INTO mdm_enterprise (id, enterprise_code, name, type, status, tenant_id, deleted) VALUES (30,'ENTRUST-30','Entrusted B','ENTRUSTED_PARTY','ENABLE',1,0)");
        if (count("SELECT COUNT(*) FROM mdm_enterprise WHERE tenant_id = 1 AND id = 10") == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mdm_enterprise
                        (id, enterprise_code, name, type, status, tenant_id, deleted)
                    VALUES (10, 'OWNER-10', 'Owner A', 'OWNED_COMPANY', 'ENABLE', 1, 0)
                    """);
        }
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate
                  (id, tenant_id, owner_company_id, product_master_id, project_code_id, first_obtained_date,
                   current_version_id, pending_version_id, current_snapshot_id, status, row_version)
                VALUES (1001, 1, 10, 20, 40, ?, 2001, NULL, 3001, 'ACTIVE', 3)
                """, LocalDate.of(2021, 1, 1));
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_version
                  (id, tenant_id, certificate_id, version_no, version_type, certificate_no,
                   approval_date, effective_date, expiry_date, classification, category_changed,
                   base_snapshot_id, status, formalized_at, formalized_by)
                VALUES (2001, 1, 1001, 1, 'INITIAL_CERTIFICATE', 'CERT-001',
                        ?, ?, ?, 'II', FALSE, NULL, 'CURRENT', ?, 99)
                """, LocalDate.of(2021, 2, 1), LocalDate.of(2021, 3, 1),
                LocalDate.of(2026, 8, 20), LocalDateTime.of(2021, 3, 1, 9, 0));
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_snapshot
                  (id, tenant_id, version_id, revision_no, product_name, registrant_name,
                   model_specification, structure_composition, intended_use, technical_requirements,
                   residence_address, production_address, entrusted_production, self_production,
                   entrusted_enterprises_json, effective_at, facts_json)
                VALUES (3001, 1, 2001, 1, 'Product A', 'Registrant', 'Model', 'Structure',
                        'Use', 'Requirements', 'Residence', 'Production', FALSE, TRUE, '[]', ?, ?)
                """, LocalDateTime.of(2021, 3, 1, 9, 0),DccRegistrationCertificateTestFacts.domestic(jdbcTemplate,2001L));
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_file
                  (id, tenant_id, owner_type, owner_id, file_kind, infra_file_id, original_name, mime_type,
                   file_size, sha256, status, bound_file_unique_flag, bound_at, bound_by)
                VALUES (4001, 1, 'VERSION', 2001, 'REGISTRATION_CERTIFICATE', 9001, 'cert.pdf',
                        'application/pdf', 128, 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                        'BOUND', 9001, ?, 99)
                """, LocalDateTime.of(2021, 3, 1, 9, 0));
    }

    private void assertCode(int code, Runnable runnable) {
        try {
            runnable.run();
        } catch (ServiceException exception) {
            assertEquals(code, exception.getCode());
            return;
        } catch (RuntimeException exception) {
            fail("expected ServiceException, got " + exception);
        }
        fail("expected ServiceException");
    }

    private String text(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, String.class, args);
    }

    private Long longValue(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private Long extractGeneratedId(Map<String, Object> keyMap) throws Exception {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        keyHolder.getKeyList().add(keyMap);
        Method method = DccRegistrationCertificateChangeService.class
                .getDeclaredMethod("extractGeneratedId", KeyHolder.class);
        method.setAccessible(true);
        return (Long) method.invoke(null, keyHolder);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DbTestConfiguration {

        @Bean
        DccRegistrationCertificateBusinessClock registrationCertificateBusinessClock() {
            return new DccRegistrationCertificateBusinessClock(
                    Clock.fixed(Instant.parse("2026-08-17T01:00:00Z"), ZoneId.of("Asia/Shanghai")));
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}
