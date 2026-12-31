package org.quranreader.data;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Morning, evening and daily adhkar: sourced texts, the user's time windows, and what was shown or read today. */
public final class Adhkar {
    public static final String KEY="dua.adhkar";
    /** DAY has no window of its own: it shares the rest of the day with the personal duas and renews each morning. */
    public enum Period {MORNING,EVENING,DAY}
    private static final List<Period> TIMED=List.of(Period.MORNING,Period.EVENING);
    public record Dhikr(String id,Period period,String text,boolean quran,int count,String referenceAr,String referenceEn,
            String gradeAr,String gradeEn,String sourceUrl,String noteAr,String noteEn) {
        public String reference(boolean arabic){return arabic?referenceAr:referenceEn;}
        public String grade(boolean arabic){return arabic?gradeAr:gradeEn;}
        public String note(boolean arabic){return arabic?noteAr:noteEn;}
    }
    /** Times are minutes after local midnight; the evening may end after midnight. */
    public record Settings(boolean timed,int morningStart,int morningEnd,int eveningStart,int eveningEnd) {
        public int start(Period period){return period==Period.EVENING?eveningStart:morningStart;}
        public int end(Period period){return period==Period.MORNING?morningEnd:eveningEnd;}
        int length(Period period){return Math.floorMod(end(period)-start(period),DAY);}
        public boolean valid() {
            for(int time:new int[]{morningStart,morningEnd,eveningStart,eveningEnd})if(time<0||time>=DAY)return false;
            int gap=Math.floorMod(eveningStart-morningStart,DAY),morning=length(Period.MORNING),evening=length(Period.EVENING);
            return morning>=30&&evening>=30&&gap>=morning&&gap+evening<=DAY;
        }
    }
    // Dawn and mid-afternoon are the usual starts and scholars differ on the ends; the user adjusts them to local prayer times.
    public static final Settings DEFAULTS=new Settings(true,5*60,11*60,15*60+30,21*60);
    private static final int DAY=24*60;
    private record Item(String text,int surah,int firstAyah,int lastAyah,int count,String referenceAr,String referenceEn,
            String gradeAr,String gradeEn,String sourceUrl,String noteAr,String noteEn) {}
    private record Catalog(int schema,String reviewedOn,List<Item> morning,List<Item> evening,List<Item> day) {}
    /** Progress entries are "session date/dhikr id", so a new day starts afresh without a reset step. */
    private record Saved(int schema,Settings settings,Boolean withoutDaily,Set<String> shown,Set<String> read,Map<String,Integer> counts) {}
    private static final Gson JSON=new Gson();
    private final java.util.function.Consumer<String> persist;
    private final Clock clock;
    private final Map<Period,List<Dhikr>> entries=new EnumMap<>(Period.class);
    private final Map<String,Integer> counts=new HashMap<>();
    private Settings settings=DEFAULTS;
    private boolean daily=true;
    private Set<String> shown=Set.of(),read=Set.of();

