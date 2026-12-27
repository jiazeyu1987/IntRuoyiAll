package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.normalizedText;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.text;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.textCollection;

/** SQL counterparts of approval-center's column getValue functions. Expressions are provider-owned SQL. */
public final class ApprovalListFilterSql {
    private ApprovalListFilterSql() { }

    public static Map<String, Field> fields(Map<String, String> facts, boolean edhrReadView) {
        String taskLabel = "CASE " + value(facts,"taskOutcome")
                + " WHEN 'CREATED' THEN '交接已创建' WHEN 'WAIT' THEN '待处理' WHEN 'RUNNING' THEN '处理中'"
                + " WHEN 'COMPLETED' THEN '任务已完成' WHEN 'CANCELLED' THEN '已取消' WHEN 'OVERDUE' THEN '已逾期'"
                + " ELSE CONCAT('任务状态未识别（'," + recorded(value(facts,"sourceStatus")) + ",'）') END";
        String decisionLabel = "CASE WHEN " + value(facts,"decisionState") + "='APPROVE' AND "
                + value(facts,"result") + "='APPROVE' THEN '审批通过' WHEN " + value(facts,"decisionState")
                + "='REJECT' AND " + value(facts,"result") + "='REJECT' THEN '审批驳回' WHEN "
                + value(facts,"decisionState") + "='UNSUPPORTED' THEN CONCAT('决定未识别（',"
                + recorded(value(facts,"decisionSourceStatus")) + ",'）') ELSE '决定未知' END";
        String applicant = edhrReadView ? "'姓名未记录'" : value(facts,"applicant");
        String reviewer = edhrReadView ? "CONCAT('姓名未记录；'," + identity(value(facts,"decisionActor")) + ")"
                : value(facts,"reviewer");
        String nodeSub = edhrReadView ? "'正式决定人见审核人列'" : "CASE WHEN " + reviewer
                + "<>'--' THEN CONCAT('审核人：'," + reviewer + ") ELSE " + value(facts,"nodeStatus") + " END";
        // join already converts each part to non-null text. Keep one flat CONCAT so the tenant
        // interceptor does not have to parse nested CASTs of the entire provider summary.
        var summaryParts = new ArrayList<>(List.of(value(facts,"title"), value(facts,"identifier"), taskLabel,
                recorded(value(facts,"sourceStatus")),recorded(value(facts,"businessStatus")),decisionLabel,
                recorded(value(facts,"decisionSourceStatus")),recorded(value(facts,"remark")),
                value(facts,"sourceRemark"),value(facts,"terminationReason")));
        if (facts.containsKey("extraSummary")) summaryParts.add(value(facts,"extraSummary"));
        Field summary = normalizedText("LOWER(TRIM(" + join(summaryParts.toArray(String[]::new)) + "))");
        return Map.of(
                "source",text("CONCAT("+value(facts,"moduleLabel")+",' ',"+value(facts,"sourceLabel")+")"),
                "capabilities",textCollection(capabilityDisplay(value(facts,"capabilities"),value(facts,"requiresSignature")),
                        "SELECT displayed_capability FROM (SELECT CASE afc.capability WHEN 'AUDIT' THEN '审计' WHEN 'EVIDENCE_LEDGER' THEN '证据账本' WHEN 'NOTIFICATION' THEN '通知' WHEN 'REMINDER' THEN '催办' WHEN 'SIGNATURE_AUTHORIZATION' THEN '签名授权' WHEN 'TIMELINE' THEN '轨迹' END displayed_capability FROM (SELECT 'AUDIT' capability UNION ALL SELECT 'EVIDENCE_LEDGER' UNION ALL SELECT 'NOTIFICATION' UNION ALL SELECT 'REMINDER' UNION ALL SELECT 'SIGNATURE_AUTHORIZATION' UNION ALL SELECT 'TIMELINE') afc WHERE FIND_IN_SET(afc.capability,REPLACE("+value(facts,"capabilities")+",' ',','))>0 UNION ALL SELECT '签名' displayed_capability WHERE "+value(facts,"requiresSignature")+"=TRUE UNION ALL SELECT afc.capability FROM (SELECT 'AUDIT' capability UNION ALL SELECT 'EVIDENCE_LEDGER' UNION ALL SELECT 'NOTIFICATION' UNION ALL SELECT 'REMINDER' UNION ALL SELECT 'SIGNATURE_AUTHORIZATION' UNION ALL SELECT 'TIMELINE') afc WHERE FIND_IN_SET(afc.capability,REPLACE("+value(facts,"capabilities")+",' ',','))>0) afcv WHERE afcv.displayed_capability IS NOT NULL","afcv.displayed_capability"),
                "keyword",summary,"businessSummary",summary,"applicant",text(applicant),
                "node",text(join(value(facts,"nodeName"),nodeSub)),"reviewer",text(reviewer),
                "approvalResult",textCollection(join(decisionLabel,recorded(value(facts,"decisionSourceStatus")),
                        "CASE " + value(facts,"result") + " WHEN 'APPROVE' THEN '通过' WHEN 'REJECT' THEN '驳回' ELSE '' END"),
                        "SELECT approval_result FROM (SELECT CASE " + value(facts,"result")
                                + " WHEN 'APPROVE' THEN '通过' WHEN 'REJECT' THEN '驳回' ELSE NULL END approval_result UNION ALL SELECT "
                                + value(facts,"result") + " UNION ALL SELECT CASE " + value(facts,"result")
                                + " WHEN 'APPROVE' THEN 'APPROVE' WHEN 'REJECT' THEN 'REJECT' ELSE NULL END) afr WHERE approval_result IS NOT NULL",
                        "afr.approval_result"),
                "approvalRemark",text("COALESCE(NULLIF("+value(facts,"remark")+",''),'--')"),
                "time",text(join(time(value(facts,"created"),"未记录"),time(value(facts,"completed"),"未记录"),
                        identity(value(facts,"completedBy")),time(value(facts,"decisionAt"),"未记录"),
                        time("COALESCE("+value(facts,"created")+","+value(facts,"initiated")+")","--"),
                        time(value(facts,"completed"),"--"))));
    }

