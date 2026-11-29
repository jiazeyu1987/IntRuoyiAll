package cn.iocoder.yudao.module.erp.service.purchase.sync;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ErpKingdeeMaterialListCursorTest {
    @Test void roundTripAndSeekPreserveTypedCompleteKey() {
        var cursor = new ErpKingdeeMaterialListCursor("B'1", "O'2", 12, "C'3");
        assertEquals(cursor, ErpKingdeeMaterialListCursor.parse(cursor.toJson()));
        String filter = cursor.filterAfter();
        assertTrue(filter.contains("FBillNo > 'B''1'"));
        assertTrue(filter.contains("FMoBillNo > 'O''2'"));
        assertTrue(filter.contains("FMoEntrySeq > 12"));
        assertTrue(filter.contains("FMoEntrySeq = 12 and FMaterialID2.FNumber > 'C''3'"));
        assertFalse(filter.contains("FMoEntrySeq > '12'"));
    }
    @Test void rejectIncompleteOrWronglyTypedKeys() {
        for (String json : new String[]{"[]", "[\"B\",\"O\",1]", "[\"B\",\"O\",\"1\",\"C\"]",
                "[\"B\",\"O\",0,\"C\"]", "[\"B\",\"O\",1,\"C\",5]", "[\"\",\"O\",1,\"C\"]"}) {
            assertThrows(RuntimeException.class, () -> ErpKingdeeMaterialListCursor.parse(json));
        }
    }
}
