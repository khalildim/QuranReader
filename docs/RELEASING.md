# Publishing and updates

The public release destination is [khalildim/QuranReader](https://github.com/khalildim/QuranReader).
Keep it public so anonymous users can download updates. Review files before each
push: do not upload personal notes, local databases, downloaded audio or credentials.
GitHub Actions overrides the update destination with the repository running the
release workflow, so forks do not point to the original owner's releases.

## First public release

1. Create the public repository and push the reviewed source. The user must approve
   this public upload. The app's bundled content retains its existing licenses;
   see `THIRD_PARTY_NOTICES.md`.
2. Set `pom.xml` to the intended stable version (currently `2.3.0`). Keep the
   installer upgrade UUID unchanged in `scripts/build-installer.ps1`.
3. Commit the release, create the matching tag (for example `v2.3.0`), and push that tag. The **Prepare Windows
   release** workflow verifies the code and builds the setup EXE and portable ZIP.
4. Open the resulting **draft** GitHub release. Review its notes and download the
   setup to test a clean install and an upgrade from the previous release. Check
   offline playback, history preservation and uninstall behavior on a test PC.
5. Publish the release when ready. Drafts and prereleases are ignored by the app.
   Share the public release page; users install `QuranReader-<version>-Setup.exe`.
   GitHub also supplies source archives. Java is bundled.

For subsequent releases, increase the three-part version, commit and tag it, then
review and publish the next draft. Never replace a published installer with
different bytes; create a new version instead. If the release is already published,
the workflow keeps its files unchanged and finishes with a notice. Generated files
remain available in the workflow artifacts. A manual run can retry an existing
draft tag; publish only after the workflow has uploaded its files.

Before each release, verify that the bundled tafsir edition is still current on
QuranEnc and review any provider corrections and reuse-term changes. Follow
[Tafsir provenance and maintenance](TAFSIR.md); retain its original responses and
notices, and never edit commentary locally. Tafsir updates ship with reviewed app
releases through the existing update channel.

## Update behavior

For dua reminders, test an upgrade with a personal entry, an edited starter verse,
a reordered list and non-default timing. Confirm all remain after the upgrade.
Also test a deliberately empty list: do not recreate starter entries. Dua state
is stored under the versioned `dua.library` preference in the existing local
database; initialization happens only when that preference has never existed.
The append-only Quran dua catalog records its size in that same saved state.
Upgrades append newly introduced verses once to nonempty lists, respecting the
200-entry limit; they preserve edited/deleted starter entries and empty lists.
Check that deleting a newly added verse and restarting does not restore it.
The hadith collection has its own `sunnahCatalogSize` marker. Test migration from
a library containing only Quran duas, confirm that all 50 selections are offered
once without changing existing entries, and inspect entry 49's disputed label in
Arabic and English, including the desktop popup. See [Dua sources](DUAS.md).
Future schema changes must migrate saved data explicitly and retain a backup,
not replace it with application defaults. Installer files remain separate from
`%LOCALAPPDATA%/QuranReader/library.db`.

- When enabled in Settings (default), the app checks GitHub on startup and every
  24 hours while running. Network failures do not block offline use.
- Only a numerically newer stable version with the exact Windows installer name
  is offered. It downloads in the background under `%LOCALAPPDATA%/QuranReader/updates`.
- The app checks expected size, a Windows executable header, and SHA-256 from the
  GitHub asset digest or matching `.sha256` sidecar. Unverified downloads are not
  offered for installation. Partial failed downloads are removed; retries start
  again. Completed verified downloads are reused after restart.
- The user chooses **Install update and close app**. The checksum is checked again,
  progress is saved, the installer opens and the app closes. Installation is not
  silent. Existing audio and SQLite data remain outside the installation folder.
- A repository with no published release shows “No public release is available yet.”
  GitHub request limits or connectivity errors can be retried from Settings.
- Portable users can download updates too; the installer creates/updates the normal
  per-user installation. It does not replace an arbitrary extracted portable folder.

SHA-256 detects damaged or substituted files relative to the trusted GitHub release;
it is not a Windows publisher signature. Current builds are unsigned. For broad
distribution, obtain a Windows code-signing certificate and add signing before
generating final checksums and publishing. Do not instruct users to disable Windows
security. GitHub account security protects the release channel.

## Direct suggestions

`feedback.accessKey` in `pom.xml` is a **public Web3Forms form key**, deliberately
included in the client. It is not an email password. It can be overridden with the
Maven property `-Dfeedback.accessKey=...` when building. Never embed SMTP credentials
or a private mail API key in the desktop app.

The app sends only an explicit suggestion (up to 2,000 characters), app version,
fixed subject and sender label to `https://api.web3forms.com/submit`. It does not
display the destination email, collect a reply-to address or upload reading data.
The UI identifies Web3Forms as the delivery service. Drafts are local, failed
submissions retain the draft, and there are no automatic POST retries. A timeout
can occur after delivery; the UI explains that a retry could duplicate a message.
“Accepted for delivery” means the API returned success, not proof of inbox arrival.

The configured form must remain active with Web3Forms. Service limits and spam
filtering apply. Before public launch, send a deliberate test from the app and
confirm delivery in the recipient inbox. Automated tests use a local fake service
and do not send real email. If abuse appears, use the provider's spam controls or
replace this endpoint with a backend that supports suitable desktop abuse checks.

References: [Web3Forms API](https://docs.web3forms.com/getting-started/api-reference),
[GitHub releases API](https://docs.github.com/en/rest/releases/releases).
