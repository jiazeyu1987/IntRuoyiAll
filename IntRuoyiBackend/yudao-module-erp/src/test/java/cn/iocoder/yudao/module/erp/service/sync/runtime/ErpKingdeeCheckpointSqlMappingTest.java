package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ErpKingdeeCheckpointSqlMappingTest {
    @Test
    void selectProjectionDoesNotAliasCursorJsonToMysqlReservedWord() {
        var metadata = new MapperBuilderAssistant(new MybatisConfiguration(), "checkpoint-mysql-projection");
        var table = TableInfoHelper.initTableInfo(metadata, ErpKingdeeSyncCheckpointDO.class);
        var cursor = table.getFieldList().stream()
                .filter(field -> field.getProperty().equals("cursorJson")).findFirst().orElseThrow();
        assertEquals("cursor_json", cursor.getColumn());
        assertEquals("cursor_json", cursor.getSqlSelect());
        assertFalse(table.getAllSqlSelect().toLowerCase().matches("(?s).*\\bas\\s+cursor\\b.*"));
        System.out.println("CHECKPOINT_SELECT_COLUMNS=" + table.getAllSqlSelect());
        var checkpoint = ErpKingdeeSyncCheckpointDO.builder().cursorJson("[1,2]").build();
        assertEquals("[1,2]", checkpoint.getCursorJson());
    }
}
