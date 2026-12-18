package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MesPqcReviewBatchRangesTest {
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesQaInspectionRegulationVersionMapper versions = mock(MesQaInspectionRegulationVersionMapper.class);
    private final MesQaInspectionRegulationProcessMapper processes = mock(MesQaInspectionRegulationProcessMapper.class);
    private final MesPqcInspectionTaskMapper tasks = mock(MesPqcInspectionTaskMapper.class);
    private final MesPqcReviewBatchRanges service = new MesPqcReviewBatchRanges(orders, versions, processes, tasks);
    private final MesProcessPoolActiveOrderDO order = new MesProcessPoolActiveOrderDO().setId(5L)
            .setQaRegulationVersionId(10L).setPqcQaSourceVersionIdsJson("[10,20]");
    private final MesQaInspectionRegulationVersionDO version = new MesQaInspectionRegulationVersionDO().setId(10L);

    private ProcessPoolTimelineEventRespVO submission(Long... events) {
        return new ProcessPoolTimelineEventRespVO().setActiveOrderId(5L).setGroupedEventIds(List.of(events));
    }

    @Test
    void usesOrderVersionAndCurrentPlanForAllGroupMembers() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "pqc-review-ranges"),
                MesPqcInspectionTaskDO.class);
        when(orders.selectByIds(any())).thenReturn(List.of(order));
        when(versions.selectByIds(any())).thenReturn(List.of(version.setSnapshotJson("""
                {"batchRanges":[{"name":"前段","mode":"BEFORE","startKey":"C:20:A"},
                                {"name":"后段","mode":"FROM","startKey":"C:20:A"}]}
                """)));
        when(processes.selectListByVersionIds(List.of(10L, 20L))).thenReturn(List.of(
                new MesQaInspectionRegulationProcessDO().setId(101L).setRegulationVersionId(10L)
                        .setProcessCode("A").setProcessName("检测").setSort(1),
                new MesQaInspectionRegulationProcessDO().setId(201L).setRegulationVersionId(20L)
                        .setProcessCode("A").setProcessName("包装").setSort(1)));
        when(tasks.selectList(any())).thenReturn(List.of(
                new MesPqcInspectionTaskDO().setSubmittedEventId(1L).setActiveOrderId(5L).setQaProcessId(101L),
                new MesPqcInspectionTaskDO().setSubmittedEventId(2L).setActiveOrderId(5L).setPlanQaProcessId(201L),
                new MesPqcInspectionTaskDO().setSubmittedEventId(3L).setActiveOrderId(6L).setQaProcessId(101L)));
        var first = submission(1L);
        var second = submission(2L);
        service.annotate(List.of(first, second));
        assertEquals("前段", first.getBatchRangeName());
        assertEquals("后段", second.getBatchRangeName());
        assertThrows(ServiceException.class, () -> service.annotate(List.of(submission(1L, 2L))));
        assertThrows(ServiceException.class, () -> service.annotate(List.of(submission(1L, 3L))));
        assertThrows(ServiceException.class, () -> service.annotate(List.of(submission(4L))));
        assertThrows(ServiceException.class, () -> service.annotate(List.of(submission())));
    }

    @Test
    void unsegmentedVersionsDoNotNeedAdditionalProcessAndTaskQueries() {
        when(orders.selectByIds(any())).thenReturn(List.of(order));
        when(versions.selectByIds(any())).thenReturn(List.of(version.setSnapshotJson("{}")));
        var row = submission(1L);
        service.annotate(List.of(row));
        assertNull(row.getBatchRangeName());
        verifyNoInteractions(tasks, processes);
    }
}
