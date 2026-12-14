# Tafsir provenance and maintenance

The app bundles **التفسير الميسر (Al-Tafsir al-Muyassar)** in Arabic. QuranEnc
attributes this work to the King Fahd Glorious Quran Printing Complex. The
QuranEnc digital edition is 1.0.1, dated **9 November 2026** and retrieved
**13 December 2026**. Both interface languages display the same Arabic text;
the English interface explicitly labels the tafsir as Arabic.

## Evidence and scope

- [Publisher attribution and edition](https://quranenc.com/en/home): Arabic
  section, `arabic_moyassar` card. At retrieval time this tafsir was absent from
  the API translation catalogue, so its website card supplies edition metadata.
- [Read the source](https://quranenc.com/en/browse/arabic_moyassar).
- [Documented public API](https://quranenc.com/en/home/api/).
- [Provider terms](https://quranenc.com/en/home/about/), “Terms and Policies”.

All 114 HTTPS API responses are retained byte-for-byte in
`src/main/resources/data/tafsir-muyassar.zip`, alongside `metadata.json`, the
original `source-card.html` and the full `terms.html`. The ZIP is about 1.3 MB.
Its SHA-256 is pinned in `TafsirText.java` and THIRD_PARTY_NOTICES.md. This is a
maintainer-pinned checksum of the retrieved data, not a publisher signature.

Every surah count is checked against the bundled Quran; every surah/ayah/global
ID must match its expected sequence. Text and footnotes must exist; unexpected
markup is rejected for manual review, never stripped silently. The app does not
display the API's Quran-text field: the existing verified Tanzil text remains
the Quran source, separately labelled from commentary. Tests compare all 6,236
displayed explanations and footnotes with the preserved responses. Corruption,
missing verses, wrong references or missing source notices disable the tafsir;
Quran reading and audio remain usable.

This verifies source attribution, transport, preservation and verse mapping. It
does not claim that a scholar has independently checked every explanation in
this application. No AI-generated commentary, unofficial mirror, OCR text or
automatic translation is used.

## Updating the edition

Release 2.3.0 review (14 December 2026): the live publisher card and visible reuse
terms matched the retained source documents. All 114 freshly fetched surah JSON
responses matched the bundled data, including all 6,236 explanations and their
footnotes. The bundled edition and its pinned checksum remain unchanged.

QuranEnc requires consumers to keep their edition current. **Before each release**:

1. Recheck the live publisher card and reuse terms above. Inspect any provider
   correction notices. If unavailable, postpone publication of a new tafsir
   edition rather than substitute an unverified source.
2. Run `python scripts/fetch-tafsir.py` from a machine with HTTPS access. It writes
   only `target/tafsir-candidate.zip`, with four concurrent requests, validates
   complete coverage and checks that the edition did not change during download.
3. Compare every `translation` and `footnotes` field with the previous archive.
   Investigate changes, especially changes without a new edition number. Confirm
   any uncertain text with the provider and a qualified reviewer; do not make
   local editorial corrections. Retain all original source information.
4. After review, replace the bundled ZIP; update the pinned hash, version/date,
   source notices, both UI attribution strings and relevant test fixtures.
5. Run `mvnw.cmd verify`, check Arabic/English UI and long-ayah wrapping, and build
   the Windows installer. Distribute the reviewed edition with the normal app
   update mechanism. Runtime network responses never overwrite bundled tafsir.

The source link in the tafsir view opens that ayah on QuranEnc, where users can
submit corrections. The app itself sends no reading data or correction messages
to QuranEnc. Offline viewing makes no tafsir network requests.