    /** Mirrors ApprovalCenterServiceImpl enrichment, including unreadable/missing account names. */
    public static String userLabel(String id, String tenant) {
        String source = " FROM system_users afu WHERE afu.id=("+id+") AND afu.tenant_id=("+tenant+") AND afu.deleted=0";
        String username="NULLIF(TRIM(afu.username),'')",nickname="NULLIF(TRIM(afu.nickname),'')";
        String name="CASE WHEN LOCATE('??',"+nickname+")>0 THEN COALESCE("+username+","+nickname+")"
                +" WHEN "+nickname+" IS NOT NULL AND "+username+" IS NOT NULL AND "+nickname+"<>"+username
                +" THEN CONCAT("+nickname+",'(',"+username+",')') ELSE COALESCE("+nickname+","+username+") END";
        return "CASE WHEN ("+id+") IS NULL THEN '--' WHEN NOT EXISTS (SELECT 1"+source+")"
                +" THEN CONCAT('用户不存在(',"+id+",')') ELSE COALESCE((SELECT "+name+source+"),CONCAT('用户 #',"+id+")) END";
    }
    public static String literal(String text) { return "'"+text.replace("'","''")+"'"; }
    public static String recorded(String sql) { return "CASE WHEN ("+sql+") IS NULL OR TRIM(CAST(("+sql+") AS CHAR))='' THEN '未记录' ELSE CAST(("+sql+") AS CHAR) END"; }
    public static String identity(String sql) { return "CASE WHEN ("+sql+") IS NULL THEN '未记录' ELSE CONCAT('系统用户 ID：',"+sql+") END"; }
    public static String join(String... sql) {
        return "CONCAT("+java.util.Arrays.stream(sql).map(s->"COALESCE(CAST(("+s+") AS CHAR),'')")
                .collect(java.util.stream.Collectors.joining(", ' ',"))+")";
    }
    private static String value(Map<String,String> facts,String key) { return facts.getOrDefault(key,"NULL"); }
    private static String capabilityDisplay(String capabilities,String requiresSignature) {
        return "CONCAT(COALESCE((SELECT GROUP_CONCAT(afc.displayed_capability SEPARATOR ' ') FROM (SELECT CASE ac.capability WHEN 'AUDIT' THEN '审计' WHEN 'EVIDENCE_LEDGER' THEN '证据账本' WHEN 'NOTIFICATION' THEN '通知' WHEN 'REMINDER' THEN '催办' WHEN 'SIGNATURE_AUTHORIZATION' THEN '签名授权' WHEN 'TIMELINE' THEN '轨迹' END displayed_capability FROM (SELECT 'AUDIT' capability UNION ALL SELECT 'EVIDENCE_LEDGER' UNION ALL SELECT 'NOTIFICATION' UNION ALL SELECT 'REMINDER' UNION ALL SELECT 'SIGNATURE_AUTHORIZATION' UNION ALL SELECT 'TIMELINE') ac WHERE FIND_IN_SET(ac.capability,REPLACE("+capabilities+",' ',','))>0) afc),''),' ',COALESCE("+capabilities+",''),CASE WHEN "+requiresSignature+"=TRUE THEN ' 签名' ELSE '' END)";
    }
    private static String time(String sql,String empty) { return "COALESCE(DATE_FORMAT(("+sql+"),'%Y-%m-%d %H:%i:%s'),'"+empty+"')"; }
}
