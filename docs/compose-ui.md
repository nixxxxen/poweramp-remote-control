# Phone UI migration

The app remains a remote for the DAP, not a local audio player. Preserve its artwork-driven
palette, localized controls and information hierarchy, and change the feel of their transitions.
Current branch is cut from the lyrics prototype independently of main. No server, API, connection,
pairing, MediaSession, playback clock, or lyrics format changes belong to this migration.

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
  the parser we use on Server. Its recent RC adds a newer Kotlin toolchain and native rendering.
  Do not couple the UI migration to it. Keep the existing word timing, backing-text rendering,
  user offset/seek behavior and reduced-motion behavior while moving other surfaces first.
- See [Compose migration guidance](https://developer.android.com/develop/ui/compose/migrate/strategy)
  and [shared elements](https://developer.android.com/develop/ui/compose/animation/shared-elements).
  Mini/full artwork should eventually live in the same scene because View-to-Compose shared
  elements are not available. Keep the existing bounded bitmap blur for now; avoid a live blur
  dependency or an Android SDK floor change.

## First slice on the branch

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
