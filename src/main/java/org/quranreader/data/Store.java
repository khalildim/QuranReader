package org.quranreader.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.quranreader.model.Download;

public final class Store implements AutoCloseable {
    public record Cache(String body, String etag, long savedAt) { }
    public record Progress(String code, int surah, double position, double duration, double heard, long updated) {
        public boolean complete() { return duration > 0 && heard / duration >= .97; }
    }
    public record Reading(int surah, int ayah, boolean complete, long updated) { }
    public record Bookmark(int surah, int ayah, long created) { }
    private final Connection db;
    private static final Gson JSON = new Gson();

    public Store(Path file) throws Exception {
        Files.createDirectories(file.toAbsolutePath().getParent());
        db = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (var s = db.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA synchronous=FULL");
            s.execute("PRAGMA busy_timeout=5000");
            s.execute("PRAGMA foreign_keys=ON");
            int version;
            try (var r = s.executeQuery("PRAGMA user_version")) { r.next(); version = r.getInt(1); }
            if (version > 1) throw new SQLException("This database requires a newer Quran Reader.");
            db.setAutoCommit(false);
            try {
                s.execute("CREATE TABLE IF NOT EXISTS preferences (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
                s.execute("CREATE TABLE IF NOT EXISTS http_cache (key TEXT PRIMARY KEY, body TEXT NOT NULL, etag TEXT, saved_at INTEGER NOT NULL)");
                s.execute("""
                    CREATE TABLE IF NOT EXISTS downloads (
                     code TEXT NOT NULL, surah INTEGER NOT NULL CHECK(surah BETWEEN 1 AND 114),
                     quality TEXT NOT NULL, status TEXT NOT NULL, bytes INTEGER NOT NULL DEFAULT 0,
                     total INTEGER NOT NULL DEFAULT -1, path TEXT NOT NULL DEFAULT '', hash TEXT NOT NULL DEFAULT '',
                     error TEXT NOT NULL DEFAULT '', timings TEXT NOT NULL DEFAULT '',
                     PRIMARY KEY(code,surah))
                    """);
                s.execute("""
                    CREATE TABLE IF NOT EXISTS progress (
                     code TEXT NOT NULL, surah INTEGER NOT NULL, position REAL NOT NULL,
                     duration REAL NOT NULL, coverage TEXT NOT NULL, heard REAL NOT NULL, updated INTEGER NOT NULL,
                     PRIMARY KEY(code,surah))
                    """);
                s.execute("CREATE TABLE IF NOT EXISTS reading (surah INTEGER PRIMARY KEY, ayah INTEGER NOT NULL, complete INTEGER NOT NULL, updated INTEGER NOT NULL)");
                s.execute("CREATE TABLE IF NOT EXISTS bookmarks (surah INTEGER NOT NULL, ayah INTEGER NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(surah,ayah))");
                s.execute("UPDATE downloads SET status='paused' WHERE status IN ('queued','downloading','verifying')");
                s.execute("PRAGMA user_version=1");
                db.commit();
            } catch (SQLException e) { db.rollback(); throw e; }
            finally { db.setAutoCommit(true); }
        }
    }

    public synchronized String getPreference(String key, String fallback) {
        try (var s = db.prepareStatement("SELECT value FROM preferences WHERE key=?")) {
            s.setString(1,key);
            try (var r = s.executeQuery()) { return r.next() ? r.getString(1) : fallback; }
        } catch (SQLException e) { throw failure(e); }
    }
    public synchronized void setPreference(String key, String value) {
        update("INSERT INTO preferences VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", key, value);
    }
    public synchronized Optional<Cache> cache(String key) {
        try (var s = db.prepareStatement("SELECT body,etag,saved_at FROM http_cache WHERE key=?")) {
            s.setString(1,key);
            try (var r = s.executeQuery()) {
                return r.next() ? Optional.of(new Cache(r.getString(1),r.getString(2),r.getLong(3))) : Optional.empty();
            }
        } catch (SQLException e) { throw failure(e); }
    }
    public synchronized void cache(String key, String body, String etag) {
        update("INSERT INTO http_cache VALUES (?,?,?,?) ON CONFLICT(key) DO UPDATE SET body=excluded.body,etag=excluded.etag,saved_at=excluded.saved_at",
                key,body,etag,System.currentTimeMillis());
    }
    public synchronized void download(Download d) {
        update("""
            INSERT INTO downloads VALUES (?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(code,surah) DO UPDATE SET quality=excluded.quality,status=excluded.status,
            bytes=excluded.bytes,total=excluded.total,path=excluded.path,hash=excluded.hash,
            error=excluded.error,timings=excluded.timings
            """,d.code(),d.surah(),d.quality(),d.status(),d.bytes(),d.total(),d.path(),d.hash(),d.error(),d.timingsJson());
    }
    public synchronized List<Download> downloads() {
        var list = new ArrayList<Download>();
        try (var s = db.createStatement(); var r = s.executeQuery("SELECT * FROM downloads ORDER BY code,surah")) {
            while(r.next()) list.add(new Download(r.getString("code"),r.getInt("surah"),r.getString("quality"),
                    r.getString("status"),r.getLong("bytes"),r.getLong("total"),r.getString("path"),
                    r.getString("hash"),r.getString("error"),r.getString("timings")));
            return list;
        } catch (SQLException e) { throw failure(e); }
    }
    public synchronized Optional<Download> download(String code,int surah) {
        try(var s=db.prepareStatement("SELECT * FROM downloads WHERE code=? AND surah=?")) {
            s.setString(1,code);s.setInt(2,surah);
            try(var r=s.executeQuery()) {
                return r.next()?Optional.of(new Download(r.getString("code"),r.getInt("surah"),r.getString("quality"),
                        r.getString("status"),r.getLong("bytes"),r.getLong("total"),r.getString("path"),
                        r.getString("hash"),r.getString("error"),r.getString("timings"))):Optional.empty();
            }
        }catch(SQLException e){throw failure(e);}
    }
    public synchronized void removeDownload(String code,int surah) { update("DELETE FROM downloads WHERE code=? AND surah=?",code,surah); }

    public synchronized void saveProgress(String code,int surah,double position,double duration,List<Coverage.Span> heard) {
        if (!Double.isFinite(position) || position < 0 || !Double.isFinite(duration) || duration < 0) return;
        var coverage = new Coverage();
        try (var s = db.prepareStatement("SELECT coverage,duration FROM progress WHERE code=? AND surah=?")) {
            s.setString(1,code); s.setInt(2,surah);
            try (var r = s.executeQuery()) {
                if(r.next()) {
                    List<Coverage.Span> existing = JSON.fromJson(r.getString(1),new TypeToken<List<Coverage.Span>>(){}.getType());
                    if (existing != null) existing.forEach(x -> coverage.add(x.start(),x.end()));
                    if(duration == 0) duration = r.getDouble(2);
                }
            }
        } catch(SQLException e) { throw failure(e); }
        heard.forEach(x -> coverage.add(x.start(),x.end()));
        update("""
            INSERT INTO progress VALUES (?,?,?,?,?,?,?) ON CONFLICT(code,surah) DO UPDATE SET
            position=excluded.position,duration=excluded.duration,coverage=excluded.coverage,
            heard=excluded.heard,updated=excluded.updated
            """,code,surah,position,duration,JSON.toJson(coverage.spans()),coverage.seconds(),System.currentTimeMillis());
    }
    public synchronized List<Progress> history() {
        var list = new ArrayList<Progress>();
        try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM progress ORDER BY updated DESC LIMIT 1000")) {
            while(r.next()) list.add(new Progress(r.getString("code"),r.getInt("surah"),r.getDouble("position"),
                    r.getDouble("duration"),r.getDouble("heard"),r.getLong("updated")));
            return list;
        } catch(SQLException e) { throw failure(e); }
    }
    public synchronized Optional<Progress> progress(String code,int surah) {
        try(var s=db.prepareStatement("SELECT * FROM progress WHERE code=? AND surah=?")) {
            s.setString(1,code);s.setInt(2,surah);
            try(var r=s.executeQuery()) {
                return r.next()?Optional.of(new Progress(r.getString("code"),r.getInt("surah"),r.getDouble("position"),
                        r.getDouble("duration"),r.getDouble("heard"),r.getLong("updated"))):Optional.empty();
            }
        }catch(SQLException e){throw failure(e);}
    }
    public synchronized void reading(int surah,int ayah,boolean complete) {
        update("""
            INSERT INTO reading VALUES (?,?,?,?) ON CONFLICT(surah) DO UPDATE SET
            ayah=excluded.ayah,complete=MAX(reading.complete,excluded.complete),updated=excluded.updated
            """,surah,ayah,complete?1:0,System.currentTimeMillis());
    }
    public synchronized List<Reading> readings() {
        var result=new ArrayList<Reading>();
        try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM reading ORDER BY updated DESC")) {
            while(r.next()) result.add(new Reading(r.getInt(1),r.getInt(2),r.getInt(3)==1,r.getLong(4)));
            return result;
        } catch(SQLException e) { throw failure(e); }
    }
    public synchronized void toggleBookmark(int surah,int ayah) {
        if(bookmarks().stream().anyMatch(b -> b.surah()==surah&&b.ayah()==ayah))
            update("DELETE FROM bookmarks WHERE surah=? AND ayah=?",surah,ayah);
        else update("INSERT INTO bookmarks VALUES (?,?,?)",surah,ayah,System.currentTimeMillis());
    }
    public synchronized List<Bookmark> bookmarks() {
        var result=new ArrayList<Bookmark>();
        try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM bookmarks ORDER BY created DESC")) {
            while(r.next()) result.add(new Bookmark(r.getInt(1),r.getInt(2),r.getLong(3)));
            return result;
        } catch(SQLException e) { throw failure(e); }
    }
    private void update(String sql,Object... values) {
        try(var s=db.prepareStatement(sql)) {
            for(int i=0;i<values.length;i++) s.setObject(i+1,values[i]);
            s.executeUpdate();
        } catch(SQLException e) { throw failure(e); }
    }
    private static IllegalStateException failure(SQLException e) { return new IllegalStateException("Local database operation failed",e); }
    @Override public synchronized void close() throws SQLException { db.close(); }
}
