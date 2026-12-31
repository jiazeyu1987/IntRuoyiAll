package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateRevocationGuard revocationGuard;
    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService historicalAccessPolicy;
    @Resource
    private DccRegistrationCertificateChangeService service;
    @Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper requestMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService entrustedNames;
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

    @MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator projectPrerequisites;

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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void changeWithoutProjectCanBeApprovedWithoutAddingAProject(boolean explicitNone) {
        seedCurrentCertificate();
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET project_code_id = NULL WHERE id = 1001");
        var facts = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id = 3001"), Map.class);
        facts.put("projectCodeIds", List.of());
        if (explicitNone) facts.put("noProjectCode", true);
        facts.remove("projectProduct");
        facts.remove("projectProducts");
        facts.remove("projectCode");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json = ? WHERE id = 3001",
                JsonUtils.toJsonString(facts));

        Long requestId = service.submitChangeForApproval(command("change-unassigned", 3,
                Map.of("PRODUCT_NAME", "Unassigned B"), null, null, null, null));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status = 'APPROVED' WHERE id = ?", requestId);
        service.approveChangeRequest(1L, 55L, requestId, "approve-unassigned");
        Long snapshotId = longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id = 1001 AND project_code_id IS NULL");
        assertEquals("Unassigned B", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId));
        var saved = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id = ?", snapshotId), Map.class);
        assertEquals(List.of(), saved.get("projectCodeIds"));
        assertEquals(explicitNone ? Boolean.TRUE : null, saved.get("noProjectCode"));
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
        assertEquals("第二类", detail.get("classification"));
        assertEquals("Product A", detail.get("productName"));
        assertEquals(text("SELECT name FROM mdm_enterprise WHERE tenant_id=1 AND id=10"),
                detail.get("ownerCompanyName"));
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
    void voidDomesticWithoutOptionalOriginalPreservesBusinessDate() {
        seedCurrentCertificate();
        jdbcTemplate.update("DELETE FROM dcc_registration_certificate_file WHERE id=4001");
        var request = command("void-domestic-no-file", 3, Map.of(), null, null, null, "验证撤销");
        assertEquals("VOIDED", service.voidCertificate(request, "123456").status());
        var detail = text("SELECT detail_json FROM dcc_registration_certificate_lifecycle_event WHERE certificate_id=1001 AND event_type='CERTIFICATE_VOIDED'");
        assertEquals(request.approvalDate(), JsonUtils.parseObject(detail, "approvalDate", LocalDate.class));
    }

    @Test
    void staleRevisionAndTopLevelVoidAreFailClosed() {
        seedCurrentCertificate();

        assertCode(REGISTRATION_CERTIFICATE_REVISION_CONFLICT.getCode(), () -> service.applyChange(command(
                "stale", 2, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null)));
        assertCode(REGISTRATION_CERTIFICATE_TOP_LEVEL_VOID_REASON_REQUIRED.getCode(), () -> service.voidCertificate(command(
                "void-no-reason", 3, Map.of(), null, null, null, " "), "123456"));

        DccRegistrationCertificateChangeResult result = assertDoesNotThrow(() -> service.voidCertificate(command(
                "void-ok", 3, Map.of(), null, null, null, "证书已依法作废"), "123456"));
        org.mockito.Mockito.verify(revocationGuard).verify(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq("123456"));

        assertEquals("VOIDED", result.status());
        org.mockito.Mockito.verifyNoInteractions(productCatalogRegistrationSyncService);
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate WHERE id = 1001"));
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate_version WHERE id = 2001"));
        assertEquals("VOIDED", text("SELECT status FROM dcc_registration_certificate_file WHERE id = 4001"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_lifecycle_event WHERE event_type = 'CERTIFICATE_VOIDED' AND certificate_id = 1001"));
    }

    @Test
    void withdrawalReleasesPendingChangeWithoutApplyingIt() {
        seedCurrentCertificate();
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString())).thenReturn(9002L, 9003L);
        Long id = service.submitChangeForApproval(command("withdraw-first", 3, Map.of("PRODUCT_NAME", "Product B"), null, null, null, null));
        var request = requestMapper.selectForDecision(1L, id);
        request.setStatus("WITHDRAWN");
        request.setWithdrawnAt(java.time.LocalDateTime.now());
        request.setWithdrawReason("资料有误");
        assertEquals(1, requestMapper.updateById(request));
        service.withdrawChangeRequest(1L, id);
        assertEquals(1, requestMapper.withdrawRequestedFiles(1L, id));
        assertEquals("WITHDRAWN", text("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id=?", id));
        assertEquals("WITHDRAWN", text("SELECT status FROM dcc_registration_certificate_change WHERE approval_request_id=?", id));
        Long next = service.submitChangeForApproval(command("after-withdrawal", 3, Map.of("PRODUCT_NAME", "Product C"), null, null, null, null));
        assertEquals("PENDING_APPROVAL", text("SELECT status FROM dcc_registration_certificate_change WHERE approval_request_id=?", next));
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
        verifyRejectedChangeResubmission(false, "CHANGE_APPROVAL");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"REGISTRATION_CERTIFICATE", "CHANGE_APPROVAL"})
    void rejectedCeChangeRetainsCurrentAndLegacyPrimaryFiles(String sourceKind) throws Exception {
        verifyRejectedChangeResubmission(true, sourceKind);
    }

    private void verifyRejectedChangeResubmission(boolean ce, String sourceKind) throws Exception {
        seedCurrentCertificate();
        if (ce) {
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                    text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
            facts.setCertificateType("CE"); facts.setClassification("Class IIa");
            jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", facts.toJson());
        }
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString())).thenReturn(9002L,9003L);
        Long source=service.submitChangeForApproval(command("rejected-source",3,Map.of("PRODUCT_NAME","Product B"),null,null,null,null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充材料',completed_at=TIMESTAMP '2026-08-17 10:00:00' WHERE id=?",source);
        service.rejectChangeRequest(1L,55L,source);
        Long sourceFile=longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?",source);
        String expectedKind = ce ? "REGISTRATION_CERTIFICATE" : "CHANGE_APPROVAL";
        assertEquals(expectedKind, text("SELECT file_kind FROM dcc_registration_certificate_file WHERE id=?", sourceFile));
        if (!expectedKind.equals(sourceKind)) {
            // 在 H2 还原旧版 CE 驳回记录，同一申请的原件和引用都使用旧分类。
            assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET file_kind=? WHERE id=?", sourceKind, sourceFile));
            assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request_file SET file_kind=? WHERE request_id=?", sourceKind, source));
        }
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
        assertEquals(sourceKind, text("SELECT file_kind FROM dcc_registration_certificate_file WHERE id=?", sourceFile));
        assertEquals(sourceKind, text("SELECT file_kind FROM dcc_registration_certificate_access_request_file WHERE request_id=?",source));
        assertEquals(expectedKind, text("SELECT file_kind FROM dcc_registration_certificate_access_request_file WHERE request_id=?",resubmitted));
        assertEquals(expectedKind, text("SELECT f.file_kind FROM dcc_registration_certificate_access_request_file rf JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id WHERE rf.request_id=?",resubmitted));
        assertEquals("rejected-source.pdf",text("SELECT f.original_name FROM dcc_registration_certificate_access_request_file rf JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id WHERE rf.request_id=?",resubmitted));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rejectedCeChangeKeepsEverySelectedLegacyCertificate(boolean withNewPrimary) throws Exception {
        seedCurrentCertificate();
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        facts.setCertificateType("CE"); facts.setClassification("Class IIa");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", facts.toJson());
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn(9002L, 9003L, 9004L, 9005L, 9006L);
        var first = changeFile("first");
        var second = changeFile("second");
        var changes = Map.of("PRODUCT_NAME", "Product B");
        var date = LocalDate.of(2026, 8, 17);
        Long source = service.submitChangeForApproval(new DccRegistrationCertificateChangeCommand(
                1L, 99L, "ce-multi", "trace-multi", 1001L, 3, date, changes, null, null, null, null, null,
                first, null, List.of(), List.of(), null, List.of(), List.of(second)));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充证书' WHERE id=?", source);
        service.rejectChangeRequest(1L, 55L, source);
        var originalIds = jdbcTemplate.queryForList("""
                SELECT business_file_id FROM dcc_registration_certificate_access_request_file
                 WHERE request_id=? ORDER BY business_file_id
                """, Long.class, source);
        assertEquals(2, originalIds.size());
        // 仅在内存库还原旧版变更申请，两份证书及申请关联过去都使用批件分类。
        assertEquals(2, jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_file SET file_kind='CHANGE_APPROVAL' WHERE id IN (?,?)
                """, originalIds.get(0), originalIds.get(1)));
        assertEquals(2, jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_access_request_file SET file_kind='CHANGE_APPROVAL' WHERE request_id=?
                """, source));
        for (var entry : Map.of(9002L, first, 9003L, second).entrySet()) {
            var infra = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();
            infra.setConfigId(1L);
            infra.setPath(entry.getValue().getOriginalFilename());
            when(fileService.getFile(entry.getKey())).thenReturn(infra);
            when(fileService.getFileContent(1L, infra.getPath())).thenReturn(entry.getValue().getBytes());
        }
        var retry = new DccRegistrationCertificateChangeCommand(1L, 99L, "ce-multi-retry", "trace-retry",
                1001L, 3, date, changes, null, null, null, null, null, withNewPrimary ? changeFile("new") : null,
                null, List.of(), List.of(), source, originalIds);
        Long request = service.submitChangeForApproval(retry);
        assertEquals(request, service.submitChangeForApproval(retry));
        String namesByKind = """
                SELECT f.original_name FROM dcc_registration_certificate_access_request_file rf
                  JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id AND f.tenant_id=rf.tenant_id
                  JOIN dcc_registration_certificate_change ch ON ch.id=f.owner_id AND ch.approval_request_id=rf.request_id
                 WHERE rf.request_id=? AND f.owner_type='CHANGE' AND rf.file_kind=f.file_kind
                   AND f.file_kind=? AND rf.status=? ORDER BY f.original_name
                """;
        var expected = withNewPrimary ? List.of("first.pdf", "new.pdf", "second.pdf") : List.of("first.pdf", "second.pdf");
        assertEquals(expected, jdbcTemplate.queryForList(namesByKind, String.class, request, "REGISTRATION_CERTIFICATE", "REQUESTED"));
        assertEquals(List.of("first.pdf", "second.pdf"), jdbcTemplate.queryForList(namesByKind, String.class, source, "CHANGE_APPROVAL", "REJECTED"));
        assertEquals(expected.size(), count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
        assertEquals(2, count("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE certificate_id=1001"));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void retryRejectsInconsistentFileCategoryOrChangeOwnerBeforeReadingContent(boolean wrongOwner) {
        seedCurrentCertificate();
        Long source = service.submitChangeForApproval(command("unmatched-source", 3, Map.of("PRODUCT_NAME", "Product B"),
                null, null, null, null));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='核实材料' WHERE id=?", source);
        service.rejectChangeRequest(1L, 55L, source);
        Long id = longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?", source);
        if (wrongOwner) {
            assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_file SET owner_id=99991 WHERE id=?", id));
        } else {
            assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request_file SET file_kind='CE_DOC' WHERE request_id=?", source));
        }
        var retry = new DccRegistrationCertificateChangeCommand(1L, 99L, "unmatched-retry", "trace", 1001L,
                3, LocalDate.of(2026, 8, 17), Map.of("PRODUCT_NAME", "Product B"), null, null, null, null, null,
                null, null, List.of(), List.of(), source, List.of(id));
        assertCode(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT.getCode(),
                () -> service.submitChangeForApproval(retry));
        verify(fileService, org.mockito.Mockito.never()).getFile(9002L);
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
    }

    @Test
    void rejectedHistoricalSupplementIsNotAnOrdinaryChangeSource() throws Exception {
        seedHistoricalCertificate();
        Long source = service.submitHistoricalApprovalDateSupplement(1L, 99L, 1001L, "historical-only", "trace", 2001L,
                1, LocalDate.of(2021, 2, 1), "历史批准日期补录", 4001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='核实旧证' WHERE id=?", source);
        service.rejectChangeRequest(1L, 55L, source);
        Long id = longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?", source);
        var retry = new DccRegistrationCertificateChangeCommand(1L, 99L, "retry-as-change", "trace-new", 1001L,
                3, LocalDate.of(2026, 8, 17), Map.of("PRODUCT_NAME", "Product B"), null, null, null, null, null,
                null, null, List.of(), List.of(), source, List.of(id));
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT.getCode(), () -> service.submitChangeForApproval(retry));
        verify(fileService, org.mockito.Mockito.never()).getFile(9002L);
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
        assertEquals("CHANGE_APPROVAL", text("SELECT file_kind FROM dcc_registration_certificate_file WHERE id=?", id));
        assertEquals("CHANGE_APPROVAL", text("SELECT file_kind FROM dcc_registration_certificate_access_request_file WHERE request_id=?", source));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void materialsOnlyChangeMergesOmittedAssociationsBeforeDtoSerialization(boolean historical) {
        var originalMapper = JsonUtils.getObjectMapper();
        // Match the server mapper, which includes explicit null properties.
        JsonUtils.init(originalMapper.copy().setDefaultPropertyInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS));
        try {
            seedCurrentCertificate();
            String read = "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?";
            var saved = new LinkedHashMap<String, Object>(JsonUtils.parseObject(text(read, 3001L), Map.class));
            saved.put("projectCodeIds", List.of(40));
            if (historical) {
                saved.put("catalogDetailIds", List.of(81, 82));
            } else {
                saved.put("projectProducts", List.of());
                saved.remove("projectProduct");
                saved.remove("catalogDetailIds");
            }
            var original = JsonUtils.toJsonString(saved);
            jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", original);
            var payload = new LinkedHashMap<>(saved);
            var protectedKeys = List.of("catalogDetailIds", "projectProducts", "projectProduct");
            protectedKeys.forEach(payload::remove);
            payload.remove("certificateStatus");
            java.util.function.Function<String, DccRegistrationCertificateChangeCommand> change = key ->
                    new DccRegistrationCertificateChangeCommand(1L, 99L, key, "trace", 1001L, 3,
                        LocalDate.of(2026, 8, 17), Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(payload)),
                        null, null, null, null, null, changeFile("decision"), null, List.of(), List.of(), null, List.of());
            if (historical) {
                payload.put("catalogDetailIds", List.of());
                assertThrows(ServiceException.class, () -> service.submitChangeForApproval(change.apply("forged-clear")));
                payload.remove("catalogDetailIds");
                payload.put("projectProducts", null);
                assertThrows(ServiceException.class, () -> service.submitChangeForApproval(change.apply("forged-null")));
                payload.remove("projectProducts");
            }
            var request = service.submitChangeForApproval(change.apply("materials-only"));
            assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
            jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
            var result = service.approveChangeRequest(1L, 55L, request, "approve");
            var after = JsonUtils.parseObject(text(read, result.resultingSnapshotId()), Map.class);
            for (String field : protectedKeys) assertEquals(saved.get(field), after.get(field), field);
            assertEquals(List.of(40), after.get("projectCodeIds"));
            assertEquals(original, text(read, 3001L));
        } finally {
            JsonUtils.init(originalMapper);
        }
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
        var fda=new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();fda.setCertificateType("FDA");fda.setOwnProduct(false);fda.setClassification("Class II");fda.setTradeName("产品");fda.setSubmissionType("PMA");fda.setKpNumber("P123");fda.setRegulationCode("21 CFR 880.XXXX");fda.setListingNumber("L123");fda.setListingDate(LocalDate.of(2026,1,1));fda.setCustomerHeld(false);fda.setApprovalLetterStatus("VALID");fda.setFactoryRegistrationStatus("ACTIVE");fda.setChangeDescription("历史说明");fda.setProjectCodeIds(List.of(40L));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",fda.toJson());
        var c = pmaChange(fda.toJson(), true, true);
        assertThrows(ServiceException.class,()->service.submitChangeForApproval(c));
        assertEquals(0,count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        fda.setChangeDescription("新增规格沿用原P号");
        for (boolean summary : List.of(true, false)) {
            var missing = pmaChange(fda.toJson(), summary, !summary);
            var failure = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(missing));
            assertTrue(failure.getMessage().contains(summary ? "Labeling" : "Summary"));
            assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
            assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
        }
        var updated = pmaChange(fda.toJson(), true, true);
        Long requestId = service.submitChangeForApproval(updated);
        org.junit.jupiter.api.Assertions.assertTrue(jdbcTemplate.queryForMap("SELECT approval_date FROM dcc_registration_certificate_change WHERE approval_request_id=?",requestId).get("approval_date") == null);
        String detail = text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?",requestId);
        org.junit.jupiter.api.Assertions.assertFalse(JsonUtils.parseObject(detail,Map.class).containsKey("approvalDate"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"EXEMPT", "PMA"})
    void leaving510kRemovesOnlyInactiveFieldsAndDoesNotReplaceApprovedEvidence(String submissionType) {
        var source = seed510k();
        source.setApprovalDate(LocalDate.of(2026, 1, 5));
        source.setFdaFileReferences(Map.of("FDA_SE_LETTER", List.of(4001L),
                "FDA_PRODUCT_DESCRIPTION_SUMMARY", List.of(4002L), "FDA_INDICATIONS_FOR_USE", List.of(4003L)));
        source.setRegistrationLink("https://example.com/approved");
        source.setCatalogDetailIds(List.of(719L, 720L));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", source.toJson());
        var target = DccRegistrationCertificateFacts.parse(source.toJson());
        target.setSubmissionType(submissionType);
        target.setChangeDescription("本次注册提交类型调整");
        if ("PMA".equals(submissionType)) target.setKpNumber("P260001");

        boolean pma = "PMA".equals(submissionType);
        if (!pma) {
            var invalid = assertThrows(ServiceException.class,
                    () -> service.submitChangeForApproval(pmaChange(target.toJson(), true, true)));
            assertTrue(invalid.getMessage().contains("仅可上传列名截图"));
        }
        var tampered = DccRegistrationCertificateFacts.parse(target.toJson());
        tampered.setFdaFileReferences(Map.of("FDA_SE_LETTER", List.of(7999L)));
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(pmaChange(tampered.toJson(), pma, pma)));
        var missing = JsonUtils.parseObject(target.toJson(), Map.class);
        missing.remove("registrationLink");
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(
                pmaChange(JsonUtils.toJsonString(missing), pma, pma)));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change"));
        Long request = service.submitChangeForApproval(pmaChange(target.toJson(), pma, pma));
        var detail = JsonUtils.parseObject(text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", request), Map.class);
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals(detail.get("factsJson"), ((Map<?, ?>)detail.get("draft")).get("factsJson"));
        assertEquals(detail.get("factsJson"), ((Map<?, ?>)detail.get("structuredValues")).get("CERTIFICATE_INFORMATION"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        var result = service.approveChangeRequest(1L, 55L, request, "leave-k-approved");
        String applied = text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", result.resultingSnapshotId());
        for (String json : List.of((String)detail.get("factsJson"), applied)) {
            var facts = DccRegistrationCertificateFacts.parse(json);
            assertEquals(submissionType, facts.getSubmissionType());
            assertEquals(null, facts.getFdaFileReferences());
            assertEquals(source.getRegistrationLink(), facts.getRegistrationLink());
            assertEquals(source.getProjectCodeIds(), facts.getProjectCodeIds());
            assertEquals(source.getCatalogDetailIds(), facts.getCatalogDetailIds());
            if ("EXEMPT".equals(submissionType)) {
                var record = JsonUtils.parseObject(json, Map.class);
                for (String key : List.of("kpNumber", "approvalDate", "approvalLetterStatus"))
                    assertTrue(!record.containsKey(key), key);
            } else {
                assertEquals("P260001", facts.getKpNumber());
                assertEquals(source.getApprovalDate(), facts.getApprovalDate());
                assertEquals("VALID", facts.getApprovalLetterStatus());
            }
        }
        var unchanged = DccRegistrationCertificateFacts.parse(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        assertEquals(source.getFdaFileReferences(), unchanged.getFdaFileReferences());
        assertEquals(source.getKpNumber(), unchanged.getKpNumber());
        assertEquals(3, count("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE id IN (4001,4002,4003) AND status='BOUND' AND owner_id=2001"));
    }

    private DccRegistrationCertificateChangeCommand pmaChange(String facts, boolean summary, boolean labeling) {
        return new DccRegistrationCertificateChangeCommand(1L, 99L, "fda-description", "trace-fda", 1001L,
                3, null, Map.of("CERTIFICATE_INFORMATION", facts), null, null, null, null, null,
                summary || labeling ? changeFile("approval") : null, null, List.of(), List.of(), null, List.of(), List.of(),
                summary ? List.of(changeFile("summary")) : List.of(),
                labeling ? List.of(changeFile("labeling")) : List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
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
    void automaticStatusCannotBeForgedOrUsedToOverwriteSpecialStatus() {
        seedCurrentCertificate();
        Map<String, Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"), Map.class));
        facts.put("certificateStatus", "EXPIRED");
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command("false-expiry", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts)), null, null, null, null)));
        facts.put("certificateStatus", "REVOKED");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", JsonUtils.toJsonString(facts));
        facts.remove("certificateStatus");
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(command("clear-revocation", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts)), null, null, null, null)));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"DOMESTIC,VALID", "CE,EXPIRED", "DOMESTIC,", "CE,"})
    void changeDoesNotRequireSubmittingDerivedValidity(String type, String originalStatus) {
        seedCurrentCertificate();
        Map<String, Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"), Map.class));
        facts.put("certificateType", type);
        if ("CE".equals(type)) facts.put("classification", "Class IIa");
        if (originalStatus == null) facts.remove("certificateStatus");
        else facts.put("certificateStatus", originalStatus);
        String original = JsonUtils.toJsonString(facts);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", original);
        facts.remove("certificateStatus");
        facts.put("remark", "补充证载信息");
        Long request = service.submitChangeForApproval(command("edit-derived", 3,
                Map.of("CERTIFICATE_INFORMATION", JsonUtils.toJsonString(facts)), null, null, null, null));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        var result = service.approveChangeRequest(1L, 55L, request, "edit-approved");
        var saved = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", result.resultingSnapshotId()));
        assertEquals("补充证载信息", saved.getRemark());
        assertEquals(false, saved.isExpired(LocalDate.of(2026, 8, 20)));
        assertEquals(true, saved.isExpired(LocalDate.of(2026, 8, 21)));
        assertEquals(original, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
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
    void domesticProductionChangeRejectsBlankNameAndForeignEnterprise() {
        seedCurrentCertificate();
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED.getCode(), () -> service.applyChange(command(
                "missing-name",3,Map.of("PRODUCTION_ADDRESS","New address"),null,true,
                "[{\"enterpriseName\":\"   \"}]",null)));
        assertCode(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED.getCode(), () -> service.applyChange(command(
                "foreign-enterprise",3,Map.of("PRODUCTION_ADDRESS","New address"),null,true,
                "[{\"enterpriseId\":99999,\"enterpriseName\":\"Other tenant\"}]",null)));
        assertEquals("Production",text("SELECT production_address FROM dcc_registration_certificate_snapshot WHERE id=3001"));
    }

    @Test
    void ceModelAdditionAndDeletionAreReadBackFromApprovedSnapshotAndHistory() {
        seedCurrentCertificate();
        Map<String,Object> facts = new LinkedHashMap<>(JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class));
        facts.put("certificateType","CE");facts.put("classification","Class IIa"); facts.put("modelSpecifications",java.util.List.of("SIM-CE-A"));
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
    void changeOnlyAcceptsAStandardClassificationForTheOriginalType() {
        seedCurrentCertificate();
        var facts = DccRegistrationCertificateFacts.parse(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        facts.setClassification("Class Im");
        var error = assertThrows(ServiceException.class, () -> service.applyChange(command("bad-class", 3,
                Map.of("CERTIFICATE_INFORMATION", facts.toJson()), null, null, null, null)));
        assertEquals("请选择当前注册证类型对应的产品分类", error.getMessage());
        facts.setClassification("第三类");
        var result = service.applyChange(command("new-class", 3, Map.of("CERTIFICATE_INFORMATION", facts.toJson()), null, null, null, null));
        assertEquals("第三类", DccRegistrationCertificateFacts.parse(text(
                "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", result.resultingSnapshotId())).getClassification());
        assertEquals("第二类", DccRegistrationCertificateFacts.parse(text(
                "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001")).getClassification());
    }

    @Test
    void unrelatedChangeCarriesForwardTheStandardNameWithoutRewritingHistory() {
        seedCurrentCertificate();
        var original = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"), Map.class);
        original.put("classification", "Ⅱ类");
        original.put("originalImportNote", "保留原始记录");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", JsonUtils.toJsonString(original));
        var result = service.applyChange(command("rename-class", 3, Map.of("PRODUCT_NAME", "改名"), null, null, null, null));
        var saved = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",
                result.resultingSnapshotId()), Map.class);
        assertEquals("第二类", saved.get("classification"));
        assertEquals("保留原始记录", saved.get("originalImportNote"));
        assertEquals("Ⅱ类", DccRegistrationCertificateFacts.parse(text(
                "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001")).getClassification());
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
        facts.put("certificateType","CE");facts.put("classification","Class IIa");facts.put("ceCertificates",java.util.List.of(Map.of("revision","1","certificateNo","CE-OLD")));
        facts.remove("firstObtainedDate");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",JsonUtils.toJsonString(facts));
        facts.put("ceCertificates",java.util.List.of(Map.of("revision","1","certificateNo","CE-NEW")));
        var result=service.applyChange(command("ce-rev-number",3,Map.of("CERTIFICATE_INFORMATION",JsonUtils.toJsonString(facts)),null,null,null,null));
        assertEquals("CERT-001",text("SELECT certificate_no FROM dcc_registration_certificate_version WHERE id=2001"));
        assertEquals("第二类",text("SELECT classification FROM dcc_registration_certificate_version WHERE id=2001"));
        assertEquals(LocalDate.of(2021,1,1),jdbcTemplate.queryForObject("SELECT first_obtained_date FROM dcc_registration_certificate WHERE id=1001",LocalDate.class));
        assertEquals("CE-NEW",JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",result.resultingSnapshotId()),Map.class).get("certificateNo"));
    }

    private cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts seed510k() {
        seedCurrentCertificate();
        var facts = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("FDA"); facts.setOwnProduct(false); facts.setProjectCodeIds(List.of(40L)); facts.setClassification("Class II"); facts.setTradeName("无");
        facts.setProductNameEn("Test Product"); facts.setProductCode("DQC");
        facts.setApprovalDate(LocalDate.of(2026,1,5));
        facts.setSubmissionType("TRADITIONAL_510K"); facts.setKpNumber("K260001"); facts.setRegulationCode("21 CFR 870");
        facts.setListingNumber("D1"); facts.setListingDate(LocalDate.of(2026,1,1)); facts.setCustomerHeld(false);
        facts.setApprovalLetterStatus("VALID"); facts.setFactoryRegistrationStatus("ACTIVE");
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001",facts.toJson());
        for (var entry : Map.of(4002L,"FDA_PRODUCT_DESCRIPTION_SUMMARY",4003L,"FDA_INDICATIONS_FOR_USE",4004L,"FDA_PRODUCT_DESCRIPTION_LABELING").entrySet())
            jdbcTemplate.update("INSERT INTO dcc_registration_certificate_file (id,tenant_id,owner_type,owner_id,file_kind,infra_file_id,original_name,mime_type,file_size,sha256,status,bound_at,bound_by) VALUES (?,1,'VERSION',2001,?,?,?,'application/pdf',128,?,'BOUND',?,99)",entry.getKey(),entry.getValue(),entry.getKey()+5000,entry.getValue()+".pdf","a".repeat(64),LocalDateTime.of(2026,1,1,9,0));
        return facts;
    }

    private DccRegistrationCertificateChangeCommand change510k(String key, Map<String,String> values, List<org.springframework.web.multipart.MultipartFile> summary) {
        return change510k(key, 3, values, summary);
    }

    private DccRegistrationCertificateChangeCommand change510k(String key, int rowVersion, Map<String,String> values,
            List<org.springframework.web.multipart.MultipartFile> summary) {
        return new DccRegistrationCertificateChangeCommand(1L,99L,key,"trace-"+key,1001L,rowVersion,null,values,null,null,null,null,null,null,
                null,List.of(),List.of(),null,List.of(),List.of(),summary,List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of());
    }

    private DccRegistrationCertificateChangeCommand kFiles(String key, int revision, Map<String,String> values,
            Long rejected, List<Long> retained, String... selected) {
        var kinds = List.of(selected);
        return new DccRegistrationCertificateChangeCommand(1L, 99L, key, "trace-" + key, 1001L, revision, null,
                values, null, null, null, null, null, kinds.contains("SE") ? changeFile("SE-" + key) : null,
                null, List.of(), List.of(), rejected, retained, List.of(),
                kinds.contains("Summary") ? List.of(changeFile("Summary-" + key)) : List.of(),
                kinds.contains("Labeling") ? List.of(changeFile("Labeling-" + key)) : List.of(),
                kinds.contains("Other") ? List.of(changeFile("Other-" + key)) : List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                kinds.contains("IFU") ? List.of(changeFile("IFU-" + key)) : List.of());
    }

    private DccRegistrationCertificateChangeCommand change510kAll(String key, int revision, Map<String,String> values) {
        return kFiles(key, revision, values, null, List.of(), "SE", "Summary", "IFU");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "TRADITIONAL_510K,Summary,IFU,SE Letter",
            "SPECIAL_510K,SE,IFU,510(k) Summary",
            "ABBREVIATED_510K,SE,Summary,Indications for Use"
    })
    void newKCannotUseOldFilesOrOtherAsTheMissingPart(String type, String first, String second, String missing) {
        var facts = seed510k();
        facts.setSubmissionType(type);
        facts.setKpNumber("K260002");
        facts.setChangeDescription("新号材料缺一类");
        var values = Map.of("CERTIFICATE_INFORMATION", facts.toJson());
        var invalid = kFiles("k-incomplete", 3, values, null, List.of(), first, second, "Other", "Labeling");
        var error = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(invalid));
        assertTrue(error.getMessage().contains(missing), error.getMessage());
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE certificate_id=1001"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE owner_type='CHANGE'"));
        org.mockito.Mockito.verifyNoInteractions(fileService);
    }

    @Test
    void newKAllFilesAndOptionalMaterialsFreezeTogetherWithoutDuplicateSubmit() {
        var facts = seed510k();
        facts.setKpNumber("K260002");
        facts.setChangeDescription("重新提交三件及其他附件");
        var command = kFiles("k-all", 3, Map.of("CERTIFICATE_INFORMATION", facts.toJson()), null, List.of(),
                "SE", "Summary", "IFU", "Other");
        Long request = service.submitChangeForApproval(command);
        assertEquals(request, service.submitChangeForApproval(command));
        assertEquals(4, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
        var detail = JsonUtils.parseObject(text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", request), Map.class);
        var set = (Map<?, ?>) detail.get("fdaFileReferences");
        assertEquals(java.util.Set.of("FDA_SE_LETTER", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_INDICATIONS_FOR_USE",
                "FDA_PRODUCT_DESCRIPTION_OTHER"), set.keySet());
        assertEquals(set, JsonUtils.parseObject((String) detail.get("factsJson"), Map.class).get("fdaFileReferences"));
        assertEquals("K260001", detail.get("sourceKpNumber"));
        assertEquals("K260002", detail.get("targetKpNumber"));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        var result = service.approveChangeRequest(1L, 55L, request, "k-all-approved");
        var applied = JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", result.resultingSnapshotId()), Map.class);
        assertEquals(set, applied.get("fdaFileReferences"));
        assertEquals(3, count("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE id IN (4001,4002,4003) AND status='BOUND' AND owner_id=2001"));
    }

    @Test
    void pendingOldStyleKChangeCannotBecomeEffectiveWithAnOriginalSeLetter() {
        var facts = seed510k();
        facts.setKpNumber("K260002");
        facts.setChangeDescription("新旧号混合快照不得生效");
        Long request = service.submitChangeForApproval(change510kAll("k-old-pending", 3, Map.of("CERTIFICATE_INFORMATION", facts.toJson())));
        var detail = JsonUtils.parseObject(text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", request), Map.class);
        ((Map) detail.get("fdaFileReferences")).put("FDA_SE_LETTER", List.of(4001L));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED',detail_json=? WHERE id=?",
                JsonUtils.toJsonString(detail), request);
        assertThrows(ServiceException.class, () -> service.approveChangeRequest(1L, 55L, request, "k-old-pending-approved"));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
    }

    @Test
    void oldIncompleteKChangeMayBeEditedWithoutRestoringCrossKAttachments() {
        var facts = seed510k();
        facts.setChangeDescription("仅替换 Summary");
        var request = service.submitChangeForApproval(change510k("legacy-summary", Map.of("CERTIFICATE_INFORMATION", facts.toJson()),
                List.of(changeFile("B2"))));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        var approved = service.approveChangeRequest(1L, 55L, request, "legacy-summary-approved");
        var summary = longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request);
        // Reproduce a historical snapshot where a changed K number retained both old VERSION ids.
        var refs = Map.of("FDA_SE_LETTER", List.of(4001L), "FDA_PRODUCT_DESCRIPTION_SUMMARY", List.of(summary),
                "FDA_INDICATIONS_FOR_USE", List.of(4003L));
        facts.setKpNumber("K260002");
        facts.setFdaFileReferences(refs);
        String legacy = facts.toJson();
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", legacy, approved.resultingSnapshotId());
        var next = service.submitChangeForApproval(change510k("legacy-name", 4, Map.of("PRODUCT_NAME", "New Product"), List.of()));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", next));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", next);
        var renamed = service.approveChangeRequest(1L, 55L, next, "legacy-approved");
        var after = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", renamed.resultingSnapshotId()));
        assertEquals(Map.of("FDA_PRODUCT_DESCRIPTION_SUMMARY", List.of(summary)), after.getFdaFileReferences());
        assertEquals(legacy, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", approved.resultingSnapshotId()));
    }

    @Test
    void rejectedNewKFilesAreReusableOnlyForTheirOwnTargetAndMustStillBeComplete() throws Exception {
        var facts = seed510k();
        facts.setKpNumber("K260002");
        facts.setChangeDescription("换号三类材料");
        var values = Map.of("CERTIFICATE_INFORMATION", facts.toJson());
        var originals = new LinkedHashMap<Long, byte[]>();
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenAnswer(call -> {
                    long id = 9201L + originals.size();
                    originals.put(id, call.getArgument(0));
                    return id;
                });
        var source = service.submitChangeForApproval(change510kAll("new-k-source", 3, values));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充说明' WHERE id=?", source);
        service.rejectChangeRequest(1L, 55L, source);
        var rows = jdbcTemplate.queryForList("""
                SELECT f.id, f.infra_file_id, f.original_name FROM dcc_registration_certificate_access_request_file rf
                  JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id
                 WHERE rf.request_id=? AND rf.status='REJECTED' ORDER BY f.id
                """, source);
        assertEquals(3, rows.size());
        var ids = new java.util.ArrayList<Long>();
        for (var row : rows) {
            ids.add(((Number) row.get("id")).longValue());
            String name = (String) row.get("original_name");
            var infra = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();
            infra.setConfigId(1L);
            infra.setPath(name);
            when(fileService.getFile(((Number) row.get("infra_file_id")).longValue())).thenReturn(infra);
            when(fileService.getFileContent(1L, name)).thenReturn(originals.get(((Number) row.get("infra_file_id")).longValue()));
        }
        for (String otherK : List.of("K260001", "K260003")) {
            facts.setKpNumber(otherK);
            var otherValues = Map.of("CERTIFICATE_INFORMATION", facts.toJson());
            assertCode(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT.getCode(),
                    () -> service.submitChangeForApproval(kFiles("retry-" + otherK, 3, otherValues, source, ids)));
        }
        var missing = assertThrows(ServiceException.class, () ->
                service.submitChangeForApproval(kFiles("retry-incomplete", 3, values, source, ids.subList(0, 2))));
        assertTrue(missing.getMessage().contains("重新上传"), missing.getMessage());
        var retry = kFiles("retry-complete", 3, values, source, ids);
        Long resubmitted = service.submitChangeForApproval(retry);
        assertEquals(resubmitted, service.submitChangeForApproval(retry));
        assertEquals(3, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND status='REQUESTED'", resubmitted));
        assertEquals(3, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND status='REJECTED'", source));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
    }

    @Test
    void rejectedIndicationsStillRequireTheCurrentDescriptionWhenRetained() throws Exception {
        var facts = seed510k();
        String unchanged = facts.toJson();
        facts.setChangeDescription("只替换适用范围文件");
        Map<String, String> changed = Map.of("CERTIFICATE_INFORMATION", facts.toJson());
        var indications = changeFile("C2");
        var first = new DccRegistrationCertificateChangeCommand(1L, 99L, "ifu-first", "trace-ifu-first",
                1001L, 3, null, changed, null, null, null, null, null, null,
                null, List.of(), List.of(), null, List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(indications));
        Long source = service.submitChangeForApproval(first);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='补充说明' WHERE id=?", source);
        service.rejectChangeRequest(1L, 55L, source);
        Long id = longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='FDA_INDICATIONS_FOR_USE'", source);
        var infra = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();
        infra.setConfigId(1L);
        infra.setPath("C2.pdf");
        when(fileService.getFile(9002L)).thenReturn(infra);
        when(fileService.getFileContent(1L, "C2.pdf")).thenReturn(indications.getBytes());

        var invalid = new DccRegistrationCertificateChangeCommand(1L, 99L, "ifu-invalid", "trace-ifu-invalid",
                1001L, 3, null, Map.of("CERTIFICATE_INFORMATION", unchanged), null, null, null, null,
                null, null, null, List.of(), List.of(), source, List.of(id));
        ServiceException error = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(invalid));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("本次变更描述"));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request WHERE certificate_id=1001"));
        var retry = new DccRegistrationCertificateChangeCommand(1L, 99L, "ifu-retry", "trace-ifu-retry",
                1001L, 3, null, changed, null, null, null, null, null, null, null, List.of(), List.of(), source, List.of(id));
        Long resubmitted = service.submitChangeForApproval(retry);
        assertEquals(resubmitted, service.submitChangeForApproval(retry));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='FDA_INDICATIONS_FOR_USE' AND status='REQUESTED'", resubmitted));
        assertEquals("REJECTED", text("SELECT status FROM dcc_registration_certificate_access_request_file WHERE request_id=?", source));
        assertEquals(3001L, longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
    }

    @Test
    void fdaSummaryReplacementFreezesReferencesAndUpdatesOnlyAfterApproval() {
        var facts=seed510k();
        var persisted = JsonUtils.parseObject(facts.toJson(), Map.class);
        persisted.put("catalogDetailIds", List.of(81, 82));
        persisted.put("projectProducts", List.of());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", JsonUtils.toJsonString(persisted));
        facts.setChangeDescription("只替换Summary");
        Long request=service.submitChangeForApproval(change510k("summary-only",Map.of("CERTIFICATE_INFORMATION",facts.toJson()),List.of(changeFile("B2"))));
        assertEquals(3001L,longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        var detail=JsonUtils.parseObject(text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?",request),Map.class);
        var references=(Map<?,?>)detail.get("fdaFileReferences");
        assertEquals(List.of(4001),references.get("FDA_SE_LETTER"));
        assertEquals(List.of(4003),references.get("FDA_INDICATIONS_FOR_USE"));
        assertEquals(false,references.containsKey("FDA_PRODUCT_DESCRIPTION_LABELING"));
        Long summary=longValue("SELECT f.id FROM dcc_registration_certificate_file f JOIN dcc_registration_certificate_access_request_file r ON r.business_file_id=f.id WHERE r.request_id=?",request);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",request);
        var result=service.approveChangeRequest(1L,55L,request,"summary-approved");
        var after=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",result.resultingSnapshotId()));
        assertEquals(List.of(81L, 82L), after.getCatalogDetailIds());
        assertEquals(List.of(), after.getProjectProducts());
        assertEquals(List.of(summary),after.getFdaFileReferences().get("FDA_PRODUCT_DESCRIPTION_SUMMARY"));
        assertEquals(List.of(4001L),after.getFdaFileReferences().get("FDA_SE_LETTER"));
        assertEquals(List.of(4003L),after.getFdaFileReferences().get("FDA_INDICATIONS_FOR_USE"));
        assertEquals("B2.pdf", text("SELECT original_name FROM dcc_registration_certificate_file WHERE id=?", summary));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE id=4002 AND status='BOUND' AND owner_type='VERSION' AND owner_id=2001"));
        assertEquals(null,cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001")).getFdaFileReferences());
    }

    @Test
    void fdaFieldChangeRetainsLatestSummaryAndNewKReplacesOnlyTheActiveSet() {
        var facts = seed510k();
        facts.setChangeDescription("只替换 Summary");
        Long first = service.submitChangeForApproval(change510k("replace-b2", Map.of("CERTIFICATE_INFORMATION", facts.toJson()), List.of(changeFile("B2"))));
        Long b2 = longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=?", first);
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", first));
        var replaced = service.approveChangeRequest(1L, 55L, first, "approve-b2");
        String frozen = text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", replaced.resultingSnapshotId());
        Long second = service.submitChangeForApproval(change510k("field-after-b2", 4, Map.of("PRODUCT_NAME", "New Product"), List.of()));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", second));
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", second));
        var renamed = service.approveChangeRequest(1L, 55L, second, "approve-field");
        var current = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", renamed.resultingSnapshotId()));
        var expected = Map.of("FDA_SE_LETTER", List.of(4001L), "FDA_PRODUCT_DESCRIPTION_SUMMARY", List.of(b2),
                "FDA_INDICATIONS_FOR_USE", List.of(4003L));
        assertEquals(expected, current.getFdaFileReferences());
        current.setKpNumber("K260002");
        current.setChangeDescription("更新 K 号，重新上传三类文件");
        Long third = service.submitChangeForApproval(change510kAll("new-k-after-b2", 5,
                Map.of("CERTIFICATE_INFORMATION", current.toJson())));
        var detail = JsonUtils.parseObject(text("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE id=?", third), Map.class);
        assertEquals("K260001", detail.get("sourceKpNumber"));
        assertEquals("K260002", detail.get("targetKpNumber"));
        assertEquals(renamed.resultingSnapshotId(), longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", third));
        var approved = service.approveChangeRequest(1L, 55L, third, "approve-new-k");
        var after = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", approved.resultingSnapshotId()));
        assertEquals("K260002", after.getKpNumber());
        Map<String, List<Long>> newKReferences = Map.of(
                "FDA_SE_LETTER", List.of(longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='FDA_SE_LETTER'", third)),
                "FDA_PRODUCT_DESCRIPTION_SUMMARY", List.of(longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='FDA_PRODUCT_DESCRIPTION_SUMMARY'", third)),
                "FDA_INDICATIONS_FOR_USE", List.of(longValue("SELECT business_file_id FROM dcc_registration_certificate_access_request_file WHERE request_id=? AND file_kind='FDA_INDICATIONS_FOR_USE'", third)));
        assertEquals(newKReferences, after.getFdaFileReferences());
        assertTrue(newKReferences.values().stream().flatMap(List::stream).noneMatch(expected.values().stream().flatMap(List::stream).toList()::contains));
        assertEquals(frozen, text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?", replaced.resultingSnapshotId()));
        assertEquals("New Product", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=?", approved.resultingSnapshotId()));
    }

    @Test
    void fdaFieldOnlyChangeAndRejectionDoNotRequireReuploadOrPolluteCurrentVersion() {
        seed510k();
        Long request=service.submitChangeForApproval(change510k("field-only",Map.of("PRODUCT_NAME","New Product"),List.of()));
        assertEquals(0,count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?",request));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='REJECTED',reject_reason='本地回归驳回' WHERE id=?",request);
        service.rejectChangeRequest(1L,55L,request);
        assertEquals(3001L,longValue("SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001"));
        assertEquals("Product A",text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=3001"));
    }

    @Test
    void fdaKNumberChangeIsAtomicAndForgedReferencesAreRejected() {
        var facts=seed510k(); facts.setKpNumber("K260002"); facts.setChangeDescription("更换K号");
        facts.setFdaFileReferences(Map.of("FDA_SE_LETTER",List.of(9999L)));
        assertThrows(ServiceException.class,()->service.submitChangeForApproval(change510k("forged",Map.of("CERTIFICATE_INFORMATION",facts.toJson()),List.of())));
        var forged = assertThrows(ServiceException.class, () -> service.submitChangeForApproval(
                change510kAll("forged-complete", 3, Map.of("CERTIFICATE_INFORMATION", facts.toJson()))));
        assertTrue(forged.getMessage().contains("材料引用"));
        facts.setFdaFileReferences(null);
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(
                change510k("K-new-missing",Map.of("CERTIFICATE_INFORMATION",facts.toJson()),List.of())));
        Long request=service.submitChangeForApproval(change510kAll("K-new",3,Map.of("CERTIFICATE_INFORMATION",facts.toJson())));
        assertEquals("K260001",JsonUtils.parseObject(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"),Map.class).get("kpNumber"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?",request);
        var result=service.approveChangeRequest(1L,55L,request,"K-approved");
        var after=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?",result.resultingSnapshotId()));
        assertEquals("K260002",after.getKpNumber());
        assertEquals(1, after.getFdaFileReferences().get("FDA_SE_LETTER").size());
        assertEquals(1, after.getFdaFileReferences().get("FDA_PRODUCT_DESCRIPTION_SUMMARY").size());
        assertEquals(1, after.getFdaFileReferences().get("FDA_INDICATIONS_FOR_USE").size());
        assertTrue(after.getFdaFileReferences().values().stream().flatMap(List::stream).noneMatch(id -> List.of(4001L,4002L,4003L).contains(id)));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void changeAttachmentsKeepSeparateCategoriesInApplicationAndBusinessFiles(boolean ce) {
        seedCurrentCertificate();
        if (ce) {
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                    text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
            facts.setCertificateType("CE"); facts.setClassification("Class IIa");
            jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", facts.toJson());
        }
        when(fileService.createFileAndReturnId(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn(9002L, 9003L, 9004L, 9005L, 9006L);
        var command = new DccRegistrationCertificateChangeCommand(1L, 99L, "category-change", "trace", 1001L, 3,
                LocalDate.of(2026, 8, 17), ce ? Map.of("PRODUCT_NAME", "Product B") : Map.of("MODEL_SPECIFICATION", "Model B"),
                null, null, null, null, null, changeFile("main"), null, List.of(), List.of(), null, List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                ce ? List.of(changeFile("doc1"), changeFile("doc2")) : List.of(),
                ce ? List.of(changeFile("ifu")) : List.of(), ce ? List.of(changeFile("other")) : List.of(),
                ce ? List.of() : List.of(changeFile("model1"), changeFile("model2")),
                ce ? List.of() : List.of(changeFile("technical")), ce ? List.of() : List.of(changeFile("other")), List.of());
        Long request = service.submitChangeForApproval(command);
        assertEquals(request, service.submitChangeForApproval(command));
        var expected = ce ? List.of("doc1.pdf:CE_DOC", "doc2.pdf:CE_DOC", "ifu.pdf:CE_IFU",
                "main.pdf:REGISTRATION_CERTIFICATE", "other.pdf:CE_OTHER_FILE")
                : List.of("main.pdf:CHANGE_APPROVAL", "model1.pdf:CHANGE_MODEL_SPECIFICATION", "model2.pdf:CHANGE_MODEL_SPECIFICATION",
                "other.pdf:CHANGE_OTHER_FILE", "technical.pdf:CHANGE_TECHNICAL_REQUIREMENTS");
        String files = """
                SELECT CONCAT(f.original_name, ':', f.file_kind) FROM dcc_registration_certificate_access_request_file rf
                  JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id AND f.tenant_id=rf.tenant_id
                  JOIN dcc_registration_certificate_change ch ON ch.id=f.owner_id AND ch.approval_request_id=rf.request_id
                 WHERE rf.request_id=? AND f.owner_type='CHANGE' AND rf.file_kind=f.file_kind
                   AND rf.status=? AND f.status='BOUND' ORDER BY f.original_name
                """;
        assertEquals(expected, jdbcTemplate.queryForList(files, String.class, request, "REQUESTED"));
        assertEquals(5, count("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE owner_type='CHANGE'"));
        assertEquals(5, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
        assertEquals("Model", text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        var result = service.approveChangeRequest(1L, 55L, request, "approve-types");
        assertEquals(expected, jdbcTemplate.queryForList(files, String.class, request, "APPROVED"));
        assertEquals(ce ? "Model" : "Model B", text("SELECT model_specification FROM dcc_registration_certificate_snapshot WHERE id=?", result.resultingSnapshotId()));
    }

    @Test
    void ceChangePrimaryCertificateKeepsCertificateCategoryInRequestAndHistory() {
        seedCurrentCertificate();
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                text("SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=3001"));
        facts.setCertificateType("CE"); facts.setClassification("Class IIa");
        facts.setCertificateNo("CE-ORIGINAL");
        facts.setApprovalDate(LocalDate.of(2021, 2, 1));
        var command = new DccRegistrationCertificateChangeCommand(1L, 99L, "ce-primary", "trace-ce-primary", 1001L, 3,
                LocalDate.of(2026, 8, 17), Map.of("PRODUCT_NAME", "Product CE"), null, null, null, null, null,
                changeFile("ce-primary"), List.of(), List.of(), List.of(), null, List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", facts.toJson());

        Long requestId = service.submitChangeForApproval(command);
        assertEquals("REGISTRATION_CERTIFICATE", text("SELECT file_kind FROM dcc_registration_certificate_file WHERE owner_type='CHANGE' AND owner_id=(SELECT id FROM dcc_registration_certificate_change WHERE approval_request_id=?)", requestId));
        assertEquals("REGISTRATION_CERTIFICATE", text("SELECT file_kind FROM dcc_registration_certificate_access_request_file WHERE request_id=?", requestId));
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

    private String filingFacts(String number, String date) {
        return JsonUtils.toJsonString(Map.of("certificateType", "DOMESTIC", "classification", "第一类",
                "ownProduct", true, "certificateNo", number, "approvalDate", date));
    }

    private DccRegistrationCertificateChangeCommand filingChange(String key, Map<String, String> changes) {
        int version = count("SELECT row_version FROM dcc_registration_certificate WHERE id=1001");
        boolean production = changes.containsKey("PRODUCTION_RELATION");
        return new DccRegistrationCertificateChangeCommand(1L, 99L, key, "trace-" + key, 1001L, version,
                null, changes, null, production ? true : null, production ? false : null,
                production ? "[{\"enterpriseId\":\"30\",\"enterpriseName\":\"Entrusted B\"}]" : null, null, null);
    }

    private Long approveFilingChange(String key, Map<String, String> changes) {
        String current = "SELECT current_snapshot_id FROM dcc_registration_certificate WHERE id=1001";
        Long previous = longValue(current);
        Long request = service.submitChangeForApproval(filingChange(key, changes));
        assertEquals(previous, longValue(current));
        assertEquals(0, count("SELECT COUNT(*) FROM dcc_registration_certificate_access_request_file WHERE request_id=?", request));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET status='APPROVED' WHERE id=?", request);
        Long result = service.approveChangeRequest(1L, 55L, request, key + "-approved").resultingSnapshotId();
        assertTrue(!previous.equals(result));
        assertEquals(result, longValue(current));
        assertEquals(1, count("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE approval_request_id=? AND approval_date IS NULL", request));
        return result;
    }

    @Test
    void filingUsesFourIndependentSnapshotChangesWithoutMutatingTheVersionOrLosingEnterprises() {
        seedCurrentCertificate();
        Map<String, Object> imported = new java.util.LinkedHashMap<>(
                JsonUtils.parseObject(filingFacts("备案-01", "2021-01-01"), Map.class));
        imported.put("classification", "Ⅰ类");
        imported.put("expiryDate", "2021-02-01");
        jdbcTemplate.update("""
                INSERT INTO dcc_project_code (id, product_master_id, project_name, project_code, status, tenant_id, deleted)
                VALUES (40, 20, 'Project 40', 'DCC-PROJ-40', 'ENABLED', 1, 0)
                """);
        imported.put("projectCodeIds", List.of(40L));
        imported.put("catalogDetailIds", List.of(81L,82L));
        String original = JsonUtils.toJsonString(imported);
        String snapshotSql = "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=?";
        jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=3001", original);
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(
                filingChange("filing-noop", Map.of("PRODUCT_NAME", "Product A"))));
        assertThrows(ServiceException.class, () -> service.submitChangeForApproval(
                filingChange("filing-hidden", Map.of("PRODUCTION_ADDRESS", "Another address"))));
        Long named = approveFilingChange("filing-name", Map.of("PRODUCT_NAME", "备案产品"));
        assertEquals("备案产品", text("SELECT product_name FROM dcc_registration_certificate_snapshot WHERE id=?", named));
        Long relation = approveFilingChange("filing-mode", Map.of("PRODUCTION_RELATION", "生产关系"));
        Long numbered = approveFilingChange("filing-number", Map.of("CERTIFICATE_INFORMATION", filingFacts("  备案-02  ", "2021-01-01")));
        Long dated = approveFilingChange("filing-date", Map.of("CERTIFICATE_INFORMATION", filingFacts("备案-02", "2021-01-02")));
        for (var id : List.of(relation, numbered, dated)) {
            assertEquals("Entrusted B", text("SELECT enterprise_name_snapshot FROM dcc_registration_certificate_snapshot_entrusted WHERE snapshot_id=? AND enterprise_id=30", id));
        }
        assertEquals("2021-01-01", JsonUtils.parseObject(text(snapshotSql, numbered), Map.class).get("approvalDate"));
        var latest = JsonUtils.parseObject(text(snapshotSql, dated), Map.class);
        assertEquals("2021-01-02", latest.get("approvalDate"));
        assertEquals("备案-02", latest.get("certificateNo"));
        assertEquals("[40]", latest.get("projectCodeIds").toString());
        assertEquals("[81, 82]", latest.get("catalogDetailIds").toString());
        assertEquals("第一类", latest.get("classification"));
        assertEquals(original, text(snapshotSql, 3001L));
        assertEquals("CERT-001", text("SELECT certificate_no FROM dcc_registration_certificate_version WHERE id=2001"));
        assertEquals(5, count("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot WHERE version_id=2001"));
        assertEquals(4, count("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE certificate_id=1001"));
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
                        ?, ?, ?, '第二类', FALSE, NULL, 'CURRENT', ?, 99)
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
