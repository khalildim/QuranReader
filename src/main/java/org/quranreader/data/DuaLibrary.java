package org.quranreader.data;

import com.google.gson.Gson;
import java.util.*;

/** User-owned data: append newly bundled verses once, never replace edits or restore deletions. */
public final class DuaLibrary {
    public static final String KEY="dua.library";
    public static final int MAX_TEXT=1500,MAX_REFERENCE=200,MAX_ENTRIES=200;
    public record Entry(String id,String text,String reference,int surah,int ayah) {}
    public record State(int schema,boolean enabled,int intervalMinutes,int displaySeconds,List<Entry> entries,String lastId,int catalogSize,int sunnahCatalogSize,int revision) {}
    private static final Gson JSON=new Gson();
    // Append-only catalog: saved catalogSize distinguishes new verses from user deletions.
    // Complete verses from the verified bundled Quran; never manually transcribe the text.
    private static final int[][] QURAN_DUAS={
        {3,8},{14,40},{14,41},{3,9},{3,53},{3,192},{3,193},{3,194},
        {10,86},{14,38},{17,80},{18,10},{20,25},{20,26},{21,89},
        {23,29},{23,97},{23,98},{23,109},{23,118},{25,74},
        {26,83},{26,84},{26,85},{28,24},{37,100},{40,8},{40,9},{59,10},{60,5}
    };
    // Already complete in the morning and evening adhkar, so they are not offered for the rest of the day.
    private static final Set<Integer> TIMED_HADITH=Set.of(18,34);
    private static final int REVISION=1;
    private final Store store;
    private final QuranText quran;
    private final SunnahDuas sunnah=new SunnahDuas();
    private State state;

