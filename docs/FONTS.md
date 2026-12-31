# Quran typography

The Quran is shown in Scheherazade New. `QuranFont.CHOICES` lists the fonts a
reader can select (`quranFont`); the selector appears in Settings when there is
more than one, and any other stored value falls back to `QuranFont.DEFAULT`.

**Hafs V22 is bundled but not offered.** It expects the QPC text. With the Tanzil
text it draws U+06DF, used 3,988 times in 2,240 ayahs, as a large disc inside
the word, and adds an empty ring to every ayah number (U+06DD). It also lacks
U+0622, used in the adhkar. Offer it only with matching, separately reviewed text.

reading requires neither a network connection nor system font installation.
The existing page design setting selects continuous Mushaf text or separate
ayahs. It does not claim to reproduce the pagination of a printed Mushaf.

## Sources and scope

- QUL documents the distinction between Unicode fonts and fonts requiring
  matched page/word glyph data: https://qul.tarteel.ai/resources/font.
- The unchanged Hafs V22 and surah-name v2 files come from the public font
  assets of https://quranfonts.com/. Their hashes and licences are recorded
  in `THIRD_PARTY_NOTICES.md` and shipped in the app's licence dialog.
- Scheherazade New 4.500 comes from SIL's official distribution. It provides
  a simpler Naskh alternative: https://software.sil.org/scheherazade/.
- Me Quran was evaluated but not bundled; QUL lists a non-commercial licence.
- Page-specific QPC glyph fonts and IndoPak fonts are not offered as substitutes
  for the app's Tanzil Uthmani text. They need separately reviewed matching data.

QUL recommends pairing its Hafs resource with the QPC script. Here, the tested
Unicode V22 file is used with unchanged Tanzil Uthmani 1.1. Coverage and Windows
rendering tests do not establish that the combination is identical to a printed
QPC edition. The application preserves the Tanzil source and its integrity check.

The reading choice affects both readers, the settings preview, tafsir's Quran
excerpt and saved Quran passages. Arabic interface titles retain Reader Kufi.
Desktop reminders draw the same font through AWT. Their lines are set as close as
the marks of each text allow, between 1.5 times the font size and the font's own spacing.

## Surah headings

The decorative font is used only for Arabic reading-page headings. English
headings remain normal readable text. Each heading retains its ordinary surah
name for accessibility and in a tooltip; if the decorative font cannot load,
the normal heading is displayed.

All 114 mappings were compared with the font's embedded GSUB ligatures and cmap.
The mapping is U+E000 plus the surah number, except 102, which is **U+E102**.
Surah 33 has the `033` ligature; most other entries also have `surahNNN` aliases.
Do not assume U+E066 is At-Takathur, and do not send ordinary Arabic verse text
through the surah-name font.

## Validation and release review

- Pin the unmodified font files in tests; check every character of all 6,236
  ayahs and the ayah-number ornaments against each reading font.
- Keep the existing source-text integrity and verbatim rendering tests.
- Exercise font changes at small/large text sizes and narrow/wide widths,
  including cell heights, selected ayah visibility and highlight geometry.
- Visually inspect 39:41 and 42:6, especially **بِوَكِيلٍ**, plus long ayahs,
  pause marks, stacked diacritics, basmalas and surah names. The previous
  JavaFX/Amiri combination obscured the beh in that word; the same source text
  is visibly legible with both new fonts in the Windows test snapshots.

Character coverage cannot prove correct Arabic shaping: Hafs passed it. Tests
therefore also check that no combining mark of the Quran takes up room of its own. Automated tests and
sample screenshots are not a scholarly proofreading of every rendered ayah.
Before a macOS/Linux release, repeat visual review on that platform's JavaFX
renderer. Never repair a visual defect by altering the Quran's source characters.
