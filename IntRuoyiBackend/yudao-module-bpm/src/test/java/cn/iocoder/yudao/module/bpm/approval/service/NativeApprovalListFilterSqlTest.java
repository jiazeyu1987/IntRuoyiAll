package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class NativeApprovalListFilterSqlTest {
    private static ApprovalTaskQueryContext context() {
        return ApprovalTaskQueryContext.of(100L,ApprovalTaskViewType.TODO,ApprovalModuleCode.BPM,null,1,10);
    }
    @Test
    void allFourViewsMapEveryVisibleFilterColumn() {
        for(var fields:List.of(NativeApprovalListFilterSql.taskFields(context(),false,List.of(),true).fields(),
                NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields(),
                NativeApprovalListFilterSql.initiatedFields(context(),List.of()).fields(),
                NativeApprovalListFilterSql.copiedFields(context(),List.of()).fields())) {
            assertEquals(Set.of("source","businessSummary","applicant","node","reviewer","approvalResult","approvalRemark","time","capabilities","keyword"),fields.keySet());
            assertFalse(fields.get("businessSummary").expression().contains("GROUP_CONCAT"));
        }
    }
    @Test
    void currentAndHistoricVariablesKeepTheirRealStorageAndTenantBoundary() {
        String todo=NativeApprovalListFilterSql.variablesJoin("t.PROC_INST_ID_",true)+NativeApprovalListFilterSql.taskFields(context(),false,List.of(),false).fields().get("businessSummary").expression();
        String done=NativeApprovalListFilterSql.variablesJoin("t.PROC_INST_ID_",false)+NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields().get("businessSummary").expression();
        assertTrue(todo.contains("ACT_RU_VARIABLE"));assertFalse(todo.contains("FROM ACT_HI_VARINST"));
        assertTrue(done.contains("ACT_HI_VARINST"));
        assertFalse(todo.contains("v.TENANT_ID_"));assertFalse(done.contains("v.TENANT_ID_"));
        assertTrue(todo.contains("nvp.TENANT_ID_=t.TENANT_ID_"));
        assertTrue(todo.contains("mes_pro_edhr_work_task"));
        assertTrue(todo.contains("当前用户缺少领域审核权限"));
    }
    @Test
    void dynamicTitlesAndUserInputUseCompleteSqlAndBoundValues() {
        var fields=NativeApprovalListFilterSql.initiatedFields(context(),List.of()).fields();
        String summary=NativeApprovalListFilterSql.variablesJoin("p.PROC_INST_ID_",false)+fields.get("businessSummary").expression();
        assertTrue(summary.contains("WITH RECURSIVE"));assertFalse(summary.contains("JSON_TABLE"));assertTrue(summary.contains("JSON_ARRAYAGG"));
        assertTrue(summary.contains("UNBOUNDED FOLLOWING"));
        PageParam request=new PageParam();
        request.setListFilters("[{\"key\":\"businessSummary\",\"operator\":\"contains\",\"value\":\"审核%\"}]");
        var query=ListFilterQueryUtils.wrapper(request,fields);
        assertFalse(query.getSqlSegment().contains("审核%"));
        assertTrue(query.getParamNameValuePairs().containsValue("%审核!%%"));
    }
    @Test
    void downloadSummaryProjectsFrozenNamesForDisplayAndSearch() {
        String projection=NativeApprovalListFilterSql.variablesJoin("t.PROC_INST_ID_",true);
        String summary=NativeApprovalListFilterSql.taskFields(context(),false,List.of(),false).fields().get("businessSummary").expression();
        assertTrue(projection.contains("WHEN 'certificateName'"));
        assertTrue(summary.contains("='DOWNLOAD_FILE' THEN"));
        assertTrue(projection.contains("注册证名称"));
        assertTrue(projection.contains("nv.certificateName"));
        assertTrue(projection.contains("nv.ownerCompanyName"));
    }
    @Test
    void approvalResultExactFilterMatchesVisibleChineseLabelAndStoredEnum() {
        var fields=NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields();
        var field=fields.get("approvalResult");
        assertNotNull(field.elementsQuery());
        assertTrue(field.elementsQuery().contains("THEN '通过'"));
        assertTrue(field.elementsQuery().contains("THEN '驳回'"));
        for(String value:List.of("通过","驳回","APPROVE","REJECT")) {
            PageParam request=new PageParam();
            request.setListFilters("[{\"key\":\"approvalResult\",\"operator\":\"eq\",\"value\":\""+value+"\"}]");
            var query=ListFilterQueryUtils.wrapper(request,fields);
            assertTrue(query.getSqlSegment().contains("EXISTS ("));
            assertTrue(query.getParamNameValuePairs().containsValue(value.toLowerCase(java.util.Locale.ROOT)));
        }
    }
    @Test
    void capabilityFiltersMatchVisibleChineseLabelsAndSignatureChip() {
        var done=NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields().get("capabilities");
        assertTrue(done.expression().contains("THEN '审计'"));
        assertTrue(done.expression().contains("THEN '通知'"));
        assertTrue(done.elementsQuery().contains("'签名'"));
        for(String value:List.of("审计","通知","签名","AUDIT","NOTIFICATION")) {
            PageParam request=new PageParam();
            request.setListFilters("[{\"key\":\"capabilities\",\"operator\":\"contains\",\"value\":\""+value+"\"}]");
            var query=ListFilterQueryUtils.wrapper(request,NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields());
            assertTrue(query.getSqlSegment().contains("LIKE"));
            assertTrue(query.getParamNameValuePairs().containsValue("%"+value.toLowerCase(java.util.Locale.ROOT)+"%"));
        }
    }
    @Test
    void exactRemarkFilterUsesOnlyTheVisibleApprovalRemarkValue() {
        var fields=NativeApprovalListFilterSql.taskFields(context(),true,List.of(),true).fields();
        String remark=fields.get("approvalRemark").expression();
        assertTrue(remark.contains("NULLIF("));
        assertFalse(remark.contains("sourceRemark"));
        assertFalse(remark.contains("terminationReason"));
        assertFalse(remark.contains("evidenceType"));
        assertFalse(remark.contains("evidenceId"));
        PageParam request=new PageParam();
        String expectedRemark="已完整记录的意见";
        request.setListFilters("[{\"key\":\"approvalRemark\",\"operator\":\"eq\",\"value\":\""+expectedRemark+"\"}]");
        var query=ListFilterQueryUtils.wrapper(request,fields);
        assertTrue(query.getSqlSegment().contains("#{ew.paramNameValuePairs.MPGENVAL1}"));
        assertEquals(expectedRemark,query.getParamNameValuePairs().values().iterator().next());
    }
    @Test
    void completeNativePredicatesStayWithinTheProductionParserContract() throws Exception {
        for(boolean done:List.of(false,true)) {
            var projection=NativeApprovalListFilterSql.taskFields(context(),done,List.of(),false);
            String sql="SELECT t.ID_ FROM "+(done?"ACT_HI_TASKINST":"ACT_RU_TASK")+" t"
                    +" LEFT JOIN ACT_HI_PROCINST p ON p.PROC_INST_ID_=t.PROC_INST_ID_"
                    +" LEFT JOIN ACT_RE_PROCDEF d ON d.ID_=t.PROC_DEF_ID_"
                    +" LEFT JOIN bpm_approval_process_ownership o ON o.process_instance_id=t.PROC_INST_ID_"
                    +NativeApprovalListFilterSql.variablesJoin("t.PROC_INST_ID_",!done)
                    +projection.joins()+" WHERE ("+projection.fields().get("businessSummary").expression()+") LIKE '%review%'";
            assertNotNull(net.sf.jsqlparser.parser.CCJSqlParserUtil.parse(sql));
        }
    }

}
