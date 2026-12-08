package org.quranreader.net;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.quranreader.data.Store;
import org.quranreader.model.*;

public final class Mp3QuranClient {
    public static final Gson JSON = new Gson();
    private final HttpClient http;
    private final URI base;
    private final Store store;
    public Mp3QuranClient(Store store) { this(store, URI.create("https://api.mp3quran.net")); }
    public Mp3QuranClient(Store store, URI base) {
        this.store=store; this.base=base;
        http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
    }
    public List<Recitation> catalogue(boolean refresh) throws IOException,InterruptedException {
        var ar=list("/v4/recitations?riwayah=hafs_an_asim&locale=ar&all=true",refresh);
        var en=list("/v4/recitations?riwayah=hafs_an_asim&locale=en&all=true",refresh);
        Map<String,String> english=new HashMap<>();
        for(var element:en) {
            var item=element.getAsJsonObject();
            english.put(string(item,"code",""),string(item.getAsJsonObject("reciter"),"name",""));
        }
        var result=new ArrayList<Recitation>();
        for(var element:ar) {
            var item=element.getAsJsonObject();
            String code=string(item,"code","");
            // This release deliberately pairs Hafs audio with the bundled Hafs text.
            boolean hafs=false;
            for(var riwayah:item.getAsJsonArray("riwayahs"))
                if("hafs_an_asim".equals(string(riwayah.getAsJsonObject(),"code",""))) hafs=true;
            if(!hafs) continue;
            var surahs=new ArrayList<Integer>();
            for(var n:item.getAsJsonObject("coverage").getAsJsonArray("surahs")) surahs.add(n.getAsInt());
            result.add(new Recitation(code,string(item.getAsJsonObject("reciter"),"name",code),
                    english.getOrDefault(code,code),string(item,"style","murattal"),
                    surahs, item.has("has_ayah_timings")&&item.get("has_ayah_timings").getAsBoolean()));
        }
        if(result.isEmpty()) throw new IOException("The audio catalogue was empty.");
        return List.copyOf(result);
    }
    private JsonArray list(String path,boolean refresh) throws IOException,InterruptedException {
        JsonArray result=new JsonArray();
        Set<String> visited=new HashSet<>();
        while(path!=null) {
            if(!visited.add(path)||visited.size()>100) throw new IOException("Invalid catalogue pagination.");
            var response=get(path,refresh?0:300_000);
            result.addAll(response.getAsJsonArray("data"));
            path=response.has("links")?string(response.getAsJsonObject("links"),"next",null):null;
            if(path!=null&&!path.startsWith("/v4/")) throw new IOException("Unexpected catalogue link.");
        }
        return result;
    }
    public List<AudioFile> files(Recitation recitation,int surah) throws IOException,InterruptedException {
        checkSurah(surah);
        var data=get("/v4/recitations/"+recitation.code()+"/surahs/"+surah,300_000).getAsJsonObject("data");
        if(data.get("surah").getAsInt()!=surah) throw new IOException("Unexpected surah in audio response.");
        List<String> levels=new ArrayList<>();
        if(data.has("timings")) for(var v:data.getAsJsonArray("timings")) levels.add(v.getAsString());
        var result=new ArrayList<AudioFile>();
        for(var pair:data.getAsJsonObject("files").entrySet()) {
            if(!Set.of("original","mp3_64").contains(pair.getKey())) continue;
            var file=pair.getValue().getAsJsonObject();
            try {
                result.add(new AudioFile(pair.getKey(),URI.create(file.get("url").getAsString()),
                        number(file,"bytes",-1),string(file,"sha256",null),
                        number(data,"duration_ms",0)/1000d,levels));
            } catch(IllegalArgumentException e) { throw new IOException("Invalid audio metadata.",e); }
        }
        if(result.isEmpty()) throw new IOException("No supported MP3 recording is available.");
        return result;
    }
    public Timings timings(Recitation recitation,int surah,int ayahCount) throws IOException,InterruptedException {
        checkSurah(surah);
        try {
            var data=get("/v4/recitations/"+recitation.code()+"/surahs/"+surah+"/ayah-timings",86_400_000)
                    .getAsJsonObject("data");
            if(data.get("surah").getAsInt()!=surah) throw new IOException("Timing data belongs to a different surah.");
            var list=new ArrayList<Timing>();
            for(var value:data.getAsJsonArray("ayahs")) {
                var row=value.getAsJsonArray();
                if(row.size()!=3 || row.get(0).getAsInt()>ayahCount) throw new IOException("Invalid timing data.");
                try { list.add(new Timing(row.get(0).getAsInt(),row.get(1).getAsLong(),row.get(2).getAsLong())); }
                catch(IllegalArgumentException e) { throw new IOException("Invalid timing interval.",e); }
            }
            return new Timings(list,data.has("complete")&&data.get("complete").getAsBoolean());
        } catch(ApiException e) { if(e.status==404) return Timings.EMPTY; throw e; }
    }
    public JsonObject get(String path,long cacheAge) throws IOException,InterruptedException {
        var cached=store.cache(path);
        if(cached.isPresent()&&System.currentTimeMillis()-cached.get().savedAt()<cacheAge)
            return parse(cached.get().body());
        for(int attempt=0;attempt<3;attempt++) {
            var builder=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(25))
                    .header("Accept","application/json").header("User-Agent","QuranReader/2.0 (desktop)");
            cached.filter(c -> c.etag()!=null&&!c.etag().isBlank()).ifPresent(c -> builder.header("If-None-Match",c.etag()));
            var response=http.send(builder.GET().build(),HttpResponse.BodyHandlers.ofString());
            int status=response.statusCode();
            if(status==304&&cached.isPresent()) {
                store.cache(path,cached.get().body(),cached.get().etag());
                return parse(cached.get().body());
            }
            if((status==429||status==503)&&attempt<2) {
                long seconds=retrySeconds(response.headers().firstValue("Retry-After").orElse("2"));
                if(seconds>30) throw new ApiException(status,"The service is busy. Please retry later.");
                Thread.sleep(Math.max(1000,seconds*1000)); continue;
            }
            if(status!=200) throw new ApiException(status,"MP3Quran returned HTTP "+status);
            if(response.body().length()>16_000_000) throw new IOException("API response is too large.");
            var parsed=parse(response.body());
            store.cache(path,response.body(),response.headers().firstValue("ETag").orElse(null));
            return parsed;
        }
        throw new IOException("MP3Quran is temporarily unavailable.");
    }
    private static long retrySeconds(String value) {
        try { return Math.max(1,Long.parseLong(value)); }
        catch(NumberFormatException e) {
            try { return Math.max(1,java.time.Duration.between(java.time.Instant.now(),
                java.time.ZonedDateTime.parse(value,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toSeconds()); }
            catch(Exception ignored) { return 2; }
        }
    }
    private static JsonObject parse(String body)throws IOException {
        try { return JsonParser.parseString(body).getAsJsonObject(); }
        catch(RuntimeException e) { throw new IOException("Invalid response from MP3Quran.",e); }
    }
    public static String string(JsonObject object,String field,String fallback) {
        var value=object==null?null:object.get(field);
        return value==null||value.isJsonNull()?fallback:value.getAsString();
    }
    public static long number(JsonObject object,String field,long fallback) {
        var value=object.get(field);
        return value==null||value.isJsonNull()?fallback:value.getAsLong();
    }
    private static void checkSurah(int n) { if(n<1||n>114) throw new IllegalArgumentException("Invalid surah"); }
    public static final class ApiException extends IOException {
        public final int status;
        public ApiException(int status,String message) { super(message); this.status=status; }
    }
}
