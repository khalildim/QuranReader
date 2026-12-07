# Quran Reader

A JavaFX desktop player for local, ayah-by-ayah Quran recordings.

## Run

Install a JDK version 21 or newer and set `JAVA_HOME` to its installation directory.
From the project directory on Windows:

```powershell
# If java is already on PATH, this sets JAVA_HOME for the current terminal:
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source -Parent) -Parent
.\mvnw.cmd javafx:run
```

On Linux/macOS, use `./mvnw javafx:run` with `JAVA_HOME` configured.
The first build needs internet access to download Maven dependencies.

## Audio library

Reciters and their audio folders are configured in `src/main/resources/reciters.json`.
Update `basePath` if your recordings are stored elsewhere, then rebuild/relaunch.
Audio files are not included with the app.

The default filename pattern is `%06d.mp3`: `001001.mp3` is surah 1, ayah 1.
An existing `001000.mp3` opening track is preserved. The player indexes matching
files in the background, ignores unrelated files and folders, and navigates through
the available tracks in numeric order. A gap does not skip the rest of a surah.
Selecting a surah with no recordings shows a message; a corrupt recording stops
with an error so you can retry it or move to the next available ayah.

## Controls and saved position

- Search reciters by name or ID, and surahs by number, English name, or Arabic name.
- Select a reciter and surah, then press Play. Changing either stops existing audio.
- Previous/Next navigate available tracks, including across surah boundaries.
- Click or drag the progress slider to seek; arrow keys and Home/End also work.
- Playback stops after the last available recording, up to surah 114.
- The reciter, track, and position are saved every 15 seconds, on pause, before
  selection changes, and on normal exit. Startup restores the position without autoplay.

Settings are stored in `~/.quranreader/playback.properties`. A Java system property,
`quranreader.settingsFile`, can override the file location for testing.

## Build and tests

```powershell
.\mvnw.cmd clean verify
```

Tests cover playback resource lifetimes, ready and pending preloads, stale callbacks,
navigation bounds, missing/corrupt audio, UTF-8 resources, and saved positions.
They use a fake audio backend and temporary settings folders, so no audio device or
personal audio files are required. Real audio decoding is checked separately in the app.

The output is `target/quranreader-1.0-SNAPSHOT.jar`. It contains application resources
and can run independently of the source directory when its JavaFX and JSON dependencies
are supplied on the module path. It is not a standalone installer or a fat JAR;
`mvnw javafx:run` is the supported development launch command.
