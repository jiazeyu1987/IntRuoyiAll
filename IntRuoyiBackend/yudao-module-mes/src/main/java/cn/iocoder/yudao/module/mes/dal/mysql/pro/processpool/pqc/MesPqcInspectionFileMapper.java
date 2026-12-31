package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MesPqcInspectionFileMapper {

    @Data
    class Source {
        private Long activeOrderId;
        private Long workOrderId;
        private Long taskId;
        private Long regulationId;
        private Long versionId;
        private String versionNo;
        private String ownerModule;
        private String fileId;
        private String fileName;
    }

    // 先限定可见提交，再按原始规程版本取一条代表任务。放行整页只查一次，不读取整份检验快照。
    @Select("""
            <script>
            SELECT s.active_order_id AS activeOrderId, s.work_order_id AS workOrderId,
                   s.task_id AS taskId, s.qa_regulation_id AS regulationId, v.id AS versionId,
                   v.version_no AS versionNo, qa.owner_module AS ownerModule,
                   NULLIF(JSON_UNQUOTE(JSON_EXTRACT(v.snapshot_json, '$.regulationFile.fileId')), 'null') AS fileId,
                   NULLIF(JSON_UNQUOTE(JSON_EXTRACT(v.snapshot_json, '$.regulationFile.name')), 'null') AS fileName
              FROM (
                SELECT t.active_order_id, t.work_order_id, t.qa_regulation_id, t.regulation_version_id,
                       MIN(t.id) AS task_id
                  FROM mes_pqc_inspection_task t
                 WHERE t.tenant_id = #{tenantId} AND t.deleted = 0 AND t.submitted_event_id IS NOT NULL
                   AND t.active_order_id IN
                   <foreach collection="orderIds" item="id" open="(" separator="," close=")">#{id}</foreach>
                   <if test="eventIds != null">
                     AND t.submitted_event_id IN
                     <foreach collection="eventIds" item="id" open="(" separator="," close=")">#{id}</foreach>
                   </if>
                 GROUP BY t.active_order_id, t.work_order_id, t.qa_regulation_id, t.regulation_version_id
              ) s
              LEFT JOIN mes_qa_inspection_regulation qa ON qa.id = s.qa_regulation_id
                   AND qa.tenant_id = #{tenantId} AND qa.deleted = 0
                   AND qa.owner_module IN ('MES_QA', 'MES_QA_COMMON')
              LEFT JOIN mes_qa_inspection_regulation_version v ON v.id = s.regulation_version_id
                   AND v.regulation_id = qa.id AND v.tenant_id = #{tenantId} AND v.deleted = 0
                   AND v.lifecycle_status IN ('PUBLISHED', 'RETIRED') AND v.snapshot_json IS NOT NULL
             ORDER BY s.active_order_id, qa.owner_module, s.task_id
            </script>
            """)
    List<Source> selectSubmitted(@Param("tenantId") Long tenantId,
                                 @Param("orderIds") List<Long> orderIds,
                                 @Param("eventIds") List<Long> eventIds);
}
