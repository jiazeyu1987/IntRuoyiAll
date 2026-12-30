package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadSubmitReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadDraftService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateUploadDraftServiceTest {
    private DccRegistrationCertificateUploadDraftService drafts;
    private DccRegistrationCertificateUploadService uploads;
    private TransactionTemplate tx;
    private JdbcTemplate jdbc;
    private MockMultipartFile file;
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + id + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        jdbc.execute("""
                CREATE TABLE dcc_registration_certificate_upload_draft (
                id VARCHAR(36) PRIMARY KEY, tenant_id BIGINT, owner_user_id BIGINT, revision INT,
                save_key VARCHAR(36), form_json TEXT, submitted_request_id BIGINT, submit_key VARCHAR(128),
                update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE dcc_registration_certificate_upload_draft_file (
                id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT, draft_id VARCHAR(36), slot_name VARCHAR(64),
                original_name VARCHAR(512), mime_type VARCHAR(255), file_size BIGINT, content BLOB)
                """);
        uploads = mock(DccRegistrationCertificateUploadService.class);
        drafts = new DccRegistrationCertificateUploadDraftService(jdbc, uploads);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        file = new MockMultipartFile("file", "evidence.png", "image/png", bytes.toByteArray());
    }

    private String form(String type) {
        return """
                {"companyId":8,"productName":"draft","facts":{"certificateType":"%s","projectCodeIds":[7,9],%s"ownProduct":false}}
                """.formatted(type, switch (type) {
                    case "FDA" -> "\"submissionType\":\"EXEMPT\",";
                    case "CE" -> "\"ceCertificates\":[{\"revision\":\"A\",\"certificateNo\":\"123\",\"issueDate\":\"2026-03-01\"},{\"revision\":\"B\",\"certificateNo\":\"456\",\"issueDate\":\"2026-05-07\"}],";
                    default -> "\"classification\":\"第三类\",";
                });
    }

    @Test
    void domesticDraftRecomputesExpiryAndClearsItWhenEffectiveDateIsRemoved() {
        String input = """
                {"companyId":8,"facts":{"certificateType":"DOMESTIC","classification":"第三类",
                "approvalDate":"2025-06-30","effectiveDate":"2026-06-19","expiryDate":"2030-06-29"}}
                """;
        var saved = drafts.save(1L, 2L, id, 0, UUID.randomUUID(), input, List.of(), Map.of());
        assertEquals(java.time.LocalDate.of(2031, 6, 18), saved.form().facts().getExpiryDate());
        var partial = drafts.save(1L, 2L, id, 1, UUID.randomUUID(),
                input.replace("\"2026-06-19\"", "null"), List.of(), Map.of());
        assertNull(partial.form().facts().getExpiryDate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOMESTIC", "CE", "FDA"})
    void partialFormsStayPrivateAndSubmitOnce(String type) throws Exception {
        var key = UUID.randomUUID();
        var slot = "FDA".equals(type) ? "fdaListingFiles" : "file";
        long startedAt = System.currentTimeMillis() / 1000 * 1000;
        var first = tx.execute(status -> drafts.save(1L, 2L, id, 0, key, form(type), null, Map.of(slot, List.of(file))));
        assertNotNull(first);
        Long fileId = first.files().get(0).id();
        assertEquals(fileId, drafts.save(1L, 2L, id, 0, key, form(type), null, Map.of(slot, List.of(file))).files().get(0).id());
        assertEquals(1, drafts.list(1L, 2L).size());
        long updatedAt = drafts.list(1L, 2L).get(0).updatedAt();
        assertTrue(updatedAt >= startedAt && updatedAt <= System.currentTimeMillis(), "草稿更新时间必须是毫秒时间戳");
        assertTrue(drafts.list(1L, 3L).isEmpty());
        assertTrue(drafts.list(2L, 2L).isEmpty());
        assertThrows(ServiceException.class, () -> drafts.get(1L, 3L, id));
        assertThrows(ServiceException.class, () -> drafts.file(2L, 2L, id, fileId));
        assertThrows(ServiceException.class, () -> drafts.file(1L, 3L, id, fileId));
        assertThrows(ServiceException.class, () -> drafts.save(1L, 3L, id, 1, UUID.randomUUID(), form(type), null, Map.of()));
        assertThrows(ServiceException.class, () -> tx.execute(status -> drafts.save(1L, 2L, UUID.randomUUID(), 0,
                UUID.randomUUID(), form(type), List.of(fileId), Map.of())));
        var edited = drafts.save(1L, 2L, id, 1, UUID.randomUUID(), form(type).replace("draft", "edited"), List.of(fileId), Map.of());
        assertEquals(2, edited.revision());
        assertEquals("edited", drafts.get(1L, 2L, id).form().productName());
        assertEquals(1, drafts.list(1L, 2L).size());
        assertThrows(ServiceException.class, () -> drafts.save(1L, 2L, id, 1, UUID.randomUUID(), form(type), null, Map.of()));
        assertArrayEquals(file.getBytes(), drafts.file(1L, 2L, id, fileId).getBytes());
        assertEquals(List.of(7L, 9L), edited.form().facts().getProjectCodeIds());
        if ("CE".equals(type)) {
            var ce = drafts.get(1L, 2L, id).form().facts().getCeCertificates();
            assertEquals("123", ce.get(0).getCertificateNo());
            assertEquals("2026-03-01", ce.get(0).getIssueDate().toString());
            assertEquals("456", ce.get(1).getCertificateNo());
            assertEquals("2026-05-07", ce.get(1).getIssueDate().toString());
        }
        verify(uploads, atLeastOnce()).validateDraftScope(1L, 2L, 8L, List.of(7L, 9L), null);
        var input = new DccRegistrationCertificateUploadSubmitReqVO();
        input.setDraftId(id);
        input.setDraftRevision(2);
        input.setFactsJson(edited.form().facts().toJson());
        input.setDraftFileIds(List.of(fileId));
        assertThrows(ServiceException.class, () -> drafts.prepareSubmission(1L, 3L, input, "submit"));
        assertThrows(ServiceException.class, () -> drafts.prepareSubmission(2L, 2L, input, "submit"));
        input.setDraftFileIds(List.of(fileId + 1));
        assertThrows(ServiceException.class, () -> drafts.prepareSubmission(1L, 2L, input, "submit"));
        input.setDraftFileIds(List.of(fileId));
        assertThrows(ServiceException.class, () -> tx.execute(status -> {
            assertNull(drafts.prepareSubmission(1L, 2L, input, "submit"));
            DccRegistrationCertificateFacts.parse(input.getFactsJson()).validateCreation();
            return null;
        }));
        assertEquals(2, drafts.get(1L, 2L, id).revision());
        var attached = "FDA".equals(type) ? input.getFdaListingFiles().get(0) : input.getFile();
        assertArrayEquals(file.getBytes(), attached.getBytes());
        tx.executeWithoutResult(status -> {
            drafts.markSubmitted(1L, 2L, id, 2, "submit", 10L);
            status.setRollbackOnly();
        });
        assertArrayEquals(file.getBytes(), drafts.file(1L, 2L, id, fileId).getBytes());
        tx.executeWithoutResult(status -> drafts.markSubmitted(1L, 2L, id, 2, "submit", 10L));
        assertEquals(10L, drafts.prepareSubmission(1L, 2L, input, "submit"));
        assertThrows(ServiceException.class, () -> drafts.prepareSubmission(1L, 2L, input, "another"));
        assertThrows(ServiceException.class, () -> drafts.get(1L, 2L, id));
        assertTrue(drafts.list(1L, 2L).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_upload_draft_file", Integer.class));
    }

    @Test
    void switchingTypesCannotCarryFilesAndBadUploadsRollback() {
        var first = drafts.save(1L, 2L, id, 0, UUID.randomUUID(), form("CE"), null, Map.of("file", List.of(file)));
        Long original = first.files().get(0).id();
        assertThrows(ServiceException.class, () -> drafts.save(1L, 2L, id, 1, UUID.randomUUID(), form("DOMESTIC"), List.of(original), Map.of()));
        var corrupt = new MockMultipartFile("file", "invalid.png", "image/png", new byte[] {1, 2});
        assertThrows(ServiceException.class, () -> tx.execute(status -> drafts.save(1L, 2L, id, 1, UUID.randomUUID(),
                form("CE"), List.of(), Map.of("file", List.of(corrupt)))));
        assertEquals(original, drafts.get(1L, 2L, id).files().get(0).id());
        assertThrows(ServiceException.class, () -> tx.execute(status -> drafts.save(1L, 2L, id, 1, UUID.randomUUID(),
                form("FDA"), null, Map.of("fdaSummaryFiles", List.of(file)))));
        assertEquals(1, drafts.get(1L, 2L, id).revision());
    }

    @Test
    void independentlyResumesAllThreeTypesAndPma() {
        for (String type : List.of("CE","DOMESTIC","FDA")) {
            drafts.save(1L, 2L, UUID.randomUUID(), 0, UUID.randomUUID(), form(type), null, Map.of());
        }
        drafts.save(1L, 2L, id, 0, UUID.randomUUID(), form("FDA").replace("EXEMPT","PMA"), null, Map.of());
        assertEquals(4, drafts.list(1L, 2L).size());
        assertEquals("PMA", drafts.get(1L, 2L, id).form().facts().getSubmissionType());
    }
}
