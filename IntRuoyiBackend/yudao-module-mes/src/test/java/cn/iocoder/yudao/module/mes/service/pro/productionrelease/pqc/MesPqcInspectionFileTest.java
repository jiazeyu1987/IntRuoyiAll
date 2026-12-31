package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionFileMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService.Link;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderWorkbenchService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcInspectionFileTest extends BaseDbUnitTest {
    @Resource private DataSource dataSource;
    @Resource private MesPqcInspectionFileMapper mapper;
    private final MesTeamLeaderWorkbenchService workbench = mock(MesTeamLeaderWorkbenchService.class);
    private final MesVersionFileService files = mock(MesVersionFileService.class);
    private MesPqcInspectionFileService service;
    private JdbcTemplate jdbc;
    private PqcReleasePageFixture fixture;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        service = new MesPqcInspectionFileService(mapper, workbench, files);
        jdbc = new JdbcTemplate(dataSource);
        fixture = new PqcReleasePageFixture(jdbc);
        jdbc.execute("ALTER TABLE mes_qa_inspection_regulation_version ADD version_no VARCHAR(32)");
        jdbc.execute("""
                CREATE TABLE mes_pqc_inspection_task (
                    id BIGINT PRIMARY KEY, tenant_id BIGINT, deleted BOOLEAN DEFAULT FALSE,
                    active_order_id BIGINT, work_order_id BIGINT, submitted_event_id BIGINT,
                    qa_regulation_id BIGINT, regulation_version_id BIGINT, plan_regulation_version_id BIGINT)
                """);
        jdbc.update("""
                INSERT INTO mes_qa_inspection_regulation (id, tenant_id, dcc_project_code_id, owner_module,
                    regulation_code, regulation_name, lifecycle_status, current_version_id)
                VALUES (81, 1, 1, 'MES_QA', 'A', '项目规程', 'PUBLISHED', 12),
                       (82, 1, 2, 'MES_QA_COMMON', 'B', '包装规程', 'PUBLISHED', 15)
                """);
        jdbc.update("""
                INSERT INTO mes_qa_inspection_regulation_version
                    (id, tenant_id, regulation_id, lifecycle_status, version_no, snapshot_json)
                VALUES (11, 1, 81, 'RETIRED', 'V1', '{"regulationFile":{"fileId":"101","name":"旧版.pdf"}}'),
                       (12, 1, 81, 'PUBLISHED', 'V2', '{"regulationFile":{"fileId":"102","name":"新版.docx"}}'),
                       (13, 1, 81, 'RETIRED', 'V0', '{"regulationFile":{"fileId":"","name":"移除.pdf"}}'),
                       (14, 1, 81, 'DRAFT', 'V3', '{"regulationFile":{"fileId":"103","name":"草稿.pdf"}}'),
                       (15, 1, 82, 'PUBLISHED', 'V5', '{"regulationFile":{"fileId":"105","name":"包装.pdf"}}')
                """);
        jdbc.update("""
                INSERT INTO mes_pqc_inspection_task (id, tenant_id, active_order_id, work_order_id,
                    submitted_event_id, qa_regulation_id, regulation_version_id, plan_regulation_version_id)
                VALUES (101,1,1,10,201,81,11,12), (102,1,1,10,202,81,11,12),
                       (103,1,1,10,NULL,81,12,12), (104,1,1,10,204,82,15,15),
                       (105,1,2,20,205,81,13,12), (106,1,3,30,206,81,14,14),
                       (107,1,1,88,207,81,12,12), (108,2,1,10,208,81,12,12)
                """);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        jdbc.execute("DROP TABLE mes_pqc_inspection_task");
        fixture.close();
    }

    private static MesPqcProductionReleasePageItem row(long id) {
        return new MesPqcProductionReleasePageItem().setApplicationId(1000 + id)
                .setActiveOrderId(id).setWorkOrderId(id * 10).setRegulationFileName("新版.docx");
    }

    @Test
    void releaseGroupsOnlySubmittedVersionsAndNeverSubstitutesTheProjectOrPlanVersion() {
        var result = service.releaseLinks(List.of(row(1), row(2), row(3), row(4)));
        assertEquals(List.of(new Link("101", "V1", false, "旧版.pdf", "AVAILABLE"),
                new Link("104", "V5", true, "包装.pdf", "AVAILABLE")), result.get(1001L));
        assertEquals(List.of(new Link("105", "V0", false, null, "NOT_UPLOADED")), result.get(1002L));
        assertEquals("INVALID_VERSION", result.get(1003L).get(0).status());
        assertTrue(result.get(1004L).isEmpty());
        jdbc.update("UPDATE mes_pqc_inspection_task SET submitted_event_id = 203 WHERE id = 103");
        assertEquals(List.of("V1", "V2", "V5"), service.releaseLinks(List.of(row(1))).get(1001L)
                .stream().map(Link::versionNo).toList());
    }

    @Test
    void leaderOnlySeesTheSelectedReviewScopeAndPreviewChecksItAgain() {
        var detail = new ProcessPoolTimelineDetailRespVO();
        detail.setActiveOrderId(1L);
        detail.setWorkOrderId(10L);
        detail.setPqcProcessSubmissions(List.of(new ProcessPoolTimelineDetailRespVO.PqcProcessSubmission().setId(202L)));
        assertEquals(List.of(new Link("102", "V1", false, "旧版.pdf", "AVAILABLE")), service.leaderLinks(detail));
        when(workbench.getPqcProcessDetail(7L, 202L, true)).thenReturn(detail);
        when(workbench.getPqcProcessDetail(7L, 202L, false)).thenThrow(new AccessDeniedException("不在当前复核范围"));
        assertThrows(AccessDeniedException.class, () -> service.leaderPreview(7L, 202L, false, 102L));
        for (long taskId : List.of(101L, 103L, 104L, 105L, 107L, 108L)) {
            assertThrows(AccessDeniedException.class, () -> service.leaderPreview(7L, 202L, true, taskId));
        }
        verifyNoInteractions(files);
        var original = FileDO.builder().id(101L).build();
        when(files.readSubmittedInspection(81L, 11L)).thenReturn(original);
        assertSame(original, service.leaderPreview(7L, 202L, true, 102L));
        verify(files, never()).readSubmittedInspection(81L, 12L);
    }
}
