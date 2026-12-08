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

## Font

Amiri Quran, copyright the Amiri Project Authors. SIL Open Font License 1.1.
The complete notice is bundled as `licenses/Amiri-OFL.txt` and available in Settings.
Source: https://github.com/google/fonts/tree/main/ofl/amiriquran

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
