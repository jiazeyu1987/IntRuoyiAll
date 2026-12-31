package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MesPqcProjectNotificationMapper {

    record Inspector(Long userId, String username, String nickname) {}
    record Binding(Long projectId, Long userId) {}
    record Report(Long projectId, String projectCode, String workOrderCode, String batchCode,
                  String reporterName, String processName, LocalDateTime submittedAt, BigDecimal productionQuantity) {}

    // 配置候选人和实际收件人使用同一份在岗校验。人员禁用、移组或失去检验角色后立即失效。
    String ACTIVE_INSPECTORS = """
            FROM mes_pro_process_pool_team_leader_scope s
            JOIN system_users u ON u.tenant_id=s.tenant_id AND u.id=s.employee_user_id AND u.deleted=0 AND u.status=0
            JOIN system_user_role ur ON ur.tenant_id=s.tenant_id AND ur.user_id=u.id AND ur.deleted=0
            JOIN system_role r ON r.tenant_id=s.tenant_id AND r.id=ur.role_id AND r.deleted=0
                AND r.code='pqc_permission' AND r.status=0
            """;
    String PQC_SCOPE = """
            WHERE s.tenant_id=#{tenantId} AND s.deleted=0 AND s.enabled=1
              AND s.leader_type='PQC' AND s.scope_type='EMPLOYEE'
            """;

    @Select("SELECT DISTINCT u.id AS user_id, u.username, u.nickname " + ACTIVE_INSPECTORS
            + PQC_SCOPE + " AND s.leader_user_id=#{leaderId} ORDER BY u.username, u.id")
    List<Inspector> selectInspectors(@Param("tenantId") Long tenantId, @Param("leaderId") Long leaderId);

    @Select("""
            SELECT project_id, user_id FROM mes_pqc_project_recipient
            WHERE tenant_id=#{tenantId} AND leader_user_id=#{leaderId} ORDER BY project_id, user_id
            """)
    List<Binding> selectBindings(@Param("tenantId") Long tenantId, @Param("leaderId") Long leaderId);

    @Delete("""
            DELETE FROM mes_pqc_project_recipient
            WHERE tenant_id=#{tenantId} AND leader_user_id=#{leaderId} AND project_id=#{projectId}
            """)
    int clearProject(@Param("tenantId") Long tenantId, @Param("leaderId") Long leaderId,
                     @Param("projectId") Long projectId);

    @Insert("""
            <script>
            INSERT INTO mes_pqc_project_recipient (tenant_id,leader_user_id,project_id,user_id) VALUES
            <foreach collection="userIds" item="userId" separator=",">
              (#{tenantId},#{leaderId},#{projectId},#{userId})
            </foreach>
            </script>
            """)
    int insertRecipients(@Param("tenantId") Long tenantId, @Param("leaderId") Long leaderId,
                         @Param("projectId") Long projectId, @Param("userIds") List<Long> userIds);

    // 同一项目可能有多个组负责。仅合并有效组长配置的本组人员。
    @Select("SELECT DISTINCT u.id " + ACTIVE_INSPECTORS + """
            JOIN mes_pqc_project_recipient c ON c.tenant_id=s.tenant_id AND c.leader_user_id=s.leader_user_id
              AND c.user_id=s.employee_user_id AND c.project_id=#{projectId}
            JOIN system_users l ON l.tenant_id=c.tenant_id AND l.id=c.leader_user_id AND l.deleted=0 AND l.status=0
            JOIN system_user_role lr ON lr.tenant_id=l.tenant_id AND lr.user_id=l.id AND lr.deleted=0
            JOIN system_role role_l ON role_l.tenant_id=lr.tenant_id AND role_l.id=lr.role_id
              AND role_l.deleted=0 AND role_l.status=0 AND role_l.code IN ('pqc_leader_permission','pqc_packaging_leader_permission')
            """ + PQC_SCOPE + " ORDER BY u.id")
    List<Long> selectRecipients(@Param("tenantId") Long tenantId, @Param("projectId") Long projectId);

    // 只认本轮活跃订单的正式报工。项目取自订单，通用包装规程的项目不能替代产品项目。
    @Select("""
            SELECT a.dcc_project_code_id AS project_id, p.project_code, w.code AS work_order_code, w.batch_code,
                   CASE JSON_UNQUOTE(JSON_EXTRACT(e.raw_payload,'$.signatureIdentityDomain'))
                     WHEN 'SYSTEM_USER' THEN u.nickname
                     WHEN 'MES_EMPLOYEE_PROFILE' THEN emp.employee_name
                   END AS reporter_name,
                   proc.process_name_snapshot AS process_name, e.server_submit_time AS submitted_at,
                   e.report_output_quantity AS production_quantity
            FROM mes_pro_process_pool_active_order a
            JOIN mes_pro_work_order w ON w.tenant_id=a.tenant_id AND w.id=a.work_order_id AND w.deleted=0
            JOIN dcc_project_code p ON p.tenant_id=a.tenant_id AND p.id=a.dcc_project_code_id
              AND p.deleted=0 AND p.library_scope='PROJECT' AND p.status='ENABLE'
            JOIN mes_pro_process_pool_event e ON e.tenant_id=a.tenant_id AND e.work_order_id=a.work_order_id
              AND e.id=#{eventId} AND e.event_type='PRODUCTION_SUBMIT' AND e.deleted=0 AND e.simulated=0
              AND e.template_type!='SIMULATED_PRODUCTION_SUBMIT'
              AND JSON_UNQUOTE(JSON_EXTRACT(e.raw_payload,'$.activeOrderId'))=CAST(a.id AS CHAR)
            LEFT JOIN system_users u ON u.tenant_id=e.tenant_id AND u.id=e.actual_employee_id AND u.deleted=0
            LEFT JOIN mes_pro_process_pool_team_employee_profile emp
              ON emp.tenant_id=e.tenant_id AND emp.id=e.actual_employee_id AND emp.deleted=0
            LEFT JOIN mes_pro_process_pool_active_order_process_snapshot proc
              ON proc.tenant_id=e.tenant_id AND proc.active_order_id=a.id AND proc.route_process_id=e.route_process_id
              AND proc.process_id=e.process_id AND proc.deleted=0 AND proc.simulated=0
            WHERE a.tenant_id=#{tenantId} AND a.id=#{activeOrderId} AND a.deleted=0 AND a.simulated=0
              AND a.active_status='ACTIVE' AND a.business_status='ACTIVE'
              AND a.release_decision_id IS NULL AND a.released_at IS NULL
              AND EXISTS (SELECT 1 FROM mes_pqc_inspection_task t
                WHERE t.tenant_id=a.tenant_id AND t.active_order_id=a.id AND t.deleted=0 AND t.simulated=0
                  AND t.superseded=0 AND t.task_status='PENDING')
              AND NOT EXISTS (SELECT 1 FROM mes_pro_process_pool_event prev
                WHERE prev.tenant_id=a.tenant_id AND prev.work_order_id=a.work_order_id AND prev.id < e.id
                  AND prev.event_type='PRODUCTION_SUBMIT' AND prev.deleted=0 AND prev.simulated=0
                  AND prev.template_type!='SIMULATED_PRODUCTION_SUBMIT'
                  AND JSON_UNQUOTE(JSON_EXTRACT(prev.raw_payload,'$.activeOrderId'))=CAST(a.id AS CHAR))
            """)
    Report selectFirstReport(@Param("tenantId") Long tenantId, @Param("activeOrderId") Long activeOrderId,
                             @Param("eventId") Long eventId);
}
