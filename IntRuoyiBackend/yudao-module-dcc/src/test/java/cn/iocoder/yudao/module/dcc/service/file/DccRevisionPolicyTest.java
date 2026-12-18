package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DccRevisionPolicyTest {
    private final DccControlledFileVersionPolicy policy = DccControlledFileVersionPolicy.defaultPolicy();

    @ParameterizedTest
    @CsvSource({"A/0,A/1,B/0", "A/3,A/4,B/0", "A/9,B/0,B/0", "H/9,J/0,J/0",
            "N/9,P/0,P/0", "Z/9,AA/0,AA/0", "AH/9,AJ/0,AJ/0", "AN/9,AP/0,AP/0",
            "AZ/9,BA/0,BA/0", "ZZ/9,AAA/0,AAA/0", "AA/0,AA/1,AB/0"})
    void formalTargetsFollowActualChangeIntent(String from, String partial, String replacement) {
        assertEquals(partial, policy.formalTarget(file(from), "PARTIAL").display());
        assertEquals(replacement, policy.formalTarget(file(from), "REPLACEMENT").display());
        assertNotNull(policy.parse(partial));
        assertNotNull(policy.parse(replacement));
    }

    @Test void zeroVersionSupportsUploadWorkingCopiesAndHistoryOrdering() {
        assertEquals("A/0", policy.initial().display());
        assertEquals("AA/0", policy.initialForNewFile("aa/0"));
        assertTrue(policy.parse("A/0").isFirstMinorIteration());
        assertFalse(policy.parse("A/1").isFirstMinorIteration());
        assertEquals("AA/0-3", policy.nextWorking(file("AA/0"),
                List.of(file("AA/0-1"), file("AA/0-2"))).display());
        var ascending = List.of("Z/9", "AA/0", "AA/0-1", "AA/0-10", "AA/1");
        for (int i = 1; i < ascending.size(); i++) {
            assertTrue(policy.parse(ascending.get(i - 1)).compareTo(policy.parse(ascending.get(i))) < 0);
            assertTrue(DccControlledFileVersion.parse(ascending.get(i - 1))
                    .compareTo(DccControlledFileVersion.parse(ascending.get(i))) < 0);
        }
    }

    @ParameterizedTest
    @CsvSource({"A/1,A/2", "A/8,A/9", "A/9,B/0", "Y/9,Z/0", "Z/9,AA/0", "AA/9,AB/0", "AZ/9,BA/0", "ZZ/9,AAA/0"})
    void partialRollover(String from, String to) {
        assertEquals(to, policy.nextMinor(file(from), List.of(file(from))).display());
    }

    @Test void parsesWorkingIterationWithoutChangingFormalIdentity() {
        var version = policy.parse("A/1-2");
        assertNotNull(version);
        assertEquals("A/1-2", version.display());
        assertEquals("A", version.majorIdentity());
        assertEquals(1, version.iterationNo());
    }

    @Test void replacementOfA3StartsB0() {
        assertEquals("B/0", policy.nextMajor(file("A/3"), List.of(file("A/3"))).display());
    }

    @Test void zRolloverRetainsExplicitIntentInReplayMatching() {
        assertEquals("AA/0", policy.nextMajor(file("Z/3"), List.of()).display());
        assertTrue(policy.matchesVersionChange(file("Z/9"), file("AA/0"), false));
        assertTrue(policy.matchesVersionChange(file("Z/3"), file("AA/0"), true));
        assertFalse(policy.matchesVersionChange(file("Z/3"), file("AA/0"), false));
    }

    @ParameterizedTest
    @CsvSource({"A/00", "A/10", "A/1-0", "A/1-01", "A/1-2147483648"})
    void invalidNumbersAreRejected(String value) { assertNull(policy.parse(value)); }

    @Test void malformedStoredVersionIsNotRebuiltFromOtherFields() {
        assertNull(policy.parseStored(DccControlledFileDO.builder().versionNo("bad").revisionCode("A").iterationNo(1).build()));
    }

    @Test void legacyFacadeUsesTheConfirmedSequenceAndNineRollover() {
        assertEquals("B/0", DccWindchillVersionNumber.parse("A/9").nextIteration().display());
        assertEquals("AA", DccWindchillVersionNumber.incrementRevision("Z"));
        assertNull(DccWindchillVersionNumber.parseStoredInitial("V1.0"));
    }

    @Test void historyOrderingIncludesWorkingNumbersNumerically() {
        var ten = DccControlledFileVersion.parse("A/1-10");
        var two = DccControlledFileVersion.parse("A/1-2");
        assertNotNull(ten); assertNotNull(two);
        assertTrue(ten.compareTo(two) > 0);
        assertTrue(two.compareTo(DccControlledFileVersion.parse("A/1")) > 0);
        assertTrue(DccControlledFileVersion.parse("A/2").compareTo(ten) > 0);
    }

    @ParameterizedTest @CsvSource({"A/1/1", "A/1/1-2"})
    void unconfirmedGrammarCannotEnterNewWritePolicy(String raw) {
        assertNull(policy.parse(raw));
        assertNull(DccWindchillVersionNumber.parse(raw));
    }
    @Test void partialRolloverIsNotInferredAsReplacementInReplayMatching() {
        assertTrue(policy.matchesVersionChange(file("A/9"),file("B/0"),false));
        assertFalse(policy.matchesVersionChange(file("A/9"),file("B/2"),false));
        assertFalse(policy.matchesVersionChange(file("A/1"),file("A/1-2"),false));
        assertTrue(policy.matchesVersionChange(file("A/3"),file("B/0"),true));
    }
    @Test void historicalOverflowNeverCrashesComparison() {
        assertNull(DccControlledFileVersion.parse("A/2147483648"));
        assertNull(DccControlledFileVersion.parse("A/1-2147483648"));
    }

    private DccControlledFileDO file(String version) {
        return DccControlledFileDO.builder().versionNo(version).build();
    }
}
