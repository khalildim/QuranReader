# Dua sources and maintenance

Reviewed **14 December 2026**. The app includes the 50 selections from
[IslamOnline: أدعية من السنة النبوية](https://islamonline.net/أدعية-من-السنة-النبوية/), alongside the existing
30 complete Quran verses from Tanzil. The article provides the selection and
numbering; individual hadith references below provide the wording and attributed
gradings. These are source checks, not independent scholarly certification.

Only the historical Arabic supplication excerpts are bundled, with references,
short grading attributions and app-authored notes. The article's introduction,
commentary, images, surrounding promises and modern English translations are not
bundled. Arabic punctuation and optional vocalization are presented for reading;
wording differences from the article are documented below. Quran text is unchanged.

## Offline behavior

`src/main/resources/data/duas-sunnah.json` contains all 50 texts, source URLs,
Arabic/English references, gradings and review notes. No network request is needed
for reading or reminders. **View hadith source** displays the full source record
and URLs, which can be copied for review. Entry 49 always shows **Disputed
authenticity / مختلف في صحته** in both the list and the desktop popup.

An unchanged bundled entry is recognized by its stable ID, text, reference and
source coordinates. Editing it makes it a personal entry; the app no longer
attaches the bundled hadith grading to that edited text.

New libraries contain 77 entries. Existing nonempty libraries receive the 48
offered hadith selections once, up to the 200-entry limit. Their edits, order, timing and
rotation cursor are retained. Empty libraries stay empty. **Add hadith
duas** explicitly restores missing entries without replacing edits or duplicating
identical text. Deleting an entry after migration does not restore it on restart.

The saved `catalogSize` (Quran) and `sunnahCatalogSize` (hadith) are independent.
Legacy records without the latter are read as zero. Keep each catalog append-only
and IDs stable; future content corrections require an explicit migration that
preserves personal edits. Never silently replace saved user text.

## References

Hadith numbering follows the linked edition, including Muslim letter suffixes.
Sahih/hasan gradings outside the two Sahih collections identify the cited scholar
or edition; disagreements are not presented as consensus.

| Article item | Reference | Grading shown | Verification |
| --- | --- | --- | --- |
| 1 | Sahih al-Bukhari 7442 | Sahih | [Source](https://sunnah.com/bukhari:7442) |
| 2 | Sahih Muslim 477 | Sahih | [Source](https://sunnah.com/muslim:477) |
| 3 | Sahih al-Bukhari 794 | Sahih | [Source](https://sunnah.com/bukhari:794) |
| 4 | Sahih al-Bukhari 3370 | Sahih | [Source](https://sunnah.com/bukhari:3370) |
| 5 | Sahih Muslim 2705a | Sahih | [Source](https://sunnah.com/muslim:2705a) |
| 6 | Sahih Muslim 2706 | Sahih | [Source](https://sunnah.com/muslim:2706) |
| 7 | Sahih al-Bukhari 6369 | Sahih | [Source](https://sunnah.com/bukhari:6369) |
| 8 | Sahih Muslim 2722 | Sahih | [Source](https://sunnah.com/muslim:2722) |
| 9 | Sahih al-Bukhari 6368 | Sahih | [Source](https://sunnah.com/bukhari:6368) |
| 10 | Sahih al-Bukhari 6374 | Sahih | [Source](https://sunnah.com/bukhari:6374) |
| 11 | Sahih Muslim 2716 | Sahih | [Source](https://sunnah.com/muslim:2716) |
| 12 | Sahih al-Bukhari 6376 | Sahih | [Source](https://sunnah.com/bukhari:6376) |
| 13 | Sahih Muslim 2739 | Sahih | [Source](https://sunnah.com/muslim:2739) |
| 14 | Sunan Abi Dawud 1554 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1554) |
| 15 | Jami at-Tirmidhi 3591 | Sahih (Darussalam) | [Source](https://sunnah.com/tirmidhi:3591) |
| 16 | Jami at-Tirmidhi 3492 | Hasan (Darussalam) | [Source](https://sunnah.com/tirmidhi:3492) |
| 17 | Sunan Abi Dawud 1544 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1544) |
| 18 | Sunan Abi Dawud 5074 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:5074) |
| 19 | Sunan Abi Dawud 1552 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1552) |
| 20 | Sunan Ibn Majah 3846 | Sahih (Darussalam) | [Source](https://sunnah.com/ibnmajah:3846) |
| 21 | Sunan Abi Dawud 985 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:985) |
| 22 | Sunan Abi Dawud 1495 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1495) |
| 23 | Jami at-Tirmidhi 3475 | Sahih (Darussalam) | [Source](https://sunnah.com/tirmidhi:3475) |
| 24 | Jami at-Tirmidhi 3233 | Hasan (Darussalam) | [Source](https://sunnah.com/tirmidhi:3233) |
| 25 | Sahih Muslim 2721a | Sahih | [Source](https://sunnah.com/muslim:2721a) |
| 26 | Sunan Abi Dawud 1522 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1522) |
| 27 | Sahih Muslim 763a | Sahih | [Source](https://sunnah.com/muslim:763a) |
| 28 | Sahih Muslim 2720 | Sahih | [Source](https://sunnah.com/muslim:2720) |
| 29 | Sahih Muslim 2719a | Sahih | [Source](https://sunnah.com/muslim:2719a) |
| 30 | Al-Bukhari, Al-Adab Al-Mufrad 699 | Sahih (Al-Albani) | [Source](https://sunnah.com/adab:699) · [Source 2](https://dorar.net/hadith/sharh/210553) |
| 31 | Sahih Muslim 2697a | Sahih | [Source](https://sunnah.com/muslim:2697a) |
| 32 | Sahih Muslim 483 | Sahih | [Source](https://sunnah.com/muslim:483) |
| 33 | Sahih Muslim 771 | Sahih | [Source](https://sunnah.com/muslim:771) |
| 34 | Sahih al-Bukhari 6306 | Sahih | [Source](https://sunnah.com/bukhari:6306) |
| 35 | Sunan Abi Dawud 1425 | Sahih (Al-Albani) | [Source](https://sunnah.com/abudawud:1425) |
| 36 | Sahih Muslim 2725a | Sahih | [Source](https://sunnah.com/muslim:2725a) |
| 37 | Sahih Muslim 2717 | Sahih | [Source](https://sunnah.com/muslim:2717) |
| 38 | Sahih al-Bukhari 6389 | Sahih | [Source](https://sunnah.com/bukhari:6389) |
| 39 | Sahih Muslim 2655 | Sahih | [Source](https://sunnah.com/muslim:2655) |
| 40 | Jami at-Tirmidhi 2140 | Hasan (At-Tirmidhi) | [Source](https://sunnah.com/tirmidhi:2140) |
| 41 | Musnad Ahmad 3712 | Sahih (Shuayb al-Arnaut) | [Source](https://dorar.net/h/TnmnxoPg) |
| 42 | Sunan an-Nasai 1305 | Hasan (Darussalam) | [Source](https://sunnah.com/nasai:1305) |
| 43 | Sunan Ibn Majah 3850 | Sahih (Darussalam) | [Source](https://sunnah.com/ibnmajah:3850) |
| 44 | Sahih Muslim 770 | Sahih | [Source](https://sunnah.com/muslim:770) |
| 45 | Musnad Ahmad 25221 | Sahih (Shuayb al-Arnaut) | [Source](https://dorar.net/h/7zI2aGOL) |
| 46 | Jami at-Tirmidhi 3434 | Sahih (Darussalam) | [Source](https://sunnah.com/tirmidhi:3434) |
| 47 | Sahih Muslim 486 | Sahih | [Source](https://sunnah.com/muslim:486) |
| 48 | Jami at-Tirmidhi 3505 | Sahih (Darussalam) | [Source](https://sunnah.com/tirmidhi:3505) |
| 49 | Al-Tabarani, Al-Mujam al-Awsat 4692 | Disputed authenticity | [Source](https://dorar.net/h/BOaTWIoO/osoul) · [Source 2](https://dorar.net/h/sJSQftuZ/osoul) |
| 50 | Jami at-Tirmidhi 3551 | Sahih (Darussalam) | [Source](https://sunnah.com/tirmidhi:3551) |

## Wording and attribution notes

- **1:** Excerpt from the night prayer supplication; wording from al-Bukhari 7442.
- **2:** Uses the full supplication in Muslim 477 rather than the article's shortened wording.
- **9:** Wording follows al-Bukhari 6368; some clauses have a different order in the article.
- **18:** Excerpt from the morning/evening supplication, retaining the opening of this clause in the narration.
- **21:** Wording follows Abu Dawud 985 without the article's additional phrase.
- **22:** Wording follows Abu Dawud 1495; the article's unfinished final phrase is omitted.
- **26:** Referenced to Abu Dawud 1522; not attributed here to Sahih al-Bukhari.
- **30:** Excerpt. Al-Bukhari's source here is Al-Adab Al-Mufrad 699, not his Sahih. Al-Albani graded it sahih in Sahih Al-Adab Al-Mufrad 538.
- **33:** Excerpt from the closing prayer supplication in Muslim 771.
- **36:** Supplication only, excluding the instruction that follows it.
- **41:** Excerpt; the cited Dorar record attributes a sahih-chain grading to Shuayb al-Arnaut in his commentary on Sharh al-Tahawiyyah, p. 71.
- **43:** Uses Ibn Majah 3850 without 'karim'; that addition to this narration has been criticised.
- **48:** Supplication only from Tirmidhi 3505; the surrounding claim in the article is not part of the reminder text.
- **49:** Disputed authenticity: al-Haythami called the chain good (Majma al-Zawaid 10/185); al-Albani graded a narration of this supplication weak (al-Silsilah al-Daifah 4168). It is not presented as an undisputed authentic hadith.
- **50:** Wording follows Tirmidhi 3551, including shakkaran, dhakkaran, rahhaban and the singular dawati.

## Morning and evening adhkar

Added **30 December 2026** in `src/main/resources/data/adhkar.json`, separate from the
personal dua list. Hadith wording was extracted from the Arabic editions of the open
[hadith-api](https://github.com/fawazahmed0/hadith-api) dataset, which also supplied the
gradings outside the two Sahih collections. The sunnah.com links are for readers; those
pages could not be opened automatically and were not compared. Quran passages come from
the bundled Tanzil text. This is a source check, not scholarly certification.

Narrations graded weak by several scholars are left out, such as Abu Dawud 5069, 5072,
5073 and 5081. Where one scholar disagrees with the grading shown, the note says so.
The morning form of Muslim 2723b follows the narration's statement that the same is said
in the morning; the full text it transmits is the evening form.

Times: the two sources below start the morning adhkar at dawn. They commonly start the evening
at Asr, and differ on when each ends. See [IslamQA 22765](https://islamqa.info/ar/answers/22765)
and [Ibn Baz](https://binbaz.org.sa/fatwas/12824/x). The user sets the times.

### Morning

| Item | Reference | Grading shown | Repeat | Link |
| --- | --- | --- | --- | --- |
| 1 | Quran 2:255; Al-Hakim 1/562 | Sahih (Al-Albani) | 1 | [Source](https://surahquran.com/Azkar-Dua-27.html) |
| 2 | Quran 112:1-4; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 3 | Quran 113:1-5; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 4 | Quran 114:1-6; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 5 | Sahih Muslim 2723b | Sahih | 1 | [Source](https://sunnah.com/muslim:2723b) |
| 6 | Sunan Abi Dawud 5068 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5068) |
| 7 | Sahih al-Bukhari 6306 | Sahih | 1 | [Source](https://sunnah.com/bukhari:6306) |
| 8 | Sunan Ibn Majah 3871 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/ibnmajah:3871) |
| 9 | Sunan Abi Dawud 5067 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5067) |
| 10 | Jami at-Tirmidhi 3388 | Hasan sahih (At-Tirmidhi) | 3 | [Source](https://sunnah.com/tirmidhi:3388) |
| 11 | Sunan Abi Dawud 5077 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5077) |
| 12 | Sunan Abi Dawud 5090 | Hasan chain (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5090) |
| 13 | Sahih Muslim 2726a | Sahih | 3 | [Source](https://sunnah.com/muslim:2726a) |
| 14 | Sunan Ibn Majah 925 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/ibnmajah:925) |
| 15 | Sahih Muslim 2692 | Sahih | 100 | [Source](https://sunnah.com/muslim:2692) |

### Evening

| Item | Reference | Grading shown | Repeat | Link |
| --- | --- | --- | --- | --- |
| 1 | Quran 2:255; Al-Hakim 1/562 | Sahih (Al-Albani) | 1 | [Source](https://surahquran.com/Azkar-Dua-27.html) |
| 2 | Quran 112:1-4; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 3 | Quran 113:1-5; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 4 | Quran 114:1-6; Sunan Abi Dawud 5082 | Hasan (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5082) |
| 5 | Sahih Muslim 2723b | Sahih | 1 | [Source](https://sunnah.com/muslim:2723b) |
| 6 | Sunan Abi Dawud 5068 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5068) |
| 7 | Sahih al-Bukhari 6306 | Sahih | 1 | [Source](https://sunnah.com/bukhari:6306) |
| 8 | Sunan Ibn Majah 3871 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/ibnmajah:3871) |
| 9 | Sunan Abi Dawud 5067 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5067) |
| 10 | Jami at-Tirmidhi 3388 | Hasan sahih (At-Tirmidhi) | 3 | [Source](https://sunnah.com/tirmidhi:3388) |
| 11 | Sunan Abi Dawud 5077 | Sahih (Al-Albani) | 1 | [Source](https://sunnah.com/abudawud:5077) |
| 12 | Sunan Abi Dawud 5090 | Hasan chain (Al-Albani) | 3 | [Source](https://sunnah.com/abudawud:5090) |
| 13 | Sahih Muslim 2709a | Sahih | 1 | [Source](https://sunnah.com/muslim:2709a) |
| 14 | Sahih Muslim 2692 | Sahih | 100 | [Source](https://sunnah.com/muslim:2692) |
| 15 | Quran 2:285-286; Sahih al-Bukhari 5009 | Sahih | 1 | [Source](https://sunnah.com/bukhari:5009) |

### Daily dhikr

Shown outside the morning and evening times, each once a day in turn with the personal
list. A repeat of 1 means that the narration gives no number.

| Item | Reference | Grading shown | Repeat | Link |
| --- | --- | --- | --- | --- |
| 1 | Sahih al-Bukhari 6405 | Sahih | 100 | [Source](https://sunnah.com/bukhari:6405) |
| 2 | Sahih al-Bukhari 6403 | Sahih | 100 | [Source](https://sunnah.com/bukhari:6403) |
| 3 | Sahih al-Bukhari 6307, Sahih Muslim 2702a | Sahih | 100 | [Source](https://sunnah.com/muslim:2702a) |
| 4 | Sahih Muslim 2695 | Sahih | 1 | [Source](https://sunnah.com/muslim:2695) |
| 5 | Sahih al-Bukhari 6406 | Sahih | 1 | [Source](https://sunnah.com/bukhari:6406) |
| 6 | Sahih al-Bukhari 6384 | Sahih | 1 | [Source](https://sunnah.com/bukhari:6384) |

## Rest-of-the-day review, 30 December 2026

The hadith duas were compared with the same dataset, ignoring vowel marks. 46 match,
apart from the spelling of "السماوات". Items 30, 41, 45 and 49 are from books the dataset
does not contain and were not compared. Items 18 and 34 stay in the source catalog but
are no longer offered in the personal list, because the morning and evening adhkar
contain them. `occasionAr` and `occasionEn` name the prayer or night given in the cited
narration. Saved lists carry a `revision`; revision 1 applied these changes once and
kept edited entries.

## Before publishing

Review changes to the Arabic text, cited narration, grading and any corrections
together. Maintain 1–50 mapping to the requested article, including the disputed
flag on item 49. Check migration from the three-verse and thirty-verse libraries,
personal edits, deleted/empty lists, capacity limits, both languages, source
wrapping and reminders while minimized. The current task intentionally did not
run a Maven build or package an installer.
