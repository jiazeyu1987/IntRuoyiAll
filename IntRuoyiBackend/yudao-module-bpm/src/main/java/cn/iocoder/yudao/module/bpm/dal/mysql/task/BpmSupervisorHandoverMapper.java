package cn.iocoder.yudao.module.bpm.dal.mysql.task;

import org.apache.ibatis.annotations.*;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;

@Mapper
public interface BpmSupervisorHandoverMapper {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT nickname, lifecycle_document_type AS documentType, lifecycle_document_no AS documentNo FROM system_users WHERE id=#{user} AND tenant_id=#{tenant} AND deleted=0 FOR UPDATE")
    LifecycleAccount lockAccount(@Param("tenant") Long tenant, @Param("user") Long user);

    @lombok.Data
    class LifecycleAccount {
        private String nickname;
        private String documentType;
        private String documentNo;
    }

    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO bpm_lifecycle_handover (tenant_id,task_id,task_name,process_instance_id,previous_user_id,previous_name,recipient_id,recipient_name,document_type,document_no,reason,actor_id) VALUES (#{tenant},#{r.id},#{name},#{process},#{r.previousAssigneeUserId},#{previous},#{r.assigneeUserId},#{recipient},#{r.lifecycleDocumentType},#{r.lifecycleDocumentNo},#{r.reason},#{actor})")
    int record(@Param("tenant") Long tenant, @Param("r") cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmSupervisorHandoverReqVO request, @Param("name") String name, @Param("process") String process, @Param("previous") String previous, @Param("recipient") String recipient, @Param("actor") Long actor);

    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO bpm_lifecycle_handover (tenant_id,source_type,task_id,task_name,process_instance_id,previous_user_id,previous_name,recipient_id,recipient_name,document_type,document_no,reason,actor_id) VALUES (#{tenant},#{r.sourceType},#{r.taskId},#{r.taskName},#{r.processInstanceId},#{r.previousUserId},#{previous},#{r.recipientId},#{recipient},#{r.documentType},#{r.documentNo},#{r.reason},#{r.actorId})")
    int recordDomain(@Param("tenant") Long tenant, @Param("r") cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO request, @Param("previous") String previous, @Param("recipient") String recipient);

    String MINE = " FROM bpm_lifecycle_handover WHERE tenant_id=#{tenant} AND (previous_user_id=#{user} OR recipient_id=#{user})";
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*)" + MINE)
    long countMine(@Param("tenant") Long tenant, @Param("user") Long user);
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT source_type AS sourceType, task_name AS taskName, previous_name AS previousName, recipient_name AS recipientName, document_type AS documentType, document_no AS documentNo, reason, create_time AS createTime, CASE WHEN recipient_id=#{user} THEN '移入' ELSE '移出' END AS direction" + MINE + " ORDER BY id DESC LIMIT #{offset},#{size}")
    java.util.List<java.util.Map<String,Object>> mine(@Param("tenant") Long tenant, @Param("user") Long user,@Param("offset") long offset,@Param("size") int size);

    /** Flowable 表无通用租户列，显式租户约束不可省略。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT ID_ FROM ACT_RU_TASK WHERE ID_ = #{taskId} AND TENANT_ID_ = #{tenantId} FOR UPDATE")
    String lockTask(@Param("taskId") String taskId, @Param("tenantId") String tenantId);
}
