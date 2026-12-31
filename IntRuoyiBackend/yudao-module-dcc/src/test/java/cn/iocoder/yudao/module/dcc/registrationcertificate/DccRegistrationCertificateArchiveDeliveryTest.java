package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryServiceImpl;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateArchiveService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateDetail;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateEvidenceService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateFileDeliveryService.ZipItem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipInputStream;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVER_ROLE_CODE;
import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials.ORDER;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Local H2 business records and real in-memory multi-page PDFs. No external storage or service. */
// Keep the archive-only system_users schema out of the shared project and approval tests.
@TestPropertySource(properties =
        "spring.datasource.url=jdbc:h2:mem:dcc_archive_delivery;MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;")
@Import({ DccRegistrationCertificateFileDeliveryServiceImpl.class,
        DccRegistrationCertificateAccessPolicyService.class, DccRegistrationCertificateBusinessClock.class,
        DccRegistrationCertificateFileDeliveryServiceTest.DbTestConfiguration.class })
class DccRegistrationCertificateArchiveDeliveryTest extends BaseDbUnitTest {
    @Resource private JdbcTemplate jdbc;
    @Resource private DccRegistrationCertificateFileDeliveryService delivery;
    @Resource private DccRegistrationCertificateAccessPolicyService policy;
    @Resource private DccRegistrationCertificateBusinessClock clock;
    @MockitoBean private DccProjectCodeService projectCodeService;
    @MockitoBean private FileService fileService;
    @MockitoBean private PermissionApi permissionApi;
    @MockitoBean private DccRegistrationCertificateProductBindingService productBindings;
    private DccRegistrationCertificateArchiveService archive;
    private DccRegistrationCertificateDetail detail;