    public Adhkar(Store store,QuranText quran){this(store,quran,Clock.systemDefaultZone());}
    public Adhkar(Store store,QuranText quran,java.util.function.Consumer<String> persist){this(store,quran,Clock.systemDefaultZone(),persist);}
    public Adhkar(Store store,QuranText quran,Clock clock) {
        this(store,quran,clock,snapshot->store.setPreference(KEY,snapshot));
    }
    private Adhkar(Store store,QuranText quran,Clock clock,java.util.function.Consumer<String> persist) {
        this.persist=persist;this.clock=clock;
        try(var stream=Adhkar.class.getResourceAsStream("/data/adhkar.json")) {
            if(stream==null)throw new IOException("Missing adhkar");
            var catalog=JSON.fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Catalog.class);
            entries.put(Period.MORNING,load(Period.MORNING,catalog.morning(),quran));
            entries.put(Period.EVENING,load(Period.EVENING,catalog.evening(),quran));
            entries.put(Period.DAY,load(Period.DAY,catalog.day(),quran));
        } catch(IOException|RuntimeException e){throw new IllegalStateException("Bundled adhkar could not be read",e);}
        try {
            var saved=JSON.fromJson(store.getPreference(KEY,null),Saved.class);
            if(saved!=null&&saved.schema()==1&&saved.settings()!=null&&saved.settings().valid()) {
                settings=saved.settings();daily=!Boolean.TRUE.equals(saved.withoutDaily());
                if(saved.shown()!=null)shown=Set.copyOf(saved.shown());
                if(saved.read()!=null)read=Set.copyOf(saved.read());
                if(saved.counts()!=null)saved.counts().forEach((key,count)->{
                    if(key!=null&&count!=null&&count>0)counts.put(key,count);
                });
            }
        } catch(RuntimeException e){e.printStackTrace();} // Only times and today's progress: the defaults are safe.
    }
    private static List<Dhikr> load(Period period,List<Item> items,QuranText quran) {
        var result=new ArrayList<Dhikr>();
        for(var item:items) {
            String text=item.text();
            if(item.surah()>0) {
                // Quran passages always come from the verified bundled text.
                var verses=quran.surah(item.surah()).verses().subList(item.firstAyah()-1,item.lastAyah());
                text=String.join(" ۝ ",verses.stream().map(v->v.text()).toList());
            }
            if(text.isBlank()||item.count()<1||item.referenceAr().isBlank()||item.referenceEn().isBlank()||item.gradeAr().isBlank()
                    ||item.gradeEn().isBlank()||!item.sourceUrl().startsWith("https://"))throw new IllegalArgumentException("Invalid dhikr");
            result.add(new Dhikr(period.name().toLowerCase(Locale.ROOT)+"-"+(result.size()+1),period,text,item.surah()>0,item.count(),
                    item.referenceAr(),item.referenceEn(),item.gradeAr(),item.gradeEn(),item.sourceUrl(),item.noteAr(),item.noteEn()));
        }
        return List.copyOf(result);
    }
    public List<Dhikr> entries(Period period){return entries.get(period);}
    public Settings settings(){return settings;}
    public void settings(Settings value) {
        if(!value.valid())throw new IllegalArgumentException("Invalid adhkar times");
        // Starting later than now would lead back to yesterday's session; what was counted today moves along.
        var old=new HashMap<String,Dhikr>();entries.values().forEach(list->list.forEach(d->old.put(key(d),d)));
        var before=this.settings;var nextShown=new TreeSet<>(shown);var nextRead=new TreeSet<>(read);var next=new HashMap<>(counts);
        this.settings=value;
        try {
            old.forEach((from,dhikr)->{
                String to=key(dhikr);if(to.compareTo(from)>=0)return;
                if(shown.contains(from))nextShown.add(to);else nextShown.remove(to);
                if(read.contains(from))nextRead.add(to);else nextRead.remove(to);
                if(counts.containsKey(from))next.put(to,counts.get(from));else next.remove(to);
            });
        } finally {this.settings=before;}
        save(value,nextShown,nextRead,next);
    }
    /** Whether daily dhikr take turns with the personal duas. */
    public boolean daily(){return daily;}
    public void daily(boolean value) {
        boolean old=daily;daily=value;
        try {save(settings,shown,read);} catch(RuntimeException e){daily=old;throw e;}
    }
    private LocalDateTime now(){return LocalDateTime.now(clock);}
    /** The latest time this period began; its date identifies the session, also after midnight. */
    private LocalDateTime began(Period period) {
        var now=now();var start=now.toLocalDate().atTime(LocalTime.MIN).plusMinutes(settings.start(period));
        return start.isAfter(now)?start.minusDays(1):start;
    }
    private long secondsLeft(Period period) {
        return java.time.Duration.between(now(),began(period).plusMinutes(settings.length(period))).toSeconds();
    }
    /** The period whose adhkar belong to this moment, if timed adhkar are on. */
    public Optional<Period> current() {
        if(!settings.timed())return Optional.empty();
        return TIMED.stream().filter(p->secondsLeft(p)>0).findFirst();
    }
    /** The period to show first when the user opens the adhkar at any time. */
    public Period nearest(){return current().orElse(now().getHour()>=3&&now().getHour()<14?Period.MORNING:Period.EVENING);}
    private List<Dhikr> remaining(Period period) {
        return entries(period).stream().filter(d->!shown.contains(key(d))&&!read.contains(key(d))).toList();
    }
    /** The next dhikr of the current period; each is shown once and reminders skip those already read. */
    public Optional<Dhikr> next() {
        return show(current().flatMap(p->remaining(p).stream().findFirst()));
    }
    /** The next daily dhikr not yet shown or read today. */
    public Optional<Dhikr> nextDaily(){return daily?show(remaining(Period.DAY).stream().findFirst()):Optional.empty();}
    private Optional<Dhikr> show(Optional<Dhikr> next) {
        next.ifPresent(d->save(settings,plus(shown,d),read));
        return next;
    }
    /** Seconds until the next dhikr: the usual interval, shortened so that all of them fit in the time left. */
    public OptionalLong delay(long interval) {
        var period=current();if(period.isEmpty())return OptionalLong.empty();
        int count=remaining(period.get()).size();
        return count==0?OptionalLong.empty():OptionalLong.of(Math.max(60,Math.min(interval,secondsLeft(period.get())/(count+1))));
    }
    public OptionalLong untilNextPeriod() {
        if(!settings.timed())return OptionalLong.empty();
        return TIMED.stream().mapToLong(p->java.time.Duration.between(now(),began(p).plusDays(1)).toSeconds()+1).min();
    }
    /** Identifies the current day of every period; counts start afresh when it changes. */
    public List<LocalDate> sessions(){return Arrays.stream(Period.values()).map(p->began(p).toLocalDate()).toList();}
    private String key(Dhikr dhikr){return began(dhikr.period()).toLocalDate()+"/"+dhikr.id();}
    public boolean isRead(Dhikr dhikr){return read.contains(key(dhikr));}
    public int count(Dhikr dhikr){return isRead(dhikr)?dhikr.count():counts.getOrDefault(key(dhikr),0);}
    public long readCount(Period period){return entries(period).stream().filter(this::isRead).count();}
    /** Counts one recitation; reaching the full number marks the dhikr as read for this session. */
    public void recite(Dhikr dhikr) {
        if(isRead(dhikr))return;
        int count=count(dhikr)+1;
        var next=new HashMap<>(counts);next.put(key(dhikr),count);
        save(settings,shown,count>=dhikr.count()?plus(read,dhikr):read,next);
    }
    public void restart(Period period) {
        var keys=entries(period).stream().map(this::key).toList();
        var next=new HashMap<>(counts);keys.forEach(next::remove);
        save(settings,without(shown,keys),without(read,keys),next);
    }
    private Set<String> plus(Set<String> values,Dhikr dhikr) {
        // Older days are no longer needed; an evening session may still belong to yesterday.
        String oldest=now().toLocalDate().minusDays(1).toString();
        var result=new TreeSet<>(values);result.removeIf(v->v.compareTo(oldest)<0);result.add(key(dhikr));return result;
    }
    private static Set<String> without(Set<String> values,List<String> removed) {
        var result=new TreeSet<>(values);removed.forEach(result::remove);return result;
    }
    private void save(Settings settings,Set<String> shown,Set<String> read) {
        save(settings,shown,read,counts);
    }
    private void save(Settings settings,Set<String> shown,Set<String> read,Map<String,Integer> progress) {
        var next=new HashMap<>(progress);
        String oldest=now().toLocalDate().minusDays(1).toString();
        next.keySet().removeIf(key->key.compareTo(oldest)<0);
        persist.accept(JSON.toJson(new Saved(1,settings,!daily,shown,read,next)));
        counts.clear();counts.putAll(next);
        this.settings=settings;this.shown=Set.copyOf(shown);this.read=Set.copyOf(read);
    }
}
