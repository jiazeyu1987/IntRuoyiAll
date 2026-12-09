package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

/** Guards current-read semantics: ordinary reads can retain the pre-parent-lock snapshot. */
class MesProcessPoolCreationCurrentReadTest {
    @org.junit.jupiter.api.BeforeAll
    static void initializeMapping() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), "pool-current-read-test"),
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolDO.class);
    }

    @Test
    void productionCreationReadsCurrentCommittedContextIncludingNullableDevice() {
        MesProProcessPoolMapper mapper = mock(MesProProcessPoolMapper.class, CALLS_REAL_METHODS);
        mapper.selectByContextForUpdate(10L, 20L, 30L, 40L, null, 50L);
        assertCurrentRead(mapper);
    }

    @Test
    void qaCreationAlsoUsesCurrentRead() {
        MesProProcessPoolMapper mapper = mock(MesProProcessPoolMapper.class, CALLS_REAL_METHODS);
        mapper.selectByQaContextForUpdate(10L, 20L, 30L);
        assertCurrentRead(mapper);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void assertCurrentRead(MesProProcessPoolMapper mapper) {
        ArgumentCaptor<Wrapper> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectOne(query.capture());
        assertTrue(query.getValue().getCustomSqlSegment().endsWith("FOR UPDATE"));
    }
}
