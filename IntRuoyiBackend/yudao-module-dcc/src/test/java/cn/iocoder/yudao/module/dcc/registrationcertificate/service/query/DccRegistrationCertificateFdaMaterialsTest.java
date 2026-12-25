package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials.*;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateFdaMaterialsTest {
    private static final List<File> FILES = List.of(
            new File(1L, "VERSION", 11L, "REGISTRATION_CERTIFICATE"),
            new File(2L, "VERSION", 11L, ORDER.get(1)),
            new File(3L, "VERSION", 11L, ORDER.get(2)),
            new File(4L, "CHANGE", 21L, ORDER.get(1)),
            new File(5L, "CHANGE", 23L, ORDER.get(0)),
            new File(6L, "CHANGE", 23L, ORDER.get(1)),
            new File(7L, "CHANGE", 23L, ORDER.get(2)),
            new File(8L, "VERSION", 11L, "FDA_PRODUCT_DESCRIPTION_LABELING"),
            new File(9L, "VERSION", 12L, ORDER.get(1)),
            new File(10L, "CHANGE", 24L, ORDER.get(1)));

    private static Map<String,List<Long>> refs(long a, long b, long c) {
        return Map.of(ORDER.get(0), List.of(a), ORDER.get(1), List.of(b), ORDER.get(2), List.of(c));
    }
    private static Snapshot snapshot(long id, String type, String k, Map<String,List<Long>> refs) {
        var f = new DccRegistrationCertificateFacts();
        f.setCertificateType("FDA");
        f.setSubmissionType(type);
        f.setKpNumber(k);
        f.setFdaFileReferences(refs);
        return new Snapshot(id, (int) id, f);
    }
    private static List<Long> ids(Selection s) {
        s.requireComplete();
        return s.parts().stream().map(Part::fileId).toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K"})
    void frozenSelectionKeepsOnlySameNumberAndSnapshotInBusinessOrder(String type) {
        var selections = resolve(11L, List.of(snapshot(6, type, "K2", refs(5,6,7)),
                snapshot(5, type, "K1", refs(1,4,3)), snapshot(4, type, "K1", refs(1,4,3)),
                snapshot(3, type, "K1", null)), List.of(
                new Change(21L,3L,4L,"K1","K1",refs(1,4,3)),
                new Change(22L,4L,5L,"K1","K1",refs(1,4,3)),
                new Change(23L,5L,6L,"K1","K2",refs(5,6,7))), FILES);
        assertEquals(List.of(1L,2L,3L), ids(selections.get(0)));
        assertEquals(List.of(1L,4L,3L), ids(selections.get(1)));
        assertEquals(List.of(1L,4L,3L), ids(selections.get(2)));
        assertEquals(List.of(5L,6L,7L), ids(selections.get(3)));
        assertEquals("K2", selections.get(3).kpNumber());
        assertEquals(List.of(3L,4L,3L), selections.get(2).parts().stream().map(Part::sourceSnapshotId).toList());
    }

    @Test
    void administratorReplacementBelongsOnlyToItsRevisionAndItsSuccessors() {
        var files = new java.util.ArrayList<>(FILES);
        files.add(new File(51L, "VERSION", 11L, ORDER.get(1), 5L));
        var type = "TRADITIONAL_510K";
        var rows = resolve(11L, List.of(snapshot(3, type, "K1", null), snapshot(4, type, "K1", refs(1,2,3)),
                snapshot(5, type, "K1", refs(1,51,3)), snapshot(6, type, "K1", refs(1,51,3)),
                snapshot(7, type, "K1", refs(1,2,3))), List.of(), files);
        assertEquals(List.of(1L,2L,3L), ids(rows.get(0)));
        assertEquals(List.of(1L,2L,3L), ids(rows.get(1)));
        assertEquals(List.of(1L,51L,3L), ids(rows.get(2)));
        assertEquals(List.of(3L,5L,3L), rows.get(3).parts().stream().map(Part::sourceSnapshotId).toList());
        assertThrows(ServiceException.class, rows.get(4)::requireComplete);
    }

    @Test
    void missingHistoricalSummaryIsNeverFilledWithAnAdministratorsLaterUpload() {
        var files = new java.util.ArrayList<>(FILES);
        files.removeIf(row -> row.id().equals(2L));
        files.add(new File(51L, "VERSION", 11L, ORDER.get(1), 5L));
        var type = "TRADITIONAL_510K";
        var rows = resolve(11L, List.of(snapshot(3,type,"K1",null), snapshot(4,type,"K1",refs(1,51,3)),
                snapshot(5,type,"K1",refs(1,51,3))), List.of(), files);
        assertThrows(ServiceException.class, rows.get(0)::requireComplete);
        assertThrows(ServiceException.class, rows.get(1)::requireComplete);
        assertEquals(List.of(1L,51L,3L), ids(rows.get(2)));
    }

    @Test
    void referencesAreNotInferredFromOtherVersionsFilesNamesOrCategoryOrder() {
        String type = "TRADITIONAL_510K";
        for (var invalid : List.of(refs(1,2,8), refs(1,9,3), refs(1,10,3), refs(1,6,3), refs(1,999,3),
                Map.of(ORDER.get(0), List.of(1L), ORDER.get(1), List.of(2L,4L), ORDER.get(2), List.of(3L)),
                Map.of(ORDER.get(0), List.of(1L), ORDER.get(1), List.of(2L)))) {
            var result = resolve(11L, List.of(snapshot(1,type,"K1",null),snapshot(2,type,"K1",invalid),
                    snapshot(3,type,"K2",refs(5,6,7))),
                    List.of(new Change(21L,1L,2L,"K1","K1",invalid),
                            new Change(23L,2L,3L,"K1","K2",refs(5,6,7))),FILES);
            assertThrows(ServiceException.class, result.get(1)::requireComplete);
        }
    }

    @Test
    void replacedSummaryCannotReturnViaAStaleFrozenMapOrAnUnrelatedEdit() {
        var type = "SPECIAL_510K";
        var snapshots = List.of(snapshot(1,type,"K1",null),snapshot(2,type,"K1",refs(1,4,3)),
                snapshot(3,type,"K1",refs(1,2,3)));
        var revised = new Change(21L,1L,2L,"K1","K1",refs(1,4,3));
        var stale = new Change(22L,2L,3L,"K1","K1",refs(1,2,3));
        for (var events : List.of(List.of(revised,stale),List.of(revised))) {
            var result = resolve(11L,snapshots,events,FILES);
            assertEquals(List.of(1L,4L,3L),ids(result.get(1)));
            assertThrows(ServiceException.class, result.get(2)::requireComplete);
            assertTrue(result.get(2).errors().get(0).contains("上一快照"));
        }
    }

    @Test
    void wrongOwnerAndConflictingBoundCandidatesCannotMasqueradeAsFrozenFiles() {
        var type = "ABBREVIATED_510K";
        var creation = snapshot(1,type,"K1",null);
        var wrongOwner = List.of(new File(1L,"VERSION",11L,ORDER.get(0)),FILES.get(1),FILES.get(2));
        assertThrows(ServiceException.class, resolve(11L,List.of(creation),List.of(),wrongOwner).get(0)::requireComplete);
        var duplicates = new java.util.ArrayList<>(FILES);
        duplicates.add(new File(11L,"CHANGE",21L,ORDER.get(1)));
        for (var files : List.of(duplicates,FILES)) {
            var reference = files == FILES ? refs(1,2,3) : refs(1,4,3);
            var result = resolve(11L,List.of(creation,snapshot(2,type,"K1",reference)),
                    List.of(new Change(21L,1L,2L,"K1","K1",reference)),files);
            assertThrows(ServiceException.class,result.get(1)::requireComplete);
            assertTrue(result.get(1).errors().get(0).contains("本次绑定"));
        }
    }

    @Test
    void changingKRejectsOldLetterAndIfuEvenIfRetainedByUpload() {
        var bad = refs(1,4,3);
        var result = resolve(11L,List.of(snapshot(1,"SPECIAL_510K","K1",null),
                snapshot(2,"SPECIAL_510K","K2",bad)),List.of(new Change(21L,1L,2L,"K1","K2",bad)),FILES);
        assertThrows(ServiceException.class, result.get(1)::requireComplete);
        assertEquals(2, result.get(1).errors().size());
        assertEquals(List.of(4L), result.get(1).parts().stream().map(Part::fileId).toList());
    }

    @Test
    void onlyExplicitFrozenReferencesCanRecoverAChangeWithoutSnapshotMap() {
        var source = List.of(snapshot(1,"SPECIAL_510K","K1",null),snapshot(2,"SPECIAL_510K","K1",null));
        assertEquals(List.of(1L,4L,3L),ids(resolve(11L,source,
                List.of(new Change(21L,1L,2L,"K1","K1",refs(1,4,3))),FILES).get(1)));
        for (var change : List.of(new Change(21L,1L,2L,"K1","K1",null),
                new Change(21L,1L,2L,"K1","K2",refs(1,4,3)))) {
            var selection = resolve(11L,source,List.of(change),FILES).get(1);
            assertThrows(ServiceException.class,selection::requireComplete);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"PMA", "EXEMPT"})
    void non510kHasNoMergedDownload(String type) {
        assertTrue(resolve(11L, List.of(snapshot(1,type,"P1",null)),List.of(),FILES).isEmpty());
    }
}
