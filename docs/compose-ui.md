# Phone UI migration

The complete migration is `de8e0b0` on `codex/phone-ui-redesign`, based on `ce22d59`. The branch retains
the enhanced-lyrics checkpoint `72c18d5` and first Compose slice `2f25a89`. The installed
application ID, private preferences, services and existing request formats are retained.
The migration ships with Phone `0.9.0` and Server `0.12.0` adds the local lyrics route.

## Gesture and lyrics corrections — 2026-12-11

The maintainer confirmed the `f4e3d68` interactions outside the five issues recorded at `ac61290`.
The follow-up in `b8244b3` changes only Phone presentation.

| Report | Implementation |
| --- | --- |
| 5. Blur after paused reopen | The new lyric list waits for its own viewport measurement and computes row focus from that layout. On API 31+ the draw cache owns the blur layer for each drawn row and applies an effect from the bounded radius cache. The existing scale layer no longer owns the blur effect. Manual and active rows stay sharp, plain lyrics have no blur layer, and API 26–30 retains the opacity fallback. |
| 6. Current line and idle return | Both actions request the same interruptible pixel scroll. It travels through intervening rows at long distances and targets the current confirmed line as it scrolls. A new text or confirmed anchor in ordinary following still takes the immediate path. Reduced motion also uses that path. The idle timeout stays at 3,000 ms after touch and fling. |
| 7. Swipe down on cover | An artwork-mode downward swipe can start on the cover or the top strip. The original gesture owner handles both. Lyrics still dismiss only from the top strip, and the central list retains scroll and seek gestures. |
| 8. Current line pill | The opaque background wraps the existing label with 11 dp horizontal and 4 dp vertical padding. The clickable Material surface retains its 48 dp interactive target. |
| 9. Mini-player title drag | The title and artist move within the clipped metadata area as the axis locks, with the marquee paused at its displayed position. A short or cancelled gesture settles to the center. A committed swipe continues in its direction and hands off to confirmed metadata keyed by track identity and the latest navigation generation. Failure, disconnect or an expired request releases the offset. |

