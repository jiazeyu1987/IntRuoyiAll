package cn.iocoder.yudao.module.mes.dal.mysql.md.item;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.MesMdItemPageReqVO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MesMdItemMixedSearchTest extends BaseDbUnitTest {
    @Resource private MesMdItemMapper mapper;
    @Resource private javax.sql.DataSource dataSource;

    @Test
    void requiresEveryWordInItsOwnFieldBeforePagination() {
        insert(31, "YX%1", "压力泵（一代）", "供美联");
        insert(32, "YX%2", "一代定制压力泵", "美联定制");
        insert(33, "YX%3", "二代压力泵", "美联一代");
        insert(34, "YX%4", "一代压力泵美联", "普通");
        insert(35, "YX05", "一代压力泵", "美联");
        var req = new MesMdItemPageReqVO();
        req.setNameWords(" 一代　 压力泵 ");
        req.setCodeWords("YX %");
        req.setRemarkWords("美联");
        req.setPageSize(1);
        req.setPageNo(1);
        var first = mapper.selectPage(req, (List<Long>) null);
        assertEquals(2L, first.getTotal());
        assertEquals(32L, first.getList().get(0).getId());
        req.setPageNo(2);
        assertEquals(31L, mapper.selectPage(req, (List<Long>) null).getList().get(0).getId());
        req.setPageNo(1);
        req.setNameWords(null);
        req.setCodeWords(null);
        assertEquals(4L, mapper.selectPage(req, (List<Long>) null).getTotal());
    }

    private void insert(long id, String code, String name, String remark) {
        new JdbcTemplate(dataSource).update("INSERT INTO mes_md_item(id, code, name, remark, tenant_id) VALUES(?,?,?,?,1)",
                id, code, name, remark);
    }
}
