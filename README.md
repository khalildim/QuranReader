# Quran Reader

An offline-first Windows Quran reader and player, implemented with Java 25,
JavaFX and SQLite. Arabic is the default interface; English and dark/light themes
are available from the header.

The button beside the app name shows the current reciter and opens a searchable
list. On smaller windows, **Reading options / خيارات القراءة** holds repeat, speed
and tafsir, and an icon bar keeps every page accessible. Settings and Duas use the
full window width, and their content scrolls vertically. The window reopens at its
last size and position.

Hover over or select an ayah to play it, read its tafsir or bookmark it. Shortcuts:
Space plays or pauses, Ctrl+F searches, Ctrl +/− (or Ctrl and the mouse wheel)
changes the text size, Ctrl+D bookmarks the selected ayah and Enter plays it.

## Use the Windows application

Download the Windows setup or portable ZIP from
[GitHub Releases](https://github.com/khalildim/QuranReader/releases/latest).
No GitHub account is needed to download a public release.

Run the release's `QuranReader-<version>-Setup.exe` for a normal per-user Windows installation.
Alternatively, use the portable ZIP:

Extract the entire `QuranReader-<version>-windows-x64.zip` and open
`QuranReader/QuranReader.exe`. Keep the adjacent `app` and `runtime` folders.
Java is included; users do not need to install a JDK.

1. All 114 surahs and 6,236 ayahs are immediately available for offline reading.
2. Connect once to load MP3Quran's recitation catalogue.
3. Choose a reciter, then download a surah from the reader or Downloads tab.
   Download all queues the available surahs for that recitation.
4. Play downloaded recordings without an internet connection.
5. Double-click an ayah (or select it and press Enter) to jump to it when timing
   data is available. Follow recitation scrolls to the highlighted ayah.

**Downloaded only** in the reciter list shows only reciters with at least one completed
surah download, along with their downloaded surah count. Choosing a reciter opens
the current surah if it is downloaded, otherwise the most recently listened-to
downloaded surah, or their first downloaded surah. A check mark in the surah list
identifies downloaded recordings for the selected reciter.

**Settings → Suggestions** saves a local draft and sends directly through Web3Forms
when the user presses Send. It requires internet access, hides the destination
email, and does not include reading history or credentials. Failed requests keep
the draft. There are no automatic retries that could send duplicate messages.

From version 2.2.0, select an ayah and choose **Tafsir of selected ayah** to read
**التفسير الميسر** offline. All 6,236 explanations are bundled from QuranEnc's
edition 1.0.1, attributed to the King Fahd Glorious Quran Printing Complex.
The view shows the selected ayah, its explanation, edition and source link, with
previous/next ayah navigation. The tafsir remains Arabic in both interface
languages. [Source verification and maintenance](docs/TAFSIR.md) documents the
preserved original responses, reuse terms and integrity checks.

**Settings → App updates** checks public GitHub releases and downloads newer
versions automatically by default. Downloads are verified by size and SHA-256;
users choose when to open the installer. Checks never block offline reading.
The configured repository must be published before updates are available. See
[Publishing and updates](docs/RELEASING.md) for the draft-release workflow.

Downloads can be paused, resumed, retried and removed. Interrupted downloads
reopen paused after a restart. Removing audio preserves history and bookmarks.
Download sizes are displayed when the server reports them. The app uses one
continuous MP3 per surah, avoiding the gaps introduced by switching ayah files.
Natural pauses in the original recitation remain.

## Desktop dua reminders (2.3.0)

Open **Dua reminders / تذكيرات الدعاء**, enable reminders, choose an interval
(1–1,440 minutes) and display duration (3–120 seconds), then save the settings.
Reminders are off by default. The first scheduled reminder appears after one
interval; Preview displays the selected entry immediately without advancing the
rotation. The list runs in order, wraps at the end and remembers its position.

The small silent rectangle appears near the bottom-right of the monitor with
your pointer, even while the main app is minimized. It does not take keyboard
focus. Click the dua to dismiss it, or let its timer expire. Hovering pauses the
dismissal countdown; leaving resumes the remaining time. A scheduled next dua
waits while you hover, without skipping entries. Long text scrolls.
Reminders need the app to be running; see the notification area options below.

### Morning and evening adhkar

Reminders follow the time of day: 15 morning adhkar in the morning, 15 evening adhkar
in the evening, and at all other times six daily dhikr taking turns with your own dua list. The default times are
05:00–11:00 and 15:30–21:00. The app does not calculate prayer times, so set them for
your city on the **Morning adhkar** and **Evening adhkar** pages.

Each dhikr appears once per period. Reminders come closer together when needed so that
all of them fit, then the rest-of-the-day reminders continue. Daily dhikr can be
turned off on the **Daily dhikr** page. You can also read them on their page and
count repetitions there; what you have read is skipped by reminders and resets with the
next period. Sources and gradings are listed in [Dua sources](docs/DUAS.md).

### Start with Windows and run hidden

While the app runs, its icon is among the hidden icons near the clock. Click it to
open the window, or right-click for a quick menu: play or pause, change surah, turn
dua reminders on or off, choose how often they appear, show a dua now, or quit.

**Settings → Windows** has two options, both off by default. **Start with Windows**
opens the app hidden when you sign in. **Keep running** makes the window's close button
hide it instead of quitting. Opening the app again shows the hidden window. Startup is
stored for the current Windows user only; turn it off before deleting a portable copy.
Choose **Quit** in the quick menu before upgrading the app manually.

Use **Add your own dua / إضافة دعاء خاص بك** at the top of the reminders page,
enter the text and an optional reference, then choose **Save dua / حفظ الدعاء**.
You can edit, remove or reorder entries. New lists start with **29 Quran
duas**, each using complete, unmodified verses from the verified bundled Tanzil
text; 20:25–26 is one dua over two verses. References: **3:8, 14:40, 14:41, 3:9, 3:53, 3:192–194, 10:86, 14:38,
17:80, 18:10, 20:25–26, 21:89, 23:29, 23:97–98, 23:109, 23:118, 25:74,
26:83–85, 28:24, 37:100, 40:8–9, 59:10 and 60:5**. Each reference is displayed.
Existing nonempty lists receive newly included verses once when opening
this version, preserving personal edits, order, timing and rotation position.
Previously deleted starter verses stay removed; later restarts do not restore
deleted entries. The saved catalog position tracks which additions were offered.
Lists are limited to 200 entries; additions stop at that limit.
Use **Add Quran duas / إضافة أدعية القرآن** to append missing
entries without overwriting edits, changing their existing order or adding
duplicates, including restoring verses you previously removed.
Added or edited text is labelled
personal and is not presented as an authenticated Quran/Hadith quotation.

The app also includes **48 hadith duas** selected from the requested IslamOnline
article, bringing a new library to **77 entries**. Items 18 and 34 of the article are
in the morning and evening adhkar instead. Duas transmitted for a particular prayer or
night say so. Each has an Arabic/English
reference and attributed grading. **View hadith source** shows the source URLs
and wording notes offline. Item **49** is clearly labelled **Disputed authenticity
/ مختلف في صحته** in the list and desktop reminder. Wording follows the checked
narration where the article differs; see [Dua sources](docs/DUAS.md).
Existing nonempty libraries receive these additions once. Use **Add hadith duas /
إضافة الأدعية الحديثية** to restore missing entries explicitly. When an older list is
first opened, the two halves of 20:25–26 are joined and unedited copies of items 18
and 34 are removed; anything you edited is kept.

Your list, modifications, order, timing and rotation position are stored in the
existing `%LOCALAPPDATA%/QuranReader/library.db`, outside the installation folder.
Normal upgrades preserve this database. An intentionally emptied list stays
empty; new app versions do not reseed or overwrite it. Invalid or newer-format
dua data is retained for recovery rather than silently reset. No dua content is
uploaded. Copy this local database with the app closed if you want a backup.

## Playback and reading

- Play/pause, seeking, previous/next surah and timed ayah navigation.
- Play a surah or selected ayah once, twice, or continuously.
- Speeds: 0.5×, 0.75×, 1×, 1.25×, 1.5× and 2×.
- Automatic resume position per recitation and surah; opening the app does not
  automatically start sound.
- Listening progress saves every five seconds and on pause, selection change,
  completion and normal exit.
- Listening completion requires at least 97% unique recording coverage. Seeking
  to the end or repeatedly playing one ayah does not mark the surah completed.
- Reading position is separate from listening position. Click/scroll to retain a
  reading location; explicitly choose Mark surah as read for completion.
- Bookmarks, separate reading/listening histories, adjustable Quran font size.
- Complete ayahs wrap and grow vertically at every supported window/font size.
- Optional automatic continuation to the next downloaded surah.
- Search surahs by number, English or Arabic name, and reciters in either language.

The English option translates the interface, not the Quran itself.

## Content and provider limitations

Quran text is bundled from the unmodified Tanzil Uthmani 1.1 source with its
copyright notice. The app verifies the file's SHA-256, verse sequence and counts
at startup. Amiri Quran is bundled for Arabic rendering. See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

The app requests **Hafs an Asim** recitations to match the bundled text.
It uses [MP3Quran v4](https://docs.mp3quran.net) directly, without a private audio
server, account, API key or Cloudflare storage.

- Catalogue: `/v4/recitations?riwayah=hafs_an_asim&locale=ar&all=true` (also English).
- Audio metadata: `/v4/recitations/{code}/surahs/{surah}`.
- Ayah timing: `/v4/recitations/{code}/surahs/{surah}/ayah-timings`.
- Stable recitation codes identify local files; numeric provider IDs are not used
  as persistent identities.
- Metadata is cached in SQLite with TTLs and conditional ETag requests.
- Only variants actually returned by the API are used. Smallest available MP3
  selects `mp3_64` when available (or original if its reported size is smaller);
  otherwise it downloads the original MP3. It does not invent compact URLs or
  re-encode recordings. Opus is not used by the JavaFX playback backend.
- Ayah highlighting, ayah seeking and ayah repeat require timing data for the exact
  recording. Recordings without timing still play continuously with surah repeat.
  Provider timing can have occasional alignment errors.
- Downloads need internet access. Previously downloaded audio, text, history and
  bookmarks remain usable when the provider is unavailable.
- The history screen shows the most recent 1,000 listening entries; older resume
  positions remain stored.

## Local data and recovery

Data is stored at `%LOCALAPPDATA%\QuranReader`:

```text
library.db                 SQLite settings, catalogue, download index and history
audio/<reciter>_rN/         full-surah MP3s
  001-original.mp3
  002-original.mp3.part    resumable incomplete file
  ...part.properties       server validator for safe resumption
updates/                   verified installers downloaded from GitHub Releases
app.lock                   prevents concurrent access by a second app instance
```

Files are written to partial paths, validated, hashed and atomically finalized
where supported. Resume uses HTTP Range plus If-Range with an ETag or last-modified
validator. If a server ignores Range, the app restarts safely. Downloads have
timeouts, bounded retries, size checks and disk-space checks. Stored SHA-256 hashes
are checked before local playback; a mismatch asks for a fresh download.
The download queue is serial to limit memory use and avoid overloading the provider.

Back up the whole data directory **after closing the app**, including the database
and audio directory. The app does not upload history or bookmarks.
For development/tests, override the data directory with
`-Dquranreader.dataDir=<absolute-directory>`.

## Development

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
