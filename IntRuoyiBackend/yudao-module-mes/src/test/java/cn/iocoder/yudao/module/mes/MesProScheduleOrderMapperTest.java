package cn.iocoder.yudao.module.mes;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderDailyCompareMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderProcessMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProScheduleOrderMapperTest extends cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest {
    @jakarta.annotation.Resource
    private MesProScheduleOrderMapper scheduleOrderMapper;

    @Test
    void scheduleOrderMapper_shouldExposeRouteAndProgressQueryContract() throws NoSuchMethodException {
        Method selectWithoutRoute = MesProScheduleOrderMapper.class.getMethod("selectListWithoutRoute");
        Method selectAutoSchedulable = MesProScheduleOrderMapper.class.getMethod("selectAutoSchedulableByIds", Collection.class);
        Method updateProgress = MesProScheduleOrderMapper.class.getMethod("updateProgress",
                Long.class, BigDecimal.class, BigDecimal.class, BigDecimal.class);

        assertNotNull(selectWithoutRoute);
        assertNotNull(selectAutoSchedulable);
        assertEquals(int.class, updateProgress.getReturnType());
    }

    @Test
    void scheduleOrderMapper_pageQueryShouldSortByPromiseDateThenPriority() throws Exception {
        String source = Files.readString(Path.of("src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/scheduleorder/MesProScheduleOrderMapper.java"),
                StandardCharsets.UTF_8);
        int methodStart = source.indexOf("default PageResult<MesProScheduleOrderDO> selectPage");
        int methodEnd = source.indexOf("default MesProScheduleOrderDO selectEffectiveByWorkOrderId", methodStart);
        String methodSource = source.substring(methodStart, methodEnd);

        int promiseOrderIndex = methodSource.indexOf(".orderByAsc(MesProScheduleOrderDO::getPromiseDate)");
        int priorityOrderIndex = methodSource.indexOf(".orderByAsc(MesProScheduleOrderDO::getPriorityNo)");
        int idOrderIndex = methodSource.indexOf(".orderByAsc(MesProScheduleOrderDO::getId)");

        assertTrue(promiseOrderIndex >= 0, "排产工单分页查询必须先按承诺交期排序");
        assertTrue(priorityOrderIndex > promiseOrderIndex, "排产工单分页查询必须在承诺交期后按优先级排序");
        assertTrue(idOrderIndex > priorityOrderIndex, "排产工单分页查询必须使用 ID 升序保持稳定顺序");
    }

    @Test
    void scheduleOrderProcessMapper_shouldExposeRouteVersionAndProgressContract() throws NoSuchMethodException {
        Method selectByRouteVersion = MesProScheduleOrderProcessMapper.class.getMethod("selectListByRouteVersionId", Long.class);
        Method updateProgress = MesProScheduleOrderProcessMapper.class.getMethod("updateProgress",
                Long.class, BigDecimal.class, BigDecimal.class, BigDecimal.class);

        assertNotNull(selectByRouteVersion);
        assertEquals(int.class, updateProgress.getReturnType());
    }

    @Test
    void dailyCompareMapper_shouldExposeDailyVarianceContract() throws NoSuchMethodException {
        Method selectByOrderDate = MesProScheduleOrderDailyCompareMapper.class.getMethod("selectListByScheduleOrderIdAndDateRange",
                Long.class, LocalDate.class, LocalDate.class);
        Method selectByProcessDates = MesProScheduleOrderDailyCompareMapper.class.getMethod("selectListByProcessIdsAndDateRange",
                Collection.class, LocalDate.class, LocalDate.class);

        assertNotNull(selectByOrderDate);
        assertNotNull(selectByProcessDates);
    }
    @Test
    void sourceScopePageExecutesSqlAndReturnsOnlyResolvedOrders() {
        var ids = new java.util.ArrayList<Long>();
        for (int i = 0; i < 3; i++) {
            var row = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO();
            row.setCode("SOURCE-SCOPE-" + i);
            row.setRemovedFromSchedule(false);
            row.setStatus(1);
            scheduleOrderMapper.insert(row);
            ids.add(row.getId());
        }
        var req = new cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderPageReqVO();
        req.setPageNo(1); req.setPageSize(10);
        req.setResolvedSourceScheduleOrderIds(java.util.List.of(ids.get(0), ids.get(2)));
        var result = scheduleOrderMapper.selectPage(req);
        assertEquals(2L, result.getTotal());
        assertEquals(java.util.Set.of(ids.get(0), ids.get(2)), result.getList().stream()
                .map(cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO::getId)
                .collect(java.util.stream.Collectors.toSet()));
    }
    @jakarta.annotation.Resource
    private javax.sql.DataSource dataSource;
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Test
    void replanCandidatesExcludeFrozenWorkOrdersAndReturnThemAfterUnfreeze() {
        jdbcTemplate = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        var ids = new java.util.ArrayList<Long>();
        for (int i = 0; i < 2; i++) {
            long workOrderId = 910000L + i;
            var row = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO();
            row.setCode("FREEZE-CANDIDATE-" + i);
            row.setWorkOrderId(workOrderId);
            row.setStatus(cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderStatusEnum.PREPARE.getStatus());
            row.setRemovedFromSchedule(false);
            row.setFrozen(false);
            row.setAutoSchedulable(true);
            scheduleOrderMapper.insert(row);
            Long tenantId = jdbcTemplate.queryForObject(
                    "SELECT tenant_id FROM mes_pro_schedule_order WHERE id = ?", Long.class, row.getId());
            jdbcTemplate.update("INSERT INTO mes_pro_work_order (id, temporary_frozen, tenant_id) VALUES (?, ?, ?)",
                    workOrderId, i == 1, tenantId);
            ids.add(row.getId());
        }
        var nightlyCandidateIds = scheduleOrderMapper.selectListForNightlyReplan().stream()
                .map(cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO::getId).toList();
        assertEquals(java.util.List.of(ids.get(0)), nightlyCandidateIds);
        var explicitlyRequestedIds = scheduleOrderMapper.selectAutoSchedulableByIds(ids).stream()
                .map(cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO::getId).toList();
        assertEquals(java.util.List.of(ids.get(0)), explicitlyRequestedIds);
        jdbcTemplate.update("UPDATE mes_pro_work_order SET temporary_frozen = false WHERE id = ?", 910001L);
        assertEquals(2, scheduleOrderMapper.selectListForNightlyReplan().size());
        assertEquals(2, scheduleOrderMapper.selectAutoSchedulableByIds(ids).size());
    }
}
