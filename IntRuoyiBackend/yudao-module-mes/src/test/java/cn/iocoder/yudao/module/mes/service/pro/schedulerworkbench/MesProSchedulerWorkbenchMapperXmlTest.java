package cn.iocoder.yudao.module.mes.service.pro.schedulerworkbench;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProSchedulerWorkbenchMapperXmlTest {

    private static final Path MAPPER_XML = Path.of("src", "main", "resources",
            "mapper", "pro", "schedulerworkbench", "MesProSchedulerWorkbenchMapper.xml");

    @Test
    void selectTodayAvailableCapacity_shouldFilterBySelectedDateThroughScheduledTasks() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectTodayAvailableCapacity");

        assertTrue(sql.contains("EXISTS"), "今日可用产能必须通过当天已排任务限定工序快照");
        assertTrue(sql.contains("mes_pro_task_schedule_ext"), "今日可用产能必须关联任务排程扩展表");
        assertTrue(sql.contains("mes_pro_task"), "今日可用产能必须关联生产任务表");
        assertTrue(sql.contains("task.start_time &gt;= #{beginTime}"), "今日可用产能必须使用 beginTime");
        assertTrue(sql.contains("task.start_time &lt; #{endTime}"), "今日可用产能必须使用 endTime");
        assertTrue(sql.contains("task_ext.schedule_order_process_id = process_snapshot.id"),
                "今日可用产能必须按排产工序快照关联任务，避免全量统计");
    }

    @Test
    void selectBottlenecks_shouldPointToScheduleRoute() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectBottlenecks");

        assertTrue(sql.contains("CONCAT('/mes/pro/route/edit/', schedule_order.route_id,"),
                "工作台瓶颈入口必须指向工艺流程编辑页");
        assertTrue(sql.contains("'?tab=schedule-config&amp;routeProcessId=', process_snapshot.route_process_id) AS targetPath"),
                "工作台瓶颈入口必须带上排产配置 Tab 和目标路线工序");
        assertTrue(!sql.contains("'/mes/pro/route' AS targetPath"),
                "工作台瓶颈入口不得再指向旧工艺路线路由");
    }

    @Test
    void selectCurrentScheduleReportedQuantity_shouldSumEnabledProcessReportedQuantity() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectCurrentScheduleReportedQuantity");

        assertTrue(sql.contains("SUM(sop.reported_quantity)"));
        assertTrue(sql.contains("sop.enabled = TRUE"));
        assertTrue(sql.contains("sop.deleted = 0") && sql.contains("so.deleted = 0"));
        assertTrue(sql.contains("so.id IN") && sql.contains("collection=\"scheduleOrderIds\""));
        assertTrue(sql.contains("MesProScheduleOrderStatusEnum@SCHEDULED.status"));
        assertTrue(sql.contains("MesProScheduleOrderStatusEnum@IN_PROGRESS.status"));
        assertFalse(sql.contains("mes_pro_feedback"));
        assertFalse(sql.contains("GREATEST("));
        assertFalse(sql.contains("MAX("));
        assertFalse(sql.contains("completed_quantity"));
        assertFalse(sql.contains("progress_percent"));
    }
    @Test
    void selectRouteActiveOrders_shouldAlignWithProcessWipScope() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectRouteActiveOrders");

        assertTrue(countOccurrences(sql, "so.id IN") >= 2
                        && countOccurrences(sql, "collection=\"scheduleOrderIds\"") >= 2,
                "工艺路线在制订单路线汇总和产品汇总都必须限定最近一次成功排产工单范围");
        assertTrue(sql.contains("MesProScheduleOrderStatusEnum@PREPARE.status"),
                "工艺路线在制订单必须覆盖待排产工单，和工序在制订单口径一致");
        assertTrue(sql.contains("MesProScheduleOrderStatusEnum@SCHEDULED.status"),
                "工艺路线在制订单必须覆盖已排产工单，避免工作台有工序在制但路线空白");
        assertTrue(sql.contains("MesProScheduleOrderStatusEnum@IN_PROGRESS.status"),
                "工艺路线在制订单必须覆盖生产中工单");
        assertTrue(sql.contains("mes_pro_schedule_order_process"),
                "工艺路线在制订单必须通过工序快照判断真实在制");
        assertTrue(sql.contains("sop.enabled = b'1'"),
                "工艺路线在制订单必须只统计启用工序");
        assertTrue(sql.contains("sop.progress_percent") && sql.contains("100"),
                "工艺路线在制订单必须只统计未完成工序，避免已完工路线继续显示在制");
        assertFalse(sql.contains("AND so.status = ${@cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderStatusEnum@IN_PROGRESS.status}"),
                "工艺路线在制订单不得只统计生产中状态，否则已排产但有未完成工序时会一直为空");
    }

    @Test
    void selectRouteActiveOrders_shouldExcludeFrozenScheduleOrders() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String sql = selectSql(mapperXml, "selectRouteActiveOrders");

        assertTrue(countOccurrences(sql, "so.frozen = b'0'") >= 2,
                "工艺路线在制订单路线汇总和产品汇总都必须排除冻结工单，避免比排产工单未冻结列表多统计");
    }

    @Test
    void selectCurrentSchedulePlannedQuantityAndBottlenecks_shouldUseLatestScheduleOrderScope() throws IOException {
        String mapperXml = Files.readString(MAPPER_XML, StandardCharsets.UTF_8);
        String plannedSql = selectSql(mapperXml, "selectCurrentSchedulePlannedQuantity");
        String bottleneckSql = selectSql(mapperXml, "selectBottlenecks");

        assertTrue(plannedSql.contains("id IN") && plannedSql.contains("collection=\"scheduleOrderIds\""),
                "当前排产计划数量必须限定最近一次成功排产工单范围");
        assertTrue(bottleneckSql.contains("schedule_order.id IN")
                        && bottleneckSql.contains("collection=\"scheduleOrderIds\""),
                "瓶颈列表必须限定最近一次成功排产工单范围");
    }

    private static String selectSql(String mapperXml, String selectId) {
        Pattern pattern = Pattern.compile("<select id=\"" + selectId + "\"[\\s\\S]*?</select>");
        Matcher matcher = pattern.matcher(mapperXml);
        assertTrue(matcher.find(), "Mapper XML 缺少 select: " + selectId);
        return matcher.group();
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

}
