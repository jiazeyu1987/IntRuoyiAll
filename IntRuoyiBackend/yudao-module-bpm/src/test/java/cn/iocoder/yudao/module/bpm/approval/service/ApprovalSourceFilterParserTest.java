package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import static org.junit.jupiter.api.Assertions.*;

class ApprovalSourceFilterParserTest {
    @Test
    void keywordAcceptsReportedSearchTermsInSqlAndLiveApprovalSources() throws Exception {
        var fields = ApprovalListFilterSql.fields(Map.of("title", "a.title", "identifier", "a.code"), false);
        var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.TODO,
                ApprovalModuleCode.EDHR, null, 1, 10);
        for (String keyword : List.of("偏差", "不合格", "NCR")) {
            var request = new PageParam();
            request.setListFilters("[{\"key\":\"keyword\",\"operator\":\"contains\",\"value\":\"" + keyword + "\"}]");
            var wrapper = ListFilterQueryUtils.wrapper(request, fields);
            assertNotNull(CCJSqlParserUtil.parse("SELECT a.id FROM approvals a WHERE "
                    + wrapper.getSqlSegment().replaceAll("#\\{[^}]+}", "?")));
            var split = cn.iocoder.yudao.framework.mybatis.core.util.ListFilterValueUtils.split(
                    request.getListFilters(), ApprovalListFilterValues.STATIC_KEYS,
                    ApprovalListFilterValues.dynamicFields(context));
            var match = new ApprovalTaskSummary();
            match.setBusinessTitle("审批：" + keyword);
            assertTrue(split.matches(match));
            match.setBusinessTitle("普通申请");
            assertFalse(split.matches(match));
        }
    }

    @Test
    void sourceContainsUsesParseableCountAndPagePredicates() throws Exception {
        var fields = ApprovalListFilterSql.fields(Map.of("moduleLabel", "'DCC'",
                "sourceLabel", "'文件审批'"), false);
        for (String value : List.of("nonexistent-source", " ")) {
            PageParam request = new PageParam();
            request.setListFilters("[{\"key\":\"source\",\"operator\":\"contains\",\"value\":\"" + value + "\"}]");
            var wrapper = ListFilterQueryUtils.wrapper(request, fields);
            String predicate = wrapper.getSqlSegment().replaceAll("#\\{[^}]+}", "?");
            assertNotNull(CCJSqlParserUtil.parse("SELECT COUNT(*) FROM dcc_document d WHERE " + predicate));
            assertNotNull(CCJSqlParserUtil.parse("SELECT d.id FROM dcc_document d WHERE " + predicate + " LIMIT 10"));
            assertTrue(wrapper.getParamNameValuePairs().containsValue("%" + value.trim() + "%"));
        }
    }

    @Test
    void nativeSourceContainsParsesActualMapperQueriesForAllViews() throws Exception {
        Configuration configuration = new Configuration();
        String resource = "mapper/approval/ApprovalFlowableTaskQueryMapper.xml";
        try (var input = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(resource))) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        var context = ApprovalTaskQueryContext.of(100L, ApprovalTaskViewType.TODO,
                ApprovalModuleCode.BPM, null, 1, 10);
        for (String view : List.of("todo", "done", "initiated", "copied")) {
            var fields = switch (view) {
                case "todo", "done" -> NativeApprovalListFilterSql.taskFields(context, view.equals("done"), List.of(), true).fields();
                case "initiated" -> NativeApprovalListFilterSql.initiatedFields(context, List.of()).fields();
                default -> NativeApprovalListFilterSql.copiedFields(context, List.of()).fields();
            };
            for (String value : List.of("nonexistent-source", " ")) {
                PageParam request = new PageParam();
                request.setListFilters("[{\"key\":\"source\",\"operator\":\"contains\",\"value\":\"" + value + "\"}]");
                var wrapper = ListFilterQueryUtils.wrapper(request, fields);
                Map<String, Object> parameters = new HashMap<>();
                parameters.put("ew", wrapper);
                parameters.put("done", view.equals("done"));
                parameters.put("global", false);
                parameters.put("candidateGroups", List.of());
                parameters.put("projection", "BPM");
                String suffix = switch (view) {
                    case "initiated" -> "Initiated";
                    case "copied" -> "Copied";
                    default -> "";
                };
                for (String query : List.of("count" + suffix, "window" + suffix)) {
                    String sql = configuration.getMappedStatement(
                                    "cn.iocoder.yudao.module.bpm.dal.mysql.approval.ApprovalFlowableTaskQueryMapper." + query)
                            .getBoundSql(parameters).getSql();
                    assertNotNull(CCJSqlParserUtil.parse(sql), view + ": " + query);
                }
                assertTrue(wrapper.getParamNameValuePairs().containsValue("%" + value.trim() + "%"));
            }
        }
    }
}
