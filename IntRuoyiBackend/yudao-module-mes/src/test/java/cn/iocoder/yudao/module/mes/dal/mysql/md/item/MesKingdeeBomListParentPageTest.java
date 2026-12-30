package cn.iocoder.yudao.module.mes.dal.mysql.md.item;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesKingdeeBomListParentPageTest extends BaseDbUnitTest {

    @Resource private MesKingdeeBomListMapper mapper;
    @Resource private DataSource dataSource;

    @BeforeEach
    void prepareLines() {
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE mes_kingdee_bom_list (
                    id BIGINT PRIMARY KEY, tenant_id BIGINT, deleted INT, source_form_id VARCHAR,
                    source_fid VARCHAR, source_line_key VARCHAR, bom_number VARCHAR, bom_type VARCHAR,
                    document_status VARCHAR, parent_material_code VARCHAR, parent_material_name VARCHAR,
                    parent_material_specification VARCHAR, parent_quantity DECIMAL, line_no INT,
                    child_material_code VARCHAR, child_material_name VARCHAR, child_material_specification VARCHAR,
                    child_unit_name VARCHAR, numerator DECIMAL, denominator DECIMAL, source_modify_time TIMESTAMP,
                    last_sync_time TIMESTAMP, create_time TIMESTAMP, update_time TIMESTAMP, creator VARCHAR, updater VARCHAR
                )
                """);
        jdbc.update("""
                INSERT INTO mes_kingdee_bom_list
                    (id, tenant_id, deleted, parent_material_code, parent_material_name, bom_number, line_no,
                     child_material_code, source_form_id, create_time, source_modify_time) VALUES
                    (1, 1, 0, 'P1', '产品', 'B1', 2, 'X', 'ENG_BOM', NULL, '2026-01-01'),
                    (2, 1, 0, 'P10', '产品', 'B3', 1, 'X', 'ENG_BOM', NULL, '2026-01-02'),
                    (3, 1, 0, 'P1', '产品', 'B1', 1, 'Y', 'ENG_BOM', NULL, '2026-01-01'),
                    (4, 1, 0, 'P1', '产品', 'B2', 1, 'X', 'LOCAL_MANUAL', '2026-01-03', NULL),
                    (5, 2, 0, 'P1', '产品', 'B4', 1, 'X', 'ENG_BOM', NULL, '2026-01-04'),
                    (6, 1, 1, 'P1', '产品', 'B5', 1, 'X', 'ENG_BOM', NULL, '2026-01-05')
                """);
    }

    @AfterEach
    void dropLines() {
        new JdbcTemplate(dataSource).execute("DROP TABLE mes_kingdee_bom_list");
    }

    @Test
    void groupsBeforePaginationAndExpandsOnlyTheExactParent() {
        var req = new MesKingdeeBomListPageReqVO();
        req.setPageSize(1);
        var first = mapper.selectPage(req);
        assertEquals(2L, first.getTotal());
        assertEquals(1, first.getList().size());
        assertEquals("P1", first.getList().get(0).getParentMaterialCode());
        assertEquals(3L, first.getList().get(0).getLineCount());
        assertEquals(List.of(3L, 1L, 4L), mapper.selectDetails("P1", req).stream()
                .map(MesKingdeeBomListDO::getId).toList());
        req.setPageNo(2);
        assertEquals("P10", mapper.selectPage(req).getList().get(0).getParentMaterialCode());
        req.setPageNo(3);
        var outOfRange = mapper.selectPage(req);
        assertTrue(outOfRange.getList().isEmpty());
        assertEquals(2L, outOfRange.getTotal());
    }

    @Test
    void filtersBeforeCountingAndExpanding() {
        var req = new MesKingdeeBomListPageReqVO();
        req.setParentMaterialCode("P1");
        req.setListFilters("""
                [{"key":"childMaterialCode","operator":"eq","value":"Y"}]
                """);
        var page = mapper.selectPage(req);
        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getLineCount());
        assertEquals(List.of(3L), mapper.selectDetails("P1", req).stream().map(MesKingdeeBomListDO::getId).toList());
        req.setBomNumber("B2");
        assertEquals(0L, mapper.selectPage(req).getTotal());
        assertTrue(mapper.selectDetails("P1", req).isEmpty());
    }
}
