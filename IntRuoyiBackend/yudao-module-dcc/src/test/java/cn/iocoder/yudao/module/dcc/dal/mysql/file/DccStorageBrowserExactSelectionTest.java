package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DccStorageBrowserExactSelectionTest {
    // Exercise the production row-selection predicate against already-authorized rows.
    private List<Long> select(Long selected, boolean working) throws Exception {
        var request = new DccControlledFilePageReqVO();
        request.setWorkingFileId(selected);
        var sql = new XMLLanguageDriver().createSqlSource(new Configuration(),
                "<script>SELECT f.id " + DccStorageBrowserMapper.JOIN + "</script>", Map.class)
                .getBoundSql(Map.of("query", request, "working", working, "latest", false,
                        "historyPermission", new QueryWrapper<>())).getSql();
        String predicate = sql.substring(sql.indexOf("WHERE 1=1"));
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:dccExactSelection")) {
            connection.createStatement().execute("CREATE TABLE ranked(id BIGINT, version_rank INT)");
            // The requested rejected-upload body is older than its newly prepared restart draft.
            connection.createStatement().execute("INSERT INTO ranked VALUES(4726,2),(4730,1)");
            try (var statement = connection.prepareStatement("SELECT f.id FROM ranked f " + predicate)) {
                if (predicate.contains("?")) statement.setLong(1, selected);
                try (var rows = statement.executeQuery()) {
                    var ids = new ArrayList<Long>();
                    while (rows.next()) ids.add(rows.getLong(1));
                    return ids;
                }
            }
        }
    }

    @Test void restartDraftDoesNotReplaceExplicitlyRequestedBody() throws Exception {
        assertEquals(List.of(4726L), select(4726L, true));
    }

    @Test void MissingAuthorizedTargetDoesNotSelectAnotherVersion() throws Exception {
        assertEquals(List.of(), select(9999L, true));
    }

    @Test void ordinaryWorkingListStillSelectsLatestVersion() throws Exception {
        assertEquals(List.of(4730L), select(null, true));
    }

    @Test void nonWorkingListDoesNotUseWorkingIdentity() throws Exception {
        assertEquals(List.of(4730L), select(4726L, false));
    }
}
