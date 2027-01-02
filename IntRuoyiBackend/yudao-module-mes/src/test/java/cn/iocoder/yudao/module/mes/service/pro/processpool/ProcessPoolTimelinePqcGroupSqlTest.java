package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Executes production XML joins/filters in isolated H2. JSON aliases cover this fixture, not MySQL parity. */
public class ProcessPoolTimelinePqcGroupSqlTest {
    private static final String NAMESPACE = "cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper";
    private static final Path XML = Path.of("src/main/resources/mapper/pro/processpool/MesProProcessPoolTimelineReadMapper.xml");

    @Test
    void reviewOrderResultsAreSeparatedByActiveCycleAndExcludeUnassignedOrApprovedRecords() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (int id = 101; id <= 105; id++) event(db, 1, id, null);
            linkInitialReviewSources(db);
            try (var st = db.createStatement()) {
                st.executeUpdate("INSERT INTO mes_pro_work_order(id,tenant_id,code,batch_code) VALUES(81,1,'WO-81','B1')");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET work_order_id=81");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET active_order_id=11 WHERE id=102");
            }
            review(db, 1, 201, 104, "APPROVED");
            var params = request("PENDING", 1, 10);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setEventIds(Set.of(101L, 102L, 103L, 104L));
            req.setPqcFormView("CURRENT");
            req.setWorkOrderCode("WO-81");
            var config = configuration();
            for (var method : List.of("selectPqcReviewOrderCount", "selectPqcReviewOrderPage")) {
                var sql = config.getMappedStatement(NAMESPACE + "." + method).getBoundSql(params);
                try (var st = db.prepareStatement(tenantSql(sql))) {
                    bind(st, sql, params);
                    try (var rows = st.executeQuery()) {
                        assertTrue(rows.next());
                        if (method.endsWith("Count")) {
                            assertEquals(2, rows.getInt(1));
                        } else {
                            assertEquals(13, rows.getLong("activeOrderId"));
                            assertEquals("B1", rows.getString("batchCode"));
                            assertTrue(rows.next());
                            assertEquals(11, rows.getLong("activeOrderId"));
                            assertEquals(2, rows.getLong("pendingReviewCount"));
                        }
                        assertFalse(rows.next());
                    }
                }
            }
        }
    }

    @Test
    void reviewOrderPaginationUsesTheSameAuthorizedPendingSourceAndTenant() throws Exception {
        var params = request("PENDING", 2, 10);
        var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
        req.setEventIds(Set.of(101L, 102L));
        req.setPqcFormView("CURRENT");
        req.setWorkOrderCode("WO-81");
        var config = configuration();
        for (var statement : List.of("selectPqcReviewOrderCount", "selectPqcReviewOrderPage")) {
            var bound = config.getMappedStatement(NAMESPACE + "." + statement).getBoundSql(params);
            String sql = tenantSql(bound);
            assertTrue(sql.contains("pool_event.tenant_id = 1"));
            assertTrue(sql.contains("pool_event.id IN ("));
            assertTrue(sql.contains("work_order.code LIKE CONCAT("));
            assertTrue(sql.contains("pqc_task.active_order_id IS NOT NULL"));
            assertTrue(sql.contains("GROUP BY pqc_task.active_order_id, pool_event.work_order_id"));
            assertTrue(sql.contains("review_task.submitted_event_id = pool_event.id"));
            assertTrue(sql.contains("latest_submission_review.review_status = 'PENDING'"));
            assertFalse(sql.contains("submitted_at >="));
            assertFalse(sql.contains("CURRENT_DATE"));
            assertEquals(statement.equals("selectPqcReviewOrderPage"), bound.getParameterMappings().stream()
                    .anyMatch(mapping -> "offset".equals(mapping.getProperty())));
            if (statement.endsWith("Page")) assertEquals(10, bound.getAdditionalParameter("offset"));
        }
    }

    @Test
    void selectedActiveOrderFiltersBothTimelineCountAndPage() throws Exception {
        var params = request("PENDING", 1, 10);
        var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
        req.setEventIds(Set.of(101L));
        req.setPqcFormView("CURRENT");
        req.setActiveOrderId(11L);
        var config = configuration();
        for (var statement : List.of("selectTimelineCount", "selectTimelinePage")) {
            var bound = config.getMappedStatement(NAMESPACE + "." + statement).getBoundSql(params);
            assertTrue(tenantSql(bound).contains("pqc_task.active_order_id = ?"));
            assertTrue(bound.getParameterMappings().stream().anyMatch(p -> p.getProperty().equals("reqVO.activeOrderId")));
        }
    }

    @Test
    void currentScopeBindsInUnmodifiedMapperAndSurvivesTenantRewriting() throws Exception {
        var configuration = new Configuration();
        try (var input = Files.newInputStream(XML)) {
            new XMLMapperBuilder(input, configuration, XML.toString(), configuration.getSqlFragments()).parse();
        }
        for (boolean current : List.of(true, false)) {
            var params = request(current ? "PENDING" : "APPROVED", 1, 1);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setEventIds(Set.of(101L, 102L));
            req.setPqcFormView(current ? "CURRENT" : "HISTORY");
            for (var name : List.of("selectTimelineCount", "selectTimelinePage", "selectPqcSubmissionGroupPayloadsByGroupIds")) {
                boolean members = name.equals("selectPqcSubmissionGroupPayloadsByGroupIds");
                var sql = configuration.getMappedStatement(NAMESPACE + "." + name).getBoundSql(members
                        ? Map.of("groupIds", List.of("g"), "currentReview", current) : params);
                assertFalse(sql.getSql().contains("${"));
                String rendered = tenantSql(sql);
                assertEquals(current, rendered.contains("review_task.inspection_group_no = 1"), name);
                assertEquals(current, rendered.contains("review_task.round_no = 1"), name);
                assertEquals(current, rendered.contains("review_task.business_date = DATE(ao.joined_at)"), name);
                assertEquals(current, rendered.contains("review_task.submitted_event_id = pool_event.id"), name);
                assertEquals(current && !members, rendered.contains("review_task.submitted_event_id = group_event.id"), name);
                if (current && name.equals("selectTimelinePage")) {
                    assertTrue(rendered.lastIndexOf("review_task.business_date") < rendered.indexOf("LIMIT ?"));
                }
            }
        }
    }

    @Test
    void pqcCountAndPageRankOnlyGroupsReachedByAuthorizedEvents() throws Exception {
        var params = request("PENDING", 1, 20);
        ((ProcessPoolTimelinePageReqVO) params.get("reqVO")).setEventIds(Set.of(101L, 102L));
        var configuration = configuration();
        for (String statement : List.of("selectTimelineCount", "selectTimelinePage")) {
            var boundSql = configuration.getMappedStatement(NAMESPACE + "." + statement).getBoundSql(params);
            String sql = boundSql.getSql().replaceAll("\\s+", " ");
            assertTrue(sql.contains(
                    "(pool_event.tenant_id, pool_event.id) IN ( SELECT ranked_group.tenant_id, ranked_group.id"));
            assertTrue(sql.contains("authorized_group.pqc_submission_group_hash = group_event.pqc_submission_group_hash"));
            assertTrue(sql.contains("authorized_event.id IN ( ? , ? )"));
            assertTrue(sql.contains("authorized_event.pqc_submission_group_hash"));
            assertFalse(sql.contains("ranked_group.tenant_id = pool_event.tenant_id"));
            assertTrue(tenantSql(boundSql).contains("pool_event.tenant_id = 1"));
        }
    }

    @Test
    void workbenchCountsOnlyWhenAnEmptyLaterPageHasNoWindowRow() {
        var mapper = mock(MesProProcessPoolTimelineReadMapper.class);
        var service = new ProcessPoolTimelineServiceImpl(mapper);
        var req = new ProcessPoolTimelinePageReqVO().setEventType("PRODUCTION_SUBMIT")
                .setAllocationView("WORKBENCH").setSubmissionReviewStatus("PENDING");
        req.setPageNo(1);
        req.setPageSize(1);
        var row = new ProcessPoolTimelineEventReadDO().setId(101L).setEventType("PRODUCTION_SUBMIT")
                .setOriginalPayloadJson("{}").setDisplayedReviewStatus("PENDING").setDisplayedReviewId(0L)
                .setDisplayedReviewRound(0).setDisplayedRevisionId(0L).setDisplayedAllocationVersion(0)
                .setWorkbenchTotal(3L);
        when(mapper.selectTimelinePage(any(), any())).thenReturn(List.of(row)).thenReturn(List.of());
        assertEquals(3L, service.getTimelinePage(req).getTotal());
        assertEquals(0L, service.getTimelinePage(req).getTotal());
        verify(mapper, never()).selectTimelineCount(any(), any());
        req.setPageNo(3);
        when(mapper.selectTimelineCount(any(), any())).thenReturn(2L);
        var emptyPage = service.getTimelinePage(req);
        assertEquals(2L, emptyPage.getTotal());
        assertTrue(emptyPage.getList().isEmpty());
        verify(mapper).selectTimelineCount(any(), any());
    }

    @Test
    void zeroOutputIsVisibleOnlyForSignedLossLinkedToTheSameOrderAndProcess() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (long id : List.of(101L, 102L, 103L, 104L, 105L)) event(db, 1L, id, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=20,route_process_id=30,process_id=40,signature_id=77,report_management_status='UNALLOCATED',report_output_quantity=0");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET signature_id=NULL WHERE id=103");
                st.executeUpdate("""
                        INSERT INTO mes_pro_process_pool_report_allocation(id,tenant_id,event_id,active_order_id,work_order_id,route_process_id,process_id,allocated_quantity,allocation_mode,lifecycle_status) VALUES
                        (1,1,101,10,20,30,40,0,'FRONTLINE_LOSS','CURRENT'),
                        (2,2,102,10,20,30,40,0,'FRONTLINE_LOSS','CURRENT'),
                        (3,1,103,10,20,30,40,0,'FRONTLINE_LOSS','CURRENT'),
                        (4,1,104,10,20,31,40,0,'FRONTLINE_LOSS','CURRENT')
                        """);
            }
            var params = productionRequest("PENDING");
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setRequirePositiveOutputQuantity(true);
            req.setAllocationView("WORKBENCH");
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("101:0:原始记录暂无修改"), productionPageRows(db, params));
        }
    }

    @Test
    void productionPageKeepsFilteringBeforePaginationAndTenantIsolation() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (long id : List.of(101L, 102L, 103L, 104L, 105L, 106L)) {
                event(db, id == 106L ? 2 : 1, id, null);
            }
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',process_id=10,report_management_status='UNALLOCATED',report_output_quantity=10,server_submit_time='2026-10-02 10:00:00'");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET process_id=20 WHERE id=105");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET report_management_status='RELEASED' WHERE id=104");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_review_copy(id,tenant_id,event_id,review_status) VALUES(301,1,102,'APPROVED'),(302,2,102,'REJECTED')");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_review_copy_field(tenant_id,review_copy_id) VALUES(1,301),(1,301),(2,302)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_event_revision(id,tenant_id,event_id,revision_status) VALUES(401,1,102,'EFFECTIVE'),(402,2,102,'EFFECTIVE')");
            }
            review(db, 1, 203, 103, "REJECTED");
            var params = productionRequest(null);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setProcessIds(Set.of(10L)); req.setRequirePositiveOutputQuantity(true);
            req.setAllocationView("WORKBENCH"); req.setPageSize(1);
            assertEquals(2, productionCount(db, params));
            assertWorkbenchPage(db, params, 102, 2, 0, 0, "PENDING");
            assertEquals(List.of("102:2:原始记录已修改 1 次"), productionPageRows(db, params));
            req.setPageNo(2);
            assertWorkbenchPage(db, params, 101, 2, 0, 0, "PENDING");
            assertEquals(List.of("101:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setPageNo(3);
            assertEquals(List.of(), productionPageRows(db, params));
            req.setAllocationView("HISTORY"); req.setPageNo(1); req.setPageSize(20);
            assertEquals(4, productionCount(db, params));
            assertEquals(List.of("104:0:原始记录暂无修改", "103:0:原始记录暂无修改",
                    "102:2:原始记录已修改 1 次", "101:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setSubmissionReviewStatus("REJECTED");
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("103:0:原始记录暂无修改"), productionPageRows(db, params));
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET actual_employee_id=7");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET actual_employee_id=8 WHERE id=102");
            }
            req.setSubmissionReviewStatus(null); req.setAllocationView("WORKBENCH");
            req.setEmployeeUserIds(Set.of(7L));
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("101:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setEmployeeUserIds(null); req.setEmployeeUserId(8L);
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("102:2:原始记录已修改 1 次"), productionPageRows(db, params));
        }
    }

    @Test
    void pqcOwnerResubmissionControlsQueueDateAndHistoryWithoutReplacingFirstSubmission() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, "g"); event(db, 1, 102, "g"); event(db, 1, 103, null);
            linkInitialReviewSources(db);
            review(db, 1, 301, 101, "REJECTED");
            correction(db, 1, 501, 101, 301, 901L);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET work_order_id=81,qa_process_id=41,actual_employee_id=7");
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_type='PQC'");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload='{\"pqcSubmissionGroupId\":\"g\","
                        + "\"supersededReviewId\":301,\"pqcResubmissionRejectedReviewId\":301}' WHERE id=101");
                st.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET before_payload='{}',"
                        + "after_payload=(SELECT raw_payload FROM mes_pro_process_pool_event WHERE id=101),"
                        + "revision_signature_snapshot=REPLACE(revision_signature_snapshot,'2026-10-02','2026-10-03'),"
                        + "server_revision_time='2026-10-03 13:00:01' WHERE id=501");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET signature_id=900 WHERE id=101");
                st.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,subject_type,action_code,actor_id,"
                        + "verification_status,signed_at,business_occurred_at,canonical_content_json) VALUES"
                        + "(900,1,'MES','MES_BATCH_RECORD','PQC_SUBMIT',7,'VALID','2026-10-02 10:00:00',NULL,'{}'),"
                        + "(901,1,'MES','MES_BATCH_RECORD','FIELD_CHANGE',7,'VALID','2026-10-03 13:00:00',"
                        + "'2026-10-03 12:30:00','{\"signatureIdentity\":{\"displayName\":\"重签检验员\"}}')");
            }
            var params = request("PENDING", 1, 1);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setPqcFormView("CURRENT");
            // A lower event id in the same group was re-signed, ahead of a different uncorrected group.
            assertEquals(List.of("101:0:原始记录已修改 1 次"), productionPageRows(db, params));
            var nextDay = java.time.LocalDate.of(2026, 10, 3).atStartOfDay();
            req.setSubmittedAtStart(nextDay).setSubmittedAtEnd(nextDay.plusDays(1));
            assertEquals(1, productionCount(db, params));
            assertResubmissionTimes(db, "selectTimelinePage", params);
            req.setSubmittedAtStart(nextDay.minusDays(1)).setSubmittedAtEnd(nextDay);
            assertEquals(List.of("103:0:原始记录暂无修改"), productionPageRows(db, params));

            review(db, 1, 302, 101, "APPROVED");
            review(db, 1, 303, 102, "APPROVED");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_type='PQC',"
                        + "reviewed_at='2026-10-03 14:00:00', review_round=2 WHERE id IN (302,303)");
                // An ordinary later correction retains the marker and must not move the submission time again.
                st.executeUpdate("INSERT INTO mes_pro_process_pool_event_revision(id,tenant_id,event_id,revision_status,"
                        + "revision_signature_id,revision_signature_user_id,modified_by_user_id,before_payload,after_payload,server_revision_time) "
                        + "SELECT 502,tenant_id,event_id,'EFFECTIVE',902,7,7,after_payload,after_payload,'2026-10-04 15:00:00' "
                        + "FROM mes_pro_process_pool_event_revision WHERE id=501");
                st.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,action_code,actor_id,"
                        + "verification_status,signed_at) VALUES(902,1,'MES','FIELD_CHANGE',7,'VALID','2026-10-04 15:00:00')");
            }
            req.setSubmissionReviewStatus("APPROVED").setPqcFormView("HISTORY");
            req.setSubmittedAtStart(nextDay).setSubmittedAtEnd(nextDay.plusDays(1));
            assertResubmissionTimes(db, "selectTimelinePage", params);
            assertResubmissionTimes(db, "selectTimelineDetailById", Map.of("id", 101L));
            assertResubmissionTimes(db, "selectPqcProcessSubmissions", Map.of("eventId", 101L,
                    "activeOrderId", 11L, "history", true, "allowedIds", List.of(101L)));
        }
    }

    private static void assertResubmissionTimes(Connection db, String query, Map<String, Object> params) throws Exception {
        var sql = configuration().getMappedStatement(NAMESPACE + "." + query).getBoundSql(params);
        try (var st = db.prepareStatement(tenantSql(sql))) {
            bind(st, sql, params);
            try (var rows = st.executeQuery()) {
                assertTrue(rows.next(), query);
                assertEquals(101L, rows.getLong("id"));
                assertEquals(java.sql.Timestamp.valueOf("2026-10-03 13:00:01"), rows.getTimestamp("submittedAt"));
                assertEquals(java.sql.Timestamp.valueOf("2026-10-02 10:00:00"), rows.getTimestamp("initialSubmittedAt"));
                if ("selectPqcProcessSubmissions".equals(query)) {
                    assertEquals(901L, rows.getLong("signatureId"));
                    assertEquals("重签检验员", rows.getString("signerName"));
                    assertEquals(java.sql.Timestamp.valueOf("2026-10-03 13:00:00"), rows.getTimestamp("signedAt"));
                    assertEquals(java.sql.Timestamp.valueOf("2026-10-03 12:30:00"), rows.getTimestamp("completedAt"));
                }
                assertFalse(rows.next(), query);
            }
        }
    }

    @Test
    void pqcPageKeepsGroupRepresentativeAndFiltersBeforePagination() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            event(db, 1, 103, null); event(db, 1, 104, null); event(db, 2, 105, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET process_id=10,server_submit_time='2026-10-02 10:00:00'");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET process_id=20 WHERE id=104");
            }
            var params = request(null, 1, 1);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setProcessIds(Set.of(10L));
            assertEquals(2, productionCount(db, params));
            assertEquals(List.of("103:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setPageNo(2);
            assertEquals(List.of("102:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setPageNo(3);
            assertEquals(List.of(), productionPageRows(db, params));
        }
    }
    @Test
    void pqcResultFilterUsesTheInspectionRecordBeforePagination() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null);
            event(db, 1, 102, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("INSERT INTO mes_pro_process_pool_pqc_record(event_id,tenant_id,deleted,inspection_result) "
                        + "VALUES(101,1,0,'FAILURE'),(102,1,0,'SUCCESS'),(102,2,0,'FAILURE'),(102,1,1,'FAILURE')");
            }
            var params = new java.util.HashMap<>(request(null, 1, 1));
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setListFilters("[{\"key\":\"pqcResult\",\"operator\":\"eq\",\"value\":\"FAILURE\"}]");
            params.put("ew", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(req,
                    cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesSubmissionListFilters.FIELDS));
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("101:0:原始记录暂无修改"), productionPageRows(db, params));
        }
    }

    @Test
    void historyAndDetailResolveCommonRegulationFromSubmittedProcessWithinTenant() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null);
            review(db, 1, 201, 101, "APPROVED");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET qa_process_id=301 WHERE id=101");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation_process(id,tenant_id,process_name,regulation_version_id) VALUES(301,1,'初包装过程检验规程',401)");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation_version(id,tenant_id,regulation_id) VALUES(401,1,501)");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation(id,tenant_id,owner_module) VALUES(501,1,'MES_QA_COMMON'),(501,2,'MES_QA')");
            }
            var page = request("APPROVED", 1, 20);
            ((ProcessPoolTimelinePageReqVO) page.get("reqVO")).setPqcFormView("HISTORY");
            for (var name : List.of("selectTimelinePage", "selectTimelineDetailById")) {
                Map<String, Object> params = name.equals("selectTimelinePage") ? page : Map.of("id", 101L);
                var sql = configuration().getMappedStatement(NAMESPACE + "." + name).getBoundSql(params);
                try (var st = db.prepareStatement(tenantSql(sql))) {
                    bind(st, sql, params);
                    try (var rows = st.executeQuery()) {
                        assertTrue(rows.next(), name);
                        assertEquals("初包装过程检验规程", rows.getString("qaProcessName"));
                        assertEquals("MES_QA_COMMON", rows.getString("qaRegulationOwnerModule"));
                        assertFalse(rows.next(), name);
                    }
                }
            }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"初包装过程检验规程", "美联初包装过程检验规程", "美联初包装"})
    void pqcProcessFilterUsesDisplayedCommonNamesBeforePagination(String smallPackaging) throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (long id = 101; id <= 103; id++) {
                event(db, 1, id, null);
            }
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET qa_process_id=id+200");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation_process(id,tenant_id,process_name,regulation_version_id) "
                        + "VALUES(301,1,'" + smallPackaging + "',401),(302,1,'大中包装过程检验规程',401),(303,1,'" + smallPackaging + "',402)");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation_version(id,tenant_id,regulation_id) VALUES(401,1,501),(402,1,502)");
                st.executeUpdate("INSERT INTO mes_qa_inspection_regulation(id,tenant_id,owner_module) VALUES(501,1,'MES_QA_COMMON'),(502,1,'MES_QA')");
            }
            for (var expected : Map.of("小包装", 101, "中大包装", 102, smallPackaging, 103).entrySet()) {
                var params = new java.util.HashMap<>(request(null, 1, 1));
                var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
                req.setListFilters("[{\"key\":\"process\",\"operator\":\"eq\",\"value\":\"" + expected.getKey() + "\"}]");
                params.put("ew", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(req,
                        cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesSubmissionListFilters.FIELDS));
                assertEquals(1, productionCount(db, params));
                assertEquals(List.of(expected.getValue() + ":0:原始记录暂无修改"), productionPageRows(db, params));
            }
        }
    }

    @Test
    void pqcDynamicTaskFiltersBindTaskJoinBeforeCountAndPagination() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null); event(db, 1, 102, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("INSERT INTO mes_pqc_inspection_task(id,tenant_id,inspection_type,round_no) VALUES(201,1,'FIRST',2),(202,1,'PATROL',3)");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET feedback_source_type='MES_PQC_INSPECTION_TASK',pqc_task_id=id+100");
            }
            var params = new java.util.HashMap<String, Object>(request(null, 1, 20));
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setListFilters("[{\"key\":\"inspectionType\",\"operator\":\"eq\",\"value\":\"FIRST\"},{\"key\":\"roundNo\",\"operator\":\"eq\",\"value\":\"2\"}]");
            params.put("ew", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(req,
                    cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesSubmissionListFilters.FIELDS));
            for (String statement : List.of("selectTimelineCount", "selectTimelinePage")) {
                var sql = configuration().getMappedStatement(NAMESPACE + "." + statement).getBoundSql(params);
                String rendered = tenantSql(sql);
                org.junit.jupiter.api.Assertions.assertTrue(rendered.contains("JOIN mes_pqc_inspection_task pqc_task"));
                org.junit.jupiter.api.Assertions.assertTrue(rendered.contains("pqc_task.inspection_type"));
                org.junit.jupiter.api.Assertions.assertTrue(rendered.contains("pqc_task.round_no"));
            }
        }
    }
    private static void assertWorkbenchPage(Connection db, Map<String, Object> params, long id, long total,
                                            long reviewId, int round, String originalStatus) throws Exception {
        var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
        assertEquals(1, sql.getSql().split("FROM mes_pro_process_pool_submission_review review_log", -1).length - 1);
        assertFalse(sql.getSql().contains("FROM mes_pro_process_pool_submission_review rr"));
        try (var st = db.prepareStatement(tenantSql(sql))) {
            bind(st, sql, params);
            try (var rows = st.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(id, rows.getLong("id"));
                assertEquals(total, rows.getLong("workbenchTotal"));
                assertEquals(originalStatus, rows.getString("displayedReviewStatus"));
                assertEquals(reviewId, rows.getLong("displayedReviewId"));
                assertEquals(round, rows.getInt("displayedReviewRound"));
                if (reviewId != 0) assertEquals("PENDING", rows.getString("submissionReviewStatus"));
                assertFalse(rows.next());
            }
        }
    }

    private static List<String> productionPageRows(Connection db, Map<String, Object> params) throws Exception {
        BoundSql sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
        // Exercise the same tenant SQL rewriting used by the application, including the CTE.
        try (var st = db.prepareStatement(tenantSql(sql))) {
            bind(st, sql, params);
            var result = new ArrayList<String>();
            try (var rows = st.executeQuery()) {
                while (rows.next()) result.add(rows.getLong("id") + ":"
                        + (rows.getString("auditCopySummary").contains("字段 2 个") ? 2 : 0)
                        + ":" + rows.getString("modificationHistorySummary"));
            }
            return result;
        }
    }

    @Test
    void orderReviewFlagUsesOnlyPendingReviewsOfTheSameTenantAndWorkOrder() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=10");
                st.executeUpdate("INSERT INTO mes_pro_edhr_nonconformance_review VALUES(2,10,0,'pending_review'),(1,11,0,'pending_review'),(1,10,1,'pending_review'),(1,10,0,'closed')");
            }
            assertOrderReviewPending(db, false);
            try (var st = db.createStatement()) {
                st.executeUpdate("INSERT INTO mes_pro_edhr_nonconformance_review VALUES(1,10,0,'pending_review')");
            }
            assertOrderReviewPending(db, true);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_edhr_nonconformance_review SET review_status='closed' WHERE tenant_id=1 AND work_order_id=10 AND deleted=0");
            }
            assertOrderReviewPending(db, false);
        }
    }

    private static void assertOrderReviewPending(Connection db, boolean expected) throws Exception {
        var params = productionRequest(null);
        var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
        try (var st = db.prepareStatement(tenantSql(sql))) {
            bind(st, sql, params);
            try (var rows = st.executeQuery()) {
                org.junit.jupiter.api.Assertions.assertTrue(rows.next());
                assertEquals(expected, rows.getBoolean("nonconformanceReviewPending"));
                org.junit.jupiter.api.Assertions.assertFalse(rows.next());
            }
        }
    }

    @Test
    void productionPageReflectsOrderFreezeAndUnfreezeWithoutAReview() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=10");
                st.executeUpdate("INSERT INTO mes_pro_work_order(id,tenant_id,temporary_frozen) VALUES(10,1,TRUE),(10,2,FALSE)");
            }
            for (boolean frozen : List.of(true, false)) {
                try (var st = db.createStatement()) {
                    st.executeUpdate("UPDATE mes_pro_work_order SET temporary_frozen=" + frozen + " WHERE id=10 AND tenant_id=1");
                }
                var params = productionRequest(null);
                var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
                try (var st = db.prepareStatement(tenantSql(sql))) {
                    bind(st, sql, params);
                    try (var rows = st.executeQuery()) {
                        org.junit.jupiter.api.Assertions.assertTrue(rows.next());
                        assertEquals(frozen, rows.getBoolean("temporaryFrozen"));
                        org.junit.jupiter.api.Assertions.assertFalse(rows.getBoolean("nonconformanceReviewPending"));
                        org.junit.jupiter.api.Assertions.assertFalse(rows.next());
                    }
                }
            }
        }
    }

    private static long productionCount(Connection db, Map<String, Object> params) throws Exception {
        var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelineCount").getBoundSql(params);
        try (var st = db.prepareStatement(tenantSql(sql))) {
            bind(st, sql, params);
            try (var rows = st.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    @Test
    void rejectedHistoryOnlyAllowsEndingTheCurrentPendingReturn() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null);
            review(db, 1, 204, 101, "REJECTED");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=20,report_output_quantity=1,raw_payload='{\"activeOrderId\":413}'");
                st.executeUpdate("""
                        INSERT INTO mes_active_order_handoff_task(id,tenant_id,active_order_id,source_id,round_id,task_type,source_type,status)
                        VALUES(1,1,413,101,203,'PRODUCTION_REVIEW','PROCESS_POOL_EVENT_REJECTED_REVIEW','TODO'),
                              (2,2,413,101,204,'PRODUCTION_REVIEW','PROCESS_POOL_EVENT_REJECTED_REVIEW','TODO')
                        """);
                var params = productionRequest("REJECTED");
                ((ProcessPoolTimelinePageReqVO) params.get("reqVO")).setAllocationView("HISTORY");
                var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
                try (var query = db.prepareStatement(tenantSql(sql))) {
                    bind(query, sql, params);
                    for (String change : List.of("round_id=203", "round_id=204", "status='CANCELED'")) {
                        st.executeUpdate("UPDATE mes_active_order_handoff_task SET " + change + " WHERE id=1");
                        try (var result = query.executeQuery()) {
                            assertTrue(result.next());
                            assertEquals("REJECTED", result.getString("submissionReviewStatus"));
                            assertEquals(!change.equals("round_id=204"), result.getBoolean("productionReportLocked"));
                            assertFalse(result.next());
                        }
                    }
                }
            }
        }
    }

    @Test
    void approvedHistoryRequiresEveryOriginalCycleToRemainOpenEvenWhenTheWorkOrderIsReused() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (long id = 101; id <= 110; id++) {
                event(db, 1, id, null);
                review(db, 1, id + 100, id, "APPROVED");
            }
            try (var st = db.createStatement()) {
                st.executeUpdate("ALTER TABLE mes_pro_process_pool_active_order ADD work_order_id BIGINT");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=20,report_output_quantity=1");
                st.executeUpdate("""
                        INSERT INTO mes_pro_process_pool_active_order
                            (id,tenant_id,work_order_id,active_status,business_status,deleted) VALUES
                            (10,1,20,'CLOSED','ACTIVE',0), (11,1,20,'ACTIVE','VOIDED',0),
                            (12,1,20,'ACTIVE','ACTIVE',1), (13,2,20,'ACTIVE','ACTIVE',0),
                            (14,1,20,'ACTIVE','ACTIVE',0), (15,1,20,'ACTIVE','ACTIVE',0)
                        """);
                st.executeUpdate("""
                        INSERT INTO mes_pro_process_pool_report_allocation
                            (id,tenant_id,event_id,active_order_id,lifecycle_status,deleted) VALUES
                            (1,1,101,10,'CURRENT',0), (2,1,102,11,'CURRENT',0),
                            (3,1,103,12,'CURRENT',0), (4,1,104,13,'CURRENT',0),
                            (5,1,105,14,'CURRENT',0), (6,1,106,14,'CURRENT',0),
                            (7,1,106,10,'CURRENT',0), (8,1,107,15,'CURRENT',0)
                        """);
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_completion_receipt(tenant_id,active_order_id) VALUES(1,15)");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload='{\"activeOrderId\":10}' WHERE id=108");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload='{\"activeOrderId\":14}' WHERE id=109");
            }
            var params = productionRequest("APPROVED");
            ((ProcessPoolTimelinePageReqVO) params.get("reqVO")).setAllocationView("HISTORY");
            var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
            var locks = new java.util.HashMap<Long, Boolean>();
            try (var query = db.prepareStatement(tenantSql(sql))) {
                bind(query, sql, params);
                try (var result = query.executeQuery()) {
                    while (result.next()) {
                        long id = result.getLong("id");
                        assertFalse(locks.containsKey(id));
                        locks.put(id, result.getBoolean("productionReportLocked"));
                        assertFalse(result.wasNull());
                    }
                }
            }
            assertEquals(Map.of(101L, true, 102L, true, 103L, true, 104L, true, 105L, false,
                    106L, true, 107L, true, 108L, true, 109L, false, 110L, true), locks);
        }
    }

    @Test
    void productionReportLockUsesCurrentCyclesWithoutChangingHistoryOrRelease() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (long id : List.of(101L, 102L, 103L, 104L)) event(db, 1, id, null);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT',work_order_id=20,report_management_status='PENDING_RELEASE',report_output_quantity=1");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload='{\"activeOrderId\":2134219677844803584}' WHERE id=104");
                st.executeUpdate("""
                        INSERT INTO mes_pro_process_pool_report_allocation(id,tenant_id,event_id,active_order_id,lifecycle_status,deleted) VALUES
                        (1,1,101,10,'CURRENT',0),(2,1,101,11,'CURRENT',0),(3,1,102,12,'CURRENT',0),
                        (4,1,103,10,'CURRENT',0),(5,1,103,11,'SUPERSEDED',0),(6,1,103,12,'CURRENT',1),
                        (7,2,103,11,'CURRENT',0),(8,1,104,10,'SUPERSEDED',0)
                        """);
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_completion_receipt(tenant_id,active_order_id,deleted) VALUES(1,11,0),(2,10,0),(1,10,1),(1,2134219677844803584,0)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_release_application(tenant_id,active_order_id,deleted) VALUES(1,12,0),(1,10,1),(2,10,0)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_completion_receipt VALUES(1,10,0,901)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_release_application(tenant_id,active_order_id,application_status) VALUES(1,10,'PQC_RELEASE_WITHDRAWN')");
            }
            review(db, 1, 204, 104, "REJECTED");
            for (String view : List.of("WORKBENCH", "HISTORY")) {
                var params = productionRequest(null);
                ((ProcessPoolTimelinePageReqVO) params.get("reqVO")).setAllocationView(view);
                var sql = configuration().getMappedStatement(NAMESPACE + ".selectTimelinePage").getBoundSql(params);
                var locks = new java.util.HashMap<Long, Boolean>();
                try (var st = db.prepareStatement(tenantSql(sql))) {
                    bind(st, sql, params);
                    try (var rows = st.executeQuery()) {
                        while (rows.next()) {
                            long id = rows.getLong("id");
                            assertFalse(locks.containsKey(id));
                            locks.put(id, rows.getBoolean("productionReportLocked"));
                            assertFalse(rows.wasNull());
                            assertFalse(rows.getBoolean("released"));
                            if (id == 104L) assertEquals("REJECTED", rows.getString("submissionReviewStatus"));
                        }
                    }
                }
                assertEquals("WORKBENCH".equals(view) ? Map.of(101L, true, 102L, true, 103L, false)
                        : Map.of(101L, true, 102L, true, 103L, false, 104L, true), locks);
            }
        }
    }

    @Test
    void scopedAllocationTotalsStillIncludeOtherReportsForSameOrderProcess() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            try (var st = db.createStatement()) {
                st.execute("CREATE TABLE mes_pro_process_pool_active_order_process_snapshot(tenant_id BIGINT,active_order_id BIGINT,route_process_id BIGINT,process_id BIGINT,planned_quantity_snapshot DECIMAL,erp_fixed_quantity_snapshot DECIMAL,production_config_snapshot_json VARCHAR,deleted INT DEFAULT 0)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_report_allocation(id,tenant_id,event_id,active_order_id,work_order_id,route_process_id,process_id,allocated_quantity,lifecycle_status) VALUES(1,1,101,10,20,30,40,60,'CURRENT'),(2,1,102,10,20,30,40,50,'CURRENT'),(3,1,103,10,20,31,40,900,'CURRENT'),(4,1,104,10,20,30,40,900,'SUPERSEDED'),(5,2,101,10,20,30,40,900,'CURRENT')");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_process_snapshot(tenant_id,active_order_id,route_process_id,process_id,planned_quantity_snapshot,erp_fixed_quantity_snapshot,production_config_snapshot_json) VALUES(1,10,30,40,900,100,'{\"lossCoefficient\":1}')");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_release_application(tenant_id,active_order_id,release_transaction_id) VALUES(1,10,50)");
                st.executeUpdate("INSERT INTO mes_pro_edhr_release_transaction(id,tenant_id,release_status) VALUES(50,1,'RELEASED')");
            }
            var params = Map.<String, Object>of("eventIds", List.of(101L));
            var sql = configuration().getMappedStatement(NAMESPACE + ".selectReportAllocationsByEventIds").getBoundSql(params);
            try (var st = db.prepareStatement(tenantSql(sql))) {
                bind(st, sql, params);
                try (var rows = st.executeQuery()) {
                    org.junit.jupiter.api.Assertions.assertTrue(rows.next());
                    assertEquals(1, rows.getLong("allocationId"));
                    assertEquals(0, new java.math.BigDecimal("10").compareTo(rows.getBigDecimal("overageQuantity")));
                    org.junit.jupiter.api.Assertions.assertTrue(rows.getBoolean("needsAdjustment"));
                    org.junit.jupiter.api.Assertions.assertTrue(rows.getBoolean("released"));
                    org.junit.jupiter.api.Assertions.assertFalse(rows.next());
                }
            }
        }
    }

    private static String tenantSql(BoundSql sql) {
        return new com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor(
                new com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler() {
                    public net.sf.jsqlparser.expression.Expression getTenantId() {
                        return new net.sf.jsqlparser.expression.LongValue(1);
                    }
                }).parserSingle(sql.getSql(), null);
    }

    @Test
    void productionQuantitiesUseWholeOrderProcessCurrentAllocations() throws Exception {
        try (Connection db = database()) {
            try (var st = db.createStatement()) {
                st.execute("ALTER TABLE mes_pro_process_pool_event ADD process_id BIGINT");
                st.execute("ALTER TABLE mes_pro_work_order ADD quantity DECIMAL(18,2)");
                st.execute("CREATE TABLE mes_pro_process_pool_report_allocation(tenant_id BIGINT,event_id BIGINT,work_order_id BIGINT,process_id BIGINT,allocated_quantity DECIMAL(18,2),lifecycle_status VARCHAR(40),deleted INT DEFAULT 0)");
                st.executeUpdate("INSERT INTO mes_pro_work_order(id,tenant_id,quantity,deleted) VALUES(20,1,500,0),(21,1,800,0),(22,1,900,1),(23,2,900,0)");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_event(id,tenant_id,event_type,work_order_id,process_id,deleted) VALUES(101,1,'PRODUCTION_SUBMIT',20,40,0),(102,1,'PRODUCTION_SUBMIT',20,40,0),(103,1,'PRODUCTION_SUBMIT',21,40,0),(104,1,'PRODUCTION_SUBMIT',22,40,0),(105,1,'PRODUCTION_SUBMIT',23,40,0),(106,1,'PRODUCTION_SUBMIT',20,NULL,0),(107,2,'PRODUCTION_SUBMIT',20,40,0),(108,1,'PQC_INSPECTION',20,40,0),(109,1,'PRODUCTION_SUBMIT',20,40,1)");
                // Only event 101 is requested. Event 102's allocation must still contribute.
                st.executeUpdate("INSERT INTO mes_pro_process_pool_report_allocation(tenant_id,event_id,work_order_id,process_id,allocated_quantity,lifecycle_status,deleted) VALUES(1,101,20,40,60.25,'CURRENT',0),(1,102,20,40,50.5,'CURRENT',0),(1,101,20,41,900,'CURRENT',0),(1,101,24,40,900,'CURRENT',0),(1,101,20,40,900,'SUPERSEDED',0),(1,101,20,40,900,'CURRENT',1),(2,101,20,40,900,'CURRENT',0)");
            }
            var params = Map.<String, Object>of("eventIds", List.of(101L, 103L, 104L, 105L, 106L, 107L, 108L, 109L));
            var sql = configuration().getMappedStatement(NAMESPACE + ".selectProductionOrderQuantitiesByEventIds").getBoundSql(params);
            try (var st = db.prepareStatement(tenantSql(sql))) {
                bind(st, sql, params);
                var quantities = new java.util.HashMap<Long, java.math.BigDecimal>();
                var totals = new java.util.HashMap<Long, java.math.BigDecimal>();
                try (var rows = st.executeQuery()) {
                    while (rows.next()) {
                        quantities.put(rows.getLong("id"), rows.getBigDecimal("processReportedQuantity"));
                        totals.put(rows.getLong("id"), rows.getBigDecimal("workOrderQuantity"));
                    }
                }
                assertEquals(Set.of(101L, 103L, 104L, 105L, 106L), quantities.keySet());
                assertEquals(0, new java.math.BigDecimal("110.75").compareTo(quantities.get(101L)));
                assertEquals(0, new java.math.BigDecimal("500").compareTo(totals.get(101L)));
                assertEquals(0, java.math.BigDecimal.ZERO.compareTo(quantities.get(103L)));
                assertEquals(0, new java.math.BigDecimal("800").compareTo(totals.get(103L)));
                // Missing/deleted/cross-tenant orders and unknown processes must remain unknown.
                for (Long id : List.of(104L, 105L, 106L)) {
                    org.junit.jupiter.api.Assertions.assertNull(quantities.get(id));
                }
                org.junit.jupiter.api.Assertions.assertNull(totals.get(104L));
                org.junit.jupiter.api.Assertions.assertNull(totals.get(105L));
            }
            var fields = cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesSubmissionListFilters.FIELDS;
            try (var st = db.prepareStatement("SELECT pool_event.id FROM mes_pro_process_pool_event pool_event "
                    + "LEFT JOIN mes_pro_work_order work_order ON work_order.id=pool_event.work_order_id "
                    + "AND work_order.tenant_id=pool_event.tenant_id AND work_order.deleted=0 "
                    + "WHERE pool_event.tenant_id=1 AND pool_event.deleted=0 AND pool_event.event_type='PRODUCTION_SUBMIT' "
                    + "AND (" + fields.get("processReportedQuantity").expression() + ")>=? "
                    + "AND " + fields.get("workOrderQuantity").expression() + "=? ORDER BY pool_event.id")) {
                st.setBigDecimal(1, new java.math.BigDecimal("110.75"));
                st.setBigDecimal(2, new java.math.BigDecimal("500"));
                var ids = new ArrayList<Long>();
                try (var rows = st.executeQuery()) {
                    while (rows.next()) ids.add(rows.getLong(1));
                }
                assertEquals(List.of(101L, 102L), ids);
            }
        }
    }

    private static void productionPageSchema(Connection db) throws Exception {
        try (var st = db.createStatement()) {
            st.execute("CREATE TABLE mes_pro_edhr_nonconformance_review(tenant_id BIGINT,work_order_id BIGINT,deleted INT DEFAULT 0,review_status VARCHAR(40))");
            for (String column : List.of("server_submit_time TIMESTAMP", "process_id BIGINT", "device_id BIGINT",
                    "template_type VARCHAR(40)", "simulated INT DEFAULT 0", "pool_id BIGINT", "device_account_id BIGINT", "workstation_id BIGINT",
                    "route_id BIGINT", "qa_process_id BIGINT", "pqc_task_id BIGINT", "feedback_source_type VARCHAR(40)",
                    "feedback_source_id BIGINT", "recordbook_source_id BIGINT", "report_output_quantity DECIMAL",
                    "report_allocated_quantity DECIMAL", "report_unallocated_quantity DECIMAL", "report_release_status VARCHAR(40)")) {
                st.execute("ALTER TABLE mes_pro_process_pool_event ADD " + column);
            }
            for (String column : List.of("code VARCHAR(40)", "name VARCHAR(40)", "product_id BIGINT", "batch_code VARCHAR(40)", "temporary_frozen BOOLEAN")) {
                st.execute("ALTER TABLE mes_pro_work_order ADD " + column);
            }
            for (String table : List.of("mes_md_item", "mes_pro_process", "mes_md_workstation")) {
                st.execute("CREATE TABLE " + table + "(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,code VARCHAR(40),name VARCHAR(40))");
            }
            st.execute("CREATE TABLE system_users(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,nickname VARCHAR(40),username VARCHAR(40))");
            st.execute("ALTER TABLE system_electronic_signature ADD business_occurred_at TIMESTAMP");
            st.execute("CREATE TABLE mes_pro_process_pool_team_employee_profile(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,display_name VARCHAR(40),employee_name VARCHAR(40))");
            st.execute("CREATE TABLE mes_pqc_inspection_task(id BIGINT,daily_production_quantity BIGINT,superseded INT NOT NULL DEFAULT 0,tenant_id BIGINT,deleted INT DEFAULT 0,active_order_id BIGINT,inspection_type VARCHAR(40),business_date DATE,shift_code VARCHAR(40),round_no INT,inspection_group_no INT,task_status VARCHAR(40),submitted_event_id BIGINT)");
            st.execute("CREATE TABLE mes_pro_process_pool_active_order(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,joined_at TIMESTAMP,active_status VARCHAR(40),business_status VARCHAR(40),release_decision_id BIGINT,released_at TIMESTAMP)");
            st.execute("CREATE TABLE mes_qa_inspection_regulation_process(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,process_code VARCHAR(40),process_name VARCHAR(40),regulation_version_id BIGINT)");
            st.execute("CREATE TABLE mes_qa_inspection_regulation_version(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,regulation_id BIGINT)");
            st.execute("CREATE TABLE mes_qa_inspection_regulation(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,owner_module VARCHAR(40))");
            st.execute("CREATE TABLE mes_pro_process_pool_pqc_record(event_id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,inspection_result VARCHAR(40),process_inspection_aggregation_status VARCHAR(40),process_inspection_review_id BIGINT,process_inspection_aggregated_at TIMESTAMP)");
            st.execute("CREATE TABLE mes_pro_edhr_batch_execution(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,work_order_id BIGINT,route_id BIGINT,batch_code VARCHAR(40),status INT,attempt_no INT)");
            st.execute("CREATE TABLE mes_pro_process_pool_report_allocation(id BIGINT,tenant_id BIGINT,event_id BIGINT,active_order_id BIGINT,work_order_id BIGINT,route_process_id BIGINT,process_id BIGINT,allocated_quantity DECIMAL,allocation_mode VARCHAR(32),lifecycle_status VARCHAR(40),deleted INT DEFAULT 0)");
            st.execute("CREATE TABLE mes_pro_process_pool_active_order_completion_receipt(tenant_id BIGINT,active_order_id BIGINT,deleted INT DEFAULT 0,withdrawn_application_id BIGINT DEFAULT 0)");
            st.execute("CREATE TABLE mes_pro_process_pool_active_order_release_application(tenant_id BIGINT,active_order_id BIGINT,deleted INT DEFAULT 0,release_transaction_id BIGINT,application_status VARCHAR(32) DEFAULT 'PQC_RELEASE_PENDING')");
            st.execute("CREATE TABLE mes_pro_edhr_release_transaction(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,release_status VARCHAR(40))");
            st.execute("CREATE TABLE mes_pro_process_pool_review_copy(id BIGINT,tenant_id BIGINT,event_id BIGINT,deleted INT DEFAULT 0,review_status VARCHAR(40))");
            st.execute("CREATE TABLE mes_pro_process_pool_review_copy_field(tenant_id BIGINT,review_copy_id BIGINT,deleted INT DEFAULT 0)");
        }
    }

    @Test
    void frozenReviewEventScopeFiltersRealCountAndPageAndEmptyScopeReturnsNothing() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "a"); event(db, 1, 102, "a");
            event(db, 1, 103, "b"); event(db, 1, 104, null); event(db, 2, 999, null);
            var params = request("PENDING", 1, 20);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            assertScopedRows(db, params, 3, List.of("104:PENDING", "103:PENDING", "102:PENDING"));
            req.setEventIds(Set.of(101L, 102L, 104L, 999L));
            assertScopedRows(db, params, 2, List.of("104:PENDING", "102:PENDING"));
            req.setPageSize(1); req.setPageNo(2);
            assertScopedRows(db, params, 2, List.of("102:PENDING"));
            req.setEventIds(Set.of());
            assertScopedRows(db, params, 0, List.of());
            req.setEventIds(null); req.setPageNo(1); req.setPageSize(20);
            assertScopedRows(db, params, 3, List.of("104:PENDING", "103:PENDING", "102:PENDING"));
        }
    }

    private static void assertScopedRows(Connection db, Map<String, Object> params, long total,
                                         List<String> expected) throws Exception {
        assertEquals(expected, rows(db, params));
        BoundSql count = configuration().getMappedStatement(NAMESPACE + ".selectTimelineCount").getBoundSql(params);
        try (var statement = db.prepareStatement(count.getSql() + " AND pool_event.tenant_id = 1")) {
            bind(statement, count, params);
            try (var result = statement.executeQuery()) { result.next(); assertEquals(total, result.getLong(1)); }
        }
    }

    @Test
    void reviewScopeKeepsExcludedGroupMembersWithoutGrantingAccessToThem() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            event(db, 1, 103, null); event(db, 1, 104, "unrelated");
            event(db, 2, 201, "g");
            review(db, 1, 301, 101, "REJECTED");
            review(db, 1, 304, 104, "REJECTED");
            review(db, 2, 401, 201, "REJECTED");
            var params = new java.util.HashMap<String, Object>(request(null, 1, 20));
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setEventIds(Set.of(102L, 103L));
            // The excluded rejected member still determines the group representative;
            // neither it nor the authorized pending sibling may leak into this page.
            assertScopedRows(db, params, 1, List.of("103:PENDING"));
            req.setSubmissionReviewStatus("PENDING");
            assertScopedRows(db, params, 1, List.of("103:PENDING"));
            req.setEventIds(Set.of(101L, 102L, 103L));
            req.setSubmissionReviewStatus(null);
            assertScopedRows(db, params, 2, List.of("103:PENDING", "101:REJECTED"));
            correction(db, 1, 501, 101, 301, 901L);
            req.setEventIds(Set.of(102L, 103L));
            assertScopedRows(db, params, 2, List.of("103:PENDING", "102:PENDING"));
        }
    }

    private static void linkInitialReviewSources(Connection db) throws Exception {
        try (var st = db.createStatement()) {
            st.executeUpdate("UPDATE mes_pro_process_pool_event SET feedback_source_type='MES_PQC_INSPECTION_TASK',"
                    + "feedback_source_id=id,pqc_task_id=id,server_submit_time='2026-10-02 10:00:00'");
            st.executeUpdate("INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,submitted_event_id,"
                    + "business_date,inspection_group_no,round_no,task_status) "
                    + "SELECT id,tenant_id,id-90,id,'2026-10-02',1,1,'SUBMITTED' FROM mes_pro_process_pool_event");
            st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,joined_at,active_status,business_status) "
                    + "SELECT active_order_id,tenant_id,'2026-10-02 08:30:00','ACTIVE','PRODUCING' FROM mes_pqc_inspection_task");
        }
    }

    @Test
    void processDetailReadsEveryAuthorizedSubmissionInTheSameCycleAndInspectionProcess() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            for (int id = 101; id <= 110; id++) event(db, id == 110 ? 2 : 1, id, id < 103 ? "g" : null);
            linkInitialReviewSources(db);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET work_order_id=81,qa_process_id=41");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET active_order_id=11 WHERE id!=104");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET qa_process_id=42 WHERE id IN (101,105)");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET actual_employee_id=7,signature_id=id+800");
                st.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,subject_type,action_code,actor_id,"
                        + "verification_status,signed_at,canonical_content_json) VALUES"
                        + "(901,1,'MES','MES_BATCH_RECORD','PQC_SUBMIT',7,'VALID','2026-10-02 09:00:00','{\"signatureIdentity\":{\"displayName\":\"首检员\"}}'),"
                        + "(902,1,'MES','MES_BATCH_RECORD','PQC_SUBMIT',7,'VALID','2026-10-02 09:30:00','{\"signatureIdentity\":{\"displayName\":\"巡检员\"}}'),"
                        + "(903,1,'MES','MES_BATCH_RECORD','PQC_SUBMIT',8,'VALID','2026-10-02 10:00:00','{}')");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET work_order_id=82 WHERE id=106");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET task_status='CANCELLED' WHERE id=107");
            }
            review(db, 1, 201, 102, "APPROVED");
            review(db, 1, 202, 108, "REJECTED");
            for (boolean history : List.of(false, true)) {
                var params = Map.<String, Object>of("eventId", 102L, "activeOrderId", 11L, "history", history,
                        "allowedIds", List.of(101L, 102L, 103L, 104L, 105L, 106L, 107L, 108L, 110L));
                var sql = configuration().getMappedStatement(NAMESPACE + ".selectPqcProcessSubmissions")
                        .getBoundSql(params);
                var ids = new ArrayList<Long>();
                try (var st = db.prepareStatement(tenantSql(sql))) {
                    bind(st, sql, params);
                    try (var rows = st.executeQuery()) {
                        while (rows.next()) {
                            long id = rows.getLong("id");
                            ids.add(id);
                            if (id == 103) {
                                org.junit.jupiter.api.Assertions.assertNull(rows.getObject("signatureId"));
                            } else {
                                assertEquals(id + 800, rows.getLong("signatureId"));
                                assertEquals(id == 101 ? "首检员" : "巡检员", rows.getString("signerName"));
                                assertEquals(rows.getTimestamp("signedAt"), rows.getTimestamp("completedAt"));
                            }
                        }
                    }
                }
                assertEquals(history ? List.of(102L) : List.of(101L, 102L, 103L), ids);
            }
        }
    }

    @Test
    void currentReviewFiltersFormalTaskAndOrderBeforeCountAndLimitButHistoryStillReadsApprovals() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            var ids = new java.util.LinkedHashSet<Long>();
            for (long id = 101; id <= 115; id++) {
                event(db, id == 115 ? 2 : 1, id, null);
                ids.add(id);
            }
            linkInitialReviewSources(db);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET active_order_id=11,business_date='2026-10-01' WHERE id=103");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET inspection_group_no=2 WHERE id=104");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET round_no=2 WHERE id=105");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET task_status='CANCELLED' WHERE id=106");
                st.executeUpdate("UPDATE mes_pro_process_pool_active_order SET business_status='COMPLETED' WHERE id=17");
                st.executeUpdate("UPDATE mes_pro_process_pool_active_order SET business_status='RELEASED' WHERE id=18");
                st.executeUpdate("UPDATE mes_pro_process_pool_active_order SET released_at=joined_at WHERE id=19");
                st.executeUpdate("UPDATE mes_pro_process_pool_active_order SET release_decision_id=71 WHERE id=20");
                st.executeUpdate("UPDATE mes_pro_process_pool_active_order SET active_status='CLOSED' WHERE id=21");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_release_application(tenant_id,active_order_id,release_transaction_id) VALUES(1,22,72),(2,11,73)");
                st.executeUpdate("INSERT INTO mes_pro_edhr_release_transaction(id,tenant_id,release_status) VALUES(72,1,'RELEASED'),(73,2,'RELEASED')");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET submitted_event_id=999 WHERE id=113");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET feedback_source_id=999 WHERE id=114");
            }
            var params = request("PENDING", 1, 1);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setPqcFormView("CURRENT");
            req.setEventIds(ids);
            assertEquals(2, productionCount(db, params));
            assertEquals(List.of("102:0:原始记录暂无修改"), productionPageRows(db, params));
            req.setPageNo(2);
            assertEquals(List.of("101:0:原始记录暂无修改"), productionPageRows(db, params));
            for (long id : List.of(103L, 105L, 106L, 107L, 112L)) review(db, 1, id + 100, id, "APPROVED");
            req.setPageNo(1); req.setPqcFormView("HISTORY"); req.setSubmissionReviewStatus("APPROVED");
            assertEquals(5, productionCount(db, params));
            assertEquals(List.of("112:0:原始记录暂无修改"), productionPageRows(db, params));
        }
    }

    @Test
    void correctedInitialMemberWinsOverHistoricalRejectedMemberAndKeepsApprovedSiblingContext() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, "g"); event(db, 1, 102, "g"); event(db, 1, 103, "g"); event(db, 1, 104, "g");
            linkInitialReviewSources(db);
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET active_order_id=11");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET task_status='CONFIRMED' WHERE id=102");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET round_no=2 WHERE id=103");
                st.executeUpdate("UPDATE mes_pqc_inspection_task SET task_status='CANCELLED' WHERE id=104");
            }
            review(db, 1, 201, 101, "REJECTED"); review(db, 1, 202, 102, "APPROVED");
            review(db, 1, 203, 103, "REJECTED");
            var params = request("PENDING", 1, 1);
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setPqcFormView("CURRENT"); req.setEventIds(Set.of(101L, 102L));
            assertEquals(0, productionCount(db, params));
            correction(db, 1, 301, 101, 201, 901L);
            assertEquals(1, productionCount(db, params));
            assertEquals(List.of("101:0:原始记录已修改 1 次"), productionPageRows(db, params));
            assertDisplayedContexts(db, true, List.of("101:301:201:0:REJECTED", "102:0:202:0:APPROVED"));
            assertDisplayedContexts(db, false, List.of("101:301:201:0:REJECTED", "102:0:202:0:APPROVED",
                    "103:0:203:0:REJECTED", "104:0:0:0:PENDING"));
        }
    }

    @Test
    void currentAndHistoryCountsKeepReleaseAndReviewFilters() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            event(db, 1, 101, null); event(db, 1, 102, null); event(db, 1, 103, null);
            review(db, 1, 201, 101, "APPROVED"); review(db, 1, 202, 102, "APPROVED");
            linkInitialReviewSources(db);
            try (var st = db.createStatement()) {
                st.executeUpdate("INSERT INTO mes_pro_process_pool_active_order_release_application(tenant_id,active_order_id,release_transaction_id) VALUES(1,12,22)");
                st.executeUpdate("INSERT INTO mes_pro_edhr_release_transaction(id,tenant_id,release_status) VALUES(22,1,'RELEASED')");
            }
            var params = new java.util.HashMap<String, Object>(request(null, 1, 20));
            var req = (ProcessPoolTimelinePageReqVO) params.get("reqVO");
            req.setEventIds(Set.of(101L, 102L, 103L));
            req.setPqcFormView("CURRENT");
            assertEquals(1, productionCount(db, params));
            req.setSubmissionReviewStatus("PENDING");
            assertEquals(1, productionCount(db, params));
            req.setSubmissionReviewStatus("APPROVED");
            assertEquals(0, productionCount(db, params));
            req.setSubmissionReviewStatus(null);
            review(db, 1, 203, 103, "REJECTED");
            assertEquals(0, productionCount(db, params));
            review(db, 1, 204, 103, "PENDING");
            assertEquals(1, productionCount(db, params));
            review(db, 1, 205, 103, "APPROVED");
            assertEquals(0, productionCount(db, params));
            req.setSubmissionReviewStatus(null); req.setPqcFormView("HISTORY");
            assertEquals(3, productionCount(db, params));
            req.setEventIds(Set.of());
            assertEquals(0, productionCount(db, params));
        }
    }

    @Test
    void approvedNewestMemberMustNotHideOlderPendingMembers() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g"); event(db, 1, 103, "g");
            review(db, 1, 203, 103, "APPROVED");
            assertRows(db, null, List.of("102:PENDING"));
            assertRows(db, "PENDING", List.of("102:PENDING"));
            assertRows(db, "APPROVED", List.of());
            review(db, 1, 202, 102, "APPROVED");
            assertRows(db, "PENDING", List.of("101:PENDING"));
            review(db, 1, 201, 101, "APPROVED");
            assertRows(db, "PENDING", List.of());
            assertRows(db, "APPROVED", List.of("103:APPROVED"));
        }
    }

    @Test
    void rejectedMemberRemainsVisibleUntilItsOwnSignedCorrectionReopensReview() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            review(db, 1, 201, 101, "REJECTED"); review(db, 1, 202, 102, "APPROVED");
            assertRows(db, null, List.of("101:REJECTED"));
            assertRows(db, "REJECTED", List.of("101:REJECTED"));
            assertRows(db, "APPROVED", List.of());
            correction(db, 1, 301, 101, 201, 901L);
            assertRows(db, "PENDING", List.of("101:PENDING"));
            assertRows(db, "REJECTED", List.of());
            review(db, 1, 203, 101, "APPROVED");
            assertRows(db, "PENDING", List.of());
            assertRows(db, "APPROVED", List.of("102:APPROVED"));
        }
    }

    @Test
    void unsignedMismatchedAndSupersededCorrectionsDoNotReopenRejectedMember() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            review(db, 1, 201, 101, "REJECTED"); review(db, 1, 202, 102, "APPROVED");
            correction(db, 1, 301, 101, 201, null);
            assertRows(db, "PENDING", List.of());
            correction(db, 1, 302, 101, 999, 902L);
            assertRows(db, "PENDING", List.of());
            correction(db, 1, 303, 101, 201, 903L);
            try (var statement = db.createStatement()) {
                statement.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload='{\"pqcSubmissionGroupId\":\"g\",\"changed\":true}' WHERE id=101");
            }
            assertRows(db, "PENDING", List.of());
            correction(db, 1, 304, 101, 201, 904L);
            review(db, 1, 205, 101, "REJECTED");
            assertRows(db, "PENDING", List.of());
            assertRows(db, null, List.of("101:REJECTED"));
        }
    }

    @Test
    void groupReviewAndCorrectionLookupsStayWithinTenantAndIgnoreDeletedMembers() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            event(db, 2, 999, "g");
            review(db, 1, 202, 102, "APPROVED");
            review(db, 2, 999, 101, "APPROVED");
            assertRows(db, "PENDING", List.of("101:PENDING"));
            review(db, 1, 201, 101, "REJECTED");
            correction(db, 2, 301, 101, 201, 901L);
            assertRows(db, "PENDING", List.of());
            assertRows(db, "REJECTED", List.of("101:REJECTED"));
            event(db, 1, 1000, "g");
            try (var statement = db.createStatement()) {
                statement.executeUpdate("UPDATE mes_pro_process_pool_event SET deleted=1 WHERE id=1000");
            }
            assertRows(db, null, List.of("101:REJECTED"));
        }
    }

    @Test
    void independentGroupsSingleEventsAndPagingHaveMatchingTotals() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "a"); event(db, 1, 102, "a"); event(db, 1, 103, "b");
            event(db, 1, 104, null); event(db, 1, 105, null);
            review(db, 1, 201, 102, "APPROVED");
            assertRows(db, "PENDING", List.of("105:PENDING", "104:PENDING", "103:PENDING", "101:PENDING"));
            assertEquals(List.of("103:PENDING", "101:PENDING"), rows(db, request("PENDING", 2, 2)));
        }
    }

    @Test
    void uncorrectedRejectedMemberMustRemainAccessibleBeforeGroupCanBeApproved() throws Exception {
        try (Connection db = database()) {
            event(db, 1, 101, "g"); event(db, 1, 102, "g");
            review(db, 1, 201, 101, "REJECTED"); review(db, 1, 202, 102, "REJECTED");
            assertRows(db, null, List.of("102:REJECTED"));
            correction(db, 1, 302, 102, 202, 902L);
            assertRows(db, null, List.of("101:REJECTED"));
            assertRows(db, "PENDING", List.of());
            correction(db, 1, 301, 101, 201, 901L);
            assertRows(db, "PENDING", List.of("102:PENDING"));
        }
    }


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"OWN_RETURN_CORRECTION","LEADER_PROFILE_CORRECTION"})
    void productionWorkbenchReopensOnlyExactSignedCorrectionWithRealPendingReview(String origin) throws Exception {
        try(Connection db=database()) {
            event(db,1,101,null);review(db,1,101,101,"REJECTED");
            try(var st=db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET event_type='PRODUCTION_SUBMIT', report_management_status='UNALLOCATED' WHERE id=101");
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_user_id=7 WHERE id=101");
            }
            var req=new ProcessPoolTimelinePageReqVO().setEventType("PRODUCTION_SUBMIT").setAllocationView("WORKBENCH").setSubmissionReviewStatus("PENDING");req.setPageNo(1);req.setPageSize(20);
            var params=Map.<String,Object>of("reqVO",req);
            assertEquals(List.of(),rows(db,params));
            correction(db,1,101,101,101,901L);
            String domain="LEADER_PROFILE_CORRECTION".equals(origin)?"MES_EMPLOYEE_PROFILE":"SYSTEM_USER";
            Long signer="LEADER_PROFILE_CORRECTION".equals(origin)?342L:7L;
            String payload="{\"activeOrderId\":413,\"signatureIdentityDomain\":\""+domain+"\",\"supersededReviewId\":101,\"count\":3}";
            try(var st=db.prepareStatement("UPDATE mes_pro_process_pool_event SET raw_payload=? WHERE id=101")) { st.setString(1,payload);st.executeUpdate(); }
            try(var st=db.prepareStatement("UPDATE mes_pro_process_pool_event_revision SET after_payload=? WHERE id=101")) { st.setString(1,payload);st.executeUpdate(); }
            try(var st=db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET work_order_id=123,route_process_id=88,actual_employee_id="+signer+",signature_user_id="+signer+",signature_id=9001 WHERE id=101");
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_type='PRODUCTION' WHERE id=101");
                st.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET before_payload='{\"count\":2}',change_reason='核对正式报工' WHERE id=101");
                st.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,action_code,subject_type,actor_id,verification_status,signed_at,canonical_content_json) VALUES(9001,1,'MES','PRODUCTION_SUBMIT','MES_BATCH_RECORD',"+signer+",'VALID','2026-10-02 10:00:00','{\"signatureIdentity\":{\"domain\":\""+domain+"\",\"signerId\":"+signer+",\"tenantId\":1}}')");
                st.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,action_code,subject_type,actor_id,verification_status,signed_at) VALUES(901,1,'MES','FIELD_CHANGE','MES_BATCH_RECORD',7,'VALID','2026-10-02 13:00:00')");
            }
            assertEquals(List.of(),rows(db,params)); // Signature alone is not a pending review.
            try(var st=db.prepareStatement("INSERT INTO mes_active_order_handoff_task(id,tenant_id,deleted,task_type,source_type,source_id,round_id,status,initiated_by,candidate_user_snapshot,active_order_id,responsibility_snapshot_json,work_order_id,route_process_id) VALUES(501,1,0,'PRODUCTION_REVIEW','PROCESS_POOL_EVENT_SIGNED_REVISION',101,101,'TODO',7,'7',413,?,123,88)")) {
                st.setString(1,"{\"correctionOrigin\":\""+origin+"\"}");st.executeUpdate();
            }
            assertEquals(List.of("101:PENDING"),rows(db,params));
            BoundSql count=configuration().getMappedStatement(NAMESPACE+".selectTimelineCount").getBoundSql(params);
            try(var st=db.prepareStatement(count.getSql()+" AND pool_event.tenant_id=1")) {bind(st,count,params);try(var result=st.executeQuery()){result.next();assertEquals(1,result.getLong(1));}}
            try(var st=db.createStatement();var audit=st.executeQuery("SELECT review_status FROM mes_pro_process_pool_submission_review WHERE id=101")){audit.next();assertEquals("REJECTED",audit.getString(1));}
            for(String mutation:List.of("round_id=999","tenant_id=2","status='DONE'","candidate_user_snapshot='8'","active_order_id=414","responsibility_snapshot_json='{\"correctionOrigin\":\"LEADER_PQC_CORRECTION\"}'")) {
                try(var st=db.createStatement()){st.executeUpdate("UPDATE mes_active_order_handoff_task SET "+mutation+" WHERE id=501");}
                assertEquals(List.of(),rows(db,params),mutation);
                try(var st=db.prepareStatement("UPDATE mes_active_order_handoff_task SET round_id=101,tenant_id=1,status='TODO',candidate_user_snapshot='7',active_order_id=413,responsibility_snapshot_json=? WHERE id=501")) {st.setString(1,"{\"correctionOrigin\":\""+origin+"\"}");st.executeUpdate();}
            }
            correction(db,1,302,101,999,902L);assertEquals(List.of(),rows(db,params)); // Newer wrong round supersedes old correction.
        }
    }

    @Test
    void originalProductionActorSignedCorrectionReopensOnlyItsExactRejectedRound() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            productionCorrection(db);
            assertProductionStatus(db, "PENDING");
            assertEquals(List.of("101:0:原始记录已修改 1 次"),
                    productionPageRows(db, productionRequest("PENDING")));
            assertEquals(List.of("101:PENDING"), rows(db, productionRequest("PENDING")));
            assertEquals(List.of(), rows(db, productionRequest("REJECTED")));
            try (var statement = db.createStatement()) {
                statement.executeUpdate("INSERT INTO mes_pro_process_pool_submission_review(id,tenant_id,event_id,leader_user_id,leader_type,review_status,reviewed_at) VALUES (202,1,101,9,'PRODUCTION','REJECTED','2026-10-02 14:00:00')");
            }
            assertProductionStatus(db, "REJECTED");
            assertEquals(List.of(), productionPageRows(db, productionRequest("PENDING")));
            assertEquals(List.of(), rows(db, productionRequest("PENDING")));
            try (var statement = db.createStatement()) {
                statement.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET review_status='APPROVED' WHERE id=202");
            }
            assertProductionStatus(db, "APPROVED");
        }
    }

    @Test
    void approvedProductionCorrectionReopensApprovalAndClosesAfterNewDecision() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            productionCorrection(db);
            String reducedPayload = "{\"activeOrderId\":414,\"signatureIdentityDomain\":\"SYSTEM_USER\",\"cleaningCount\":3,\"outputQuantity\":80,\"supersededReviewId\":201}";
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET review_status='APPROVED' WHERE id=201");
            }
            // A return-correction task cannot supersede an approval even when all its other evidence is valid.
            assertProductionStatus(db, "APPROVED");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET modified_by_user_id=9,revision_signature_user_id=9,revision_signature_snapshot=REPLACE(revision_signature_snapshot,'\"actorId\":7','\"actorId\":9') WHERE id=301");
                st.executeUpdate("UPDATE system_electronic_signature SET actor_id=9 WHERE id=901");
                st.executeUpdate("UPDATE mes_active_order_handoff_task SET initiated_by=9,responsibility_snapshot_json='{\"correctionOrigin\":\"APPROVED_PRODUCTION_CORRECTION\"}' WHERE id=501");
            }
            try (var st = db.prepareStatement("UPDATE mes_pro_process_pool_event SET raw_payload=?,report_output_quantity=80,report_allocated_quantity=100,report_management_status='PENDING_RELEASE' WHERE id=101")) {
                st.setString(1, reducedPayload); st.executeUpdate();
            }
            try (var st = db.prepareStatement("UPDATE mes_pro_process_pool_event_revision SET after_payload=? WHERE id=301")) {
                st.setString(1, reducedPayload); st.executeUpdate();
            }
            assertProductionStatus(db, "PENDING");
            assertEquals(List.of("101:PENDING"), rows(db, productionRequest("PENDING")));
            assertEquals(List.of(), productionPageRows(db, productionRequest("APPROVED")));
            var workbenchRequest = productionRequest("PENDING");
            ((ProcessPoolTimelinePageReqVO) workbenchRequest.get("reqVO")).setAllocationView("WORKBENCH");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET review_round=3 WHERE id=201");
            }
            assertWorkbenchPage(db, workbenchRequest, 101, 1, 201, 3, "APPROVED");
            assertEquals(List.of("101:PENDING"), rows(db, workbenchRequest),
                    "a signed quantity reduction remains in the workbench while its TODO review task is eligible, even if the old allocation is now over the corrected quantity");
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='8' WHERE id=501");
            }
            assertProductionStatus(db, "APPROVED");
            assertEquals(List.of(), rows(db, workbenchRequest));
            try (var st = db.createStatement()) {
                st.executeUpdate("UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='9' WHERE id=501");
                st.executeUpdate("INSERT INTO mes_pro_process_pool_submission_review(id,tenant_id,event_id,leader_user_id,leader_type,review_status,reviewed_at) VALUES(202,1,101,9,'PRODUCTION','APPROVED','2026-10-02 14:00:00')");
            }
            assertProductionStatus(db, "APPROVED");
            assertEquals(List.of(), rows(db, productionRequest("PENDING")));
        }
    }

    @Test
    void leaderOperatedOriginalEmployeeSignedCorrectionReopensAndThenClosesItsReview() throws Exception {
        try (Connection db = database()) {
            productionPageSchema(db);
            leaderProductionCorrection(db);
            assertProductionStatus(db, "PENDING");
            assertEquals(List.of("101:0:原始记录已修改 1 次"), productionPageRows(db, productionRequest("PENDING")));
            try (var statement = db.createStatement()) {
                statement.executeUpdate("INSERT INTO mes_pro_process_pool_submission_review(id,tenant_id,event_id,leader_user_id,leader_type,review_status,reviewed_at) VALUES(202,1,101,9,'PRODUCTION','APPROVED','2026-10-02 14:00:00')");
            }
            assertProductionStatus(db, "APPROVED");
            assertEquals(List.of(), rows(db, productionRequest("PENDING")));
        }
    }

    @Test
    void mysqlUnsignedLongIdentityNumbersReopenTheSameSignedRevision() throws Exception {
        try (Connection db = database()) {
            leaderProductionCorrection(db);
            try (var statement = db.createStatement()) {
                statement.execute("DROP ALIAS JSON_TYPE");
                statement.execute("CREATE ALIAS JSON_TYPE FOR '" + getClass().getName() + ".jsonTypeUnsignedLong'");
                statement.executeUpdate("UPDATE mes_pro_process_pool_event SET actual_employee_id=9908100467,signature_user_id=9908100467");
                statement.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_user_id=9908100913");
                statement.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET modified_by_user_id=9908100913,revision_signature_user_id=9908100467");
                statement.executeUpdate("UPDATE mes_active_order_handoff_task SET initiated_by=9908100913,candidate_user_snapshot='9908100913'");
                statement.executeUpdate("UPDATE system_electronic_signature SET actor_id=9908100467");
            }
            for (String field : List.of("mes_pro_process_pool_event.raw_payload", "mes_pro_process_pool_event_revision.after_payload",
                    "mes_pro_process_pool_event_revision.revision_signature_snapshot", "system_electronic_signature.canonical_content_json")) {
                String[] parts = field.split("\\.");
                try (var select = db.createStatement(); var result = select.executeQuery("SELECT id," + parts[1] + " FROM " + parts[0])) {
                    while (result.next()) {
                        String json = result.getString(2);
                        if (json == null) continue;
                        json = json.replaceAll(":9([,}])", ":9908100913$1").replaceAll(":7([,}])", ":9908100467$1");
                        try (var update = db.prepareStatement("UPDATE " + parts[0] + " SET " + parts[1] + "=? WHERE id=?")) {
                            update.setString(1, json); update.setLong(2, result.getLong(1)); update.executeUpdate();
                        }
                    }
                }
            }
            assertProductionStatus(db, "PENDING");
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "OPERATOR", "SIGNER", "SNAPSHOT_OPERATOR", "SNAPSHOT_SIGNER", "FROZEN_OPERATOR", "FROZEN_SIGNER",
            "FROZEN_DOMAIN", "FROZEN_TENANT", "ORIGIN", "ROUND", "CANDIDATE", "TENANT", "SIGNATURE_ACTOR", "SIGNATURE_STATUS"
    })
    void invalidDelegatedProductionIdentityDoesNotReopenReview(String invalid) throws Exception {
        try (Connection db = database()) {
            leaderProductionCorrection(db);
            String mutation = switch (invalid) {
                case "OPERATOR" -> "UPDATE mes_pro_process_pool_event_revision SET modified_by_user_id=8 WHERE id=301";
                case "SIGNER" -> "UPDATE mes_pro_process_pool_event_revision SET after_payload=REPLACE(after_payload,'\"productionCorrectionSignerId\":7','\"productionCorrectionSignerId\":8') WHERE id=301";
                case "SNAPSHOT_OPERATOR" -> "UPDATE mes_pro_process_pool_event_revision SET revision_signature_snapshot=REPLACE(revision_signature_snapshot,'\"operatorId\":9','\"operatorId\":8') WHERE id=301";
                case "SNAPSHOT_SIGNER" -> "UPDATE mes_pro_process_pool_event_revision SET revision_signature_snapshot=REPLACE(revision_signature_snapshot,'\"actorId\":7','\"actorId\":8') WHERE id=301";
                case "FROZEN_OPERATOR" -> "UPDATE system_electronic_signature SET canonical_content_json=REPLACE(canonical_content_json,'\"operatorId\":9','\"operatorId\":8') WHERE id=901";
                case "FROZEN_SIGNER" -> "UPDATE system_electronic_signature SET canonical_content_json=REPLACE(canonical_content_json,'\"signerId\":7','\"signerId\":8') WHERE id=901";
                case "FROZEN_DOMAIN" -> "UPDATE system_electronic_signature SET canonical_content_json=REPLACE(canonical_content_json,'SYSTEM_USER','MES_EMPLOYEE_PROFILE') WHERE id=901";
                case "FROZEN_TENANT" -> "UPDATE system_electronic_signature SET canonical_content_json=REPLACE(canonical_content_json,'\"tenantId\":1','\"tenantId\":2') WHERE id=901";
                case "ORIGIN" -> "UPDATE mes_active_order_handoff_task SET responsibility_snapshot_json='{\"correctionOrigin\":\"OWN_RETURN_CORRECTION\"}' WHERE id=501";
                case "ROUND" -> "UPDATE mes_active_order_handoff_task SET round_id=302 WHERE id=501";
                case "CANDIDATE" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='8' WHERE id=501";
                case "TENANT" -> "UPDATE mes_pro_process_pool_event_revision SET tenant_id=2 WHERE id=301";
                case "SIGNATURE_ACTOR" -> "UPDATE system_electronic_signature SET actor_id=9 WHERE id=901";
                case "SIGNATURE_STATUS" -> "UPDATE system_electronic_signature SET verification_status='INVALID' WHERE id=901";
                default -> throw new IllegalArgumentException(invalid);
            };
            try (var statement = db.createStatement()) {
                statement.executeUpdate(mutation);
                if ("SIGNER".equals(invalid)) statement.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload=REPLACE(raw_payload,'\"productionCorrectionSignerId\":7','\"productionCorrectionSignerId\":8') WHERE id=101");
            }
            assertProductionStatus(db, "REJECTED");
            assertEquals(List.of(), rows(db, productionRequest("PENDING")));
        }
    }

    private static void leaderProductionCorrection(Connection db) throws Exception {
        productionCorrection(db);
        String after = "{\"activeOrderId\":414,\"signatureIdentityDomain\":\"SYSTEM_USER\",\"cleaningCount\":3,\"supersededReviewId\":201,\"productionCorrectionOperatorId\":9,\"productionCorrectionSignerId\":7}";
        try (var statement = db.prepareStatement("UPDATE mes_pro_process_pool_event_revision SET modified_by_user_id=9,revision_signature_snapshot='{\"signatureId\":901,\"actorId\":7,\"operatorId\":9,\"signedAt\":\"2026-10-02T13:00:00\"}',after_payload=? WHERE id=301")) {
            statement.setString(1, after); statement.executeUpdate();
        }
        try (var statement = db.prepareStatement("UPDATE mes_pro_process_pool_event SET raw_payload=? WHERE id=101")) {
            statement.setString(1, after); statement.executeUpdate();
        }
        try (var statement = db.createStatement()) {
            statement.executeUpdate("UPDATE system_electronic_signature SET canonical_content_json='{\"signatureIdentity\":{\"domain\":\"SYSTEM_USER\",\"operatorId\":9,\"signerId\":7,\"tenantId\":1}}' WHERE id=901");
            statement.executeUpdate("UPDATE mes_active_order_handoff_task SET initiated_by=9,responsibility_snapshot_json='{\"correctionOrigin\":\"LEADER_PRODUCTION_CORRECTION\"}' WHERE id=501");
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "WRONG_USER", "WRONG_DOMAIN", "WRONG_SIGNED_DOMAIN", "WRONG_FIELD_ACTION", "INVALID_SIGNATURE",
            "WRONG_SIGNATURE_ACTOR", "WRONG_ORIGINAL_SIGNER", "WRONG_REJECT", "WRONG_REVISION", "UNSIGNED_REVISION",
            "WRONG_TENANT", "WRONG_BODY", "NO_BUSINESS_DIFF", "OLD_REVISION", "WRONG_LEADER_TYPE",
            "TASK_MISSING", "TASK_CANCELED", "TASK_WRONG_ORIGIN", "TASK_WRONG_ROUND", "TASK_WRONG_CYCLE",
            "TASK_WRONG_ACTOR", "TASK_WRONG_LEADER", "TASK_MULTI_LEADER", "TASK_JSON_LEADER", "TASK_DUPLICATED",
            "TASK_LEADER_PADDED_LEFT", "TASK_LEADER_PADDED_RIGHT", "TASK_LEADER_EMPTY", "TASK_LEADER_WHITESPACE"
    })
    void invalidProductionCorrectionKeepsOriginalRejectedProjection(String invalid) throws Exception {
        try (Connection db = database()) {
            productionCorrection(db);
            String mutation = switch (invalid) {
                case "WRONG_USER" -> "UPDATE mes_pro_process_pool_event_revision SET modified_by_user_id=8,revision_signature_user_id=8,revision_signature_snapshot='{\"signatureId\":901,\"actorId\":8,\"signedAt\":\"2026-10-02T13:00:00\"}' WHERE id=301";
                case "WRONG_DOMAIN" -> "UPDATE mes_pro_process_pool_event SET raw_payload=REPLACE(raw_payload,'SYSTEM_USER','MES_EMPLOYEE_PROFILE') WHERE id=101";
                case "WRONG_SIGNED_DOMAIN" -> "UPDATE system_electronic_signature SET canonical_content_json=REPLACE(canonical_content_json,'SYSTEM_USER','MES_EMPLOYEE_PROFILE') WHERE id=9001";
                case "WRONG_FIELD_ACTION" -> "UPDATE system_electronic_signature SET action_code='PRODUCTION_SUBMIT' WHERE id=901";
                case "INVALID_SIGNATURE" -> "UPDATE system_electronic_signature SET verification_status='INVALID' WHERE id=901";
                case "WRONG_SIGNATURE_ACTOR" -> "UPDATE system_electronic_signature SET actor_id=8 WHERE id=901";
                case "WRONG_ORIGINAL_SIGNER" -> "UPDATE mes_pro_process_pool_event SET signature_user_id=8 WHERE id=101";
                case "WRONG_REJECT" -> "UPDATE mes_pro_process_pool_event_revision SET after_payload=REPLACE(after_payload,'201','999') WHERE id=301";
                case "WRONG_REVISION" -> "UPDATE mes_pro_process_pool_event_revision SET revision_status='REVOKED' WHERE id=301";
                case "UNSIGNED_REVISION" -> "UPDATE mes_pro_process_pool_event_revision SET revision_signature_id=NULL WHERE id=301";
                case "WRONG_TENANT" -> "UPDATE mes_pro_process_pool_event_revision SET tenant_id=2 WHERE id=301";
                case "WRONG_BODY" -> "UPDATE mes_pro_process_pool_event SET raw_payload='{}' WHERE id=101";
                case "NO_BUSINESS_DIFF" -> "UPDATE mes_pro_process_pool_event_revision SET before_payload=after_payload WHERE id=301";
                case "OLD_REVISION" -> "UPDATE mes_pro_process_pool_event_revision SET server_revision_time='2026-10-02 11:00:00' WHERE id=301";
                case "WRONG_LEADER_TYPE" -> "UPDATE mes_pro_process_pool_submission_review SET leader_type='PQC' WHERE id=201";
                case "TASK_MISSING" -> "DELETE FROM mes_active_order_handoff_task WHERE id=501";
                case "TASK_CANCELED" -> "UPDATE mes_active_order_handoff_task SET status='CANCELED' WHERE id=501";
                case "TASK_WRONG_ORIGIN" -> "UPDATE mes_active_order_handoff_task SET responsibility_snapshot_json='{\"correctionOrigin\":\"LEADER_PQC_CORRECTION\"}' WHERE id=501";
                case "TASK_WRONG_ROUND" -> "UPDATE mes_active_order_handoff_task SET round_id=302 WHERE id=501";
                case "TASK_WRONG_CYCLE" -> "UPDATE mes_active_order_handoff_task SET active_order_id=415 WHERE id=501";
                case "TASK_WRONG_ACTOR" -> "UPDATE mes_active_order_handoff_task SET initiated_by=8 WHERE id=501";
                case "TASK_WRONG_LEADER" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='8' WHERE id=501";
                case "TASK_MULTI_LEADER" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='9,8' WHERE id=501";
                case "TASK_JSON_LEADER" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='[9]' WHERE id=501";
                case "TASK_LEADER_PADDED_LEFT" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot=' 9' WHERE id=501";
                case "TASK_LEADER_PADDED_RIGHT" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='9 ' WHERE id=501";
                case "TASK_LEADER_EMPTY" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='' WHERE id=501";
                case "TASK_LEADER_WHITESPACE" -> "UPDATE mes_active_order_handoff_task SET candidate_user_snapshot=' ' WHERE id=501";
                case "TASK_DUPLICATED" -> "INSERT INTO mes_active_order_handoff_task SELECT 502,tenant_id,deleted,notification_only,active_order_id,work_order_id,route_process_id,task_type,source_type,source_id,round_id,candidate_user_snapshot,responsibility_snapshot_json,initiated_by,status FROM mes_active_order_handoff_task WHERE id=501";
                default -> throw new IllegalArgumentException("Unknown invalid fixture: " + invalid);
            };
            try (var statement = db.createStatement()) {
                statement.executeUpdate(mutation);
                if ("WRONG_DOMAIN".equals(invalid)) {
                    statement.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET after_payload=REPLACE(after_payload,'SYSTEM_USER','MES_EMPLOYEE_PROFILE') WHERE id=301");
                } else if ("WRONG_REJECT".equals(invalid)) {
                    statement.executeUpdate("UPDATE mes_pro_process_pool_event SET raw_payload=REPLACE(raw_payload,'201','999') WHERE id=101");
                }
            }
            assertProductionStatus(db, "REJECTED");
            assertEquals(List.of(), rows(db, productionRequest("PENDING")));
        }
    }

    @Test
    void newerEffectiveProductionRevisionCannotReuseOlderSignedCorrectionTask() throws Exception {
        try (Connection db = database()) {
            productionCorrection(db);
            try (var statement = db.createStatement()) {
                statement.executeUpdate("INSERT INTO mes_pro_process_pool_event_revision SELECT 302,tenant_id,event_id,revision_status,revision_signature_id,revision_signature_user_id,modified_by_user_id,revision_signature_snapshot,after_payload,TIMESTAMP '2026-10-02 14:00:00',deleted,before_payload,change_reason FROM mes_pro_process_pool_event_revision WHERE id=301");
            }
            assertProductionStatus(db, "REJECTED");
        }
    }

    @Test
    void longSystemLeaderIdRequiresEveryCandidateByteToMatch() throws Exception {
        try (Connection db = database()) {
            productionCorrection(db);
            try (var statement = db.createStatement()) {
                statement.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET leader_user_id=9908090341 WHERE id=201");
                statement.executeUpdate("UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='9908090341' WHERE id=501");
            }
            assertProductionStatus(db, "PENDING");
            try (var statement = db.createStatement()) {
                statement.executeUpdate("UPDATE mes_active_order_handoff_task SET candidate_user_snapshot='9908090342' WHERE id=501");
            }
            assertProductionStatus(db, "REJECTED");
        }
    }

    private static Map<String, Object> productionRequest(String status) {
        var params = request(status, 1, 20);
        ((ProcessPoolTimelinePageReqVO) params.get("reqVO")).setEventType("PRODUCTION_SUBMIT");
        return params;
    }

    private static void assertProductionStatus(Connection db, String expected) throws Exception {
        assertEquals(List.of("101:" + expected), rows(db, productionRequest(null)));
        BoundSql count = configuration().getMappedStatement(NAMESPACE + ".selectTimelineCount")
                .getBoundSql(productionRequest(expected));
        try (var statement = db.prepareStatement(count.getSql() + " AND pool_event.tenant_id = 1")) {
            bind(statement, count, productionRequest(expected));
            try (var result = statement.executeQuery()) { result.next(); assertEquals(1L, result.getLong(1)); }
        }
    }

    private static void productionCorrection(Connection db) throws Exception {
        String before = "{\"activeOrderId\":414,\"signatureIdentityDomain\":\"SYSTEM_USER\",\"cleaningCount\":2}";
        String after = "{\"activeOrderId\":414,\"signatureIdentityDomain\":\"SYSTEM_USER\",\"cleaningCount\":3,\"supersededReviewId\":201}";
        try (var statement = db.prepareStatement("INSERT INTO mes_pro_process_pool_event(id,tenant_id,event_type,raw_payload,work_order_id,route_process_id,actual_employee_id,signature_user_id,signature_id) VALUES(101,1,'PRODUCTION_SUBMIT',?,123,88,7,7,9001)")) {
            statement.setString(1, after); statement.executeUpdate();
        }
        try (var statement = db.createStatement()) {
            statement.executeUpdate("INSERT INTO mes_pro_process_pool_submission_review(id,tenant_id,event_id,leader_user_id,leader_type,review_status,reviewed_at) VALUES(201,1,101,9,'PRODUCTION','REJECTED','2026-10-02 12:00:00')");
            statement.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,action_code,subject_type,actor_id,verification_status,signed_at,canonical_content_json) VALUES(9001,1,'MES','PRODUCTION_SUBMIT','MES_BATCH_RECORD',7,'VALID','2026-10-02 10:00:00','{\"signatureIdentity\":{\"domain\":\"SYSTEM_USER\",\"signerId\":7,\"tenantId\":1}}')");
            statement.executeUpdate("INSERT INTO system_electronic_signature(id,tenant_id,module_code,action_code,subject_type,actor_id,verification_status,signed_at) VALUES(901,1,'MES','FIELD_CHANGE','MES_BATCH_RECORD',7,'VALID','2026-10-02 13:00:00')");
            statement.executeUpdate("INSERT INTO mes_active_order_handoff_task(id,tenant_id,active_order_id,work_order_id,route_process_id,task_type,source_type,source_id,round_id,candidate_user_snapshot,responsibility_snapshot_json,initiated_by,status) VALUES(501,1,414,123,88,'PRODUCTION_REVIEW','PROCESS_POOL_EVENT_SIGNED_REVISION',101,301,'9','{\"correctionOrigin\":\"OWN_RETURN_CORRECTION\"}',7,'TODO')");
        }
        try (var statement = db.prepareStatement("INSERT INTO mes_pro_process_pool_event_revision(id,tenant_id,event_id,revision_status,revision_signature_id,revision_signature_user_id,modified_by_user_id,revision_signature_snapshot,after_payload,server_revision_time,before_payload,change_reason) VALUES(301,1,101,'EFFECTIVE',901,7,7,'{\"signatureId\":901,\"actorId\":7,\"signedAt\":\"2026-10-02T13:00:00\"}',?,'2026-10-02 13:00:00',?,'核对清洗次数')")) {
            statement.setString(1, after); statement.setString(2, before); statement.executeUpdate();
        }
    }

    private static void assertRows(Connection db, String status, List<String> expected) throws Exception {
        var params = request(status, 1, 20);
        assertEquals(expected, rows(db, params));
        // Execute the actual production count statement with the explicit test tenant predicate.
        BoundSql count = configuration().getMappedStatement(NAMESPACE + ".selectTimelineCount").getBoundSql(params);
        try (var statement = db.prepareStatement(count.getSql() + " AND pool_event.tenant_id = 1")) {
            bind(statement, count, params);
            try (var result = statement.executeQuery()) { result.next(); assertEquals(expected.size(), result.getLong(1)); }
        }
    }

    private static List<String> rows(Connection db, Map<String, Object> params) throws Exception {
        BoundSql sql = configuration().getMappedStatement(NAMESPACE + ".testPqcRows").getBoundSql(params);
        try (var statement = db.prepareStatement(sql.getSql())) {
            bind(statement, sql, params);
            List<String> result = new ArrayList<>();
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(rows.getLong(1) + ":" + rows.getString(2));
            }
            return result;
        }
    }

    @Test
    void actualGroupPayloadQueryCarriesEachDisplayedVersionAndReviewRound() throws Exception {
        try(Connection db=database()) {
            event(db,1,101,"g");event(db,1,102,"g");
            event(db,1,103,"unrelated");review(db,1,203,103,"APPROVED");
            assertDisplayedContexts(db,List.of("101:0:0:0:PENDING","102:0:0:0:PENDING"));
            review(db,1,201,101,"REJECTED");
            review(db,2,999,101,"APPROVED");
            try(var st=db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_submission_review SET review_round=3 WHERE id=201");
            }
            assertDisplayedContexts(db,List.of("101:0:201:3:REJECTED","102:0:0:0:PENDING"));
            correction(db,1,301,101,201,901L);
            correction(db,2,999,101,201,999L);
            // R4-05: reviewability is derived PENDING, while the formal optimistic context
            // must retain the persisted REJECTED decision and its original review round.
            assertDisplayedContexts(db,List.of("101:301:201:3:REJECTED","102:0:0:0:PENDING"));
            assertRows(db,"PENDING",List.of("102:PENDING"));
            try(var st=db.createStatement()) {
                st.executeUpdate("UPDATE mes_pro_process_pool_event_revision SET revision_status='REVOKED' WHERE tenant_id=1 AND id=301");
                st.executeUpdate("UPDATE mes_pro_process_pool_event SET deleted=1 WHERE id=102");
            }
            assertDisplayedContexts(db,List.of("101:0:201:3:REJECTED"));
            review(db,1,202,101,"APPROVED");
            assertDisplayedContexts(db,List.of("101:0:202:0:APPROVED"));
        }
    }

    private static void assertDisplayedContexts(Connection db,List<String> expected) throws Exception {
        assertDisplayedContexts(db, false, expected);
    }

    private static void assertDisplayedContexts(Connection db, boolean currentReview, List<String> expected) throws Exception {
        var parameters=Map.<String,Object>of("groupIds",List.of("g"), "currentReview", currentReview);
        var sql=configuration().getMappedStatement(NAMESPACE+".selectPqcSubmissionGroupPayloadsByGroupIds").getBoundSql(parameters);
        org.junit.jupiter.api.Assertions.assertFalse(sql.getSql().contains("latest_submission_review"),
                "Member context already uses exact per-event reviews; do not join the full review projection again");
        var actual=new ArrayList<String>();
        try(var statement=db.prepareStatement(sql.getSql())) {
            bind(statement,sql,parameters);
            try(var rows=statement.executeQuery()) {
                while(rows.next()) {
                    org.junit.jupiter.api.Assertions.assertEquals("g",JsonUtils.parseTree(rows.getString("originalPayloadJson")).path("pqcSubmissionGroupId").asText());
                    actual.add(rows.getLong("id")+":"+rows.getLong("displayedRevisionId")+":"+rows.getLong("displayedReviewId")+":"+rows.getInt("displayedReviewRound")+":"+rows.getString("displayedReviewStatus"));
                }
            }
        }
        assertEquals(expected,actual);
    }

    private static Configuration configuration() throws Exception {
        // Reuse the real projection join/filter fragments; no handwritten representative-selection SQL.
        String probe = """
                <select id="testPqcRows" resultType="map">
                  <bind name="offset" value="(reqVO.pageNo - 1) * reqVO.pageSize"/>
                  SELECT pool_event.id, COALESCE(latest_submission_review.review_status, 'PENDING')
                  FROM mes_pro_process_pool_event pool_event
                  <include refid="LatestSubmissionReviewJoin"/>
                  WHERE pool_event.tenant_id = 1 AND <include refid="TimelineFilters"/>
                  ORDER BY pool_event.id DESC LIMIT #{offset}, #{reqVO.pageSize}
                </select>
                """;
        // MySQL CAST(... AS CHAR) preserves numeric text; H2 defaults CHAR to length 1.
        // MySQL CAST(... AS BINARY) keeps all bytes; H2 BINARY defaults to fixed length 1.
        // Normalize only these dialect casts, keeping exact byte equality and all status predicates.
        // H2 does not prove MySQL collation behavior; the real MySQL expression has separate evidence.
        String xml = Files.readString(XML).replace(" AS CHAR)", " AS VARCHAR)")
                .replace(" AS BINARY)", " AS VARBINARY)")
                .replace("</mapper>", probe + "</mapper>");
        Configuration configuration = new Configuration();
        new XMLMapperBuilder(new StringReader(xml), configuration, XML.toString(), configuration.getSqlFragments()).parse();
        return configuration;
    }

    private static Map<String, Object> request(String status, int page, int size) {
        var request = new ProcessPoolTimelinePageReqVO().setEventType("PQC_INSPECTION").setSubmissionReviewStatus(status);
        request.setPageNo(page); request.setPageSize(size);
        return Map.of("reqVO", request);
    }

    private static void bind(java.sql.PreparedStatement statement, BoundSql sql, Map<String, Object> params) throws Exception {
        var meta = new Configuration().newMetaObject(params);
        int index = 1;
        for (var mapping : sql.getParameterMappings()) {
            String name = mapping.getProperty();
            statement.setObject(index++, sql.hasAdditionalParameter(name) ? sql.getAdditionalParameter(name) : meta.getValue(name));
        }
    }

    private static Connection database() throws Exception {
        Connection db = DriverManager.getConnection("jdbc:h2:mem:pqc_group_" + UUID.randomUUID() + ";MODE=MySQL");
        try (var statement = db.createStatement()) {
            String type = ProcessPoolTimelinePqcGroupSqlTest.class.getName();
            statement.execute("CREATE ALIAS JSON_VALID FOR '" + type + ".jsonValid'");
            statement.execute("CREATE ALIAS JSON_EXTRACT FOR '" + type + ".jsonExtract'");
            statement.execute("CREATE ALIAS JSON_UNQUOTE FOR '" + type + ".jsonUnquote'");
            statement.execute("CREATE ALIAS JSON_TYPE FOR '" + type + ".jsonType'");
            statement.execute("CREATE DOMAIN IF NOT EXISTS UNSIGNED AS BIGINT");
            // Columns checked against existing event/review/revision migrations; only queried columns are needed here.
            statement.execute("CREATE TABLE mes_pro_process_pool_event(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,event_type VARCHAR(40),raw_payload VARCHAR(4000),pqc_submission_group_hash VARCHAR(64),work_order_id BIGINT,report_management_status VARCHAR(40))");
            statement.execute("CREATE TABLE mes_pro_process_pool_report_allocation_state(event_id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,current_version INT)");
            statement.execute("CREATE TABLE mes_pro_work_order(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0)");
            statement.execute("CREATE TABLE mes_pro_process_pool_submission_review(id BIGINT,tenant_id BIGINT,event_id BIGINT,leader_user_id BIGINT,review_round INT DEFAULT 0,review_status VARCHAR(30),review_remark VARCHAR(50),reviewed_at TIMESTAMP,deleted INT DEFAULT 0)");
            statement.execute("CREATE TABLE mes_pro_process_pool_event_revision(id BIGINT,tenant_id BIGINT,event_id BIGINT,revision_status VARCHAR(30),revision_signature_id BIGINT,revision_signature_user_id BIGINT,modified_by_user_id BIGINT,revision_signature_snapshot VARCHAR(2000),after_payload VARCHAR(4000),server_revision_time TIMESTAMP,deleted INT DEFAULT 0)");
            statement.execute("ALTER TABLE mes_pro_process_pool_event ADD route_process_id BIGINT");
            statement.execute("ALTER TABLE mes_pro_process_pool_event ADD actual_employee_id BIGINT");
            statement.execute("ALTER TABLE mes_pro_process_pool_event ADD signature_user_id BIGINT");
            statement.execute("ALTER TABLE mes_pro_process_pool_event ADD signature_id BIGINT");
            statement.execute("ALTER TABLE mes_pro_process_pool_submission_review ADD leader_type VARCHAR(30)");
            statement.execute("ALTER TABLE mes_pro_process_pool_event_revision ADD before_payload VARCHAR(4000)");
            statement.execute("ALTER TABLE mes_pro_process_pool_event_revision ADD change_reason VARCHAR(200)");
            statement.execute("CREATE TABLE system_electronic_signature(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,module_code VARCHAR(30),action_code VARCHAR(40),subject_type VARCHAR(40),actor_id BIGINT,verification_status VARCHAR(30),signed_at TIMESTAMP,canonical_content_json VARCHAR(2000))");
            statement.execute("CREATE TABLE mes_active_order_handoff_task(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,notification_only INT DEFAULT 0,active_order_id BIGINT,work_order_id BIGINT,route_process_id BIGINT,task_type VARCHAR(40),source_type VARCHAR(40),source_id BIGINT,round_id BIGINT,candidate_user_snapshot VARCHAR(2000),responsibility_snapshot_json VARCHAR(2000),initiated_by BIGINT,status VARCHAR(30))");
        }
        return db;
    }

    private static void event(Connection db, long tenant, long id, String group) throws Exception {
        try (var statement = db.prepareStatement("INSERT INTO mes_pro_process_pool_event(id,tenant_id,event_type,raw_payload,pqc_submission_group_hash) VALUES (?,?,'PQC_INSPECTION',?,?)")) {
            statement.setLong(1, id); statement.setLong(2, tenant);
            statement.setString(3, group == null ? "{}" : "{\"pqcSubmissionGroupId\":\"" + group + "\"}");
            statement.setString(4, group == null ? null : sha256(group)); statement.executeUpdate();
        }
    }

    private static String sha256(String value) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static void review(Connection db, long tenant, long id, long event, String status) throws Exception {
        try (var statement = db.prepareStatement("INSERT INTO mes_pro_process_pool_submission_review(id,tenant_id,event_id,review_status,reviewed_at) VALUES (?,?,?,?, '2026-10-02 12:00:00')")) {
            statement.setLong(1, id); statement.setLong(2, tenant); statement.setLong(3, event); statement.setString(4, status); statement.executeUpdate();
        }
    }

    private static void correction(Connection db, long tenant, long id, long event, long review, Long signature) throws Exception {
        String payload = "{\"pqcSubmissionGroupId\":\"g\",\"supersededReviewId\":" + review + "}";
        try (var statement = db.prepareStatement("UPDATE mes_pro_process_pool_event SET raw_payload=? WHERE id=? AND tenant_id=?")) {
            statement.setString(1, payload); statement.setLong(2, event); statement.setLong(3, tenant); statement.executeUpdate();
        }
        try (var statement = db.prepareStatement("INSERT INTO mes_pro_process_pool_event_revision(id,tenant_id,event_id,revision_status,revision_signature_id,revision_signature_user_id,modified_by_user_id,revision_signature_snapshot,after_payload,server_revision_time) VALUES (?,?,?,'EFFECTIVE',?,7,7,?,?, '2026-10-02 13:00:00')")) {
            statement.setLong(1, id); statement.setLong(2, tenant); statement.setLong(3, event); statement.setObject(4, signature);
            statement.setString(5, "{\"signatureId\":" + signature + ",\"actorId\":7,\"signedAt\":\"2026-10-02T13:00:00\"}");
            statement.setString(6, payload); statement.executeUpdate();
        }
    }

    public static boolean jsonValid(String json) {
        if (json == null) return false;
        try { return JsonUtils.parseTree(json) != null; } catch (RuntimeException invalidJson) { return false; }
    }
    public static String jsonExtract(String json, String path) {
        if (json == null) return null;
        var node = JsonUtils.parseTree(json);
        if (path.startsWith("$[")) node = node.path(Integer.parseInt(path.substring(2, path.length() - 1)));
        else if (!"$".equals(path)) {
            for (String segment : path.substring(2).split("\\.")) node = node.path(segment);
        }
        return node.isMissingNode() ? null : node.toString();
    }
    public static String jsonUnquote(String json) {
        if (json == null) return null;
        var node = JsonUtils.parseTree(json);
        return node.isTextual() ? node.textValue() : node.toString();
    }
    public static String jsonType(String json) {
        if (json == null) return null;
        var node = JsonUtils.parseTree(json);
        return node.isIntegralNumber() ? "INTEGER" : node.isNull() ? "NULL" : node.isTextual() ? "STRING" : "OBJECT";
    }

    // Reproduces the JSON_TYPE result observed for the real MySQL correction's long account IDs.
    public static String jsonTypeUnsignedLong(String json) {
        if (json != null && JsonUtils.parseTree(json).isIntegralNumber()
                && JsonUtils.parseTree(json).longValue() > Integer.MAX_VALUE) return "UNSIGNED INTEGER";
        return jsonType(json);
    }
}