    @BeforeEach
    void prepare() {
        archive = new DccRegistrationCertificateArchiveService(jdbc,
                new DccRegistrationCertificateEvidenceService(jdbc), policy, clock);
        jdbc.execute("CREATE TABLE IF NOT EXISTS system_users(id BIGINT,tenant_id BIGINT,nickname VARCHAR(64),dept_id BIGINT,deleted TINYINT)");
        jdbc.update("""
                INSERT INTO dcc_registration_certificate(id,tenant_id,owner_company_id,current_version_id,current_snapshot_id,status)
                VALUES(501,1,20,601,701,'ACTIVE')
                """);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_version(id,tenant_id,certificate_id,version_no,version_type,status,formalized_at)
                VALUES(601,1,501,1,'INITIAL_CERTIFICATE','CURRENT',CURRENT_TIMESTAMP)
                """);
        detail = DccRegistrationCertificateDetail.builder().certificateId(501L).versionId(601L)
                .snapshotId(701L).status("CURRENT").build();
    }

    @Test
    void initialExpiryRecalculationPreservesArchiveAndRejectsUnrelatedMissingOrigins() throws Exception {
        insertSnapshot(701,601,1,"{\"certificateType\":\"DOMESTIC\",\"expiryDate\":\"2030-01-01\"}");
        document(1,"VERSION",601,"REGISTRATION_CERTIFICATE",pdf("original",1));
        var original = archive.load(1L,99L,detail);
        assertEquals(1, original.files().size());

        insertSnapshot(702,601,2,"{\"certificateType\":\"DOMESTIC\",\"expiryDate\":\"2029-12-31\"}");
        updatePointer(702);
        String audit = """
                INSERT INTO dcc_registration_certificate_audit
                (tenant_id,owner_company_id,certificate_id,version_id,snapshot_id,event_key,event_type,
                 actor_id,result,request_trace_id,detail_json,occurred_at)
                VALUES(1,20,501,601,702,?,'MODIFY_CERTIFICATE_ATTRIBUTES',?,'SUCCESS',?,?,CURRENT_TIMESTAMP)
                """;
        jdbc.update(audit, "DIRECT_CORRECTION:INITIAL_EXPIRY_20261229:701", 0, "INITIAL_EXPIRY_20261229:701", """
                {"mode":"DIRECT","migration":"20261229_dcc_registration_initial_expiry","snapshotId":701,
                 "actorId":0,"before":{"expiryDate":"2030-01-01"},"after":{"expiryDate":"2029-12-31"}}
                """);
        var updated = archive.load(1L,99L,detail);
        assertEquals(702L, updated.snapshotId());
        assertEquals(original.files(), updated.files());

        jdbc.update(audit, "DIRECT_CORRECTION:99:manual", 99, "manual", "{\"mode\":\"DIRECT\"}");
        var error = assertThrows(ServiceException.class, () -> archive.load(1L,99L,detail));
        assertEquals("修改记录缺少文件来源", error.getMessage());
    }

    private void manager() {
        when(permissionApi.hasAnyRoles(99L, APPROVER_ROLE_CODE)).thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L,"dcc:registration-certificate:access-request:approve")).thenReturn(true);
    }

    private static byte[] pdf(String marker, int pages) throws Exception {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            for (int n=1; n<=pages; n++) {
                var page = new PDPage();
                document.addPage(page);
                try (var stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(PDType1Font.HELVETICA, 14);
                    stream.newLineAtOffset(30, 740);
                    stream.showText(marker + "-" + n);
                    stream.endText();
                }
            }
            document.save(bytes);
            return bytes.toByteArray();
        }
    }

    private void document(long id, String owner, long ownerId, String kind, byte[] content) throws Exception {
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_file
                  (id,tenant_id,owner_type,owner_id,file_kind,infra_file_id,original_name,mime_type,file_size,sha256,status,bound_at,bound_by)
                VALUES(?,1,?,?,?,?,'same.PDF','application/pdf',?,?,'BOUND',CURRENT_TIMESTAMP,99)
                """,id,owner,ownerId,kind,1000+id,content.length,cn.hutool.crypto.digest.DigestUtil.sha256Hex(content));
        when(fileService.getFile(1000+id)).thenReturn(FileDO.builder().id(1000+id).configId(33L)
                .path("local-" + id).name("same.PDF").type("application/pdf").size((long)content.length).build());
        when(fileService.getFileContent(33L, "local-" + id)).thenReturn(content);
    }

    private void snapshot(int id, String type, String k, List<Long> files) {
        var facts = new java.util.LinkedHashMap<String,Object>();
        facts.put("certificateType", "FDA");
        facts.put("submissionType", type);
        facts.put("kpNumber", k);
        if (files != null) facts.put("fdaFileReferences", Map.of(ORDER.get(0),List.of(files.get(0)),
                ORDER.get(1),List.of(files.get(1)),ORDER.get(2),List.of(files.get(2))));
        insertSnapshot(id,601, id-700, JsonUtils.toJsonString(facts));
    }

    private void insertSnapshot(long id, long version, int revision, String json) {
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_snapshot
                  (id,tenant_id,version_id,revision_no,product_name,entrusted_production,self_production,entrusted_enterprises_json,effective_at,facts_json)
                VALUES(?,1,?,?,'Device',FALSE,FALSE,'[]',CURRENT_TIMESTAMP,?)
                """, id, version, revision, json);
    }

    private void change(long id, long before, long after, Long request, String status) {
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_change
                  (id,tenant_id,owner_company_id,certificate_id,source_version_id,source_snapshot_id,resulting_snapshot_id,
                   event_id,approval_request_id,approval_date,selected_change_types_json,selected_item_count,status,actor_id,applied_at)
                VALUES (?,1,20,501,601,?,?,?,?,'2025-04-09','["CERTIFICATE_INFORMATION"]',1,?,99,CURRENT_TIMESTAMP)
                """, id,before,after,id+1000,request,status);
    }

    private void initial(String type) throws Exception {
        snapshot(701,type,"K123456",null);
        document(1,"VERSION",601,"REGISTRATION_CERTIFICATE",pdf("K123456-A1",2));
        document(2,"VERSION",601,ORDER.get(1),pdf("K123456-B1",1));
        document(3,"VERSION",601,ORDER.get(2),pdf("K123456-C1",2));
    }

    private void updatePointer(long id) {
        detail.setSnapshotId(id);
        jdbc.update("UPDATE dcc_registration_certificate SET current_snapshot_id=? WHERE id=501",id);
    }

    private byte[] merge(long id, boolean historical, String key) {
        var selection = archive.requireSelection(1L,detail,id,historical);
        var result = delivery.downloadFdaPdf(1L,99L,detail,selection,historical,key,
                new DccRequestAuditContext("127.0.0.1","unit-test",key));
        assertEquals("application/pdf",result.contentType());
        assertEquals(selection.kpNumber() + "_510k.pdf",result.fileName());
        return result.bytes();
    }

    private static List<String> pages(byte[] bytes, int count) throws Exception {
        try (PDDocument document = PDDocument.load(bytes)) {
            assertEquals(count,document.getNumberOfPages());
            return new PDFTextStripper().getText(document).lines().map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }

    @ParameterizedTest
    @ValueSource(strings={"SPECIAL_510K","ABBREVIATED_510K","TRADITIONAL_510K"})
    void sameNamesPreserveRealPageOrderAndHistoricalBytes(String type) throws Exception {
        manager();
        initial(type);
        var original = List.of("K123456-A1-1","K123456-A1-2","K123456-B1-1","K123456-C1-1","K123456-C1-2");
        assertEquals(original,pages(merge(701,false,"created"),5));
        snapshot(702,type,"K123456",List.of(1L,4L,3L));
        change(11,701,702,null,"APPLIED");
        document(4,"CHANGE",11,ORDER.get(1),pdf("K123456-B2",2));
        document(5,"VERSION",601,"FDA_PRODUCT_DESCRIPTION_LABELING",pdf("LABEL",1));
        document(6,"VERSION",601,"FDA_PRODUCT_DESCRIPTION_OTHER",pdf("OTHER",1));
        updatePointer(702);
        var replaced = List.of("K123456-A1-1","K123456-A1-2","K123456-B2-1","K123456-B2-2","K123456-C1-1","K123456-C1-2");
        assertEquals(replaced,pages(merge(702,false,"changed"),6));
        assertThrows(ServiceException.class, () -> merge(701,false,"stale"));
        assertEquals(original,pages(merge(701,true,"history"),5));
        assertEquals(List.of("K123456-B2-1","K123456-B2-2"),pages(delivery.download(1L,99L,4L,"individual",
                new DccRequestAuditContext("127.0.0.1","test","individual")).bytes(),2));
        snapshot(703,type,"K123456",List.of(1L,4L,3L));
        change(12,702,703,null,"APPLIED");
        updatePointer(703);
        assertEquals(replaced,pages(merge(703,false,"fields"),6));
        snapshot(704,type,"K654321",List.of(7L,8L,9L));
        change(13,703,704,null,"APPLIED");
        document(7,"CHANGE",13,ORDER.get(0),pdf("K654321-A",1));
        document(8,"CHANGE",13,ORDER.get(1),pdf("K654321-B",1));
        document(9,"CHANGE",13,ORDER.get(2),pdf("K654321-C",2));
        updatePointer(704);
        assertEquals(List.of("K654321-A-1","K654321-B-1","K654321-C-1","K654321-C-2"),pages(merge(704,false,"new-k"),4));
        assertEquals(replaced,pages(merge(702,true,"history-k"),6));
        verify(fileService,never()).getFileContent(33L,"local-5");
        verify(fileService,never()).getFileContent(33L,"local-6");
        assertEquals(19,count("access_audit","result='SUCCESS'"));
        assertEquals(0,count("download_consumption","result='SUCCESS'"));
    }

    @Test
    void legacyCrossNumberReferencesIdentifyBothGapsAndPermitOnlyCompleteHistoricalDownload() throws Exception {
        manager();
        initial("TRADITIONAL_510K");
        snapshot(702, "TRADITIONAL_510K", "K654321", List.of(1L, 4L, 3L));
        change(11, 701, 702, null, "APPLIED");
        document(4, "CHANGE", 11, ORDER.get(1), pdf("K654321-B2", 1));
        updatePointer(702);
        var archived = archive.load(1L, 99L, detail);
        var current = archived.fdaSelections().stream().filter(s -> s.snapshotId().equals(702L)).findFirst().orElseThrow();
        assertEquals("K654321", current.kpNumber());
        assertEquals(List.of(4L), current.parts().stream().map(p -> p.fileId()).toList());
        assertEquals(2, current.errors().size());
        assertTrue(current.errors().stream().anyMatch(s -> s.contains("SE Letter") && s.contains("缺件")));
        assertTrue(current.errors().stream().anyMatch(s -> s.contains("Indications for Use") && s.contains("缺件")));
        assertThrows(ServiceException.class, () -> merge(702, false, "incomplete"));
        assertThrows(ServiceException.class, () -> merge(702, true, "incomplete-history"));
        assertThrows(ServiceException.class, () -> merge(701, false, "outdated"));
        verify(fileService, never()).getFileContent(any(), anyString());
        assertEquals(0, count("download_consumption", "result='SUCCESS'"));
        assertEquals(List.of("K123456-A1-1", "K123456-A1-2", "K123456-B1-1", "K123456-C1-1", "K123456-C1-2"),
                pages(merge(701, true, "original-k"), 5));
        verify(fileService, never()).getFileContent(33L, "local-4");
    }

    private int count(String table, String condition) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_" + table + " WHERE " + condition, Integer.class);
    }

    private void grant(long id) {
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_grant
                  (id,tenant_id,request_id,request_file_id,owner_company_id,certificate_id,business_file_id,
                   grantee_user_id,grant_type,grant_key,status,granted_at,expires_at,detail_json)
                VALUES (?,1,101,?,20,501,?,99,'DOWNLOAD',?,'ACTIVE',?,?,'{}')
                """,id,id,id,"file-" + id,clock.now().minusMinutes(1),clock.now().plusHours(1));
    }

    @Test
    void zipRequiresEveryGrantAndPreservesTheSelectedFilesAcrossRepeatedDownloads() throws Exception {
        initial("TRADITIONAL_510K");
        grant(1);
        var context = new DccRequestAuditContext("127.0.0.1", "unit-test", "zip");
        var first = new ZipItem(1L, detail, null);
        var items = List.of(first, new ZipItem(3L, detail, 701L));
        assertThrows(ServiceException.class, () -> delivery.downloadZip(1L, 99L, items, "denied", context));
        assertThrows(ServiceException.class, () -> delivery.downloadZip(1L, 99L, List.of(first, first), "duplicate", context));
        verifyNoInteractions(fileService);
        grant(3);
        for (int n = 0; n < 2; n++) {
            var bytes = delivery.downloadZip(1L, 99L, items, "zip-" + n, context);
            try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
                assertEquals("original-1/same.PDF", zip.getNextEntry().getName());
                assertArrayEquals(fileService.getFileContent(33L, "local-1"), zip.readAllBytes());
                assertEquals("original-2/same.PDF", zip.getNextEntry().getName());
                assertArrayEquals(fileService.getFileContent(33L, "local-3"), zip.readAllBytes());
                assertNull(zip.getNextEntry());
            }
        }
        assertEquals(4, count("access_audit", "result='SUCCESS'"));
        assertEquals(2, count("access_audit", "result='SUCCESS' AND business_file_id=3"));
        assertEquals(0, count("download_consumption", "result='SUCCESS'"));
        verify(fileService, never()).getFile(1002L);
    }

    @Test
    void zipWithInvalidSourceDoesNotRecordAnySuccess() throws Exception {
        initial("TRADITIONAL_510K");
        manager();
        var context = new DccRequestAuditContext("127.0.0.1", "unit-test", "wrong");
        var items = List.of(new ZipItem(1L, detail, null), new ZipItem(2L, detail, 702L));
        assertThrows(ServiceException.class, () -> delivery.downloadZip(1L, 99L, items, "wrong", context));
        assertEquals(0, count("access_audit", "result='SUCCESS'"));
        assertEquals(2, count("access_audit", "result='FAILURE'"));
    }

    @Test
    void historicalSingleDownloadPreservesOriginalNameAndAuditsSource() throws Exception {
        manager();
        initial("TRADITIONAL_510K");
        snapshot(702,"TRADITIONAL_510K","K123456",List.of(1L,4L,3L));
        change(7011,701,702,null,"APPLIED");
        document(4,"CHANGE",7011,ORDER.get(1),pdf("B2",2));
        jdbc.update("UPDATE dcc_registration_certificate_snapshot SET product_name='New Product' WHERE id=702");
        updatePointer(702);
        var context = new DccRequestAuditContext("127.0.0.1","unit-test","source");
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,2L,detail,702L,"bad-source",context));
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,4L,detail,701L,"bad-change",context));
        verifyNoInteractions(fileService);
        var initial = delivery.downloadAtSource(1L,99L,2L,detail,701L,"initial",context);
        assertEquals("same.PDF",initial.fileName());
        assertEquals(List.of("K123456-B1-1"),pages(initial.bytes(),1));
        assertEquals(1,count("access_audit","result='SUCCESS' AND detail_json LIKE '%sourceSnapshotId%701%'"));
        var changed = delivery.downloadAtSource(1L,99L,4L,detail,702L,"changed",context);
        assertEquals(List.of("B2-1","B2-2"),pages(changed.bytes(),2));
        assertEquals(delivery.download(1L,99L,2L,"latest",context).fileName(),changed.fileName());
        assertEquals(initial.fileName(),changed.fileName());
    }

    @Test
    void aSourceSnapshotCannotBypassFileGrantAndCertificateBoundaries() throws Exception {
        initial("SPECIAL_510K");
        var context = new DccRequestAuditContext("127.0.0.1","unit-test","denied");
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,2L,detail,701L,"no-grant",context));
        manager();
        detail.setCertificateId(502L);
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,2L,detail,701L,"wrong-cert",context));
        detail.setCertificateId(501L);
        detail.setVersionId(602L);
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,2L,detail,701L,"wrong-ver",context));
        verifyNoInteractions(fileService);
        assertEquals(0,count("access_audit","result='SUCCESS'"));
    }

    @Test
    void allThreeGrantsRequiredBeforeStorageAndReusableWithPerFileAudits() throws Exception {
        initial("TRADITIONAL_510K");
        grant(1);
        grant(2);
        clearInvocations(fileService);
        assertThrows(ServiceException.class, () -> merge(701,false,"missing"));
        verifyNoInteractions(fileService);
        assertEquals(0,count("download_consumption","result='SUCCESS'"));
        grant(3);
        assertEquals(5,pages(merge(701,false,"once"),5).size());
        assertEquals(3,count("access_audit","result='SUCCESS'"));
        assertEquals(5,pages(merge(701,false,"twice"),5).size());
        assertEquals(6,count("access_audit","result='SUCCESS'"));
        assertEquals(0,count("download_consumption","result='SUCCESS'"));
    }

    @Test
    void thirdFileAuditFailureRollsBackEarlierAudits() throws Exception {
        initial("TRADITIONAL_510K");
        grant(1);
        grant(2);
        grant(3);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_access_audit
                (tenant_id,business_file_id,actor_user_id,event_type,event_key,result,occurred_at,detail_json)
                VALUES(1,3,99,'DOWNLOAD','conflict:PDF:3:DOWNLOAD:SUCCESS','SUCCESS',CURRENT_TIMESTAMP,'{}')
                """);
        assertThrows(ServiceException.class, () -> merge(701,false,"conflict"));
        assertEquals(0,count("download_consumption","result='SUCCESS'"));
        assertEquals(1,count("access_audit","result='SUCCESS'"));
        assertEquals(3,count("access_audit","result='FAILURE'"));
        assertEquals(5,pages(merge(701,false,"next"),5).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"unreadable", "corrupt", "changed", "non-pdf", "stale", "encrypted", "empty-pages"})
    void incompleteOrChangedInputCannotProducePdf(String problem) throws Exception {
        initial("SPECIAL_510K");
        grant(1);
        grant(2);
        grant(3);
        switch (problem) {
            case "unreadable" -> when(fileService.getFileContent(33L,"local-3")).thenThrow(new IllegalStateException("offline"));
            case "corrupt" -> {
                byte[] bad = "not a PDF".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                jdbc.update("UPDATE dcc_registration_certificate_file SET file_size=?,sha256=? WHERE id=3",
                        bad.length,cn.hutool.crypto.digest.DigestUtil.sha256Hex(bad));
                when(fileService.getFileContent(33L,"local-3")).thenReturn(bad);
            }
            case "encrypted", "empty-pages" -> {
                try (var doc = new PDDocument(); var stream = new java.io.ByteArrayOutputStream()) {
                    if (problem.equals("encrypted")) {
                        doc.addPage(new PDPage());
                        doc.protect(new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy(
                                "owner", "reader", new org.apache.pdfbox.pdmodel.encryption.AccessPermission()));
                    }
                    doc.save(stream);
                    var bytes = stream.toByteArray();
                    jdbc.update("UPDATE dcc_registration_certificate_file SET file_size=?,sha256=? WHERE id=3",
                            bytes.length,cn.hutool.crypto.digest.DigestUtil.sha256Hex(bytes));
                    when(fileService.getFileContent(33L,"local-3")).thenReturn(bytes);
                }
            }
            case "changed" -> when(fileService.getFileContent(33L,"local-3")).thenReturn(pdf("Other",2));
            case "non-pdf" -> jdbc.update("UPDATE dcc_registration_certificate_file SET original_name='file.docx' WHERE id=3");
            case "stale" -> jdbc.update("UPDATE dcc_registration_certificate SET current_snapshot_id=702 WHERE id=501");
        }
        var failure = assertThrows(ServiceException.class, () -> merge(701,false,"failure"));
        if (problem.equals("encrypted")) assertTrue(failure.getMessage().contains("已加密"));
        if (problem.equals("empty-pages")) assertTrue(failure.getMessage().contains("没有可合并的页面"));
        assertEquals(0,count("download_consumption","result='SUCCESS'"));
        assertEquals(0,count("access_audit","result='SUCCESS'"));
    }

    @Test
    void ceHistoricalAndCurrentMainsCannotSwapEvenWithMatchingNames() throws Exception {
        manager();
        insertSnapshot(701,601,1,"{\"certificateType\":\"CE\",\"certificateNo\":\"CE-OLD\",\"approvalDate\":\"2024-06-19\"}");
        insertSnapshot(702,601,2,"{\"certificateType\":\"CE\",\"certificateNo\":\"CE-NEW\",\"approvalDate\":\"2025-04-09\"}");
        document(1,"VERSION",601,"REGISTRATION_CERTIFICATE",pdf("CE-OLD",1));
        document(2,"CHANGE",21,"REGISTRATION_CERTIFICATE",pdf("CE-NEW",1));
        change(21,701,702,null,"APPLIED");
        updatePointer(702);
        var context = new DccRequestAuditContext("127.0.0.1","unit-test","ce");
        var old = delivery.downloadAtSource(1L,99L,1L,detail,701L,"ce-old",context);
        var active = delivery.downloadAtSource(1L,99L,2L,detail,702L,"ce-new",context);
        assertEquals("same.PDF", old.fileName());
        assertEquals("same.PDF", active.fileName());
        assertEquals(List.of("CE-OLD-1"),pages(old.bytes(),1));
        assertEquals(List.of("CE-NEW-1"),pages(active.bytes(),1));
        assertThrows(ServiceException.class, () -> delivery.downloadAtSource(1L,99L,1L,detail,702L,"ce-cross",context));
    }

    @Test
    void archiveLinksFilelessApplicationsAndSnapshotsByBusinessIdentity() throws Exception {
        initial("SPECIAL_510K");
        snapshot(702,"SPECIAL_510K","K123456",List.of(1L,2L,3L));
        change(21,701,702,31L,"APPLIED");
        updatePointer(702);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_access_request
                (id,tenant_id,owner_company_id,certificate_id,requester_user_id,request_type,request_key,purpose,status,
                  requested_at,completed_at,detail_json)
                VALUES (31,1,20,501,99,'UPLOAD_CERTIFICATE','change','reason','APPROVED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,
                  '{"operation":"CHANGE_CERTIFICATE","sourceKpNumber":"K123456","targetKpNumber":"K123456"}'),
                  (32,1,20,501,99,'UPLOAD_CERTIFICATE','modify','reason','APPROVED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,
                   '{"operation":"MODIFY_CERTIFICATE_ATTRIBUTES","snapshotId":701}'),
                  (33,2,20,501,99,'UPLOAD_CERTIFICATE','other','reason','APPROVED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,
                   '{"operation":"MODIFY_CERTIFICATE_ATTRIBUTES","snapshotId":701}')
                """);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_change_item
                (tenant_id,change_id,item_type,before_value_json,after_value_json,sort_order)
                VALUES (1,21,'PRODUCT_NAME','{"value":"Previous"}','{"value":"Current"}',1)
                """);
        var result = archive.load(1L,99L,detail);
        assertEquals(2,result.applications().size());
        assertEquals("K123456",result.changes().get(0).targetKpNumber());
        assertEquals(1,result.changeItems().size());
        assertEquals(3,result.files().size());
        assertEquals(2,result.fdaSelections().size());
        assertEquals(List.of(1L,2L,3L),result.fdaSelections().get(1).parts().stream()
                .map(DccRegistrationCertificateFdaMaterials.Part::fileId).toList());
        assertThrows(ServiceException.class,() -> archive.load(2L,99L,detail));
    }

    @Test
    void oneChangePerIdKeepsPendingAndRejectedItemsOutsideFormalFilesAndPdfSelections() throws Exception {
        initial("SPECIAL_510K");
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_access_request
                (id,tenant_id,owner_company_id,certificate_id,requester_user_id,request_type,request_key,purpose,status,
                 requested_at,completed_at,reject_reason,detail_json)
                VALUES (35,1,20,501,99,'UPLOAD_CERTIFICATE','pending','reason','SUBMITTED',CURRENT_TIMESTAMP,NULL,NULL,
                  '{"operation":"CHANGE_CERTIFICATE","changeId":25}'),
                  (36,1,20,501,99,'UPLOAD_CERTIFICATE','rejected','reason','REJECTED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'wrong content',
                  '{"operation":"CHANGE_CERTIFICATE","changeId":26}')
                """);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_change
                  (id,tenant_id,owner_company_id,certificate_id,source_version_id,source_snapshot_id,
                   event_id,approval_request_id,selected_change_types_json,selected_item_count,status,actor_id)
                VALUES (25,1,20,501,601,701,1025,35,'["PRODUCT_NAME","CERTIFICATE_INFORMATION"]',2,'PENDING_APPROVAL',99),
                       (26,1,20,501,601,701,1026,36,'["PRODUCT_NAME"]',1,'REJECTED',99),
                       (27,1,20,501,602,702,1027,NULL,'["PRODUCT_NAME"]',1,'REJECTED',99)
                """);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_change_item
                (tenant_id,change_id,item_type,before_value_json,after_value_json,sort_order)
                VALUES (1,25,'PRODUCT_NAME','{"value":"Previous"}','{"value":"Requested"}',1),
                       (1,25,'CERTIFICATE_INFORMATION','{"value":"{}"}','{"value":"{}"}',2),
                       (1,26,'PRODUCT_NAME','{"value":"Previous"}','{"value":"Rejected"}',1),
                       (1,27,'PRODUCT_NAME','{"value":"Other"}','{"value":"Other version"}',1)
                """);
        document(4,"CHANGE",25,ORDER.get(1),pdf("PENDING",1));
        document(5,"CHANGE",26,ORDER.get(1),pdf("REJECTED",1));
        var result = archive.load(1L,99L,detail);
        assertEquals(2,result.applications().size());
        assertTrue(result.applications().stream().anyMatch(a -> Long.valueOf(36L).equals(a.get("id"))
                && "wrong content".equals(a.get("rejectReason"))));
        assertTrue(result.changes().isEmpty());
        assertEquals(List.of(25L,26L),result.unapprovedChanges().stream().map(c -> c.id()).toList());
        assertEquals(List.of(35L,36L),result.unapprovedChanges().stream().map(c -> c.requestId()).toList());
        assertEquals(List.of("PENDING_APPROVAL","REJECTED"),result.unapprovedChanges().stream().map(c -> c.status()).toList());
        assertTrue(result.unapprovedChanges().stream().allMatch(c -> c.resultingSnapshotId() == null));
        assertEquals(List.of(25L,25L,26L),result.changeItems().stream()
                .map(i -> ((Number)i.get("changeId")).longValue()).toList());
        assertEquals(3,result.files().size());
        assertEquals(List.of(1L,2L,3L),archive.requireSelection(1L,detail,701L,false).parts().stream()
                .map(DccRegistrationCertificateFdaMaterials.Part::fileId).toList());
    }

    @Test
    void domesticRenewalShowsDecisionsAndNewApprovalWithoutExposingVoidedSourceFiles() throws Exception {
        insertSnapshot(701,601,1,"{\"certificateType\":\"DOMESTIC\"}");
        document(1,"VERSION",601,"REGISTRATION_CERTIFICATE",pdf("original",1));
        change(41,701,701,null,"APPLIED");
        change(42,701,701,null,"APPLIED");
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_version(id,tenant_id,certificate_id,version_no,version_type,status,
                formalized_at,base_snapshot_id,approval_date) VALUES(602,1,501,2,'RENEWAL_CERTIFICATE','PENDING_EFFECTIVE',CURRENT_TIMESTAMP,701,'2025-04-09')
                """);
        insertSnapshot(702,602,1,"{\"certificateType\":\"DOMESTIC\"}");
        jdbc.update("UPDATE dcc_registration_certificate SET pending_version_id=602 WHERE id=501");
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_lifecycle_event(id,tenant_id,owner_company_id,certificate_id,
                  source_version_id,target_version_id,source_snapshot_id,target_snapshot_id,event_key,event_type,
                  event_sequence,detail_json,occurred_at)
                VALUES(801,1,20,501,601,602,701,702,'renew','RENEWAL_UPLOADED',2,
                  '{"voidOriginalCertificate":true,"voidChangeIds":[41]}',CURRENT_TIMESTAMP)
                """);
        var before = archive.load(1L,99L,detail);
        assertEquals(1,before.files().size());
        assertEquals(List.of(602L),before.relatedVersionIds());
        assertEquals(2,before.changes().size());
        change(43,701,701,null,"APPLIED");
        assertEquals(3,archive.load(1L,99L,detail).changes().size());
        jdbc.update("UPDATE dcc_registration_certificate_version SET status='VOIDED' WHERE id=601");
        jdbc.update("UPDATE dcc_registration_certificate_version SET status='CURRENT' WHERE id=602");
        jdbc.update("UPDATE dcc_registration_certificate_change SET status='VOIDED' WHERE id=41");
        jdbc.update("UPDATE dcc_registration_certificate SET current_version_id=602,pending_version_id=NULL WHERE id=501");
        insertSnapshot(703,602,2,"{\"certificateType\":\"DOMESTIC\",\"domesticChangeIds\":[42,43]}");
        updatePointer(703);
        detail.setVersionId(602L);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_lifecycle_event(id,tenant_id,owner_company_id,certificate_id,
                  source_version_id,target_version_id,source_snapshot_id,target_snapshot_id,event_key,event_type,
                  event_sequence,detail_json,occurred_at)
                VALUES(802,1,20,501,601,602,701,703,'activate','ACTIVATION_APPLIED',4,'{}',CURRENT_TIMESTAMP)
                """);
        jdbc.update("""
                INSERT INTO dcc_registration_certificate_activation_replay
                  (tenant_id,activation_event_id,source_event_id,certificate_id,source_sequence,applied_sequence,replay_result,detail_json)
                VALUES(1,802,1042,501,1,1,'APPLIED','{}'), (1,802,1043,501,3,2,'APPLIED','{}')
                """);
        document(2,"CHANGE",41,"CHANGE_APPROVAL",pdf("voided",1));
        byte[] retained = pdf("retained",1);
        document(3,"CHANGE",42,"CHANGE_APPROVAL",retained);
        document(4,"CHANGE",42,"CHANGE_OTHER_FILE",pdf("retained-attachment",1));
        change(44,701,701,null,"APPLIED");
        document(5,"CHANGE",44,"CHANGE_APPROVAL",pdf("not-retained",1));
        document(6,"CHANGE",43,"CHANGE_APPROVAL",pdf("deleted",1));
        jdbc.update("UPDATE dcc_registration_certificate_file SET deleted=1 WHERE id=6");
        var after = archive.load(1L,99L,detail);
        assertEquals(List.of(3L,4L),after.files().stream().map(row -> ((Number)row.get("id")).longValue()).toList());
        assertTrue(after.files().stream().allMatch(row -> ((Number)row.get("sourceSnapshotId")).longValue()==701L
                && !row.containsKey("activatedFacts") && !row.containsKey("latestFacts")));
        assertTrue(after.relatedVersionIds().isEmpty());
        assertEquals(702L,after.renewal().targetSnapshotId());
        assertEquals(703L,after.renewal().activatedSnapshotId());
        assertEquals("VOIDED",after.renewal().sourceStatus());
        assertEquals(List.of(41L),after.renewal().voidChangeIds());
        assertEquals(List.of(41L,42L,43L),after.domesticDecisions().stream()
                .map(DccRegistrationCertificateArchiveService.DomesticDecision::changeId).toList());
        assertEquals(List.of("VOIDED","APPLIED","APPLIED"),after.domesticDecisions().stream()
                .map(DccRegistrationCertificateArchiveService.DomesticDecision::status).toList());
        assertTrue(after.domesticDecisions().get(2).replayed());
        assertFalse(after.domesticDecisions().get(1).replayed());
        assertThrows(ServiceException.class,() -> policy.assertFilePreviewAllowed(1L,99L,501L,601L,clock.now()));
        var context = new DccRequestAuditContext("127.0.0.1","unit-test","retained-change");
        assertThrows(ServiceException.class,() -> delivery.downloadAtSource(1L,99L,3L,detail,701L,"no-grant",context));
        manager();
        for (long id : List.of(1L,2L,5L,6L)) {
            assertThrows(ServiceException.class,() -> delivery.download(1L,99L,id,"voided-"+id,context));
        }
        assertThrows(ServiceException.class,() -> delivery.downloadAtSource(1L,99L,3L,detail,703L,"wrong-snapshot",context));
        assertArrayEquals(retained, delivery.downloadAtSource(1L,99L,3L,detail,701L,"retained",context).bytes());
        insertSnapshot(704,602,3,"{\"certificateType\":\"DOMESTIC\",\"domesticChangeIds\":[44]}");
        jdbc.update("UPDATE dcc_registration_certificate_change SET resulting_snapshot_id=704 WHERE id=44");
        updatePointer(704);
        assertEquals(List.of(5L), archive.load(1L,99L,detail).files().stream()
                .map(row -> ((Number) row.get("id")).longValue()).toList());
        assertThrows(ServiceException.class,() -> delivery.download(1L,99L,3L,"withdrawn",context));
        assertNotNull(delivery.download(1L,99L,5L,"late-approved-retained",context).bytes());
    }
}
