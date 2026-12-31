# Third-party content and libraries

## Quran text

The bundled `src/main/resources/data/quran-uthmani.txt` is the unmodified
Tanzil Quran Text (Uthmani), version 1.1. Copyright (C) 2007–2026 Tanzil Project.
Licensed under Creative Commons Attribution 3.0 with the additional preservation
conditions in the source notice. The original copyright and permission notice is
included at the end of the bundled file.

Source: https://tanzil.net
License: https://tanzil.net/docs/text_license
Download: https://tanzil.net/pub/download/index.php?quranType=uthmani&outType=txt-2&agree=true

SHA-256:
`bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8`

The authoritative digest is the constant in `QuranText.java`. It is checked at
startup, alongside verse ordering and counts. Text must not be edited, normalized,
or corrected in place. Source updates require review and corresponding integrity
test updates. The app links to Tanzil in Settings.

## Tafsir: Al-Tafsir al-Muyassar (Arabic)

Published by the King Fahd Glorious Quran Printing Complex, as attributed by
QuranEnc.com. Digital provider: QuranEnc.com, key `arabic_moyassar`, edition
**1.0.1, 9 November 2026**, retrieved 13 December 2026 directly over HTTPS.

Source: https://quranenc.com/en/browse/arabic_moyassar
API: https://quranenc.com/en/home/api/
Reuse terms: https://quranenc.com/en/home/about/

`src/main/resources/data/tafsir-muyassar.zip` contains all 114 original API
responses, unchanged, including their text, footnotes and reference fields. It
also retains the publisher attribution/version card, the complete source terms
page and a retrieval manifest. No tafsir is generated, summarized or translated
by the application. Tafsir is displayed separately from the Tanzil Quran text.

QuranEnc permits downloading and republication subject to preserving content,
crediting publisher and source, stating the edition, retaining transcript
information, notifying the source of notes, updating to its latest edition and
avoiding inappropriate advertisements. The app displays attribution and edition,
links each ayah to the provider for review/corrections, and contains no ads.
See the retained `terms.html` for the provider's full wording.

Archive SHA-256:
`11fa38f301febeb6fcaa98f22c3775d7abd8b10fef38b9aace611a16d2303ea8`

`TafsirText.java` pins this digest and validates all 6,236 references and per-surah
checksums before displaying any commentary. These are provenance and data
integrity checks, not an independent scholarly certification of every passage.
Review the provider edition before every release; see `docs/TAFSIR.md`.

## Historical Arabic supplications

The 50 entries in `src/main/resources/data/duas-sunnah.json` follow the selection
and numbering of IslamOnline's **أدعية من السنة النبوية**:
https://islamonline.net/أدعية-من-السنة-النبوية/

The bundled content consists of historical Arabic hadith excerpts, bibliographic
references, short attributed gradings and app-authored review notes. Modern
article commentary, website graphics and English hadith translations are not
included. Individual sources were checked against Sunnah.com and the Dorar
hadith encyclopedia on 14 December 2026. Attribution does not imply endorsement.
Entry 49 has conflicting gradings and is explicitly labelled disputed.
Source URLs, wording decisions and the full reference table: `docs/DUAS.md`.

## Fonts

**Uthmanic Hafs V22** (KFGQPC HAFS Uthmanic Script), copyright King Fahd
Glorious Quran Printing Complex. Bundled unchanged, under its embedded
free-use/copy/distribution licence; full terms: `licenses/KFGQPC-Hafs.txt`.
Public source: https://quranfonts.com/fonts/QPC%20Hafs%20font/UthmanicHafs_V22.ttf
Resource description: https://qul.tarteel.ai/resources/font/qpc-hafs-font
SHA-256: `aa68bffce289b4c0ebac68e90502eb69e42356abcd1603cb2b8e99c2c723f145`

**Scheherazade New 4.500**, copyright SIL Global, under the SIL Open Font
License 1.1. The regular font is unchanged; full terms: `licenses/Scheherazade-OFL.txt`.
Source: https://software.sil.org/downloads/r/scheherazade/ScheherazadeNew-4.500.zip
SHA-256 of bundled TTF: `794bac8dc9e83d1d620bc471ea694f5f31d0965ce8006490a79dfc51a2d283b3`

**Surah name font v2**, attributed to QUL / Tarteel and contributors, under
CC BY 4.0 as listed at https://qul.tarteel.ai/resources/font/surah-name-font-v2.
Bundled unchanged from the public QuranFonts distribution:
https://quranfonts.com/fonts/Surah%20name%20font%20v2/surah-name-v2.ttf
Attribution and licence links: `licenses/Surah-Names.txt`.
SHA-256: `2d4678ef53ef76c361c32c13a9ad26317b8f8219089ab5822aafa6ed5d17502a`

These files were retrieved on 31 December 2026. QuranFonts files are pinned
independently; they are not claimed to be byte-identical to QUL's downloads.
The two reading fonts render the existing Tanzil Unicode text. This is a
responsive reading layout, not a reproduction of QPC page divisions or an
adoption of QPC's separately encoded text. Surah glyphs never replace ayah text.
See `docs/FONTS.md` for validation and limitations.

Amiri Quran, copyright the Amiri Project Authors. SIL Open Font License 1.1.
The complete notice is bundled as `licenses/Amiri-OFL.txt` and available in Settings.
Source: https://github.com/google/fonts/tree/main/ofl/amiriquran

Reem Kufi, copyright the Reem Kufi Project Authors. SIL Open Font License 1.1.
Used for titles as `fonts/ReaderKufi.ttf`, a modified version: fixed at the semi-bold
weight (600), with wider spaces, with final letters
joined to their dots, and renamed "Reader Kufi". It stays under the same licence. The complete notice is bundled as `licenses/ReemKufi-OFL.txt`.
Source: https://github.com/google/fonts/tree/main/ofl/reemkufi
SHA-256 of the original: `33ead1986cd48c138c4d906c9e5a6341877268461f97623409a2014de1cd4aa4`
SHA-256 of the bundled version: `62f36127b87618cf13f1397ee26e0ca26f14e8cba0716fdbd91ea059344321d1`

## Recordings and timing data

Audio and timing metadata are downloaded on demand from MP3Quran:
https://www.mp3quran.net
API documentation: https://docs.mp3quran.net

No recordings are bundled or rehosted. Reciter names are displayed with recordings.
Recordings are retained in the user's local audio library. Provider availability,
qualities, timing coverage and accuracy can change. Third-party rights remain with
their respective owners.

## Software dependencies

The release includes the following components and their upstream licenses.
Dependency JARs retain their embedded notices.

| Component | License |
| --- | --- |
| OpenJFX | GPL v2 with Classpath Exception |
| Eclipse Temurin/OpenJDK runtime | GPL v2 with Classpath Exception; bundled runtime legal directory |
| Gson | Apache License 2.0 |
| Xerial SQLite JDBC | Apache License 2.0; SQLite public domain |
| SLF4J | MIT |

The existing project Quran icon and surah-name metadata are retained.
