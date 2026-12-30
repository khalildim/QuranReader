# Development

Requirements: Windows x64, JDK 25 with JavaFX-compatible Windows multimedia
support, and internet access for the first Maven dependency download.

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source -Parent) -Parent
.\mvnw.cmd javafx:run
```

In IntelliJ, reload the Maven project and select JDK 25. Run
`org.quranreader.Launcher`; the launcher avoids the JavaFX classpath startup issue.

```powershell
# Deterministic unit and local HTTP integration tests (no external API dependency)
.\mvnw.cmd -B -ntp verify

# Also exercise the live catalogue, timestamps and one small MP3 download
.\mvnw.cmd -B -ntp verify '-Dquranreader.live=true'

# Build, test and package a portable Windows distribution with bundled runtime
.\scripts\package-windows.ps1

# Build a setup EXE (also requires .NET SDK 9+ and internet on first build)
.\scripts\package-windows.ps1 -Installer

# Create just the setup from an existing application image
.\scripts\build-installer.ps1
```

Outputs are in `target/distribution`. Packaging uses
[JDK jpackage](https://docs.oracle.com/en/java/javase/25/docs/specs/man/jpackage.html).
The ZIP and setup EXE include SHA-256 sidecars. Packages are unsigned.
The installer script provisions pinned WiX 5.0.2 and its UI/utility extensions
under `target/tools`. Installation is per-user under
`%LOCALAPPDATA%\Programs\QuranReader` by default, with Start Menu/desktop shortcut
options and Windows uninstall support. Application data stays separately in
`%LOCALAPPDATA%\QuranReader`; uninstalling the app preserves downloaded audio and
reading/listening history. The setup includes Java and JavaFX, so end users need
neither Java nor .NET to use the app.
A Windows GitHub Actions workflow verifies and packages the app on pushes and PRs.

## Code structure

- `data/`: verified Quran text, local paths, SQLite persistence, listening coverage.
- `model/`: validated immutable API/download/timing models.
- `net/`: MP3Quran client, safe resumable transfer and persistent download queue.
- `SurahPlayer`: playback state and repetition, independent of the JavaFX media
  backend for deterministic tests.
- `ui/`: localized reading/download views; virtualized lists keep long surahs
  and large catalogues responsive.
- `QuranReaderApp`: application lifecycle, navigation and coordination.
- `src/test/`: playback, persistence, content integrity, HTTP caching, transfers
  and an opt-in live-provider smoke test.

Audio network requests and file verification run outside the JavaFX UI thread.
SQLite uses WAL and ordered writes; data is kept outside the installation directory.
