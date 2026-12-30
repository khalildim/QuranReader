# Quran Reader

Read the Quran, listen to recitations, and receive dua reminders on your Windows computer. Quran text and tafsir work offline; download audio once to listen without internet.

Arabic is the default interface. English and light/dark themes are available. The Quran and tafsir remain in Arabic.

## Download and install

**[Download the latest version](https://github.com/khalildim/QuranReader/releases/latest)**

- **Installer:** download `QuranReader-<version>-Setup.exe` and run it.
- **Portable:** extract the entire Windows ZIP and open `QuranReader/QuranReader.exe`. Keep the `app` and `runtime` folders beside it.

Java is included. No GitHub account is needed to download. Current releases support **Windows x64**; macOS and Linux installers are not yet available.

## Get started

1. Open a surah to start reading—all 114 surahs are included.
2. Connect to the internet, choose a reciter, and download the surahs you want.
3. Play your downloaded recordings anytime, including offline. Use **Downloaded only** to find reciters already on your device.
4. Select an ayah to view its tafsir or add a bookmark. Double-click it to play from that ayah when timing is available.

## Reading and listening

- Adjust the Quran text size, playback speed, and repeat mode: once, twice, or continuously.
- Follow the highlighted ayah during playback. Highlighting and ayah repeat require timing data, which is not available for every recording and may occasionally be misaligned.
- Return to saved reading and listening positions, bookmarks, and history.
- Read **التفسير الميسر** offline by selecting an ayah and opening its tafsir.
- Pause, resume, or remove audio downloads from **Downloads**.

On smaller windows, open **Reading options / خيارات القراءة** for repeat, speed, and tafsir.

**Shortcuts:** Space to play/pause, Ctrl+F to search, Ctrl +/− to resize text, Ctrl+D to bookmark the selected ayah, and Enter to play it.

## Duas and adhkar

Open **Dua reminders / تذكيرات الدعاء**, enable reminders, choose their interval and display duration, then save.

- Reminders appear on your desktop while the app is running, even when minimized. Click to dismiss; hovering pauses the disappearance timer.
- Read morning, evening, and daily adhkar and count repetitions. Set morning/evening times for your location—the app does not calculate prayer times.
- Use **Add your own dua / إضافة دعاء خاص بك** to save personal duas. You can edit, remove, and reorder your list.
- Personal duas, settings, and progress are kept during normal updates. Sources and authenticity labels are available for included duas.

Under **Settings → Windows**, enable **Start with Windows** or **Keep running** if you want reminders in the background. Right-click the app icon near the Windows clock and choose **Quit** to exit completely.

## Updates, suggestions, and backups

- **Updates:** open **Settings → App updates** to check for newer versions. Automatic downloads are enabled by default; you choose when to run the installer.
- **Suggestions:** use **Settings → Suggestions** to send feedback. Sending requires internet access.
- **Backup:** quit the app, then copy `%LOCALAPPDATA%\QuranReader` to a safe location. This folder contains your downloaded audio, history, bookmarks, settings, and personal duas.

## Sources

Quran text: Tanzil Uthmani. Recitations: MP3Quran. Tafsir: QuranEnc's edition of **التفسير الميسر**.

[Dua sources](docs/DUAS.md) · [Tafsir sources](docs/TAFSIR.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)

For contributors: [Development](docs/DEVELOPING.md) · [Publishing releases](docs/RELEASING.md)
