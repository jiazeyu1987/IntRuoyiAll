package cn.iocoder.yudao.module.mes.service.pro.scheduleorder;

import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class MesProScheduleOrderProductFilterTest {
    @Test
    void publicPagePreservesNoMatchConstraintThroughMapperSql() {
        var service = new MesProScheduleOrderServiceImpl();
        var items = mock(MesMdItemMapper.class);
        var mapper = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper.class,
                CALLS_REAL_METHODS);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO.class);
        ReflectionTestUtils.setField(service, "itemMapper", items);
        ReflectionTestUtils.setField(service, "scheduleOrderMapper", mapper);
        var req = new MesProScheduleOrderPageReqVO();
        req.setProductCode("code");
        req.setProductName("name");
        req.setProductId(9L);
        var first = new MesMdItemDO();
        first.setId(1L);
        var second = new MesMdItemDO();
        second.setId(2L);
        when(items.selectListByCodeLike("code")).thenReturn(List.of(first));
        when(items.selectListByNameLike("name")).thenReturn(List.of(second));
        doAnswer(invocation -> {
            cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<?> wrapper = invocation.getArgument(1);
            String sql = wrapper.getSqlSegment();
            org.junit.jupiter.api.Assertions.assertTrue(sql.contains("product_id ="), sql);
            org.junit.jupiter.api.Assertions.assertTrue(sql.contains("product_id IN"), sql);
            org.junit.jupiter.api.Assertions.assertTrue(wrapper.getParamNameValuePairs().containsValue(9L));
            org.junit.jupiter.api.Assertions.assertTrue(wrapper.getParamNameValuePairs().containsValue(-1L));
            return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(List.of(), 0L);
        }).when(mapper).selectPage(eq(req), any(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class));
        assertEquals(0L, service.getScheduleOrderPage(req).getTotal());
        verify(mapper).selectPageByProductIds(req, List.of(-1L));
    }

    @Test
    void intersectsAllProductFiltersWithoutLosingEmptyResult() {
        MesProScheduleOrderServiceImpl service = new MesProScheduleOrderServiceImpl();
        MesMdItemMapper items = mock(MesMdItemMapper.class);
        ReflectionTestUtils.setField(service, "itemMapper", items);
        MesProScheduleOrderPageReqVO req = new MesProScheduleOrderPageReqVO();
        req.setProductCode("code");
        req.setProductName("name");
        MesMdItemDO first = new MesMdItemDO();
        first.setId(1L);
        MesMdItemDO second = new MesMdItemDO();
        second.setId(2L);
        when(items.selectListByCodeLike("code")).thenReturn(List.of(first));
        when(items.selectListByNameLike("name")).thenReturn(List.of(second));
        assertEquals(List.of(-1L), ReflectionTestUtils.invokeMethod(service,
                "resolveSchedulePageProductIds", req, List.of()));
        when(items.selectListByNameLike("name")).thenReturn(List.of(first));
        assertEquals(List.of(1L), ReflectionTestUtils.invokeMethod(service,
                "resolveSchedulePageProductIds", req, List.of(1L, 2L)));
        assertEquals(List.of(-1L), ReflectionTestUtils.invokeMethod(service,
                "resolveSchedulePageProductIds", req, List.of(2L)));
        assertEquals(List.of(), ReflectionTestUtils.invokeMethod(service,
                "resolveSchedulePageProductIds", new MesProScheduleOrderPageReqVO(), List.of()));
    }
}