Source inspection found that the old positioning coroutine could read the retained
`LazyListState.layoutInfo` before the new viewport was measured. It also read focus and assigned
`RenderEffect` in the same reusable transform-layer block. The reported problem can look
similar to intentional manual-reading focus, which has a Current line control. JVM checks
exercise successive viewport attachments at a fixed paused line and separately confirm the
manual-reading bypass. The underlying device rendering failure and any Android layer reuse
defect remain unconfirmed. See [STATUS.md](../STATUS.md#device-checks).

## Player gestures and reading — 2026-12-10

`9b80a15` fixes anchor rounding, separates lyric timing from slider presentation, establishes
contrast-safe theme inheritance and makes lyric reads recover safely. The maintainer confirmed
readable artwork-derived colors, stable automatic lyrics and no lag observed in the cases tried.
This is not a quantitative zero-error result or completion of every device/format gate below.

The scene locks one gesture to the location and mode at touch-down. Swiping up on the expanded
cover opens lyrics. Swiping down from the 48 dp top region hides lyrics or collapses the artwork
player, according to the starting mode. The lyric list keeps its scroll and seek gestures even
at the top. The chevron and artwork/text button provide the same actions without swiping.
System Back retains its existing priority. Dragging, reversing and settling use the displayed
cover and panel progress.

Horizontal mini-player swipes include the shared cover, metadata and Play/Pause region. Left
sends Next, right sends Previous, and the existing coordinator and connection gate handle each
command. Once motion crosses touch slop in a gesture region, the scene consumes the input in the
Initial pass through release so the dock or button cannot also register a tap. Queue, dialogs
and secondary screens block the scene's player gestures.
[Compose gesture propagation](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures)

The expanded player's top region contains only the collapse chevron. Library's landing screen,
Search and Settings keep their connection pills and Player devices links. Mini and full metadata
measure natural one-line width against the available width. Overflow moves at 22 dp/s and
holds 1.1 seconds at each end. The scroll direction follows the paragraph direction. Hidden
labels stop animating. With system animations off, each label is a single ellipsized line with
its full text exposed to accessibility.

An opaque Current line pill floats over synchronized rows while following is suspended. The
3,000 ms inactivity window begins once touch and inertial scrolling have ended. New manual input
invalidates the pending return. The timer belongs to the visible reading session and resumes
following the line at the current service-sampled position. Plain text keeps its unsynchronized
notice. Reading manually keeps all rows sharp. While following, visible inactive rows use a
bounded set of cached effects up to 2.2 dp, weighted by distance from the follow position. The
active row stays sharp. Android 12+ uses hardware layer blur. API 26–30 uses a subtle opacity
falloff with the same scale and color emphasis.
[Compose RenderEffect support](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/layer/GraphicsLayer#renderEffect())

JVM checks cover gesture-region ownership, command and click arbitration, reversible progress,
idle-return cancellation, metadata overflow and direction, focus and the existing timing anchor.
The maintainer subsequently confirmed the requested behavior outside the five follow-up issues
above; broader device coverage remains separate. See [STATUS.md](../STATUS.md).

## Interface

The library uses a neutral dark surface, large section titles, and compact rows or category
cards. The same spacing, typography, 48 dp actions and selection states carry through Search,
Queue and settings. The current cover supplies a contrast-checked accent and the background
colors of the expanded player. A root Surface supplies the theme's text color to each ordinary
screen. Artwork accents remain readable against the actual gradient during palette transitions.
File metadata keeps its fixed color families with a contrast floor. The same measured artwork
moves between the mini-player and the full player as the surface expands, and recedes into the
lyrics pane. Buttons morph continuously and the Queue sheet rises over a dimmed, stationary
player. Compose transitions use the system animation duration scale.

Library is the default landing screen. Its pairing card and connection pill lead to Player
devices, which is also reachable from Search and Settings. The unpaired full player shows a
pairing card. With a saved player
and no current track, the dock opens the idle player so its available controls and Queue remain
reachable. A notification opens the full player on the existing host. While reconnecting, the
dock retains available metadata, the status changes, and remote controls wait for confirmation.

Library, Search and Settings keep independent viewports. Back closes the focused dialog, then
the secondary screen if one is covering the player, clears visible selection, closes Queue,
collapses the player, and finally pops a Library level. Platform Back dismisses the IME first.
Search Artist/Album opens the exact provider container on a temporary Library stack; returning
restores the original result, sections, query and scroll. The Queue sheet holds its own viewport.

## Migration and checks

| Capability | New surface or action | Migration state | Verification |
| --- | --- | --- | --- |
| Artwork, cover palette and Previous/Next gestures | Shared cover, drag preview, mini-player and transport row | Shared geometry and axis ownership with original navigation coordinator and bounded bitmap/palette caches | Geometry, touch slop, regions, one command and tap suppression policies, cached-neighbor and stale-delivery suites. Physical hit regions and motion open. |
| Play/Pause, seek, volume, ratings 0–5, Like/Dislike, shuffle and metadata | Player and mini-player; rating dialog and volume slider | Compose controls and original glyph paths redrawn at transition progress; receipt-time playback position and device volume commands | Pending target reversal, snapshot/seek, metadata and command suites. Physical tap/drag and lock screen open. |
| Categories, hierarchy, sorting and long Library paging | Library categories and lazy track/container rows | Existing page chain and sort store, stable track and occurrence keys, thumbnail caches, selection and Add | Library parsing, sort, current-track, thumbnail and selection contracts. Device scroll and large font open. |
| Categorized Search and keyboard history | Search input, Tracks/Artists/Albums sections, show more/retry and removable recent queries | Independent section continuations, query gates, exact container routing, retained viewports | Grouped result merge, history, exact Search origin and stale-response suites. Device IME and full navigation path open. |
| Queue order, repeated occurrences, play, reload and Add | Vertical Queue, occurrence-keyed lazy rows, row menu and selection toolbar | Original exact targets and content generation, partial batch outcome, retained viewport | Queue request, identity, presentation and add contracts. Device rapid Back/reopen and position checks open. |
| Plain/LRC/Enhanced LRC, backing vocals and line seek | Player lyrics pane, artwork and top-region swipes, manual scroll and floating Current line action | Compose lazy rows and accessible text, idle follow, bounded visible-row focus, cached text layout and fragment paths, service-owned prefetch and retention | Timing, line seek, focus, manual input and timer cancellation, palette/contrast and plain notice fixtures. Physical scroll/fling, blur and screen-off open. |
| Language, transport, developer mode and logs | Settings and Compose dialogs | Original private stores, diagnostic buffer and service preference notifications | Localization and transport/pairing JVM suites. OEM permission and Settings flows open. |
| QR/manual pairing, re-pair, forget, diagnostics | Player devices, Compose confirmation/token dialogs and ZXing scanner | Private binder-independent pairing handoff; Activity result, Android permission and settings surfaces | Pairing request/replay/orientation suites and manifest. Camera, permission and update on handset open. |
| About and notification entry | Compose About and full-player deep entry | Package version, API, license and existing repository/notices links | APK metadata and source entry point. Physical notification entry open. |

The only View-based presentation is the ZXing camera scanner. Android owns permission prompts,
system settings and the IME. Compose owns the lyric list, measurement lifecycle, scroll, and
semantics. The small Canvas drawing leaf uses Android `StaticLayout` for word clipping and
bidirectional wrapping. Queue uses an in-scene scrim and tinted panel, replacing the transient
bitmap capture and blur that served the separate Activity window.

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
  elements are unavailable. The in-scene Queue uses a scrim and a tinted sheet across the full SDK range.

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

## Historical verification of the first slice

JDK 21, Kotlin and Compose compiler 2.2.21, Compose BOM 2025.10.01, Android SDK 36,
minimum API 26. Both JVM suites passed (174 Server, 260 Phone), both lint tasks completed
without errors, and the Phone debug APK built with the same permanent update certificate.
APK v2, four packaged ABIs and 16 KiB ZIP alignment were verified. The Phone APK is roughly
13 MiB rather than 5.6 MiB; Compose brings in the official AndroidX graphics-path runtime.
The Server APK was not rebuilt or changed. No physical-device UI verdict is claimed.

Local ignored files for an in-place comparison:
- outputs/compose-ui-baseline-72c18d5/phone-debug.apk
- outputs/compose-ui-preview/phone-debug.apk

## Visual verification

On a paired phone, drill into Library and Search while retaining the original viewport. Expand
the dock, open lyrics and Queue, clear selection with Back, then collapse to the same viewport.
Exercise faster taps, artwork swipes, section continuation, the IME and disabled system animations.
Check high font scale and a short window, including the scrollable compact control deck.
Compare physical frame timing in equivalent builds when numerical measurements are needed.
See [FrameTimingMetric](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics).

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

## Implementation boundaries

`MainActivity` owns the platform result launchers and host lifecycle. `PhoneViewModel` holds
routes and dialogs. `BrowseModel` owns the navigation stack, list/query viewports, observable
pages and request gates. `PlayerModel` adapts playback, palette, local control targets and lyrics
reading. `PhoneRuntime` attaches one listener while the Activity is started. Compose collects
connection state with lifecycle awareness. The service replays the original playback snapshot
only for the current paired Server. The seek leaf uses the progress coordinator for cosmetic
motion. Lyric row selection and active fragment drawing sample the same service anchor directly,
independent of pending slider state. A new confirmed timing sample also snaps the following
viewport to the current line. The elapsed label changes by second. Sampling pauses outside the
visible full-player scene or while the host is stopped.

Native rows reuse the original track and representative artwork requests and caches. Selection,
play targets and Queue entries retain occurrence IDs. Search and Library remain lazy API v1
reads with the existing Server normalization, paging and generation contracts. New navigation
uses the provider IDs already returned with Search containers. Direct links from arbitrary
tracks to exact Album/Artist IDs remain a separate capability.

The reviewed [Accompanist Lyrics UI API](https://accompanist.docs.mocharealm.com/lyrics-ui/use/)
accepts an external position, row actions, timed syllables and accompaniment data. Its
[published 2.0.0 metadata](https://central.sonatype.com/artifact/com.mocharealm.accompanist/lyrics-ui/2.0.0)
uses Kotlin 2.4.10. Adopting it would add a model conversion and require checking a newer consumer
toolchain. The existing time/UTF-16 segment model and Canvas clipping already cover the required
formats and backing vocals. The in-repo renderer measures a visible row at its current width
and font scale, caches the active fragment paths, and suspends the smooth sweep with reduced
motion.

Kotlin/Compose compiler 2.2.21, BOM 2025.10.01, AGP 8.13.2, Gradle 8.14.3, JDK 21, API 26 minimum
and compile/target 36 are retained. The host declares Activity Compose 1.13.0 and Lifecycle
Compose/ViewModel 2.9.4 for state collection and retention. The Compose compiler follows the
Kotlin version independently of the BOM. AGP 8.13 supports API 36 and the pinned wrapper.
See [Compose BOM](https://developer.android.com/develop/ui/compose/bom) and
[AGP compatibility](https://developer.android.com/build/releases/agp-8-13-0-release-notes).
