# Current project status

## Release state

- Current published versions: Server `0.11.0` / code 14 and Phone `0.8.0` / code 17.
- Local API: backward-compatible `v1`.
- Published Server application-source revision: `6bb22a8`
  (`6bb22a87c77a7563e4855b460c1507b00def1ecc`).
- Phone `0.8.0` APK-source revision: `9616976`
  (`9616976a16a8cdf1daf91f3515807b9c7fc6e8bc`).

The maintainer confirmed Phone `0.8.0` publication on 2026-11-04. GitHub Release
[`server-v0.11.0_phone-v0.8.0`](https://github.com/nixxxxen/poweramp-remote-control/releases/tag/server-v0.11.0_phone-v0.8.0)
was published at 2026-11-03 17:20:48 UTC (2026-11-04 in Asia/Krasnoyarsk). Its two public APK
SHA-256 digests match the verified local bundle below. Phone includes the connection-policy work;
Server is the exact previously published `0.11.0` binary. Earlier Library/Queue signed validation
is retained separately as historical evidence.

## Gesture and lyrics corrections — unreleased (2026-12-11)

The Phone-only follow-up is based on `ac61290` on `codex/phone-ui-redesign`. The maintainer confirmed
the behavior of `f4e3d68` outside the five cases listed here.

5. **Paused blur after reopening.** Following is retained by the reading state. Manual mode
   independently keeps rows sharp and displays Current line. Previously the positioning effect
   could sample a retained layout from the previous opening, and blur was applied inside the
   reusable transform layer. The new list waits for its measured viewport and each drawn row
   owns its blur layer in the draw cache. The existing effect levels, active-row sharpness and
   old-Android fallback remain. Inspection of pinned Compose 1.9.4 shows that the reusable
   layer wrapper recreates its underlying graphics layer and resets the mutation flags. Native
   layer reuse as the cause of the reported failure remains unconfirmed.
6. **Return to Current line.** The previous return flag forced a snap, as did a distant target.
   The button and 3,000 ms idle timer now request the same directional pixel scroll. It travels
   through intermediate rows from the live viewport, can be interrupted by new manual input
   and tracks the latest confirmed line during travel. Initialization, new text, confirmed anchor
   changes in ordinary following, and reduced motion retain immediate positioning.
7. **Collapse from artwork.** Artwork now accepts downward collapse through the same gesture
   owner as the top strip. Lyrics remain top-only for dismissal, with central scrolling intact.
8. **Current line chip.** The filled, floating label uses narrower padding inside a Material
   Surface. The font and 48 dp accessible target are retained.
9. **Mini title drag.** The mini branch now supplies a live horizontal offset to the clipped
   title/artist block, with marquee paused in place. Cancellation settles the offset without a
   command. Release still dispatches one existing command. Only matching confirmed track
   identity and the latest navigation generation can drive a directional title handoff.
   An external change, failure, disconnect or command expiry clears obsolete motion.

### Verification

- One clean pinned-wrapper debug run with JDK 21 and Android SDK 36 ran both modules' unit
  suites, lint and debug packaging in 13 s. All 107 tasks executed. Server passed **179/179**
  tests in 33 suites. Phone passed **286/286** tests in 57 suites. Zero failures, errors or
  skips. Both lint reports contain zero issues.
- Focused JVM checks exercise six viewport attachments with the same paused lyric index,
  manual-reading focus, explicit and idle return, cancellation, continuous travel across 142
  variable-height rows in both directions, gesture regions, live mini offset, one-command and
  click-suppression policy, same-title/different-identity confirmation and stale generations.
  Existing playback-anchor, karaoke, Poweramp and Web UI regressions passed.
- Build Tools 36.0.0 verified both APKs against their previous debug manifests and permissions,
  including the same application IDs and foreground service types. APK v2 signatures,
  permanent signer equality with prior debug and published APKs, and 16 KiB ZIP alignment passed.
  Server remains `0.11.0` / code 14 and its debug APK is byte-identical to the previous verification
  artifact. Phone remains `0.8.0` / code 17. Both retain min SDK 26 and compile/target 36.
- Phone debug APK for in-place update with the previous signer is
  `outputs/compose-player-ui-fixes/phone-debug.apk` (13,669,626 bytes).
  SHA-256 `551b6d773a59f24b360854393412738927f229a9a819aff48838921b815431f2`.

### Device verification

ADB listed zero devices and the local SDK has no emulator. Actual blur on the third and later
paused openings, GPU output on different Android versions, the in-place install, scroll motion,
touch targets and fast swipe/metadata handoffs remain open on hardware. JVM viewport tests
confirm focus input and lifecycle behavior without playback frames, while drawing requires an
Android device. The changes are in the working tree.

## Maintainer checkpoint (2026-12-10)

Current fixes are committed as `9b80a15` (`fix(lyrics): preserve timing and recover reads with
readable colors`), on top of Compose migration `de8e0b0`. Published versions remain unchanged.
The maintainer confirmed readable artwork-adapted text, no observed lyric lag in the cases tried,
and stable automatic lyric loading. This is ordinary-use confirmation, not a measured zero-error
timing result or a completed all-format/OEM/manual matrix.

Checkpoint control on 2026-12-10:

- The pinned wrapper, installed JDK 21 and SDK 36 completed offline unit-test/lint validation for
  both modules: **BUILD SUCCESSFUL**, 5 s; 2 tasks executed, 67 up-to-date. Test/analysis inputs and
  results were already current; JVM tests were **not re-executed**. XML reports retain Server
  **179** / 33 suites and Phone **268** / 55 suites, no failures/errors/skips; both lint reports
  contain zero issues.
- The existing `outputs/compose-lyrics-fixes/` APK hashes match the table below. Fresh v2 signature
  and 16 KiB alignment checks pass for both, with the existing permanent update certificate.
  Package IDs/versions/target SDK remain unchanged. No APK was rebuilt or re-signed in this task;
  the clean build recorded below is the original 2026-12-05 run.
- Source review and `git diff --check` passed. No device manipulation, new UI implementation,
  merge, release or push was performed.

## Player gestures and reading — unreleased (2026-12-10)

The Phone presentation work is committed as `f4e3d68`, based on `6a3b99d` on `codex/phone-ui-redesign`.
The shared cover accepts swipe up for lyrics. A top-strip swipe down closes the layer at
touch-down, while central lyrics remain scrollable even at the start of the list. The explicit
controls and system Back remain available. Horizontal dock swipes use the existing remote track
commands, including on the shared cover. Queue, secondary screens and dialogs block them.
The expanded header is reduced to the collapse action. Library, Search and Settings keep their
connection status entry.

Visible title/artist/album overflow travels both ways with pauses. Labels respect measured
width, font scale and reading direction. Synced lyrics have an opaque floating Current line
action and resume following after 3,000 ms without further input once touch and fling finish.
The active row stays sharp. Visible inactive rows use cached proximity blur on API 31+ and
opacity/scale focus on API 26–30. Manual reading and plain lyrics stay sharp. The service-owned
position, lyric fetch/cache and transport retain their existing paths.
See [docs/compose-ui.md](docs/compose-ui.md#player-gestures-and-reading--2026-12-10).

### Verification

- One clean pinned-wrapper debug run with JDK 21 and Android SDK 36 executed 107 tasks in 19 s.
  It ran both modules' JVM suites, lint and debug packaging. Phone's lint found the obsolete
  expanded title resource. After removing the two localized entries, an incremental Phone-only
  test, lint and signed build completed in 10 s.
- Server passed **179/179** JVM tests in 33 suites. Phone passed **280/280** in 57 suites.
  There were zero failures, errors or skips. Final lint reports for both modules contain zero
  issues. Focused JVM tests cover hit-region selection, one-layer release, mini navigation and
  click consumption policy, cancelled/multi-pointer input, timer gates and replacement, measured
  overflow/ping-pong geometry and blur weights. The receipt-time anchor and karaoke regression
  suites passed, as did the Server Poweramp and Web UI suites.
- Build Tools 36.0.0 verified both manifests and requested permissions against the preceding
  Compose APKs. Server remains `dev.r4remote.poweramp` `0.11.0` / 14 with `connectedDevice`.
  Phone remains `dev.r4remote.poweramp.phone` `0.8.0` / 17 with
  `connectedDevice|mediaPlayback`. Both retain min SDK 26, compile/target 36, APK v2 signatures
  and 16 KiB ZIP alignment. Both certificates match the published and previous debug APKs.
  The Server debug APK is byte-identical to the previous Compose verification build.
- The signed Phone debug APK is `outputs/compose-player-interactions/phone-debug.apk`
  (14,433,962 bytes). SHA-256 `63cf9f8a577a03f3376ece5d9cd77acb8655a2b9513fe7acb0b9af999d7e7198`.
  Its package, version and signer allow in-place installation with existing application data.

ADB listed zero devices and the local SDK had no emulator during that implementation audit.
The maintainer subsequently confirmed the preceding task's behavior except the five reported
issues above. Broader device/API-level coverage remains separate; no new agent-run hardware
checks are claimed. This is an unreleased implementation checkpoint.

## Compose lyrics timing, contrast and read recovery — unreleased (2026-12-05)

Baseline Compose migration is committed as `de8e0b0` on `codex/phone-ui-redesign`. The fixes
below form an unreleased checkpoint. They retain Server `0.11.0` / code 14 and Phone `0.8.0` / code 17.

- Metadata and volume mutations previously converted the Server's position back to seconds and
  started a fresh anchor, repeatedly discarding fractions. The Server now retains that anchor
  through presentation-only updates. API v1 adds the extrapolated sample and its timing revision.
  Phone keeps the initial receipt-time anchor for that revision in the same connection. Lyrics
  row and word fill sample that anchor directly. Slider correction, preview and pending seek stay
  local to the slider. The Poweramp Intent API still reports in-track position in whole seconds.
  [Poweramp API source](https://github.com/maxmpz/powerampapi/blob/60cac5a24348bde03e0619c0ab891bd752750b92/poweramp_api_lib/src/main/java/com/maxmpz/poweramp/player/PowerampAPI.java#L1442-L1467)
- The root `Box` previously left the inherited Material text color unresolved for unstyled
  labels. The app now seeds the dark background's content color through a root `Surface`.
  Primary, secondary and disabled roles are distinct. The artwork accent and metadata families
  are checked against their dark surfaces. The animated gradient stays inside the same contrast
  envelope and the no-artwork palette is neutral.
- A cancelled Server caller previously cancelled the shared read. On Phone, a transient response
  also consumed the sole attempt until manual Retry or a connection change. Server read waiters
  now cancel independently and the worker drops obsolete queued jobs. Phone permits up to two
  delayed generation-checked attempts for explicit transient failures. The same underlying
  audio continues to share prefetch and ready text across repeated Queue occurrences.

### Verification

One clean pinned-wrapper debug run with JDK 21 and local SDK 36 completed all 107 tasks. Server
passed **179/179** JVM tests in 33 suites. Phone passed **268/268** in 55 suites. Both lint reports
show no issues. Focused fixtures cover repeated non-playback events, the legacy/API v1 sample
pair, pause/resume, both seek directions, playback rebind, karaoke during slider drag/pending
seek, coalesced reader cancellation, fast A → B → C, bounded recovery and neutral/saturated
palette contrast. Existing Poweramp controls, metadata, transport and Web UI suites pass.

Both debug APKs retain their package IDs, SDKs and versions. APK Signature Scheme v2 and 16 KiB
ZIP alignment pass with Build Tools 36.0.0. Both certificates match the published versions.
Install both APKs for the new timing contract.

| Debug APK | Bytes | SHA-256 |
| --- | ---: | --- |
| `outputs/compose-lyrics-fixes/server-debug.apk` | 3,895,703 | `d0d277969e42589f468486d1630589837c63139c8c04ba5694b7caf8dc17fe7f` |
| `outputs/compose-lyrics-fixes/phone-debug.apk` | 13,604,526 | `fb016097cb2ce6d99825f70186eb427304de748afb38b570845d486b3e78998f` |

ADB showed no connected device during the original audit. The maintainer subsequently confirmed
ordinary appearance/timing/loading as recorded above; broader formats, quantitative alignment and
the full device matrix remain open. Whole-second Poweramp samples, connection latency and file
timing can still affect measured alignment. `git diff --check` passes.

## Compose Phone UI — unreleased (2026-12-04)

`codex/phone-ui-redesign`, commit `de8e0b0` based on `ce22d59`. One Compose host now covers Library, Search, Settings,
Player devices, About, dialogs, mini/full Player, Lyrics and Queue. Existing Phone preferences,
stable row/occurrence identities, page gates, artwork caches, service-owned lyric retention and
the receipt-time playback anchor are reused. The legacy Activity navigation, list adapters and
screen layouts were removed. The camera scanner and Android permission/settings flows retain
their platform presentation. The Queue sheet dims the stationary player using scene layers.

The APK and checks for migration checkpoint `de8e0b0` are recorded below, not for the later fixes. See
[`docs/compose-ui.md`](docs/compose-ui.md) for the feature-by-feature migration table. Device
appearance, motion and the paired end-to-end matrix remain open until a Phone and player are
available. No Server source, API, version or release asset changed.

### Automated verification and artifact

One clean pinned-wrapper debug run used JDK 21, the local platform 36, and the existing
external debug-signing configuration. It ran both modules' unit tests, lint and debug packaging.
The initial Phone lint report identified missing Russian plural forms. Phone-only incremental
verification passed after correcting the resource and checking the compact metadata layout.
Server was built only in the combined run.

- Server **174/174** JVM tests in 33 suites. Phone **258/258** JVM tests in 54 suites.
  Zero failures, errors or skips. Final lint reports for both modules report no issues.
- Both debug APKs pass APK Signature Scheme v2 and 16 KiB ZIP alignment with SDK Build Tools
  36.0.0. The expected service types are Server `connectedDevice` and Phone
  `connectedDevice|mediaPlayback`. Both retain min SDK 26 and compile/target 36.
- Signed Phone debug APK is `outputs/compose-ui-redesign/phone-debug.apk` (14,385,138 bytes).
  SHA-256 `5a9f70263e90b716cf5d87eab098a13261427a010538ecacfe8367a7d5884cba`.
  It keeps `dev.r4remote.poweramp.phone`, `0.8.0` / code 17, the previous permissions and four
  packaged ABIs. The certificate matches both published Phone 0.8.0 and the earlier Compose
  preview, which allows in-place installation with the same application data.
- Server debug metadata retains `dev.r4remote.poweramp`, `0.11.0` / code 14 and the same signer.
  The published Server APK remains the existing asset. The third-party notice update records
  Compose/Lifecycle dependencies for the redesign.
- `git diff --check` passes. ADB reported an empty device list. The visual check, in-place
  install on hardware, and paired Library/Search → Player → Lyrics/Queue → Back, keyboard,
  selection, rapid input and screen-off paths remain unverified on devices.

The working tree is based on `ce22d59`. No release, merge, or push was performed.

## Karaoke fill and vocal labels — unreleased (2026-12-03)

On top of de79dc2 (basic word timing verified by the maintainer). Implemented progressive fill
inside timed fragments, respecting reduced motion; removed v1:/v2: labels, with explicitly tagged
backing text shown smaller below the primary row. The Phone still uses its existing shared
playback clock. The Server sends optional backing text and end times without changing v1 segment
tuples. The earlier post-change device report is not evidence for the new visual rendering.

Both debug APKs build, pass v2 signature and 16 KiB alignment checks with the existing update
certificate, and keep their versions, application IDs and SDKs. Server 174 / Phone 259 JVM
tests pass; lint reports zero errors (6 Server / 27 Phone warnings). An additional parser smoke test
converted public LRCLIB Lyricsfile record 40044167 timing to Enhanced LRC with placeholder words:
all 63 rows retained fragment timing with no visible markers. No commercial lyrics were copied
to the repository. The exact Mornye tag and on-device animation still need verification.

## Enhanced LRC / JDK 21 — unreleased (2026-12-03)

On top of the Phone presentation checkpoint 1ace081. The Server now strips valid inline Enhanced
LRC markers and parses fragment time through the official Accompanist Lyrics Core 0.5.1 JVM artifact.
Plain and ordinary LRC remain on the existing path. Optional, bounded segment offsets preserve
compatibility with the old API v1 Phone parser. The Phone highlights elapsed fragments in the active
row on the same extrapolated playback clock; it does not add a timer, controller, or service. Invalid
optional timing falls back to readable lines. No change to pairing, storage access, media playback,
Queue UI, SDK settings, application IDs, or version codes.

Gradle's project daemon selects JDK 21 because the official artifact is compiled for Java 21.
On this Mac, JDK 21.0.13 was installed alongside JDK 17; the Android toolchain did not change.
Verification: clean combined debug run, 101 tasks executed, Server 172 tests / 33 suites and Phone
258 tests / 54 suites, no failures or skips. Lint: zero errors, 6 Server and 27 Phone warnings.
Original fixtures cover embedded FLAC Enhanced LRC, Unicode, duplicate stamps, signed offsets,
square-bracket inline timing, bad optional timing, and backward seeks; no commercial lyrics are stored.

Both debug APKs have the existing permanent update certificate and pass v2 signature and 16 KiB
ZIP-alignment checks. Outputs remain app/build/outputs/apk/debug/app-debug.apk and
phone/build/outputs/apk/debug/phone-debug.apk. The package/version/minSdk/targetSdk metadata matches
the previous debug checkpoint. No release build or upload was made.

Device verification is still open: update both debug APKs together over the matching signed
baseline, without uninstalling; verify the Mornye-edited Sān-Z track and ordinary lyrics on the
player/phone, including pause and seek. The exact embedded tag on that track was not obtained.

## Lyrics / Player presentation — unreleased (2026-11-05)

Branch `codex/lyrics-prototype`, base `ae0a41a`. Phone UI only; Server/API, format readers,
encoding, connection/pairing, service-owned lyrics cache and receipt-time playback anchor are
unchanged. Versions remain Server `0.11.0`/14, Phone `0.8.0`/17. No release, commit or push.

Implemented:

- The previous active color was 84% neutral gray. It now preserves a visible artwork hue as a
  luminous pastel, with a pure dark-background contrast guard and a light neutral fallback. It
  reuses the already-delivered palette. Smaller gray surrounding/past rows, wrap/follow and
  existing phrase motion remain.
- Ready plain text alone gets the localized **Lyrics are not synchronized** / **Текст не
  синхронизирован** notice in a separate wrapping footer. It is absent for loading, errors,
  missing text and timed lyrics before the first timestamp. Technical captions stay absent.
  Both lyrics scrollbars and fast-scroll indicators are disabled; scrolling/fling/seek stay enabled.
- Lower control order is Queue / Previous / Play-Pause / Next / artwork-text. Targets are
  48/54/64/54/48 dp, with four equal flexible gaps: 268 dp fits inside the 284 dp available on a
  320 dp screen. Play-Pause stays centered; rating/Like/Dislike/Shuffle also have 48 dp targets.
  Artwork remains the flexible height region, not a new scrolling Player page.
- The text/artwork icon uses an actual reversible stroke/frame morph through the existing motion
  drawable/button family, not resource swapping or icon cross-fading. Current-progress retargeting,
  replay/restore endpoint, stop/detach, reduced motion and actual-mode accessibility are retained.
  Toggling ready text does not invalidate/reload the service result.
- The existing QueueActivity is a translucent vertical auxiliary surface. Only Queue content
  translates (320 ms entry / 280 ms exit, proportional on reversal); fixed chrome stays outside it.
  The shared navigation coordinator handles Back, mini-player and tab exits once, without adding a
  horizontal tab transition. Selection Back still clears selection first. A launch gate rejects
  double taps, stale completions cannot close a newer state, and departing content is not reset
  to y=0 before its window disappears. Disabled animations apply immediately.
- Queue's stationary backdrop is captured only from Player content, excluding navigation/chrome,
  downsampled to at most 320 × 320 pixels (~400 KiB retained), then blurred off-main in three
  bounded passes. No OEM window-blur support, new dependency, image analysis, disk persistence,
  polling or runtime is required. The snapshot is released on return/destruction and retained
  across Queue recreation. An unavailable capture/process-restored task has a readable dark
  fallback; a new normal open recaptures. Queue paging, entry identity, current matching, selection
  and Add to Queue data paths are unchanged.

Verification:

```text
clean :app:testDebugUnitTest :phone:testDebugUnitTest
:app:lintDebug :phone:lintDebug :app:assembleDebug :phone:assembleDebug
```

- One final combined pinned-wrapper run: **BUILD SUCCESSFUL**, 16 s, all **101 tasks executed**.
  Server **169/169** tests / 33 classes, Phone **256/256** / 54 classes: **425 total**, zero
  failures/errors/skips. The earlier focused Phone run passed 30 tests; no full/clean run was
  repeated. New tests cover hue/contrast/fallback, notice states including before the first
  timestamp, morph endpoints/current-progress reversal/replay/reduced motion, 320 dp control
  geometry, fixed Queue chrome, single launch/dismissal/stale generations, selection Back and
  bounded/cancellable blur. Existing metadata/control/Web UI, lyrics/cache/seek/anchor,
  navigation/Library/Search/Queue/transport regressions also pass.
- Both debug lint tasks pass with zero errors: **6 Server / 27 Phone existing warnings**. Existing
  SDK XML-version, getAllNetworks and Gradle deprecation notices remain. No dependency/toolchain,
  Server, API, service, connection, cache or playback-anchor source was changed.
- APK manifests retain legacy IDs, min API 26 / target/compile 36, Server `0.11.0`/14 and Phone
  `0.8.0`/17, unchanged permissions and one expected foreground service per module. Phone's
  manifest change only assigns Queue its translucent/no-window-animation theme.
- Both debug APKs pass v2 signature verification with the existing permanent certificate
  (`c609934dae5ac333ca9f585c2078761d032b0a1d22e6a60348de34f8d28362f4`) and
  `zipalign -c -P 16 4`. The existing external debug-only signing init permits data-preserving
  updates; no release task or tracked signing configuration was changed.
- Phone: `phone/build/outputs/apk/debug/phone-debug.apk`, **5,555,396 bytes**,
  SHA-256 `f82c1c8c02eee2b31c3ac461f70f15c1e0482136d5a0d6d57988943ccfea81bf`.
  Server: `app/build/outputs/apk/debug/app-debug.apk`, **3,467,650 bytes**,
  SHA-256 `ba426c76f1759e46adbf5ca3c038418afa557828d5b32d1addbd16ef0de8e3bf`, exactly the
  `ae0a41a` debug binary. This UI update requires only the new Phone APK over that matching baseline.
- `git diff --check` passes. PROJECT.md, ROADMAP.md and this handoff are updated. No device
  installation/UI audit was performed; automated checks are not a visual or real-device result.

Manual checks — **not performed for this UI change**:

- [ ] Compact portrait screen and large font: all five controls/48 dp targets, rating/shuffle,
  seek/volume/insets remain accessible; Player does not scroll.
- [ ] Timed text: bright colored/neutral active phrase, gray past rows, wrapping, smooth follow,
  manual fling + Current line, timestamp seek; no scrollbar even during motion.
- [ ] Plain text: only the subtle unsynchronized footer; none in loading/error/no-text or the
  interval before the first synchronized timestamp. Footer never overlaps text/controls.
- [ ] Rapid text/artwork taps: morph reverses without jumps; selected/action/state descriptions
  agree; restore/rebind/screen-off retains mode/ready text without a new read or false animation.
- [ ] Queue open/close and quick repeated open/Back: one Activity, vertical reversal, stationary
  blurred background/fixed mini-player and bottom navigation, no horizontal slide/old-frame flash
  or list-position reset before dismissal. Check missing-backdrop fallback after process death.
- [ ] Queue selection Back first clears selection; toolbar/system Back dismiss alike; mini-player
  and all four tabs exit once; return/recreation/reconnect, pagination, duplicate exact play/current
  indicator and single/batch Add stay correct.
- [ ] System animations disabled (also during motion): immediate toggle/Queue endpoints, no stuck
  offsets; artwork, playback controls, mini-player and existing content-only tab transitions work.

The maintainer's earlier general confirmation is not evidence that this new matrix has passed.

## Lyrics completion — checkpoint ae0a41a (2026-11-05)

The following format/runtime implementation and verification describe `ae0a41a`, not the newer
Phone-only UI changes or current APK above. Its detailed format/device matrix remains open.

Branch `codex/lyrics-prototype`, base `12ddcd8`. The maintainer confirmed basic prototype reading
and display; this task implements the requested expansion, not a release. Server remains
`0.11.0`/14, Phone `0.8.0`/17, API `v1`. The expanded implementation is recorded as a local
checkpoint; no push, tag or release task was run.

Implemented changes and actual causes:

- Activity owned/cancelled the read in `onStop`, discarded ready text and reloaded when opened.
  Current-track prefetch now belongs to the existing controller/service, with a dedicated bounded
  executor separate from controls/artwork/Library. Repeated snapshots and UI listeners share one
  attempt/result. Eight ready entries use stable Server ID + underlying ID, not Queue entry IDs.
  Current ready text survives screen-off/rebind/brief reconnect; revisit TTL is five minutes.
  A replacement connection cancels an unfinished old HTTP generation but retains a ready result.
- Main is now a subscriber: closing text or stopping the Activity does not cancel the shared read
  or force loading. Mode is a separate private boolean; manual offset/follow state is identity-gated
  in service memory/saved state. Forget, Server change and access/settings generation clear text.
  Server additively publishes `lyricsAccessVersion`, persistent across restarts, on its folder/
  encoding changes and observed grant revocation through the existing access probe. No polling.
- The lyric list previously sat over a visible artwork background/clip and used uniformly small
  text. Artwork and lyrics are now siblings: text mode hides the whole artwork surface, including
  frame/image/shadow/clip. Active phrases are large, muted from the cached artwork palette;
  surrounding/past rows are smaller/gray, wrap without ellipsis and smoothly move/scale. Neutral
  fallback, reduced motion, manual scrolling and Current line remain. Technical captions are gone.
- Timestamped-row taps use the existing integer-second seek and pending/confirmed-position path.
  Milliseconds are floored (1250 → 1 s), invalid/out-of-duration values rejected. Exact displayed
  Server/occurrence/settings identity and live connection gate dispatch. No Play command is sent;
  scroll and untimed rows cannot seek. Shared receipt-time anchor remains the only playback clock.
- Server keeps same-basename external LRC priority and read-only SAF access. Added BOM UTF-16/32,
  conservative legacy models plus explicit Server encoding selection, Media3 ID3v2.2/3/4 USLT/SYLT,
  MP4 ©lyr and Ogg Vorbis/Opus LYRICS. SYLT MPEG-frame timestamps remain plain, never false ms.
  Metadata budgets, output limits, no-progress/deadline checks and cancellation/resource closure
  remain bounded. MP4 skips audio instead of copying/mapping it. No audio, tags or LRC are written.

The [full support/evidence matrix](PROJECT.md#formats-encodings-and-evidence) distinguishes
implemented field/encoding/timing from device verification. New fixtures contain original text,
not real lyrics/audio. Legacy encoding detection is statistical, not guaranteed: short/ambiguous
input returns `encoding_required`; an explicit choice reads Windows-1251/1252/KOI8-R. Unicode/BOM
has priority; a legacy fallback does not corrupt valid UTF-8. Invalid embedded encoding does not
incorrectly suggest that an LRC setting repairs an audio tag.

Dependencies were evaluated rather than claiming all Poweramp formats from a library name.
Selected Java pins: Media3 Extractor `1.10.1` (matching Phone), mp4parser `1.9.56`, VorbisJava `0.8`,
juniversalchardet `2.5.0`; SLF4J no-op `2.0.17` suppresses library diagnostic output. TagLib's native
wrapper lacks SYLT/budget hooks and adds ABI/toolchain cost; Jaudiotagger's complete readers require
paths rather than bounded SAF channels. Neither was added. APK native-entry count is zero. Server
grew from 500,677 to 3,467,650 bytes (about 0.48 → 3.31 MiB); Phone is 5,546,223 bytes. Full notices,
source links, MPL-1.1, EPL-2.0 and mp4parser NOTICE are included in Server assets and the repository.
No dependency source is modified; no native build/SDK upgrade is needed.

Verification:

```text
clean :app:testDebugUnitTest :phone:testDebugUnitTest
:app:lintDebug :phone:lintDebug :app:assembleDebug :phone:assembleDebug
```

- One final clean combined wrapper run: **BUILD SUCCESSFUL**, 18 s, 101 tasks executed.
- Server **169/169** JVM tests / 33 classes; Phone **243/243** / 52 classes; **412 total**, no
  failures/errors/skips. New coverage includes BOM/legacy/ambiguous encoding, all ID3 versions and
  declared strings, ms/frame SYLT, multi-page Ogg/Opus, UTF-8/UTF-16 MP4 after a >4 MiB audio block,
  malformed bounds/oversized metadata, cancellation/deadline, access-version/anchor preservation,
  cache TTL/LRU, dedup/stale/reconnect/Forget, paused seek/floor/bounds, palette and resource parity.
  Existing metadata/control/Web UI, Library/Search/Queue, transport/navigation/anchor tests pass.
- Earlier targeted tests found and fixed MP4 lookahead versus physical channel bounds and UTF-16
  generic-box verification behavior. The final read-only adapter avoids that data-dumping writer
  path. A legacy Auto fixture intentionally requiring explicit choice was retained as a safe
  ambiguity case rather than weakening confidence thresholds. No extra clean/full suites repeated.
- Lint: zero errors. Server **6 update advisories** (wrapper, pinned Media3/SLF4J/VorbisJava/charset,
  test JSON); Phone **27 existing warnings**. Existing getAllNetworks/Gradle deprecations remain.
  Pins are compatible/tested here, not represented as the newest versions.
- Both debug APKs assemble, retain min API 26 / target/compile 36, expected package IDs/versions,
  one foreground runtime each and no new storage/media permission. Scheme v2 signatures verify
  with the existing permanent certificate, and both pass `zipalign -c -P 16 4`. The same local
  debug-only signing init used for the checkpoint allows data-preserving test updates; no release
  signing/build configuration or publication is changed. Server's metadata dependency additions
  and generated license-asset task are the only new build work.
- Current APKs: `app/build/outputs/apk/debug/app-debug.apk`,
  `phone/build/outputs/apk/debug/phone-debug.apk`.
  SHA-256: Server `ba426c76f1759e46adbf5ca3c038418afa557828d5b32d1addbd16ef0de8e3bf`;
  Phone `d0c8774c7e2745f146a984c53992963480692dc11a90b2f63ef3c2ac7fef4db8`.
- `git diff --check` passes. No saved Bearer token, lyrics or private paths were read for a new
  agent device/API audit. No full new device matrix is claimed; the prior prototype audit below
  is historical.

Maintainer follow-up (2026-11-05): the expanded functionality works in ordinary use. This does not
individually confirm every format/encoding or lifecycle case below. Requested next presentation
changes are brighter artwork-derived active text, a subtle plain-text-only "Текст не синхронизирован"
notice, invisible lyrics scrollbars, moving the artwork/text toggle and Queue action into the
lower controls, a matching toggle morph, and bottom-up Queue opening/downward dismissal.
These presentation changes are not implemented in this checkpoint.

Remaining manual checks — **not individually confirmed for these APKs**:

- [ ] Real MP3 ID3v2.2/3/4 USLT/SYLT (ms and MPEG frames), FLAC, M4A/MP4, Vorbis and Opus files;
  Unicode BOMs, Windows-1251/1252/KOI8-R, ambiguous/short text with explicit fallback, missing and
  damaged tags, external-LRC priority. Add broader containers only after a supported reader/fixture.
- [ ] Small screen/large system font, long wrapped phrase, artwork-derived/neutral contrast,
  transitions and reduced motion; no residual artwork square/caption; controls/volume stay usable.
- [ ] Track change while reading, fast panel open before completion, background current-track
  prefetch with Main closed, stale track/Server/Queue-occurrence actions, no duplicate requests.
- [ ] Lock/unlock, tabs, recreation/rebind and reconnect: ready text/mode/manual reading retained,
  fresh highlight, no repeated read/loading flash; actual process death may reload.
- [ ] Paused/playing row seek, floor/bounds, forward/back seek and confirmation; no accidental tap
  during scroll and no seek from untimed rows; Current line resumes follow; return to artwork.
- [ ] Forget/Server replacement, grant revoke/regrant and encoding change, startup/foreground access
  probe, outside-tree track, removed SD, cancellation/oversize/time-limit errors and explicit retry.
- [ ] Unchanged pairing/transport, MediaSession, artwork/theme/swipes, Library/Search/Queue,
  mini-player/navigation and existing playback controls.

Known boundaries: local ExternalStorageProvider trees / lowercase same-basename .lrc; metadata
budgets can reject very large tags/directories. Other containers (APE/WMA/WAV/AIFF/DSF), Ogg FLAC/
Speex/chained lyric switching, MP4 mdta/protected media and encrypted/compressed ID3 are not
advertised. No instant external-edit/revocation event or word karaoke is invented. Current ready
text can outlive cache TTL until track/settings change; old-file revisits expire after five minutes.

## Local lyrics prototype — checkpoint 12ddcd8 (2026-11-04)

The following is historical checkpoint evidence. Its format limitations, test counts, APK hashes
and pending follow-up describe `12ddcd8`, **not** the expanded checkpoints/debug APKs above.

Branch `codex/lyrics-prototype`, based on local `main` at `bf39bba`. The maintainer approved the
extra Server-side read-only music-folder selection. Research and the prototype implementation
are now recorded as a local checkpoint, without a version change, push, tag or publication. The release above
remains the published baseline; these debug APKs are test candidates, not replacement releases.

Implemented:

- Same `RemotePlaybackService` and provider adapter resolve the current positive underlying
  `trackRealId` to its exact public path. No display-name guesses or Queue entry IDs as audio IDs.
- Server system folder picker retains read-only SAF grants for up to four local music trees;
  Forget releases them independently of pairing. No new manifest storage/media permission,
  all-files access, private Poweramp database, audio/tag/LRC writes, dependency or cloud service.
- Sidecar-first UTF-8/BOM LRC/plain text, then FLAC Vorbis-comment `LYRICS`. A bounded single
  worker/cache handles cancellation, current-track validation and resource closure. Limits: 5 s,
  128 KiB text, 1000 rows/timestamp expansions, 2048 characters/row, 4 MiB FLAC metadata/128 blocks,
  one exact adjacent directory of at most 4096 entries, 8 ready cache entries with 60 s TTL.
- Additive Bearer-only `GET /api/v1/lyrics?trackRealId=…`, strict current-ID selector, source/kind/
  nullable millisecond timestamps/status, no paths/URIs or text in playback snapshots. Old Server
  404 is a friendly unsupported state. Web UI cookie access and arbitrary file selectors are denied.
- Phone 48 dp artwork/text toggle in the existing artwork square, lazy text rows, timestamped-row
  highlight, smooth follow, manual-scroll suspension and explicit Current line. Uses the existing
  service-owned receipt-time playback anchor; no second clock or polling. View/reading state
  survives recreation/rebind without storing text. Track/Server/connection/generation checks and
  cancellation reject stale work. Loading/access/missing/unsupported/read-error/retry states and
  new EN/RU resources are implemented; Player controls, artwork caches and navigation remain.

Actual R4 evidence (Android 12/API 31, Poweramp `build-1031-bundle-play` / code `1031004`):

- Public rows expose exact `folder_files._id`, filename/folder, optional `file_path`,
  `has_lyrics_tag` and `lrc_files_id`. Paths on the removable SD use volume-relative representation.
  `/files/15512` is metadata: `content read` does not yield audio bytes.
- Installed a matching **debug** Server with the existing signing certificate via in-place update;
  application data stayed in place. Selected the SD Music folder in the real Android SAF picker
  and approved read access. The grant remained present across subsequent APK updates.
- Selected real track `15512` (`Polaris - Aftertouch.flac`) with the public play command:
  **Server process** reported `READY / embedded_flac / 49 rows / 4081 ms`. Earlier shell/header
  inspection found a 1743-byte UTF-8 `LYRICS`, 53 raw lines and 49 timestamps. No text was logged.
- Selected real track `12568` (`Spiritbox - Deep End.flac`): **Server process** reported
  `READY / sidecar_lrc / 3 rows / 2869 ms`. The existing same-basename sidecar is 84 bytes, five
  raw lines, two timestamps (`00:00.00`, `00:05.00`), info tags and an untimed row. It is a short
  sample, **not** proof of complete/correct lyrics or playback synchronization for that song.
- Found and fixed an actual Android 12 issue: a nonexistent child document can throw during SAF
  tree validation before open. A bounded exact-parent lookup now distinguishes absence and allows
  the real FLAC fallback; no exception-message parsing or library scan. Cold reads cost 2.9–4.1 s.
- Final debug update retained the music grant and again read `12568` as local LRC (3 rows,
  2933 ms). Actual negative cases: FLAC `15566` without text → `NOT_FOUND` (2482 ms); MP3 `55`
  without sidecar → `UNSUPPORTED` (119 ms); Forget folder access → the access-required message,
  not false absence (`ACCESS_REQUIRED`, 14 ms). Re-selected the same SD Music tree through SAF;
  `12568` again returned `READY / sidecar_lrc / 3 rows / 2611 ms`. The grant is restored.
  Changing the track during an active read cancelled the old read and showed the controlled
  stale-track message instead of accepting its result.
- No tags, audio, LRC or library settings were modified. Test playback was paused afterwards.
  This is a lyrics-only audit, not a rerun of the historical build-1025 release matrix.

Official Poweramp API `38a42f3` exposes path/identity/availability, not a confirmed local-text
readback API. ID3 USLT/SYLT (including non-ms SYLT timestamps), MP4 `©lyr` and Ogg were researched
but are **not implemented/device-verified**. The evaluated native TagLib wrapper was not added.
Sources, LRC rules, API details and access restrictions are in
[PROJECT.md](PROJECT.md#local-lyrics--unreleased-2026-11-05).

Verification completed in one final combined wrapper run:

```text
clean :app:testDebugUnitTest :phone:testDebugUnitTest
:app:lintDebug :phone:lintDebug :app:assembleDebug :phone:assembleDebug
```

- Server: 159 JVM tests / 31 classes; Phone: 236 tests / 51 classes; zero failures/errors/skips.
  Includes metadata/control/Web UI, paging/Queue/Search/transport regressions and new strict lyrics
  query, LRC/BOM/offset/duplicates/limits, original FLAC fixtures, cache TTL/LRU/access invalidation,
  active cancellation/timeout closure, Bearer/cookie/selector HTTP tests, parsing/line selection,
  shared-anchor pause/seek, stale identity and cancelled HTTP work; Phone resource parity passes.
- Both debug lint tasks pass, zero errors. Two new English counter wording warnings were fixed,
  followed only by `:app:lintDebug :app:assembleDebug` (no repeated clean/full suites). Remaining:
  Server 2 dependency/tool-version warnings; Phone 27 existing layout/resource/tool warnings.
- Both clean debug APKs build; manifests retain min SDK 26 / target 36, legacy IDs, service counts
  and original permissions. Versions stay Server `0.11.0`/14, Phone `0.8.0`/17. APK v2 signatures
  and alignment pass. A temporary local Gradle init script uses the configured existing signer for
  **debug** updates; no tracked signing/build configuration or release task was changed.
- Debug outputs: `app/build/outputs/apk/debug/app-debug.apk` and
  `phone/build/outputs/apk/debug/phone-debug.apk`. Install both for the prototype route/UI.
- Final APK SHA-256: Server `34bc4d1961e201f5f2dd9c9bbe385f9d25db864fc220b0f006dd14d35ced6407`;
  Phone `60261ec718fcbcec24c7c410550a9594b26f206bef162730b92e1cfdb457a07f`.
- `git diff --check` passes. No release build or publication was run.

Maintainer follow-up (2026-11-04): basic end-to-end lyrics functionality works on Phone. Broader
track/format coverage still needs testing; this is not confirmation of every case below. Reported
follow-up work is broader format/encoding support, artwork-derived animated typography without
the artwork square or source captions, current-track prefetch, service-owned ready-text retention
across screen-off/rebind, and timestamp-row seeking. These are not implemented in this checkpoint.

Remaining manual matrix — **not marked passed**:

- [ ] Remaining storage checks: cancel/deny picker, external permission revocation, process restart,
  outside-tree track, malformed/oversized input, removed SD and large-directory/time-limit errors.
- [ ] Phone: artwork/text transition, typography and readable current row; timed/plain modes,
  manual reading + Current line, Back/recreation/rebind, reduced motion and accessibility.
- [ ] Phone playback: pause/resume, forward/back seek, external change (including Queue duplicates),
  stale response after track/Server change, reconnect, background/screen-off and return.
- [ ] Existing controls/seek/volume, artwork/theme/swipes, mini-player/navigation, Library/Search/
  Queue, MediaSession and transport still work while entering/leaving lyrics.

During the agent's device audit only R4 was connected; no saved Bearer token was read and no
direct HTTP device test is claimed. The maintainer subsequently confirmed basic Phone operation
with the prepared APKs, separately from that audit.
Precise karaoke timing is not promised: the upstream Poweramp position is second-granularity. Other
document providers, streams/CUE, non-UTF-8 LRC, ID3/MP4/Ogg and broader Android/OEM coverage remain
outside this prototype. No Phone manual matrix is marked complete.

## Connection policy and recovery — completed implementation

Implementation was committed as `ee6795a` (`feat(phone): add transport preferences and resilient
reconnect`) on `codex/connection-policy`, based on `main` at `d4f8733`. The maintainer confirmed the
complete manual matrix on 2026-11-03. The published update advances only Phone to `0.8.0` / code 17;
Server source and build configuration are identical to the previous release.

Confirmed source-level causes and fixes:

- Hard-coded LAN-first callbacks destroyed Direct before authenticating LAN. Three saved modes
  (`LAN_ONLY`, default `LAN_PREFERRED`, `DIRECT_PREFERRED`) now govern automatic selection, manual
  selection, pairing, and recovery. A bounded replacement probe keeps the working socket until its
  replacement supplies a valid snapshot. Direct preference keeps a healthy LAN fallback to avoid
  oscillation; a new explicit policy/manual action can retry the preferred path.
- Repeated recovery callbacks reset fallback timers; same-address WebSocket failures retried
  forever while Wi-Fi remained up. Earlier recovery deadlines now win. Confirmed LAN loss skips
  the initial grace; two failures or 15 seconds after first failure consider alternatives and
  quarantine the failed endpoint for 60 seconds. NSD failure/loss does not replace a healthy status.
- NSD could report a P2P-interface address as LAN. Public NSD Network (API 33+) or a verified
  on-link infrastructure route (26–32) identifies LAN; LAN HTTP/WebSocket traffic binds to that
  Network. Group existence alone never confirms a connection.
- HTTP Upgrade without a snapshot had no overall deadline, and a missing P2P action callback
  bypassed negotiation timeout. First-snapshot deadline is now 25 seconds total (existing 5-second
  TCP + 10-second upgrade + 10-second snapshot allowance); P2P's existing 30-second timer starts
  before its action callback. The 20-second idle Ping plus 20-second reply timeout is unchanged.
- Pending/confirmed socket tokens and P2P operation/channel generations reject stale callbacks.
  Group release precedes a replacement negotiation. One dropped-group recovery is allowed, but a
  rejected/timed-out negotiation requires explicit retry. API-only Direct failure can reuse its
  verified group after Server restart. Queued commands check generation before dispatch, and no
  Queue-add or other mutation is replayed after ambiguous network failure.
- Player devices has two transport actions, confirmation for LAN under Direct preference, a
  temporary manual priority, a 60-second attempt bound, safe failure reasons, and current-transport/
  concurrent-operation gating. Cancelled confirmation leaves the runtime untouched. Network
  failures retain pairing; authentication rejection requests Re-pair without deleting stored data.
- Settings has persisted transport switches and Developer mode (off by default). One typed safe
  event reaches both Logcat and the optional process-memory buffer (100 one-line entries). Off
  clears/stops collection; the log dialog snapshots on Refresh, preserves reading offset, and
  includes Clear/Close. No disk logs, secrets, raw exceptions, polling, or new runtime are added.

Earlier implementation verification (2026-10-25, before the release version bump):

```text
./gradlew clean :app:testDebugUnitTest :phone:testDebugUnitTest \
  :app:lintDebug :phone:lintDebug :app:assembleDebug :phone:assembleDebug
```

- Server **147/147**, Phone **221/221**, total **368/368**, zero failures/errors/skips. This includes
  new policy/manual-priority/fallback/attempt-token/deadline/buffer tests and real loopback tests
  for an upgraded socket without a snapshot and an ambiguous Queue-add disconnect without retry.
- Both debug lint tasks pass: Server has 2 warnings and Phone 27 warnings, zero errors. Build output
  also notes the API-26-compatible initial `getAllNetworks()` seed is deprecated, existing Gradle
  deprecations, and the installed command-line tools' SDK XML-version advisory.
- Both clean debug APKs build. Follow-up checks were limited to Phone test/lint/assemble after
  review corrections for old-LAN loss during a new probe, queued pairing cancellation, P2P channel
  release on shutdown, and interrupted negotiation without repeated approval. Safe diagnostic
  reason/duration fields were also rechecked. All passed; no further Server run was needed.
- APK manifests retain min API 26, target/compile 36, Server `0.11.0` / code 14, Phone `0.7.0` /
  code 16, and the existing single runtime service in each application. Both APKs verify with
  Signature Scheme v2 and Android Debug certificate SHA-256
  `4d2c7c0d0f8f2b81495d62884a96f361650573d8e99635a6f8cc754e36ec6265`;
  both pass `zipalign -c -P 16 4`.
- `git diff --check` passes. Server source, manifests, API `v1`, version declarations, release APKs,
  release tags, and published assets are unchanged.

Physical timing measurements are not yet available; the times above are nominal source/protocol
bounds and Android suspension can delay callback delivery. The loopback test's injected 500 ms
first-snapshot deadline completed in about 504 ms; this is JVM evidence, not a screen-off/OEM timing
claim. The maintainer subsequently confirmed the complete functional device matrix below;
no quantitative physical timing results were supplied.

### Direct-preferred reconnect regression (2026-10-27)

- The reported Server stop/restart regression is explained by two source paths:
  `handleSocketFailure()` called `unavailable(DIRECT)`, immediately allowing LAN even with a usable
  verified group; the first LAN snapshot then stopped Direct and correctly—but prematurely—held
  that fallback. Earlier fallback permission was not cleared by confirmation, and timeout-set
  `directSuppressed` could survive indefinitely into later automatic recovery.
- A confirmed-path loss now starts one fresh 60-second `DIRECT_PREFERRED` recovery window. A
  repeated socket/group callback cannot reset it or release LAN early. Confirmation ends the
  cycle and clears its fallback state. Manual priority, `LAN_ONLY`, and `LAN_PREFERRED` remain
  covered by targeted regressions.
- With a usable verified group, API recovery keeps the existing 1/2/4/8/15-second backoff during
  that window instead of applying the generic two-failure/15-second endpoint quarantine. It does
  not renegotiate Android. Group loss uses the existing bounded P2P recovery instead. Expiry opens
  LAN fallback; a retained group is released only after LAN supplies a valid snapshot.
- If still disconnected after expiry, a later matching endpoint discovery or the existing
  60-second cooldown retry starts a new bounded cycle, clearing transient suppression and old
  rejection of the reusable Direct endpoint. No new cycle starts while connecting or healthy.
  Terminal permission/negotiation/manual-switch failure is tracked separately and still requires
  user retry, including a failure delivered while transient fallback suppression is active.
  Healthy confirmed LAN fallback is not repeatedly displaced.
- Safe diagnostic reasons now distinguish `RECOVERY_DIRECT_PRIORITY`, `RECOVERY_REUSE_GROUP`,
  `RECOVERY_DISCOVER_DIRECT`, `RECOVERY_LAN_FALLBACK`, `RECOVERY_SELECT_DIRECT`, and
  `RECOVERY_SELECT_LAN`. No endpoint, credential, payload, or raw exception is logged.
- Targeted verification only (the earlier full run above was not repeated): `ConnectionPolicyTest`,
  `DirectPreferredRecoveryTest`, `WifiDirectRecoveryPolicyTest`, and `TransportRecoveryPolicyTest`;
  **24/24** tests, zero failures/errors/skips; `:phone:assembleDebug` and `git diff --check` pass.
  No clean, lint, Server tasks, full suites, release tasks, API or version changes were made for
  this correction. The existing connection-policy work was preserved and is now committed.
- Device verification is **maintainer-confirmed on 2026-11-03**, including the complete manual
  matrix and the reported Server stop/restart correction. Final signed-candidate checks remain
  separate from this implementation validation.

### Manual connection-policy matrix — passed 2026-11-03

- [x] All three modes with both transports available; persistence after process restart.
- [x] LAN loss, immediate allowed fallback, return home/new DHCP address, and no P2P-as-LAN label.
- [x] Server unavailable with Wi-Fi still up; bounded alternatives; Server stop/restart.
- [x] Direct group loss versus API-only loss; recovery and no repeated approval prompts.
- [x] Both manual switches, Direct-preferred LAN confirmation/cancel, temporary priority and failure.
- [x] Policy changes during discovery/negotiation/probe; Forget/Stop; no stale status or callbacks.
- [x] Nearby permission denial, Wi-Fi/Location off, approval refusal/timeout, and explicit retry.
- [x] Background, screen-off/paused playback, rebind, and saved settings after restart.
- [x] Developer mode on/off, 100-entry eviction, safe fields, Refresh reading offset/end, Clear.
- [x] Queue-add interrupted after delivery: one factual result, no automatic second append; playback,
  MediaSession, Library/Search/Queue, pairing, and Web UI regressions.

### Phone 0.8.0 release artifacts — built and verified 2026-11-03

The clean combined pipeline documented in `RELEASING.md` passed from application-source commit
`9616976a16a8cdf1daf91f3515807b9c7fc6e8bc` in 30 seconds (153 tasks, 152 executed):

- Server debug: **147/147** JVM tests.
- Phone debug: **230/230** JVM tests.
- Phone release: **230/230** JVM tests.
- Total: **607/607** executions, zero failures, errors, or skips.
- Both debug APKs and the release-signed Phone APK assembled successfully.
- Server debug lint: zero errors, 2 warnings. Phone debug/release lint: zero errors, 27 warnings
  each. Existing `getAllNetworks()`/Gradle deprecations and the installed SDK XML advisory remain.
- Phone package `dev.r4remote.poweramp.phone`, `0.8.0` / code 17, min API 26, target/compile 36.
  The manifest retains one `PhoneConnectionService` with `connectedDevice|mediaPlayback`.
- Both bundle APKs verify with Signature Scheme v2 and the same permanent RSA-4096 release signer;
  its SHA-256 fingerprint matches the public Phone `0.7.0` certificate and the historical record
  below. Both pass `zipalign -c -P 16 4`.
- Debug APK signatures/alignment also pass, with the existing Android Debug certificate.
- Server source, root build files, and wrapper are identical to the public source tag. The reused
  Server is byte-for-byte the previous public APK, embedding source `6bb22a8`.
- Phone SHA-256:
  `769b3c4fcaee35383df9fcccbc242a7663f2d4c62ec7b152e3bd65429131551c`.
- Server SHA-256:
  `6a2f1341e7b9e3ae356e954f613415ff41f8189522c4c4c96a161ac357361ed7`.
- Bundle: `outputs/release-0.11.0_phone-0.8.0/`, exactly two APKs, `SHA256SUMS.txt`, `LICENSE`,
  `THIRD_PARTY_NOTICES.md`, and `Apache-2.0.txt`. Checksum verification and all copy comparisons pass.
- No new screenshots were made; README explicitly identifies the retained Phone `0.7.0` screenshots.

The release is now published with these exact APKs. The complete implementation device matrix is
maintainer-confirmed; a separate itemized report for the final signed installation/smoke checklist
was not supplied, so no additional device results are inferred from publication. Documentation-only
follow-ups do not change the Phone APK-source revision or require another build.

## Implemented product

### Runtime, pairing, and connectivity

- One started-and-bound Server `connectedDevice` foreground service owns all Poweramp integration,
  state, HTTP/WebSocket API, Web UI, LAN NSD, and Wi-Fi Direct publication.
- One Phone `connectedDevice|mediaPlayback` foreground service owns discovery, pairing, network
  connections, reconnect, playback state, Library/Search/Queue requests, and one Media3 session.
- Initial pairing uses an address-free QR with stable Server identity and a short-lived one-time
  secret. Manual persistent Bearer-token pairing remains available for devices without a camera.
- Phone `0.8.0` makes transport preference configurable and adds bounded, authenticated recovery.
- Pairing identity is never an IP address. Activities do not own or restart either connection
  runtime.

### Playback and Android integration

- Play, pause, previous, next, absolute seek, shuffle on/off, ratings `0…5`, Like, and Dislike.
- Title, artist, album, artwork, codec, bit depth, sample rate, bitrate, source category, list
  position, playback state, duration, and locally extrapolated progress.
- Player-device `STREAM_MUSIC` volume state/control; Phone never decodes audio or changes its own
  volume.
- One remote Media3 session supplies notification, lock-screen, and compatible Wear OS controls.
- Main Player has an artwork-derived dark theme, cached artwork swipe navigation, retargetable
  control motion, smooth progress, and a verified LAN/Wi-Fi Direct status indicator.

### Library

- Browse All tracks, Artists, Albums, plain/nested Folders, and Playlists through Poweramp's public
  ContentProvider; no Phone database copy is created.
- Server consumes one provider Cursor into a bounded immutable snapshot, closes provider resources,
  and serves lazy `1…100`-row pages through opaque continuation tokens. There is no fixed total-row
  ceiling; lists beyond 1000 rows are verified.
- Track and representative category artwork load lazily through shared bounded memory/disk caches.
- Exact current-track identity is shown for ordinary tracks and exact Queue occurrences; containers
  and ambiguous Playlist identities are never guessed.
- Track lists sort by Poweramp order, title, album, artist, duration, date added, or play count in
  either direction. Sorting applies to the complete snapshot before pagination.
- Loaded content, scroll state, navigation stacks, and sorting preferences survive applicable
  recreation, rebind, and same-Server reconnect paths.

### Search

- Global Search presents independent Tracks, Artists, and Albums sections with independent Show
  more/retry continuation and no artificial result ceiling.
- Comparison normalizes case, spacing, Unicode marks, dash variants, and standalone `and`/`&`;
  bounded Damerau-Levenshtein fallback handles one or two plausible Artist/Album typos.
- Multi-artist membership uses Poweramp's public `multi_artists` relation, so solo and collaboration
  tracks browse under the canonical Artist and related Albums appear in results.
- Explicit `artist - track` and `artist - album` queries use the same verified relations. Track
  fuzzy matching remains intentionally disabled to avoid noise.
- Search has a one-tap clear action and a private removable 20-entry history shown only with focused
  empty input and a visible keyboard.

### Queue

- Queue is displayed in exact Poweramp provider order with distinct entry IDs for repeated tracks;
  an existing occurrence can be selected and identified exactly.
- Queue playback position is presented as `1/N…N/N` only for verified Queue state while API `v1`
  preserves the raw Poweramp value.
- Capability-gated **Add to Queue** works for one row or an ordered selection of up to 100 loaded
  track, Playlist-entry, or Queue-entry rows. Duplicate tracks and exact occurrences are preserved.
- Server revalidates the complete batch through public item URIs, serializes public Queue inserts,
  then sends one documented queue reload broadcast after any successful prefix. Adding does not
  start or change playback.
- Provider batch insertion is not transactional. Responses report requested/added counts and the
  first safe failure; Phone never automatically retries an ambiguous mutation or edits Queue rows
  optimistically.
- Queue removal, clearing, reordering, and Play Next are absent because the audited public Poweramp
  API exposes no supported external contract for them.

### Phone presentation

- Published Phone 0.8.0 has Player, Library, Search and Settings tabs. The unreleased Compose host
  retains Library, Search and Settings, expands Player from the shared dock, and opens Queue
  within the player scene.
- Compose lazy rows route taps, long-press selection and overflow independently, keyed by their
  exact track or occurrence identity. Search-history removal remains a separate action.
- English fallback and Russian resources cover screens, dialogs, scanner, accessibility, service
  notification, and metadata formatting. App language is System default, Russian, or English.
- Settings adds saved transport policy and optional Developer mode/View logs while retaining
  language, About, repository, license, and third-party-notice actions.

### Embedded Web UI

- The English dependency-free same-origin Web UI supports session login, playback, seek, rating,
  Like/Dislike, shuffle, artwork, metadata, and player-device volume.
- Library/Search/Queue remain Phone/API features; the Web UI has no partial library surface.

## Published 0.11.0 / 0.7.0 verification (historical)

### Signed release automation

The published application revision `6bb22a87c77a7563e4855b460c1507b00def1ecc` completed:

```text
clean
:app:testReleaseUnitTest        147/147
:phone:testReleaseUnitTest      211/211
:app:lintRelease
:phone:lintRelease
:app:assembleRelease
:phone:assembleRelease
```

- Total JVM executions: **358/358**, zero failures, errors, or skips.
- Both release lint tasks pass with zero errors. Server retains two dependency/tool update
  advisories; Phone retains 26 non-fatal layout/performance/RTL/resource/dependency suggestions.
- Server package: `dev.r4remote.poweramp`, version `0.11.0` / code 14.
- Phone package: `dev.r4remote.poweramp.phone`, version `0.7.0` / code 16.
- Both retain min API 26, target/compile API 36, one expected foreground service, and 16 KiB-aware
  ZIP alignment.
- Both verify with APK Signature Scheme v2 and one permanent RSA-4096 signer,
  `CN=Poweramp Remote Release`.
- Signing-certificate SHA-256:
  `C6:09:93:4D:AE:5A:C3:33:CA:9F:58:5C:20:78:76:1D:03:2B:0A:1D:22:E6:A6:03:48:DE:34:F8:D2:83:62:F4`.
- Candidate APK SHA-256:
  - Server: `6a2f1341e7b9e3ae356e954f613415ff41f8189522c4c4c96a161ac357361ed7`;
  - Phone: `5c7aa5ad089e2c6e45b444f2ec6f7e5857a068f63d5411b006412436aa137a8c`.
- Both APKs embed VCS revision `6bb22a87c77a7563e4855b460c1507b00def1ecc`.

### Real-device validation

The maintainer installed the exact signed published APKs over public Server `0.10.2` and Phone
`0.6.0` and confirmed the complete [`RELEASING.md`](RELEASING.md) matrix. The established test setup
uses a Hiby R4 on Android 12 for Server/Poweramp and a Samsung Galaxy S24 Ultra on Android 16 for
Phone.

Confirmed areas include:

- in-place version update and preservation of Server token/identity and Phone pairing/credential;
- Player, Player devices, Library, Search, Queue, Settings, About, language, insets, keyboard,
  navigation, Back, recreation, reconnect, background, screen-off, and restart behavior;
- All tracks/Artists/Albums/Folders/Playlists, long paging, artwork, sorting, exact playback, current
  indicators, empty/error/retry states, and unchanged Poweramp follow-on order;
- categorized Search relevance, punctuation/diacritic/typo handling, multi-artist membership,
  related Albums, structured queries, independent continuation, history, and no 1000-row limit;
- Queue empty/multi-page/duplicate behavior, exact entry playback, `1/N…N/N`, Queue exit, single
  and ordered batch additions, duplicate preservation, and refresh without playback restart;
- playback controls, rating/shuffle, volume, artwork transitions, MediaSession, notification,
  lock-screen, Wear OS, LAN, Wi-Fi Direct fallback/recovery, QR/manual pairing, and Web UI.

## Known limitations

- Local HTTP/WebSocket traffic is authenticated but not encrypted. Use only trusted networks and do
  not expose port `8765` to the internet.
- Pairing persistence stores one Server; multiple-player/client management is deferred until needed.
- Wi-Fi Direct behavior still varies by Android/OEM permissions, Location Mode, approval, and
  group-owner selection.
- Queue removal, Clear, Reorder, and Play Next are unavailable pending a separate public-API
  investigation. Local lyrics now include LRC/ID3/FLAC/MP4/Ogg and guarded legacy decoding under
  read-only SAF, with service-owned Phone prefetch/retention and row seeking. Basic operation of
  the expanded feature is maintainer-confirmed; the full format/device matrix remains open. Scoped Search
  is deferred.
- `bitRate` units and non-Queue `positionInList` index base remain Poweramp-defined uncertainties;
  API `v1` preserves their raw values.
- Library edit visibility is snapshot-based: Reload begins a fresh snapshot. A successful local
  Queue add invalidates only Queue and triggers its fresh load.
- Broader Android vendor/Poweramp version coverage remains useful but is not a blocker for the
  validated release.

## Publication completed and next work

The maintainer pushed `main`, created `server-v0.11.0_phone-v0.8.0` at `9616976`, and published
the six bundle assets. The local bundle remains `outputs/release-0.11.0_phone-0.8.0/`; Server keeps
source revision `6bb22a8`. No release-preparation work remains active for this version.

Priorities agreed on 2026-11-04:

- Near-term Phone UI: verify dock expansion and browse restoration on the redesign branch.
  Direct navigation from arbitrary tracks to their exact Album/Artist remains separate.
- Near-term lyrics: validate the implemented format/encoding, artwork-derived typography,
  prefetch/retention and timestamp-row seeking on actual devices; complete the matrix above and
  decide whether additional containers/fields are needed.
- Advanced Queue control remains essential and requires its own supported-API audit.
- Repeat controls are retained at lower priority; a Poweramp-owned sleep timer is optional and
  low priority for the primary walking/pocket-player use case.
- Multiple players, Server-side client management, and speculative diagnostics expansion are
  deferred. Scoped Search remains for later; transport encryption is useful but not urgent.

The navigation redesign and lyrics are unreleased. Repeat and timer remain planned. Published
Phone `0.8.0` behavior is unchanged.
Other suggestions require discussion.

Future implementation order is maintained in [`ROADMAP.md`](ROADMAP.md); durable architecture and
protocol contracts are maintained in [`PROJECT.md`](PROJECT.md).
