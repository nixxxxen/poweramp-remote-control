# Phone UI migration

The app remains a remote for the DAP, not a local audio player. Preserve its artwork-driven
palette, localized controls and information hierarchy, and change the feel of their transitions.
The original `codex/compose-ui` checkpoint is `2f25a89`, based on lyrics checkpoint `72c18d5`.
On 2026-12-04 the tree was already clean; `codex/phone-ui-redesign` was created from `2f25a89`,
preserving both without merging into main. No Server, API, connection, pairing, MediaSession,
playback clock, or lyrics format changes belong to this migration. The target below is planned,
not an assertion that the first slice is a completed new UI.

## References and decisions

- [Mochy](https://github.com/realidkroo/Mochy-Music) uses native Kotlin and Compose. Its
  [artwork scene](https://github.com/realidkroo/Mochy-Music/blob/main/app/src/main/kotlin/com/mochyy/mochymusic/ui/player/MorphingCover.kt)
  keeps one cover around through compact/full/lyrics transitions and reads the moving geometry in
  layout or draw scopes, rather than rebuilding the player for every frame. Reimplement this
  pattern independently; the project is GPL-3.0 and no Mochy source or assets are copied.
- [Mornye](https://github.com/mornyeapp/Mornye) separates Flutter presentation from Rust services.
  Its [release notes](https://github.com/mornyeapp/Mornye/releases/tag/v5.4.5) show an expanding
  mini-player, different behavior under reduced motion, and haptics only at gesture commitment.
  Its [changelog](https://github.com/mornyeapp/Mornye/blob/main/CHANGELOG.md) distinguishes visible
  word motion from off-screen work. Use it as a behavior reference, not a code dependency.
- [Symfonium](https://support.symfonium.app/t/missing-songs-on-jellyfin-10-9-nightly/2038) is
  closed source; take reference from its readable panels and one-handed navigation, not its internals.
- [Accompanist Lyrics UI](https://github.com/6xingyv/accompanist-lyrics-ui) is independent of
  the parser we use on Server. The source audit below supersedes assumptions about an earlier RC:
  assess the actual published artifact and its consumer requirements before adoption. Keep word
  timing, backing-text rendering, seek and reduced motion regardless of renderer choice.
- See [Compose migration guidance](https://developer.android.com/develop/ui/compose/migrate/strategy)
  and [shared elements](https://developer.android.com/develop/ui/compose/animation/shared-elements).
  Mini/full artwork should eventually live in the same scene because View-to-Compose shared
  elements are not available. Keep the existing bounded bitmap blur for now; avoid a live blur
  dependency or an Android SDK floor change.

## Historical first slice — checkpoint 2f25a89

All four destinations use the same Compose tab bar with 48 dp+ targets and localized semantics.
The shared mini-player and the full player's title/artist/album are native Compose surfaces.
Only confirmed metadata changes run the text transition; the old artwork/lyrics and playback
controls remain in place. The mini-player uses the same service-owned artwork and command hooks.
Queue uses a Compose toolbar for browse/selection mode and a lazy, occurrence-keyed Compose list.
The existing row View is retained through AndroidView, including single tap, long press, add menu,
thumbnail cache, and the exact currently playing indicator. The Java screen still owns pagination,
retry, selection, and commands. The queue is still an auxiliary activity in this slice. Its
motion uses a retargetable spring over a stationary backdrop; the existing Back and destination
gate remains authoritative and reduced motion settles immediately.

## Verification and paired preview

JDK 21, Kotlin and Compose compiler 2.2.21, Compose BOM 2025.10.01, Android SDK 36,
minimum API 26. Both JVM suites passed (174 Server, 260 Phone), both lint tasks completed
without errors, and the Phone debug APK built with the same permanent update certificate.
APK v2, four packaged ABIs and 16 KiB ZIP alignment were verified. The Phone APK is roughly
13 MiB rather than 5.6 MiB; Compose brings in the official AndroidX graphics-path runtime.
The Server APK was not rebuilt or changed. No physical-device UI verdict is claimed.

Local ignored files for an in-place comparison:
- outputs/compose-ui-baseline-72c18d5/phone-debug.apk
- outputs/compose-ui-preview/phone-debug.apk

## Remaining migration and parity gates

| Surface | Plan | Must keep |
| --- | --- | --- |
| Player + mini-player | One persistent Compose scene, a shared artwork node and sheet anchors. Adapt confirmed snapshots and commands, not a second player model. | Cover swipes; artwork colors; title/artist/album and metadata; seek, volume, rating, like/dislike, shuffle; device availability; mini controls; accessibility. |
| Queue | Move the existing list/commands to the persistent scene as an overlay; retain occurrence IDs and lazy list state. | Press Back mid-open then reopen; paginate, select, enqueue, retry and restore the exact scroll position; no duplicate command or stale page. |
| Lyrics | Embed the existing LyricsPanel when first migrating the player, then compare any new renderer against it. | Plain, line and word sync; separate backing text; shared clock; seek, pause, scroll/restore and reduced motion. |
| Library + Search | Stateful Compose navigation with stable list keys and separate list/query viewports. | Search cancellation, filters, artist/album/playlists/folders, pagination, current-track indicator, multi-select and add. |
| Settings and pairing | Adapt persisted preferences and existing device actions. Keep QR and platform permission flows separate until exercised. | Same app ID/disk state, manual connection and QR pairing, transport and recovery, existing EN/RU strings, retention and accessibility. |
| Backend and external surfaces | No migration planned. | Keep Poweramp intent handling, Server APK, Web UI, remote service, MediaSession/notification/watch controls, caches and API v1. |

When testing performance, use the same queue and playback on the same handset in two release-like
builds. Open, press Back during motion, reopen immediately, scroll and add one known track.
Record visual continuity, actual tap behavior and whether reduced motion settles in one frame.
[FrameTimingMetric](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)
can compare the P95/P99 frame overrun on Android 12+ if a numerical comparison is useful.

## Source audit — 2026-12-04

Public source files were read, not only screenshots/READMEs. Revisions make the observations
reproducible; reference version pins are not upgrade recommendations for this app.

- Mochy `c69043612626defefabbbc1a1829a30774c6bcdf`:
  [MorphingCover](https://github.com/realidkroo/Mochy-Music/blob/c69043612626defefabbbc1a1829a30774c6bcdf/app/src/main/kotlin/com/mochyy/mochymusic/ui/player/MorphingCover.kt),
  [BottomSheetPlayer](https://github.com/realidkroo/Mochy-Music/blob/c69043612626defefabbbc1a1829a30774c6bcdf/app/src/main/kotlin/com/mochyy/mochymusic/ui/player/BottomSheetPlayer.kt),
  [dependencies](https://github.com/realidkroo/Mochy-Music/blob/c69043612626defefabbbc1a1829a30774c6bcdf/gradle/libs.versions.toml).
  Native Compose, shared mini/full/lyrics geometry, layer/layout-scoped progress and retargetable
  motion; Coil, Material3 and custom drawing are building blocks, not one magic animation engine.
  Its alpha Material3 pin is not automatically suitable here. GPL-3.0 source/assets are not copied.
- Mornye `4907776908cbcc88063a94336c9ebc0bf5d05a0a`:
  [AppMotion](https://github.com/mornyeapp/Mornye/blob/4907776908cbcc88063a94336c9ebc0bf5d05a0a/lib/theme/app_motion.dart),
  [MiniPlayer](https://github.com/mornyeapp/Mornye/blob/4907776908cbcc88063a94336c9ebc0bf5d05a0a/lib/widgets/mini_player.dart),
  [lyric motion](https://github.com/mornyeapp/Mornye/blob/4907776908cbcc88063a94336c9ebc0bf5d05a0a/lib/widgets/lyric_scroll_motion.dart),
  [word sweep](https://github.com/mornyeapp/Mornye/blob/4907776908cbcc88063a94336c9ebc0bf5d05a0a/lib/widgets/player_lyrics_word_sweep.dart).
  Flutter/Riverpod UI and Rust backend; unified motion specifications, mini-player geometry handoff,
  visible-row spring displacement and reduced motion. Adopt the interaction principles independently,
  not Dart/Rust or its local playback clocks. Root license is LGPL-3.0, not MIT.
- Official Jetcaster `924e1b5587f54f1a8b48c39aee0f30c2f503f97d`:
  [Home](https://github.com/android/compose-samples/blob/924e1b5587f54f1a8b48c39aee0f30c2f503f97d/Jetcaster/mobile/src/main/java/com/example/jetcaster/ui/home/Home.kt).
  Lifecycle-aware state collection, shared theme/scaffold and state-driven screen composition;
  reference architecture only, not a replacement playback backend.
- Lyrics UI `80be3874120ce2e01883f212729e30ffb5d1feb7`:
  [module build](https://github.com/6xingyv/accompanist-lyrics-ui/blob/80be3874120ce2e01883f212729e30ffb5d1feb7/src/build.gradle.kts),
  [versions](https://github.com/6xingyv/accompanist-lyrics-ui/blob/80be3874120ce2e01883f212729e30ffb5d1feb7/gradle/libs.versions.toml).
  Candidate Compose renderer, separate from the existing Core 0.5.1 parser. Audited source builds
  with compile SDK 37 and a newer Kotlin/AGP line. Check published consumer metadata/API separately;
  neither drop-in compatibility nor a mandatory app SDK increase follows from source build pins.

Symfonium is a visual reference, not an inspected UI source repository. Its author
[describes it as not open source](https://support.symfonium.app/t/missing-songs-on-jellyfin-10-9-nightly/2038);
do not invent its rendering stack. Official
[shared-element guidance](https://developer.android.com/develop/ui/compose/animation/shared-elements)
does not provide View-to-Compose shared elements. A mini-player Compose island cannot automatically
morph into an artwork View in another Activity: use a common Compose scene/transition scope or
implement measured geometry independently. This does not require rewriting the backend.

## Repository audit and complete migration target

At `2f25a89`, five `AbstractComposeView` components sit in the old Activities; several create
separate MaterialThemes. `ComposeQueueList` is LazyColumn around BaseAdapter `getView()` rows in
AndroidView, not a native Compose Queue. Main (1666 lines), LibrarySearch (2182), Queue (928),
Settings, Player devices and About still own presentation/screen state. Counts are an audit
snapshot, not performance evidence. No physical visual/performance verdict is claimed.

Target one native Kotlin/Compose presentation host and app theme, Library/Search/Settings routes,
a persistent mini/full player scene, and coordinated Queue/device/secondary surfaces. Scanner and
system permission flows may remain separate. Extract Activity screen state into presentation
holders; reuse pagers, request/identity gates, preferences and commands. A lifecycle-aware service
adapter exposes immutable models/actions and replays the original PlaybackUiSnapshot unchanged.
It must not issue commands, restart work or re-anchor playback as a recomposition side effect.

Replace the Player tab with upward expansion from mini-player; collapse/Back returns to the exact
browse/query/scroll state. Keep mini Play/Pause. Define unpaired/empty/disconnected launch behavior
before removing the tab: Library is a reasonable default and Player devices must remain reachable
without any mini-player. Queue becomes an in-scene vertical surface, not another task-stack hop.
Define Back priorities for modal/selection/Queue/player/browse layers explicitly.

Create coherent typography, spacing, shapes, artwork-derived contrast-safe colors, component states
and motion tokens before migrating all screens. Preserve this remote's identity, not a reference's
assets or its local/streaming features. Glyph morphs, shared artwork, metadata, sheets and list
transitions need deliberate behavior, not a generic fade applied everywhere.

Keep high-frequency progress/karaoke separate from navigation/list state. Read motion in appropriate
draw/layer/layout scopes, cache text measurement/paint resources, render visible content, and sample
the existing anchor rather than integrating another clock. Preserve pending seek/manual follow.
Existing bitmap/palette/thumbnail caches remain owners; a new image composable must not introduce
parallel network loads or credential-bearing keys. Retain API 26 with bounded graphics fallbacks.

### Completion boundary agreed on 2026-12-04

The maintainer explicitly requests a finished or nearly finished transition, not another foundation,
showcase Player or partial chrome slice. Internal stages are allowed; they are not the stopping
condition. All ordinary screens/routes must reach the new presentation, including Library, Search,
Queue, Player, lyrics, Settings, Player devices, dialogs/logs and About. Use native Compose list rows,
not BaseAdapter/ListView wrappers. Any retained View must be a named narrow platform/custom-drawing
leaf with a reason, not a whole old screen or LyricsPanel/ListView hidden under AndroidView.

In addition to the earlier parity table, preserve independent categorized Search continuations,
normalization/typos/structured queries, Search-to-container-and-Back state, keyboard-gated removable
history, long paging/sorting, exact current/Queue occurrence identity, duplicate/batch additions,
selection-first Back, all playback/volume/rating/shuffle/metadata controls, plain/timed/Enhanced LRC
word fill and backing vocals, prefetch/ready retention, row seek, notice/follow behavior, Settings
language/transport/logs, QR/manual pairing, re-pair/forget and notification entry. No unsupported
Remove/Clear/Reorder/Play Next actions. Keep EN/RU, insets/IME, 48 dp targets, compact/large-font
layouts, accessibility, reduced motion and screen-off/rebind/recreation/service independence.

Necessary compatible dependency updates are allowed. SDK-floor/architecture/license changes or
feature removal require a concrete decision, not an assumption. Check actual full UI continuity
and behavior, then run required pinned-wrapper verification once; a successful debug build is not
proof of smoothness. Do not benchmark unoptimized debug against optimized release. If no device is
available, leave visual checks open. Update implementation/evidence gates honestly; no merge,
release or push is authorized. The current task only researches/prepares this migration.
