package cn.iocoder.yudao.module.erp.service.sync.admin;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class KingdeeReconcileTest {
    @Test void duplicateIsNeverEligibleForFill() {
        var row = new KingdeeReconcile.Row("A","name",null);
        var result = KingdeeReconcile.compare(List.of("A","B"),List.of(row,row),List.of());
        assertEquals("DUPLICATE",result.get(0).status());
        assertEquals("SOURCE_MISSING",result.get(1).status());
    }
    @Test void comparesOnlyRequestedKeysAndReportsField() {
        var source = new KingdeeReconcile.Row("A","name",null);
        var local = new KingdeeReconcile.Row("A","old",null);
        assertEquals(List.of("名称"),KingdeeReconcile.compare(List.of("A"),List.of(source),List.of(local)).get(0).fields());
        assertThrows(IllegalArgumentException.class, () -> KingdeeReconcile.compare(List.of("B"),List.of(source),List.of()));
    }
    @Test void comparesBothSidesWithoutTreatingLocalOnlyAsDeletableOrFillable() {
        var a = new KingdeeReconcile.Row("A","source",null);
        var b = new KingdeeReconcile.Row("B","local",null);
        var results = KingdeeReconcile.compare(List.of("A","B"),List.of(a),List.of(b));
        assertEquals(List.of("LOCAL_MISSING","SOURCE_MISSING"),results.stream().map(KingdeeReconcile.Difference::status).toList());
    }}
