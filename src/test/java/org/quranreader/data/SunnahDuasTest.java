package org.quranreader.data;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SunnahDuasTest {
    @Test void allFiftySelectionsHaveSourcesAndTheDisputedEntryIsExplicit() {
        var catalog=new SunnahDuas();assertEquals(50,catalog.sources().size());
        assertEquals(50,catalog.sources().stream().map(SunnahDuas.Source::id).distinct().count());
        for(var source:catalog.sources()) {
            assertFalse(source.referenceAr().isBlank());assertFalse(source.referenceEn().isBlank());
            assertFalse(source.gradeAr().isBlank());assertFalse(source.gradeEn().isBlank());assertFalse(source.sourceUrls().isEmpty());
        }
        var disputed=catalog.sources().get(48);assertEquals(49,disputed.number());assertTrue(disputed.disputed());
        assertEquals("Disputed authenticity",disputed.grade(false));assertEquals("مختلف في صحته",disputed.grade(true));
        assertTrue(disputed.noteEn().contains("al-Haythami"));assertTrue(disputed.noteEn().contains("al-Albani"));
        assertEquals(2,disputed.sourceUrls().size());
        assertEquals("اللهم إنك عفو تحب العفو فاعف عني.",catalog.sources().get(42).text());
        assertEquals("Sunan Abi Dawud 1522",catalog.sources().get(25).referenceEn());
        assertEquals("Al-Bukhari, Al-Adab Al-Mufrad 699",catalog.sources().get(29).referenceEn());
    }
    @Test void editedOrPersonalTextCannotKeepTheHadithSourceLabel() {
        var catalog=new SunnahDuas();
        for(var source:catalog.sources()) {
            var entry=source.entry();assertEquals(source,catalog.source(entry).orElseThrow());
            assertTrue(catalog.source(new DuaLibrary.Entry(entry.id(),entry.text()+" edited",entry.reference(),0,0)).isEmpty());
            assertTrue(catalog.source(new DuaLibrary.Entry(entry.id(),entry.text(),"personal reference",0,0)).isEmpty());
            assertTrue(catalog.source(new DuaLibrary.Entry("personal",entry.text(),entry.reference(),0,0)).isEmpty());
        }
    }
}
