package cn.iocoder.yudao.module.erp.dal.mysql;

import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ErpProductionPickListLocalDraftQueryTest {
    @Test void formalOrderLookupExcludesDraftsWhileListExpansionStillIncludesThem() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "pick-draft-query"),
                ErpKingdeeProductionPickListItemDO.class);
        var mapper = mock(ErpKingdeeProductionPickListItemMapper.class);
        doCallRealMethod().when(mapper).selectListByProductionOrderNo(anyString());
        doCallRealMethod().when(mapper).selectListByPickListIds(anyCollection());
        doAnswer(call -> {
            var wrapper = (AbstractWrapper<?, ?, ?>) call.getArgument(0);
            String sql = wrapper.getSqlSegment();
            assertTrue(sql.contains("production_order_no"));
            assertTrue(sql.contains("source_form_id <>"));
            assertTrue(wrapper.getParamNameValuePairs().containsValue("LOCAL_MANUAL"));
            assertTrue(wrapper.getParamNameValuePairs().containsValue("MO-1"));
            return List.of();
        }).when(mapper).selectList(any(Wrapper.class));
        mapper.selectListByProductionOrderNo("MO-1");
        doAnswer(call -> {
            var wrapper = (AbstractWrapper<?, ?, ?>) call.getArgument(0);
            String sql = wrapper.getSqlSegment();
            assertTrue(sql.contains("production_pick_list_id"));
            assertFalse(sql.contains("source_form_id"));
            return List.of();
        }).when(mapper).selectList(any(Wrapper.class));
        mapper.selectListByPickListIds(List.of(1L));
    }
}
