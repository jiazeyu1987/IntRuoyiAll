package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.MesProductionReleaseController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleasePageReqVO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import jakarta.annotation.Resource;
import javax.sql.DataSource;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MesPqcReleasePageRoundOwnershipTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;
    private static final long ACTOR_USER_ID = 900L;

    @Resource
    private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;

    @Resource
    private MesProEdhrNonconformanceReviewMapper reviewMapper;

    @Resource
    private DataSource dataSource;

    private JdbcTemplate jdbcTemplate;
    private PqcReleasePageFixture pageFixture;

    private MesPqcProductionReleaseServiceImpl service;

    @BeforeEach
    void setUpRoundFixture() {
        jdbcTemplate = new JdbcTemplate(dataSource);
        pageFixture = new PqcReleasePageFixture(jdbcTemplate);
        jdbcTemplate.execute("CREATE DOMAIN IF NOT EXISTS UNSIGNED AS BIGINT");
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS mes_pro_edhr_nonconformance_review (
                    id BIGINT PRIMARY KEY,
                    review_code VARCHAR(64),
                    source_type VARCHAR(32) NOT NULL,
                    source_id BIGINT NOT NULL,
                    active_order_id BIGINT NOT NULL,
                    batch_execution_id BIGINT,
                    batch_execution_code VARCHAR(64),
                    work_order_id BIGINT,
                    work_order_code VARCHAR(128),
                    batch_code VARCHAR(128),
                    previous_batch_status INT,
                    previous_work_order_temporary_frozen BOOLEAN,
                    review_status VARCHAR(32) NOT NULL,
                    disposition VARCHAR(64),
                    nonconformance_reason VARCHAR(500),
                    review_material_url VARCHAR(1024),
                    review_material_file_id BIGINT,
                    review_materials_json CLOB,
                    review_opinion VARCHAR(500),
                    qa_signature VARCHAR(500),
                    qa_user_id BIGINT,
                    qa_reviewer_user_id BIGINT,
                    frozen_at TIMESTAMP,
                    closed_at TIMESTAMP,
                    unfrozen_at TIMESTAMP,
                    voided_at TIMESTAMP,
                    trace_snapshot_json CLOB,
                    remark VARCHAR(500),
                    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    creator VARCHAR(64) DEFAULT '',
                    updater VARCHAR(64) DEFAULT '',
                    deleted BIT NOT NULL DEFAULT FALSE,
                    tenant_id BIGINT NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.update("DELETE FROM mes_pro_edhr_nonconformance_review");
        seedApplicationAndTask(1L);
        insertReview(101L, 1001L, 1001L, "closed", "rework", "first-round rework",
                LocalDateTime.of(2026, 9, 1, 10, 0), LocalDateTime.of(2026, 9, 2, 10, 0));
        service = new MesPqcProductionReleaseServiceImpl(
                applicationMapper, null, null, null, null, null, null, null, null, null,
                reviewMapper, Clock.systemUTC());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "candidateResolver",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver.class));
    }

    @AfterEach
    void cleanRoundApplications() {
        pageFixture.close();
        for (long id = 1L; id <= 7L; id++) {
            jdbcTemplate.update("DELETE FROM mes_pro_process_pool_active_order_release_application "
                    + "WHERE id = ? AND tenant_id = ? AND request_idempotency_key = ?",
                    id, TENANT_ID, "request-" + id);
        }
    }

    @Test
    void pageUsesTheProjectsPublishedFileEvenWhenTheOrderVersionHasNoFile() {
        seedApplicationAndTask(3L);
        seedApplicationAndTask(4L);
        seedApplicationAndTask(5L);
        jdbcTemplate.update("""
                INSERT INTO dcc_project_code (id, tenant_id, project_code, project_name, status)
                VALUES (81, 1, 'ID', '压力泵', 'ENABLE'), (86, 1, 'ABC', '未上传文件的项目', 'ENABLE')
                """);
        jdbcTemplate.update("""
                INSERT INTO mes_qa_inspection_regulation
                    (id, tenant_id, dcc_project_code_id, owner_module, regulation_code, regulation_name,
                     lifecycle_status, current_version_id)
                VALUES (82, 1, 81, 'MES_QA', 'PQC-ID-001', '规程标题', 'PUBLISHED', 84),
                       (87, 1, 86, 'MES_QA', 'PQC-ABC-001', '另一份规程', 'PUBLISHED', 88)
                """);
        jdbcTemplate.update("""
                INSERT INTO mes_qa_inspection_regulation_version (id, tenant_id, regulation_id, lifecycle_status, snapshot_json)
                VALUES (83, 1, 82, 'RETIRED', '{"regulationFile":{"fileId":"601","name":"PQC-ID-001 旧版.pdf"}}'),
                       (84, 1, 82, 'PUBLISHED', '{"regulationFile":{"fileId":"602","name":"PQC-ID-001 (G 1).docx"}}'),
                       (85, 1, 82, 'RETIRED', '{}'),
                       (88, 1, 87, 'PUBLISHED', '{"regulationFile":{"fileId":"","name":"已移除.pdf"}}'),
                       (89, 1, 82, 'DRAFT', '{"regulationFile":{"fileId":"603","name":"草稿.pdf"}}')
                """);
        jdbcTemplate.update("""
                INSERT INTO mes_pro_process_pool_active_order
                    (id, tenant_id, work_order_id, dcc_project_code_id, qa_regulation_id, qa_regulation_version_id)
                VALUES (1003, 1, 5003, 81, 82, 85), (1004, 1, 5004, 81, 82, 83), (1005, 1, 5005, 86, 87, 88)
                """);
        var pending = page("PENDING", 1).getList().get(0);
        assertEquals("ID", pending.getProjectCode());
        assertEquals("PQC-ID-001 (G 1).docx", pending.getRegulationFileName());
        var controller = new MesProductionReleaseController(service);
        var json = new ObjectMapper().findAndRegisterModules().setSerializationInclusion(JsonInclude.Include.NON_NULL);
        var row = json.valueToTree(ReflectionTestUtils.invokeMethod(controller, "toPageItemResp", pending));
        assertEquals("ID", row.path("projectCode").asText());
        assertEquals("PQC-ID-001 (G 1).docx", row.path("regulationFileName").asText());
        var released = page("PRODUCTION_RELEASED", 1);
        assertEquals(2L, released.getTotal());
        assertEquals(5L, released.getList().get(0).getApplicationId());
        assertEquals(null, released.getList().get(0).getRegulationFileName());
        var noFile = json.valueToTree(ReflectionTestUtils.invokeMethod(controller, "toPageItemResp", released.getList().get(0)));
        assertTrue(noFile.path("regulationFileName").isNull());
        var query = new MesPqcProductionReleasePageQuery().setViewStatus("COMPLETED").setPageNo(1).setPageSize(1)
                .setListFilters("""
                        [{"key":"projectCode","operator":"eq","value":"id"},
                         {"key":"regulationFileName","operator":"contains","value":"(G 1).docx"}]
                        """);
        var filtered = service.getPqcReleasePage(ACTOR_USER_ID, query);
        assertEquals(1L, filtered.getTotal());
        assertEquals(List.of(4L), ids(filtered));
        assertEquals("PQC-ID-001 (G 1).docx", filtered.getList().get(0).getRegulationFileName());
        jdbcTemplate.update("UPDATE mes_qa_inspection_regulation_version SET tenant_id = 2 WHERE id = 84");
        assertEquals(null, page("PENDING", 1).getList().get(0).getRegulationFileName());
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, query).getTotal());
    }

    @Test
    void pqcPageKeepsReviewOwnershipByApplicationRoundAcrossFiveViews() {
        PageResult<MesPqcProductionReleasePageItem> firstRoundSnapshot = page("REWORKED", 1);
        assertEquals(1L, firstRoundSnapshot.getTotal());
        assertEquals(List.of(1L), ids(firstRoundSnapshot));
        assertEquals(101L, firstRoundSnapshot.getList().get(0).getNonconformanceReviewId());
        assertEquals("rework", firstRoundSnapshot.getList().get(0).getNonconformanceDisposition());

        for (long id = 2L; id <= 7L; id++) {
            seedApplicationAndTask(id);
        }
        insertReview(102L, 1001L, 1001L, "closed", "void", "second-round void",
                LocalDateTime.of(2026, 9, 4, 10, 0), LocalDateTime.of(2026, 9, 5, 10, 0));
        insertReview(105L, 1005L, 1005L, "closed", "concession_release", "concession release",
                LocalDateTime.of(2026, 9, 12, 10, 0), LocalDateTime.of(2026, 9, 13, 10, 0));
        insertReview(106L, 1006L, 1006L, "closed", "rework", "independent rework",
                LocalDateTime.of(2026, 9, 13, 10, 0), LocalDateTime.of(2026, 9, 14, 10, 0));
        insertReview(107L, 1007L, 1007L, "closed", "void", "independent void",
                LocalDateTime.of(2026, 9, 14, 10, 0), LocalDateTime.of(2026, 9, 15, 10, 0));

        assertPage("PENDING", 1L, 3L);
        assertPage("RELEASED", 1L, 4L);
        assertPage("CONCESSION_RELEASED", 1L, 5L);

        var concessionReleased = page("PRODUCTION_RELEASED", 1);
        assertEquals(2L, concessionReleased.getTotal());
        assertEquals(List.of(5L), ids(concessionReleased));
        assertEquals("CONCESSION_RELEASED", concessionReleased.getList().get(0).getViewStatus());
        var normallyReleased = page("PRODUCTION_RELEASED", 2);
        assertEquals(2L, normallyReleased.getTotal());
        assertEquals(List.of(4L), ids(normallyReleased));
        assertEquals("RELEASED", normallyReleased.getList().get(0).getViewStatus());
        assertTrue(page("PRODUCTION_RELEASED", 3).getList().isEmpty());
        assertEquals(0L, service.getPqcReleasePage(901L, exactQuery("PRODUCTION_RELEASED", 4L, 104L)).getTotal());
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("PRODUCTION_RELEASED", 4L, 105L)).getTotal());
        var releasedFilter = exactQuery("PRODUCTION_RELEASED", 5L, 105L).setListFilters(
                "[{\"key\":\"releaseStatusDisplay\",\"operator\":\"contains\",\"value\":\"已让步放行\"}]");
        assertEquals(List.of(5L), ids(service.getPqcReleasePage(ACTOR_USER_ID, releasedFilter)));

        PageResult<MesPqcProductionReleasePageItem> firstReworkPage = page("REWORKED", 1);
        assertEquals(2L, firstReworkPage.getTotal());
        assertEquals(List.of(6L), ids(firstReworkPage));

        PageResult<MesPqcProductionReleasePageItem> secondReworkPage = page("REWORKED", 2);
        assertEquals(2L, secondReworkPage.getTotal());
        assertEquals(List.of(1L), ids(secondReworkPage));
        assertEquals(101L, secondReworkPage.getList().get(0).getNonconformanceReviewId());
        assertEquals("rework", secondReworkPage.getList().get(0).getNonconformanceDisposition());

        PageResult<MesPqcProductionReleasePageItem> firstVoidPage = page("VOIDED", 1);
        assertEquals(2L, firstVoidPage.getTotal());
        assertEquals(List.of(7L), ids(firstVoidPage));
        PageResult<MesPqcProductionReleasePageItem> secondVoidPage = page("VOIDED", 2);
        assertEquals(2L, secondVoidPage.getTotal());
        assertEquals(List.of(2L), ids(secondVoidPage));
        assertEquals(102L, secondVoidPage.getList().get(0).getNonconformanceReviewId());
        assertEquals("void", secondVoidPage.getList().get(0).getNonconformanceDisposition());

        var expectedIds = List.of(7L, 6L, 5L, 4L, 2L, 1L);
        var expectedResults = List.of("VOIDED", "REWORKED", "CONCESSION_RELEASED", "RELEASED", "VOIDED", "REWORKED");
        for (int index = 0; index < expectedIds.size(); index++) {
            var completed = page("COMPLETED", index + 1);
            assertEquals(6L, completed.getTotal());
            assertEquals(List.of(expectedIds.get(index)), ids(completed));
            assertEquals(expectedResults.get(index), completed.getList().get(0).getViewStatus());
        }
        assertTrue(page("COMPLETED", 7).getList().isEmpty());
        assertEquals(0L, service.getPqcReleasePage(901L, exactQuery("COMPLETED", 4L, 104L)).getTotal());
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("COMPLETED", 4L, 105L)).getTotal());
        var filtered = service.getPqcReleasePage(ACTOR_USER_ID, new MesPqcProductionReleasePageQuery()
                .setPageNo(1).setPageSize(10).setViewStatus("COMPLETED").setWorkOrderCode("WO-ROUND-1").setBatchCode("B-ROUND-1"));
        assertEquals(2L, filtered.getTotal());
        assertEquals(List.of(2L, 1L), ids(filtered));
    }

    @Test
    void latestSourceReviewExcludesDeletedRowsWithoutLettingDeletedHigherIdHideTheLiveReview() {
        seedDeletedReviews();

        var reviews = reviewMapper.selectLatestBySourceIds("ACTIVE_ORDER", List.of(1001L, 1002L), TENANT_ID);

        assertEquals(List.of(101L), reviews.stream().map(review -> review.getId()).toList());
    }

    @Test
    void activeOrderReviewListExcludesDeletedRowsAndKeepsTheLiveReview() {
        seedDeletedReviews();

        var reviews = reviewMapper.selectListByActiveOrderIds(List.of(1001L, 1002L), TENANT_ID);

        assertEquals(List.of(101L), reviews.stream().map(review -> review.getId()).toList());
    }

    private void seedDeletedReviews() {
        insertReview(201L, 1001L, 1001L, "closed", "void", "deleted newer review",
                LocalDateTime.of(2026, 9, 4, 10, 0), LocalDateTime.of(2026, 9, 5, 10, 0));
        insertReview(202L, 1002L, 1002L, "closed", "void", "deleted only review",
                LocalDateTime.of(2026, 9, 4, 10, 0), LocalDateTime.of(2026, 9, 5, 10, 0));
        assertEquals(2, jdbcTemplate.update(
                "UPDATE mes_pro_edhr_nonconformance_review SET deleted = TRUE WHERE id IN (201, 202)"));
    }

    @Test
    void exactApplicationAndTaskAreFilteredBeforePagination() {
        seedApplicationAndTask(4L);
        seedApplicationAndTask(5L);
        var result = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("RELEASED", 4L, 104L));
        assertEquals(1L, result.getTotal());
        assertEquals(List.of(4L), ids(result));
        assertEquals(104L, result.getList().get(0).getPqcReleaseWorkTaskId());
    }

    @Test
    void exactPendingApplicationKeepsItsFormalTaskIdentity() {
        seedApplicationAndTask(3L);
        var result = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("PENDING", 3L, 103L));
        assertEquals(1L, result.getTotal());
        assertEquals(List.of(3L), ids(result));
    }

    @Test
    void closedGateDoesNotRestorePendingTaskOrOpenAnOldApprovalLink() {
        seedApplicationAndTask(3L);
        var controller = new MesProductionReleaseController(service);
        var flows = mock(MesReleaseRehearsalService.class);
        var permissions = mock(PermissionApi.class);
        ReflectionTestUtils.setField(controller, "signatureFlows", flows);
        ReflectionTestUtils.setField(controller, "inspectionFiles", mock(MesPqcInspectionFileService.class));
        ReflectionTestUtils.setField(controller, "permissions", permissions);
        when(permissions.hasAnyPermissions(ACTOR_USER_ID, "mes:pro-production-release:pqc-approve")).thenReturn(true);
        when(flows.completedApplicationIds()).thenReturn(Set.of(3L));
        when(flows.list(ACTOR_USER_ID, MesReleaseRehearsalService.Stage.PQC)).thenReturn(List.of());
        var user = new LoginUser();
        user.setId(ACTOR_USER_ID);
        user.setTenantId(TENANT_ID);
        var previous = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            var req = new MesPqcProductionReleasePageReqVO();
            req.setViewStatus("PENDING");
            req.setIncludeReleaseRehearsals(true);
            assertEquals(0L, controller.getPqcReleasePage(req).getData().getTotal());
            req.setApplicationId(3L);
            req.setPqcReleaseWorkTaskId(103L);
            var oldLink = controller.getPqcReleasePage(req).getData().getList().get(0);
            assertEquals("SIGNATURE_FLOW_COMPLETED", oldLink.getViewStatus());
            assertEquals(null, oldLink.getSignatureFlow());
            req.setViewStatus("COMPLETED");
            req.setIncludeReleaseRehearsals(false);
            assertEquals("SIGNATURE_FLOW_COMPLETED", controller.getPqcReleasePage(req).getData().getList().get(0).getViewStatus());
            verify(flows, times(1)).list(ACTOR_USER_ID, MesReleaseRehearsalService.Stage.PQC);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    @Test
    void completedSignatureFlowIsNotAFormalReleaseAndRetainsTaskOwnership() {
        seedApplicationAndTask(3L);
        var completed = exactQuery("COMPLETED", 3L, 103L).setSignedApplicationIds(List.of(3L));
        var row = service.getPqcReleasePage(ACTOR_USER_ID, completed).getList().get(0);
        assertEquals("SIGNATURE_FLOW_COMPLETED", row.getViewStatus());
        assertEquals("PQC_RELEASE_PENDING", row.getApplicationStatus());
        assertEquals(0L, service.getPqcReleasePage(901L, completed).getTotal());
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, completed.setPqcReleaseWorkTaskId(104L)).getTotal());
        completed.setPqcReleaseWorkTaskId(103L);
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, completed.setViewStatus("PENDING")).getTotal());
        assertEquals(0L, service.getPqcReleasePage(ACTOR_USER_ID, completed.setViewStatus("RELEASED")).getTotal());
        completed.setViewStatus("COMPLETED").setListFilters(
                "[{\"key\":\"releaseStatusDisplay\",\"operator\":\"contains\",\"value\":\"流程结束\"}]");
        assertEquals(1L, service.getPqcReleasePage(ACTOR_USER_ID, completed).getTotal());
    }

    @Test
    void mismatchedTaskCannotReturnTheApplicationOrAnotherRow() {
        seedApplicationAndTask(4L);
        seedApplicationAndTask(5L);
        var result = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("RELEASED", 4L, 105L));
        assertEquals(0L, result.getTotal());
        assertEquals(List.of(), ids(result));
    }

    @Test
    void exactIdentityDoesNotExpandFrozenCandidateVisibility() {
        seedApplicationAndTask(4L);
        var result = service.getPqcReleasePage(901L, exactQuery("RELEASED", 4L, 104L));
        assertEquals(0L, result.getTotal());
        assertEquals(List.of(), ids(result));
    }

    @Test
    void exactIdentityDoesNotCrossTenantBoundary() {
        seedApplicationAndTask(4L);
        var previousTenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        try {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(2L);
            var result = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("RELEASED", 4L, 104L));
            assertEquals(0L, result.getTotal());
            assertEquals(List.of(), ids(result));
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(previousTenant);
        }
    }

    @Test
    void partialOrNonPositiveExactIdentityIsRejectedRatherThanBecomingAnUnfilteredPage() {
        for (Long[] pair : new Long[][] {{4L, null}, {null, 104L}, {0L, 104L}, {4L, 0L}, {-1L, 104L}}) {
            var query = exactQuery("RELEASED", pair[0], pair[1]);
            assertThrows(RuntimeException.class, () -> service.getPqcReleasePage(ACTOR_USER_ID, query));
        }
    }

    private MesPqcProductionReleasePageQuery exactQuery(String view, Long applicationId, Long taskId) {
        var query = new MesPqcProductionReleasePageQuery().setPageNo(1).setPageSize(1).setViewStatus(view);
        var wrapper = new BeanWrapperImpl(query);
        assertTrue(wrapper.isWritableProperty("applicationId"), "PQC page needs a formal application identity filter");
        assertTrue(wrapper.isWritableProperty("pqcReleaseWorkTaskId"), "PQC page needs a formal task identity filter");
        wrapper.setPropertyValue("applicationId", applicationId);
        wrapper.setPropertyValue("pqcReleaseWorkTaskId", taskId);
        return query;
    }

    @Test
    void pageRoundDecorationDoesNotMaterializeReviewEvidence() {
        String largeEvidence = "{\"evidence\":\"" + "x".repeat(32768) + "\"}";
        jdbcTemplate.update("UPDATE mes_pro_edhr_nonconformance_review "
                + "SET review_materials_json = ?, trace_snapshot_json = ? WHERE id = 101",
                largeEvidence, largeEvidence);
        var rows = applicationMapper.selectPqcPageRoundReviews(List.of(1L), TENANT_ID);
        assertEquals(1, rows.size());
        var review = rows.get(0);
        assertEquals(101L, review.getId());
        assertEquals("closed", review.getReviewStatus());
        assertEquals("rework", review.getDisposition());
        assertEquals("first-round rework", review.getNonconformanceReason());
        assertEquals(LocalDateTime.of(2026, 9, 2, 10, 0), review.getClosedAt());
        org.junit.jupiter.api.Assertions.assertNull(review.getReviewMaterialsJson());
        org.junit.jupiter.api.Assertions.assertNull(review.getTraceSnapshotJson());
    }

    @Test
    void pageDecorationIsBoundedToRequestedRoundsAndPreservesTimestampRules() {
        seedApplicationAndTask(2L);
        LocalDateTime boundary = LocalDateTime.of(2026, 9, 4, 9, 0);
        insertReview(102L, 1001L, 1001L, "closed", "void", "next round", boundary, boundary);
        insertReview(103L, 1001L, 1001L, "closed", "void", "latest same-round review", boundary.plusHours(1), boundary.plusHours(1));
        insertReview(104L, 1001L, 1001L, "closed", "void", "deleted", boundary, boundary);
        jdbcTemplate.update("UPDATE mes_pro_edhr_nonconformance_review SET deleted = TRUE WHERE id = 104");
        insertReview(105L, 1001L, 1001L, "closed", "void", "other tenant", boundary, boundary);
        jdbcTemplate.update("UPDATE mes_pro_edhr_nonconformance_review SET tenant_id = 2 WHERE id = 105");
        // The real schema requires frozen_at; reject invalid fixtures rather than relaxing that constraint.
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                insertReview(106L, 1001L, 1001L, "closed", "void", "no freeze time", null, null));
        var voided = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("VOIDED", 2L, 102L));
        assertEquals(1L, voided.getTotal());
        assertEquals(103L, voided.getList().get(0).getNonconformanceReviewId());
        var rows = applicationMapper.selectPqcPageRoundReviews(List.of(1L, 2L), TENANT_ID);
        var byApplication = rows.stream().collect(java.util.stream.Collectors.toMap(
                MesProcessPoolActiveOrderReleaseApplicationMapper.PqcApplicationReview::getApplicationId,
                MesProcessPoolActiveOrderReleaseApplicationMapper.PqcApplicationReview::getId));
        assertEquals(java.util.Map.of(1L, 101L, 2L, 103L), byApplication);
        assertEquals(1, applicationMapper.selectPqcPageRoundReviews(List.of(2L), TENANT_ID).size());
        assertTrue(applicationMapper.selectPqcPageRoundReviews(List.of(2L), 2L).isEmpty());
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application SET applied_at = "
                + "(SELECT applied_at FROM mes_pro_process_pool_active_order_release_application WHERE id = 1) WHERE id = 2");
        assertEquals(List.of(103L, 103L), applicationMapper.selectPqcPageRoundReviews(List.of(1L, 2L), TENANT_ID)
                .stream().map(r -> r.getId()).toList());
    }

    @Test
    void strictNextRoundBoundaryIgnoresDeletedAndOtherTenantApplicationsButNotInvisibleTasks() {
        seedApplicationAndTask(2L);
        seedApplicationAndTask(3L);
        seedApplicationAndTask(4L);
        seedApplicationAndTask(5L);
        LocalDateTime boundary = LocalDateTime.of(2026, 9, 4, 9, 0);
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application "
                + "SET active_order_id = 1001, applied_at = ? WHERE id IN (3, 4, 5)", boundary.minusHours(1));
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application SET deleted = TRUE WHERE id = 3");
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application SET tenant_id = 2 WHERE id = 4");
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application SET applied_at = ? WHERE id = 5", boundary);
        jdbcTemplate.update("UPDATE mes_pro_edhr_work_task SET candidate_user_snapshot = '1900,9001' WHERE id IN (102, 105)");
        insertReview(102L, 1001L, 1001L, "closed", "void", "before next round",
                boundary.minusMinutes(1), boundary.minusMinutes(1));
        insertReview(103L, 1001L, 1001L, "closed", "rework", "exact next round",
                boundary, boundary);
        try {
            assertEquals(List.of(1L), ids(page("VOIDED", 1)));
            assertEquals(102L, page("VOIDED", 1).getList().get(0).getNonconformanceReviewId());
            assertEquals(0L, page("REWORKED", 1).getTotal());
            var rows = applicationMapper.selectPqcPageRoundReviews(List.of(1L, 2L, 5L), TENANT_ID);
            var byApplication = rows.stream().collect(java.util.stream.Collectors.toMap(
                    MesProcessPoolActiveOrderReleaseApplicationMapper.PqcApplicationReview::getApplicationId,
                    MesProcessPoolActiveOrderReleaseApplicationMapper.PqcApplicationReview::getId));
            assertEquals(java.util.Map.of(1L, 102L, 2L, 103L, 5L, 103L), byApplication);
        } finally {
            jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application SET tenant_id = ? WHERE id = 4", TENANT_ID);
        }
    }

    @Test
    void pageDecorationKeepsDirectPqcReviewPriority() {
        seedApplicationAndTask(4L);
        LocalDateTime at = LocalDateTime.of(2026, 9, 12, 10, 0);
        insertReview(201L, 1004L, 1004L, "pending_review", null, "active order", at, null);
        insertReview(200L, 4L, 1004L, "pending_review", null, "direct PQC", at, null);
        jdbcTemplate.update("UPDATE mes_pro_edhr_nonconformance_review SET source_type = 'PQC_RELEASE' WHERE id = 200");
        var result = service.getPqcReleasePage(ACTOR_USER_ID, exactQuery("RELEASED", 4L, 104L));
        assertEquals(200L, result.getList().get(0).getNonconformanceReviewId());
    }

    @Test
    void revokedApprovalIsHistoryOnlyAndNewApplicationIsPending() {
        seedApplicationAndTask(4L);
        seedApplicationAndTask(5L);
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application "
                + "SET application_status = 'PQC_APPROVAL_REVOKED', pqc_decision = 'APPROVE' WHERE id = 4");
        jdbcTemplate.update("UPDATE mes_pro_process_pool_active_order_release_application "
                + "SET application_status = 'PQC_RELEASE_PENDING', active_order_id = 1004 WHERE id = 5");
        assertEquals(0L, page("PRODUCTION_RELEASED", 1).getTotal());
        assertPage("PENDING", 1L, 5L);
        var history = page("COMPLETED", 1).getList().get(0);
        assertEquals(4L, history.getApplicationId());
        assertEquals("PQC_APPROVAL_REVOKED", history.getViewStatus());
    }

    private void assertPage(String viewStatus, long total, long expectedApplicationId) {
        PageResult<MesPqcProductionReleasePageItem> result = page(viewStatus, 1);
        assertEquals(total, result.getTotal(), viewStatus);
        assertEquals(List.of(expectedApplicationId), ids(result), viewStatus);
    }

    private PageResult<MesPqcProductionReleasePageItem> page(String viewStatus, int pageNo) {
        return service.getPqcReleasePage(ACTOR_USER_ID, new MesPqcProductionReleasePageQuery()
                .setPageNo(pageNo)
                .setPageSize(1)
                .setViewStatus(viewStatus));
    }

    private static List<Long> ids(PageResult<MesPqcProductionReleasePageItem> result) {
        return result.getList().stream().map(MesPqcProductionReleasePageItem::getApplicationId).toList();
    }

    private void seedApplicationAndTask(long id) {
        long activeOrderId = id == 1L || id == 2L ? 1001L : 1000L + id;
        long workOrderId = id == 1L || id == 2L ? 5001L : 5000L + id;
        String workOrderCode = id == 1L || id == 2L ? "WO-ROUND-1" : "WO-" + id;
        String batchCode = id == 1L || id == 2L ? "B-ROUND-1" : "B-" + id;
        long workTaskId = 100L + id;
        String applicationStatus = switch ((int) id) {
            case 1, 2, 6, 7 -> "PQC_RELEASE_REJECTED";
            case 3 -> "PQC_RELEASE_PENDING";
            default -> "RELEASED";
        };
        String pqcDecision = switch ((int) id) {
            case 1, 6 -> "NONCONFORMANCE_REWORK";
            case 2, 7 -> "NONCONFORMANCE_VOID";
            default -> null;
        };
        Long batchExecutionId = id == 1L || id == 2L ? 1001L : 2000L + id;
        LocalDateTime appliedAt = switch ((int) id) {
            case 1 -> LocalDateTime.of(2026, 9, 1, 9, 0);
            case 2 -> LocalDateTime.of(2026, 9, 4, 9, 0);
            default -> LocalDateTime.of(2026, 9, 10, 9, 0).plusDays(id - 3L);
        };
        jdbcTemplate.update("""
                    INSERT INTO mes_pro_process_pool_active_order_release_application
                        (id, active_order_id, work_order_id, work_order_code, route_id, route_version_id,
                         product_id, batch_code, batch_execution_id, pqc_release_work_task_id, pqc_decision,
                         application_status, source_snapshot_hash, version, request_idempotency_key,
                         business_idempotency_key, applied_by, applied_at, tenant_id, deleted)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?, ?, FALSE)
                    """,
                    id, activeOrderId, workOrderId, workOrderCode, 700L, 701L, 9001L, batchCode,
                    batchExecutionId, workTaskId, pqcDecision, applicationStatus, "hash-" + id,
                    "request-" + id, "business-" + id, ACTOR_USER_ID,
                    appliedAt, TENANT_ID);

            jdbcTemplate.update("""
                    INSERT INTO mes_pro_edhr_work_task
                        (id, task_code, task_type, batch_execution_id, business_scope_type, business_scope_id,
                         assignee_user_id, candidate_user_snapshot, status, action_url, signature_cell_key,
                         tenant_id, deleted)
                    VALUES (?, ?, 'PQC_PRODUCTION_RELEASE', ?, 'RELEASE_APPLICATION', ?, ?, '900', 'TODO',
                            '/mes/pro/production-release', 'PQC_RELEASE', ?, FALSE)
                    """,
                    workTaskId, "PQC-TASK-" + id, batchExecutionId, id, ACTOR_USER_ID, TENANT_ID);
    }

    private void insertReview(Long id, Long sourceId, Long activeOrderId, String reviewStatus,
                               String disposition, String reason, LocalDateTime frozenAt, LocalDateTime closedAt) {
        jdbcTemplate.update("""
                INSERT INTO mes_pro_edhr_nonconformance_review
                    (id, review_code, source_type, source_id, active_order_id, review_status, disposition,
                     nonconformance_reason, frozen_at, closed_at, deleted, tenant_id)
                VALUES (?, ?, 'ACTIVE_ORDER', ?, ?, ?, ?, ?, ?, ?, FALSE, ?)
                """, id, "PQC-REVIEW-" + id, sourceId, activeOrderId, reviewStatus, disposition, reason,
                frozenAt, closedAt, TENANT_ID);
    }
}