    public DuaLibrary(Store store,QuranText quran) {
        this.store=store;this.quran=quran;
        String saved=store.getPreference(KEY,null);
        if(saved==null) {
            var entries=new ArrayList<>(quranDuas(0));entries.addAll(sunnahEntries(0));
            commit(new State(1,false,30,15,entries,"",QURAN_DUAS.length,sunnah.sources().size(),REVISION));
        } else {
            // Invalid/newer data is preserved for recovery; silently resetting would lose edits.
            try {state=validate(JSON.fromJson(saved,State.class));}
            catch(RuntimeException e){throw new IllegalStateException("Dua data could not be read; original saved data has been preserved.",e);}
            updateCatalog();tidy();
        }
    }
    public State state(){return state;}
    public SunnahDuas sunnah(){return sunnah;}
    private List<Entry> sunnahEntries(int from) {
        return sunnah.sources().stream().skip(from).filter(s->!TIMED_HADITH.contains(s.number())).map(SunnahDuas.Source::entry).toList();
    }
    private void updateCatalog() {
        if(state.catalogSize()==QURAN_DUAS.length&&state.sunnahCatalogSize()==sunnah.sources().size())return;
        // The original release had three starters and no catalogSize field (Gson reads 0).
        int previous=state.catalogSize()==0?3:state.catalogSize();
        var entries=new ArrayList<>(state.entries());
        // An intentionally emptied library stays empty, including across updates.
        if(!entries.isEmpty()) {
            appendMissing(entries,quranDuas(previous));
            appendMissing(entries,sunnahEntries(state.sunnahCatalogSize()));
        }
        commit(new State(1,state.enabled(),state.intervalMinutes(),state.displaySeconds(),entries,state.lastId(),QURAN_DUAS.length,sunnah.sources().size(),state.revision()));
    }
    /** Once per list: join the split dua of 20:25-26 and drop duas now in the timed adhkar. Edited entries are kept. */
    private void tidy() {
        if(state.revision()>=REVISION)return;
        var old=state.entries();var first=verse(20,25,25);var second=verse(20,26,26);
        boolean join=old.contains(first)&&old.contains(second);
        var entries=new ArrayList<Entry>();
        for(var entry:old) {
            if(join&&entry.equals(second))continue;
            if(sunnah.source(entry).filter(s->TIMED_HADITH.contains(s.number())).isPresent())continue;
            entries.add(join&&entry.equals(first)?verse(20,25,26):entry);
        }
        // Continue after the nearest earlier dua when the last one shown was removed.
        String last=state.lastId();
        if(!last.isEmpty()) {
            var ids=new HashSet<String>();entries.forEach(e->ids.add(e.id()));
            for(int i=index(last),n=0;n<old.size()&&!ids.contains(last);n++)last=old.get(Math.floorMod(--i,old.size())).id();
            if(!ids.contains(last))last="";
        }
        commit(new State(1,state.enabled(),state.intervalMinutes(),state.displaySeconds(),entries,last,state.catalogSize(),state.sunnahCatalogSize(),REVISION));
    }
    private String verses(int surah,int first,int last) {
        return String.join(" ۝ ",quran.surah(surah).verses().subList(first-1,last).stream().map(v->v.text()).toList());
    }
    private Entry verse(int surah,int first,int last){return new Entry("quran-"+surah+"-"+first,verses(surah,first,last),"",surah,first);}
    private List<Entry> quranDuas(int from) {
        var result=new ArrayList<Entry>();
        for(int i=from;i<QURAN_DUAS.length;i++) {
            int surah=QURAN_DUAS[i][0],ayah=QURAN_DUAS[i][1];
            // One supplication over two verses; its catalog position stays so that saved sizes remain valid.
            if(surah==20&&ayah==26)continue;
            result.add(verse(surah,ayah,surah==20&&ayah==25?26:ayah));
        }
        return result;
    }
    /** Explicit user action only: append missing verses, keeping edits, order and rotation. */
    public int addQuranDuas() {
        return addMissing(quranDuas(0));
    }
    public int addSunnahDuas(){return addMissing(sunnahEntries(0));}
    private int addMissing(List<Entry> candidates) {
        var entries=new ArrayList<>(state.entries());
        appendMissing(entries,candidates);
        int added=entries.size()-state.entries().size();
        if(added>0)replace(entries,state.lastId());
        return added;
    }
    private void appendMissing(List<Entry> entries,List<Entry> candidates) {
        var ids=new HashSet<String>();var texts=new HashSet<String>();
        for(var entry:entries){ids.add(entry.id());texts.add(entry.text());}
        for(var entry:candidates) {
            if(entries.size()>=MAX_ENTRIES)break;
            // Edited starter entries keep their original ID; do not replace or duplicate them.
            if(ids.add(entry.id())&&texts.add(entry.text()))entries.add(entry);
        }
    }
    public boolean isQuran(Entry entry){return lastAyah(entry)>0;}
    /** The final verse of an unmodified passage of one or two verses, or 0 when it is not one. */
    public int lastAyah(Entry entry) {
        if(entry.surah()<1)return 0;
        int size=quran.surah(entry.surah()).verses().size();
        for(int last=entry.ayah();last<=Math.min(size,entry.ayah()+1);last++)
            if(entry.text().equals(verses(entry.surah(),entry.ayah(),last)))return last;
        return 0;
    }
    public void settings(boolean enabled,int intervalMinutes,int displaySeconds) {
        commit(new State(1,enabled,intervalMinutes,displaySeconds,state.entries(),state.lastId(),state.catalogSize(),state.sunnahCatalogSize(),state.revision()));
    }
    public Entry add(String text,String reference) {
        var entry=new Entry(UUID.randomUUID().toString(),text,reference,0,0);
        var entries=new ArrayList<>(state.entries());entries.add(entry);replace(entries,state.lastId());return entry;
    }
    public Entry edit(String id,String text,String reference) {
        var entries=new ArrayList<>(state.entries());int index=index(id);
        var old=entries.get(index);
        var entry=old.text().equals(text)&&old.reference().equals(reference)?old:new Entry(id,text,reference,0,0);
        entries.set(index,entry);replace(entries,state.lastId());return entry;
    }
    public void remove(String id) {
        int index=index(id);var entries=new ArrayList<>(state.entries());entries.remove(index);
        String last=state.lastId();
        if(last.equals(id))last=entries.isEmpty()?"":entries.get(Math.floorMod(index-1,entries.size())).id();
        replace(entries,last);
    }
    public void move(String id,int direction) {
        if(direction!=-1&&direction!=1)throw new IllegalArgumentException("Invalid move");
        int from=index(id),to=from+direction;
        if(to<0||to>=state.entries().size())return;
        var entries=new ArrayList<>(state.entries());Collections.swap(entries,from,to);replace(entries,state.lastId());
    }
    public Optional<Entry> next() {
        if(state.entries().isEmpty())return Optional.empty();
        int previous=-1;
        for(int i=0;i<state.entries().size();i++)if(state.entries().get(i).id().equals(state.lastId()))previous=i;
        var entry=state.entries().get((previous+1)%state.entries().size());
        replace(state.entries(),entry.id());return Optional.of(entry);
    }
    private int index(String id) {
        for(int i=0;i<state.entries().size();i++)if(state.entries().get(i).id().equals(id))return i;
        throw new IllegalArgumentException("Dua entry not found");
    }
    private void replace(List<Entry> entries,String lastId) {
        commit(new State(1,state.enabled(),state.intervalMinutes(),state.displaySeconds(),entries,lastId,state.catalogSize(),state.sunnahCatalogSize(),state.revision()));
    }
    private void commit(State candidate) {
        var checked=validate(candidate);store.setPreference(KEY,JSON.toJson(checked));state=checked;
    }
    private State validate(State value) {
        if(value==null||value.schema()!=1||value.intervalMinutes()<1||value.intervalMinutes()>1440
                ||value.displaySeconds()<3||value.displaySeconds()>120||value.entries()==null
                ||value.entries().size()>MAX_ENTRIES||value.lastId()==null
                ||value.catalogSize()<0||value.catalogSize()>QURAN_DUAS.length
                ||value.revision()<0||value.sunnahCatalogSize()<0||value.sunnahCatalogSize()>sunnah.sources().size()
                ||(value.catalogSize()>0&&value.catalogSize()<3))
            throw new IllegalArgumentException("Invalid dua settings");
        var ids=new HashSet<String>();
        for(var e:value.entries()) {
            if(e==null||e.id()==null||e.id().isBlank()||e.id().length()>100||!ids.add(e.id())
                    ||e.text()==null||e.text().isBlank()||e.text().length()>MAX_TEXT
                    ||e.reference()==null||e.reference().length()>MAX_REFERENCE)
                throw new IllegalArgumentException("Invalid dua entry");
            if(e.surah()!=0||e.ayah()!=0) {
                if(e.surah()<1||e.surah()>114||e.ayah()<1||e.ayah()>quran.surah(e.surah()).verses().size())
                    throw new IllegalArgumentException("Invalid dua source reference");
            }
        }
        if(!value.lastId().isEmpty()&&!ids.contains(value.lastId()))throw new IllegalArgumentException("Invalid dua sequence position");
        return new State(1,value.enabled(),value.intervalMinutes(),value.displaySeconds(),List.copyOf(value.entries()),value.lastId(),value.catalogSize(),value.sunnahCatalogSize(),value.revision());
    }
}
