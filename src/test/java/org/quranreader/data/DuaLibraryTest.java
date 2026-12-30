package org.quranreader.data;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DuaLibraryTest {
    @TempDir Path temp;
    private void saveLegacyState(Store store,DuaLibrary library) {
        var json=new com.google.gson.Gson().toJsonTree(library.state()).getAsJsonObject();
        json.remove("catalogSize");json.remove("sunnahCatalogSize");json.remove("revision");store.setPreference(DuaLibrary.KEY,json.toString());
    }
    @Test void upgradesOriginalThreeVerseCatalogOnceWithoutOverwritingPersonalChanges() throws Exception {
        try(var store=new Store(temp.resolve("upgrade.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            for(var entry:List.copyOf(library.state().entries()).subList(3,77))library.remove(entry.id());
            var removed=library.state().entries().get(1);library.remove(removed.id());
            library.edit(library.state().entries().getFirst().id(),"دعاء عدّلته بنفسي","ملاحظتي");
            var personal=library.add("دعاء شخصي محفوظ","");library.move(personal.id(),-1);
            library.settings(true,17,23);library.next();var before=library.state();saveLegacyState(store,library);
            var upgraded=new DuaLibrary(store,new QuranText());var after=upgraded.state();
            assertEquals(before.entries().size()+74,after.entries().size());
            assertEquals(before.entries(),after.entries().subList(0,before.entries().size()));
            assertEquals(before.lastId(),after.lastId());assertTrue(after.enabled());
            assertEquals(17,after.intervalMinutes());assertEquals(23,after.displaySeconds());
            assertFalse(after.entries().stream().anyMatch(e->e.id().equals(removed.id())));
            assertEquals(30,after.catalogSize());assertEquals(50,after.sunnahCatalogSize());
            upgraded.remove(after.entries().getLast().id());var saved=upgraded.state();
            assertEquals(saved,new DuaLibrary(store,new QuranText()).state());
        }
    }
    @Test void legacyEmptyListRemainsEmptyAfterCatalogUpgrade() throws Exception {
        try(var store=new Store(temp.resolve("empty-upgrade.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());
            saveLegacyState(store,library);var upgraded=new DuaLibrary(store,new QuranText());
            assertTrue(upgraded.state().entries().isEmpty());assertEquals(30,upgraded.state().catalogSize());
            assertEquals(upgraded.state(),new DuaLibrary(store,new QuranText()).state());
        }
    }
    @Test void catalogUpgradeSkipsCopiedVersesAndRespectsCapacity() throws Exception {
        try(var store=new Store(temp.resolve("capacity-upgrade.db"))) {
            var library=new DuaLibrary(store,new QuranText());var catalog=library.state().entries();
            for(var entry:List.copyOf(catalog).subList(3,77))library.remove(entry.id());
            library.add(catalog.get(3).text(),"My copy");
            while(library.state().entries().size()<199)library.add("Personal "+library.state().entries().size(),"");
            var before=library.state().entries();saveLegacyState(store,library);
            var upgraded=new DuaLibrary(store,new QuranText());
            assertEquals(200,upgraded.state().entries().size());
            assertEquals(before,upgraded.state().entries().subList(0,199));
            assertEquals(catalog.get(4),upgraded.state().entries().getLast());
        }
    }
    @Test void initializesFromVerifiedQuranWithoutChangingExistingUserData() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            store.setPreference("language","en");store.reading(2,255,false);store.toggleBookmark(18,1);
            var quran=new QuranText();var library=new DuaLibrary(store,quran);
            assertFalse(library.state().enabled());assertEquals(77,library.state().entries().size());
            for(var entry:library.state().entries().subList(0,29)) {
                assertTrue(library.isQuran(entry));
                assertTrue(entry.text().startsWith(quran.surah(entry.surah()).verses().get(entry.ayah()-1).text()));
            }
            assertEquals(48,library.state().entries().stream().filter(e->library.sunnah().source(e).isPresent()).count());
            assertEquals("en",store.getPreference("language",""));assertEquals(255,store.readings().getFirst().ayah());assertEquals(18,store.bookmarks().getFirst().surah());
        }
    }
    @Test void reopeningAnExistingDatabasePreservesEditsSettingsOrderAndRotation() throws Exception {
        Path file=temp.resolve("library.db");DuaLibrary.State saved;
        try(var store=new Store(file)) {
            var library=new DuaLibrary(store,new QuranText());var first=library.state().entries().getFirst();
            library.edit(first.id(),"دعاء شخصي محفوظ","ملاحظتي");
            var added=library.add("A personal reminder","My note");library.move(added.id(),-1);
            library.remove(library.state().entries().get(1).id());library.settings(true,17,23);
            assertEquals(first.id(),library.next().orElseThrow().id());saved=library.state();
        }
        // The same constructor runs when a newer installation opens the old local database.
        try(var store=new Store(file)) {
            var library=new DuaLibrary(store,new QuranText());assertEquals(saved,library.state());
            assertFalse(library.isQuran(library.state().entries().getFirst()));
            assertEquals(saved.entries().get(1).id(),library.next().orElseThrow().id());
        }
    }
    @Test void deliberatelyEmptyListIsNeverReseededOnRestart() throws Exception {
        Path file=temp.resolve("library.db");
        try(var store=new Store(file)) {
            var library=new DuaLibrary(store,new QuranText());library.next();
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());
            library.settings(true,1,3);assertTrue(library.next().isEmpty());
        }
        try(var store=new Store(file)) {assertTrue(new DuaLibrary(store,new QuranText()).state().entries().isEmpty());}
    }
    @Test void sequenceCyclesAndRemovingCurrentEntryKeepsItsSuccessorNext() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());var original=library.state().entries();
            for(int i=0;i<original.size()*2;i++)assertEquals(original.get(i%original.size()).id(),library.next().orElseThrow().id());
            library.next();var current=library.next().orElseThrow();library.remove(current.id());
            assertEquals(original.get(2).id(),library.next().orElseThrow().id());
            var unchanged=library.state().entries().getFirst();assertTrue(library.isQuran(library.edit(unchanged.id(),unchanged.text(),unchanged.reference())));
            assertFalse(library.isQuran(library.edit(unchanged.id(),unchanged.text()+" ","")));
        }
    }
    @Test void invalidOrFutureSavedDataIsPreservedInsteadOfReset() throws Exception {
        for(String invalid:List.of("not json","{\"schema\":2}","{\"schema\":1,\"entries\":null}")) {
            try(var store=new Store(temp.resolve("invalid.db"))) {
                store.setPreference(DuaLibrary.KEY,invalid);
                assertThrows(IllegalStateException.class,()->new DuaLibrary(store,new QuranText()));
                assertEquals(invalid,store.getPreference(DuaLibrary.KEY,""));
            }
        }
    }
    @Test void addingQuranDuasPreservesEditsOrderSettingsAndRotationWithoutDuplicates() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            for(var entry:List.copyOf(library.state().entries()).subList(3,29))library.remove(entry.id());
            var edited=library.edit(library.state().entries().getFirst().id(),"دعاء عدّلته بنفسي","ملاحظتي");
            var personal=library.add("دعاء شخصي إضافي","");library.move(personal.id(),-1);
            library.settings(true,17,23);library.next();var before=library.state();
            assertEquals(26,library.addQuranDuas());var after=library.state();
            assertEquals(before.entries(),after.entries().subList(0,before.entries().size()));
            assertEquals(before.lastId(),after.lastId());assertEquals(17,after.intervalMinutes());assertEquals(23,after.displaySeconds());assertTrue(after.enabled());
            assertEquals(edited,after.entries().getFirst());assertFalse(library.isQuran(after.entries().getFirst()));
            assertEquals(0,library.addQuranDuas());assertEquals(after,library.state());
            assertEquals(after,new DuaLibrary(store,new QuranText()).state());
        }
    }
    @Test void explicitImportCanRefillAnEmptyListAndSkipsExistingCopiedText() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());String copied=library.state().entries().getFirst().text();
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());
            assertTrue(new DuaLibrary(store,new QuranText()).state().entries().isEmpty());
            library.add(copied,"My saved copy");assertEquals(28,library.addQuranDuas());assertEquals(29,library.state().entries().size());
            assertEquals(1,library.state().entries().stream().filter(e->e.text().equals(copied)).count());assertEquals(0,library.addQuranDuas());
        }
    }
    @Test void QuranImportRespectsTheListCapacityWithoutRemovingPersonalEntries() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());
            for(int i=0;i<199;i++)library.add("Personal dua "+i,"");
            var original=library.state().entries();assertEquals(1,library.addQuranDuas());assertEquals(200,library.state().entries().size());
            assertEquals(original,library.state().entries().subList(0,199));assertEquals(0,library.addQuranDuas());
        }
    }
    @Test void invalidChangesAndFailedWritesDoNotReplaceSavedState() throws Exception {
        var store=new Store(temp.resolve("library.db"));
        try {
            var library=new DuaLibrary(store,new QuranText());var state=library.state();String raw=store.getPreference(DuaLibrary.KEY,"");
            assertThrows(IllegalArgumentException.class,()->library.settings(true,0,15));
            assertThrows(IllegalArgumentException.class,()->library.settings(true,30,121));
            assertThrows(IllegalArgumentException.class,()->library.add(" ",""));
            assertThrows(IllegalArgumentException.class,()->library.add("x".repeat(1501),""));
            assertEquals(raw,store.getPreference(DuaLibrary.KEY,""));assertEquals(state,library.state());
            store.close();assertThrows(IllegalStateException.class,()->library.add("New entry",""));assertEquals(state,library.state());
        } finally {store.close();}
    }
    @Test void existingQuranLibraryReceivesHadithDuasOnlyOnce() throws Exception {
        try(var store=new Store(temp.resolve("hadith-upgrade.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            for(var entry:List.copyOf(library.state().entries()).subList(29,77))library.remove(entry.id());
            library.edit(library.state().entries().getFirst().id(),"دعائي المحفوظ","ملاحظتي");
            var personal=library.add("دعاء شخصي","");library.move(personal.id(),-1);library.settings(true,17,23);library.next();
            var before=library.state();var json=new com.google.gson.Gson().toJsonTree(before).getAsJsonObject();
            json.remove("sunnahCatalogSize");store.setPreference(DuaLibrary.KEY,json.toString());
            var upgraded=new DuaLibrary(store,new QuranText());var after=upgraded.state();
            assertEquals(before.entries().size()+48,after.entries().size());
            assertEquals(before.entries(),after.entries().subList(0,before.entries().size()));
            assertEquals(before.lastId(),after.lastId());assertTrue(after.enabled());assertEquals(17,after.intervalMinutes());assertEquals(23,after.displaySeconds());
            var hadith=after.entries().getLast();upgraded.edit(hadith.id(),"تعديلي الشخصي","");
            upgraded.remove(after.entries().get(before.entries().size()).id());var saved=upgraded.state();
            assertEquals(saved,new DuaLibrary(store,new QuranText()).state());
            assertEquals(1,upgraded.addSunnahDuas());assertEquals(0,upgraded.addSunnahDuas());
            assertTrue(upgraded.state().entries().stream().anyMatch(e->e.id().equals(hadith.id())&&e.text().equals("تعديلي الشخصي")));
        }
    }
    @Test void updateJoinsTheSplitVerseAndDropsTimedDuasButKeepsEditedOnes() throws Exception {
        var quran=new QuranText();var verses=quran.surah(20).verses();
        for(boolean edited:new boolean[]{false,true})try(var store=new Store(temp.resolve("tidy"+edited+".db"))) {
            var library=new DuaLibrary(store,quran);var joined=library.state().entries().get(12);
            assertEquals(verses.get(24).text()+" ۝ "+verses.get(25).text(),joined.text());assertEquals(26,library.lastAyah(joined));
            var sources=library.sunnah().sources();var gson=new com.google.gson.Gson();
            var entries=new ArrayList<>(library.state().entries());
            entries.set(12,new DuaLibrary.Entry("quran-20-25",verses.get(24).text(),"",20,25));
            entries.add(13,new DuaLibrary.Entry("quran-20-26",verses.get(25).text(),"",20,26));
            for(int number:new int[]{18,34}) {
                var entry=sources.get(number-1).entry();
                entries.add(edited?new DuaLibrary.Entry(entry.id(),entry.text()+" آمين","",0,0):entry);
            }
            if(edited)entries.set(13,new DuaLibrary.Entry("quran-20-26","دعائي","",0,0));
            var json=gson.toJsonTree(library.state()).getAsJsonObject();json.remove("revision");
            json.add("entries",gson.toJsonTree(entries));json.addProperty("lastId","quran-20-26");store.setPreference(DuaLibrary.KEY,json.toString());
            var updated=new DuaLibrary(store,quran);
            if(edited)assertEquals(entries,updated.state().entries());
            else {
                assertEquals(library.state().entries(),updated.state().entries());
                assertEquals("quran-20-25",updated.state().lastId());assertEquals("quran-21-89",updated.next().orElseThrow().id());
            }
            var saved=updated.state();assertEquals(saved,new DuaLibrary(store,quran).state());
        }
    }
    @Test void hadithImportRespectsCapacityAndSkipsCopiedText() throws Exception {
        try(var store=new Store(temp.resolve("hadith-import.db"))) {
            var library=new DuaLibrary(store,new QuranText());var source=library.sunnah().sources().getFirst();
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());
            library.add(source.text(),"My copy");
            while(library.state().entries().size()<199)library.add("Personal "+library.state().entries().size(),"");
            var before=library.state().entries();assertEquals(1,library.addSunnahDuas());
            assertEquals(200,library.state().entries().size());assertEquals(before,library.state().entries().subList(0,199));
            assertEquals(library.sunnah().sources().get(1).entry(),library.state().entries().getLast());
        }
    }
}
