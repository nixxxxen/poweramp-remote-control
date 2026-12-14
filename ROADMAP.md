# Poweramp Remote Roadmap

Server and Phone Client have independent version numbers. The current published versions are
Server `0.11.0` / code 14 and Phone `0.8.0` / code 17. Local API `v1` remains backward-compatible.

Completed verification is recorded in [`STATUS.md`](STATUS.md). Durable architecture and protocol
rules live in [`PROJECT.md`](PROJECT.md).

## Released milestones

### Server 0.4.0–0.7.0 — local remote foundation

- authenticated local HTTP/WebSocket API and embedded same-origin Web UI;
- one persistent `connectedDevice` foreground service owning Poweramp integration;
- LAN NSD discovery and the first native Phone Client;
- playback, metadata, artwork, rating, shuffle, and seek controls.

### Server 0.8.0 / Phone 0.2.0 — Wi-Fi Direct fallback

- automatic Wi-Fi Direct discovery for the exact paired Server when LAN discovery fails;
- the same stable Server identity, credential, API `v1`, and control path on both transports;
- Android/OEM permission, Location Mode, group-owner, and approval requirements remain visible.

### Server 0.8.1 / Phone 0.2.1 — autonomous recovery

- peer/service discovery and reconnect moved fully into the existing foreground services;
- background, screen-off, channel-loss, and existing-group recovery no longer depend on Activities.

### Server 0.9.0 / Phone 0.3.0 — Android media integration

- player-device system media-volume state and control;
- one Phone Media3 session for notification, lock-screen, and compatible Wear OS controls;
- complete LAN-to-Wi-Fi-Direct transport reinitialization without a second runtime.

### Server 0.10.0 / Phone 0.4.0 — secure pairing and Phone surfaces

- address-free QR pairing with a two-minute one-time secret and stable Server identity;
- manual Bearer-token fallback, Player devices diagnostics, re-pair, and forget;
- service-owned playback-position restoration and the compact native Phone player.

### Phone 0.4.1 — lifecycle and layout fixes

- binder-independent scanner handoff and reliable manual pairing fallback;
- safe system/cutout/navigation insets and compact-screen player corrections.

### Server 0.10.1 / Phone 0.4.2 — pairing hardening

- strict `org.json` QR request parsing and scanner-delivery deduplication;
- socket-receipt playback timestamps, scanner orientation handling, and square artwork;
- unchanged credentials, transports, service architecture, and API `v1`.

### Server 0.10.2 / Phone 0.5.0 — localization and navigation

- complete English/Russian Phone presentation and English Server/Web UI;
- persisted System default/Russian/English app-language selection;
- Settings, About, Player devices, and signed in-place upgrade compatibility.

### Server 0.10.2 / Phone 0.6.0 — player presentation

- artwork-derived dark theme, cached artwork swipe navigation, and track transitions;
- animated controls and smooth locally extrapolated playback progress;
- compact LAN/Wi-Fi Direct status and stable metadata-chip styling.

## Server 0.11.0 / Phone 0.7.0 — Library, Search, and Queue

The release is published and passed the complete signed in-place device matrix.

- Library browsing for All tracks, Artists, Albums, folder hierarchy, and Playlists;
- lazy bounded pages with no fixed total-row ceiling, cached track/category artwork, exact current-
  row identity, and stable state across navigation and reconnect;
- per-list sorting by Poweramp order, title, album, artist, duration, date added, and play count in
  both directions;
- categorized Global Search for Tracks, Artists, and Albums with independent continuation,
  punctuation/diacritic normalization, bounded typo matching, multi-artist relations, structured
  `artist - track/album` queries, and removable local history;
- shared mini-player and content-only transitions across Player, Library, Search, and Settings;
- Queue browsing in Poweramp order, exact duplicate occurrence playback/current indication, and
  Queue-only `1/N…N/N` presentation;
- public single and ordered batch Add to Queue for up to 100 track-capable rows, preserving
  duplicates without starting playback;
- Server `0.11.0` / code 14 and Phone `0.7.0` / code 16 retain the legacy application IDs,
  permanent release certificate, pairing data, one-service architecture, and API `v1`.

## Server 0.11.0 / Phone 0.8.0 — connection policy and recovery

Published on 2026-11-04 (Asia/Krasnoyarsk), with the exact previously published Server APK.
Implementation and the complete manual connection-policy matrix were maintainer-confirmed on
2026-11-03. Release APK hashes match the prepared and verified bundle.

- **Allow Wi-Fi Direct connections**: off means `LAN_ONLY`; on permits Direct fallback;
- **Prefer Wi-Fi Direct**: on means `DIRECT_PREFERRED`; off with Direct allowed means
  `LAN_PREFERRED`.

`DIRECT_PREFERRED` keeps a healthy authenticated Direct connection even when LAN is
available, while retaining LAN discovery as bounded fallback. The UI does not allow the impossible
state “prefer a disabled transport”. QR pairing follows the saved policy; LAN-only never silently
permits Direct. Manual-token pairing remains LAN-only.

Contextual actions:

- **Switch to Wi-Fi Direct**, disabled while already on Direct or while Direct is disallowed;
- **Switch to LAN**, disabled while already on LAN;
- when Direct is preferred, manual LAN switching asks for confirmation;
- a confirmed manual choice is temporary and clears when that transport becomes unavailable, the
  paired device changes, or the user chooses the other transport.

The saved mode is independent of pairing and Activity binding. A 60-second preference/manual window
permits fallback without repeatedly abandoning healthy connections. After confirmed connection loss,
Direct preference starts a fresh bounded recovery cycle and reuses a verified usable P2P group for
Server API recovery. Old fallback/suppression state cannot permanently select LAN after Server
restart. A healthy confirmed LAN fallback remains stable. Existing backoff/heartbeat,
non-postponable recovery deadlines, generation-gated probes, Network-bound LAN identity, bounded
P2P negotiation, and safe optional in-memory diagnostics now share the existing runtime. Developer
mode and the connection-event viewer are implemented with a 100-entry process buffer.

All policy changes stay inside the existing `PhoneConnectionService` and
`RemoteClientController`. Connected transport is reported only after an identity-checked,
authenticated API/WebSocket connection succeeds—not from a P2P group or discovered endpoint.
Permissions, Location Mode, Android/OEM approval, group-owner selection, and bounded fallback must
remain recoverable and user-visible.

- [x] Persisted three-state connection policy and manual transport actions.
- [x] Bounded recovery, confirmed transport status, and stale-callback protection.
- [x] Direct-preferred recovery after short/long Server stop/restart.
- [x] Developer mode and 100-event connection-log viewer.
- [x] Complete manual connection-policy and regression matrix confirmed by the maintainer.
- [x] Clean debug baseline and signed Phone release build verified on 2026-11-03; bundle prepared.
- [x] Publish Phone `0.8.0` with the unchanged Server `0.11.0` APK.

## Next priorities

The primary use case is one Phone controlling one player during walks: the player stays in a pocket
with wired headphones while the Phone is readily at hand. Prioritize actions that avoid taking out
the player. Work is driven by actual needs; no release dates or next version numbers are assigned.
The UI changes and lyrics below are near-term goals; their exact implementation order is not fixed.
New suggestions become planned scope only after agreement.

### Compose Phone UI — implemented on the redesign branch

- [x] Use one Kotlin/Compose host and theme for Library, Search, Settings, Player devices, About,
  the shared mini/full player, lyrics and Queue. Remove the old Activity navigation and View rows.
- [x] Preserve selection-first Back, independent browse/query viewports, settings, and pairing
  handoff. Expose Player devices from the idle/unpaired landing state.
- [x] Make the mini-player expand upward with shared cover geometry and collapse to its originating
  view. Queue opens within that scene and has its own viewport.
- [x] Fix timing-anchor drift, theme contrast and bounded lyric-read recovery (`9b80a15`). The
  maintainer confirmed readable/adapted text, no lag observed in checked tracks and stable loading
  on 2026-12-10; this does not establish zero timing error or complete the full device matrix.
- [ ] Verify device visuals and motion, large font/IME/cutouts, rapid reversals, Queue and lyrics,
  notification entry, pairing and screen-off recovery with a paired Phone and player.
- [ ] Broaden line/word alignment measurements with known-good timecodes, recovery failure cases,
  difficult cover palettes and formats beyond the maintainer's ordinary-use confirmation.

Implementation and parity checks are recorded in [docs/compose-ui.md](docs/compose-ui.md).
Phone and Server retain their published version numbers. The Compose branch is unreleased.

### Player gestures and reading — implemented on the redesign branch

The 2026-12-10 changes are committed as `f4e3d68` and reuse the existing timing, contrast,
prefetch/recovery and cached text. On 2026-12-11 the maintainer confirmed the preceding task's
requirements other than the five follow-up issues listed below.

- [x] Open lyrics with an upward swipe on the expanded cover or the artwork/text button. A downward
  swipe from the top strip hides lyrics or collapses the player according to the starting layer.
  Central lyrics gestures stay with the scroll and seek list.
- [x] Replace the expanded heading and connection pill with an accessible collapse chevron.
  Keep the pill at the Library landing screen and in Search and Settings.
- [x] Measure and scroll overflowing one-line metadata back and forth in the mini and full
  player, with endpoint pauses, RTL alignment and a reduced-motion static presentation.
- [x] Float the opaque Current line action over synced lyrics and resume automatically three
  seconds after touch and fling. Renewed input and visibility changes cancel obsolete returns.
- [x] Focus visible inactive synced rows by proximity. Keep the active line, plain text and
  manually read rows sharp. Use opacity and scale on API 26–30.
- [x] Route physical left/right mini-player swipes to Next/Previous, including on the shared
  cover. Lock the gesture axis, consume recognized movement through release, and retain ordinary
  taps and Play/Pause. Block gestures under Queue, dialogs and secondary screens.
- [x] Maintainer confirmation of the preceding task's requested behavior outside the five reported
  exceptions. This is not a new all-OEM/API-level matrix. See [STATUS.md](STATUS.md).

### Gesture and lyrics corrections (2026-12-11)

The fixes use the existing gesture owner, playback anchor and reading cache.

- [x] Apply inactive lyric blur from the measured viewport and its row draw cache on each
  attachment, including on pause. JVM coverage includes six repeated attachments.
- [x] Animate Current line and three-second idle return from the actual manually scrolled viewport,
  in either direction. Keep authoritative row/word timing independent of viewport animation.
- [x] Permit downward collapse from the artwork as well as the top strip. Keep lyrics top-only
  dismissal, central scrolling, upward lyrics opening and horizontal artwork navigation intact.
- [x] Make the floating Current line pill visually smaller without reducing its label size or
  accessible touch target and without restoring a full-width opaque footer.
- [x] Make mini-player title motion follow the finger during horizontal drag. Cancelled/short
  gestures return it without navigation; committed gestures send exactly one existing command and
  transition directionally to confirmed metadata. Keep dock tap, Play/Pause and metadata marquee.
- [ ] Confirm the actual hardware blur on paused openings one through six and check both ways
  of returning from a distant lyric row, cover dismissal, mini title interruption and touch targets
  on a paired phone. See [STATUS.md](STATUS.md#gesture-and-lyrics-corrections--unreleased-2026-12-11).

### Exact Album and Artist from the current track — separate capability

Open a track's Album or Artist from the player or row menu where verified provider identities
are available. Resolve exact IDs including multi-artist membership. Search Artist and Album
results already carry exact browse identities and continue to open those containers. Direct
links for other tracks need their own supported contract.

### Lyrics — near-term feature

The original LRC/FLAC checkpoint `12ddcd8` on `codex/lyrics-prototype` has real Server-process and
basic maintainer-confirmed Phone evidence. The 2026-11-05 completion now implements broader
formats/encodings, new typography, service-owned prefetch/retention and timestamp-row seeking.
[STATUS.md](STATUS.md#lyrics-completion--checkpoint-ae0a41a-2026-11-05) separates automated fixtures from
actual device evidence and lists the remaining matrix. The maintainer confirmed ordinary operation
of the expanded feature; this does not close the full matrix. Published versions are unchanged.

- [x] Inspect public definitions, existing Server ownership, installed permissions, and limited
  real-file samples; distinguish shell access from app access.
- [x] Agree on and implement the Server-side read-only SAF music-folder grant, without all-files
  or new media permissions. Confirm grant retention across a matching debug update.
- [x] Confirm exact current-track audio/LRC access and embedded FLAC extraction inside Server.
- [x] Implement the bounded sidecar-first/embedded-fallback worker/cache and additive Bearer-only
  current-track route; keep paths private, cancel stale reads, do not send text with snapshots.
- [x] Implement the artwork/text toggle, real timestamp highlighting, manual-scroll suspension,
  explicit follow action and stale-response rejection using the shared playback-position model.
- [ ] Complete the remaining storage-error and actual Phone matrix (timing, seek, recreation,
  screen-off, reconnect, artwork and unchanged controls).
- [x] Expand embedded formats/encodings with a support/evidence matrix and bounded Java readers:
  ID3v2.2/3/4 USLT/SYLT, MP4 ©lyr, Ogg Vorbis/Opus LYRICS, Unicode BOMs and guarded legacy choices.
  Synthetic original fixtures pass; newly added real-file/encoding cases still need device checks.
- [x] Replace prototype typography with large artwork-derived active lines and smoothly
  receding smaller surrounding lines; remove the artwork square and technical source captions
  in text mode while preserving artwork mode and player controls.
- [x] Prefetch the confirmed current track independently of the visible screen. Retain ready text
  in the existing Phone service across screen-off/rebind and seek through timestamped-row taps.
- [x] Finish lyrics presentation: brighter artwork-derived active color, a subtle unsynchronized
  text notice, and no visible lyrics scrollbar.
- [x] Move the artwork/text toggle and Queue action into the lower player controls; give the
  toggle the existing control family's retargetable morph. Queue opens upward from the bottom
  and dismisses downward. The Compose branch dims the stationary player behind the Queue sheet.
  The paired device matrix is still open.
- [ ] Confirm the new Phone-only presentation on compact screens/large font, timed/plain text,
  rapid toggle/Queue taps, selection and system Back, mini-player/tab returns, recreation and
  disabled animations on paired devices with the Compose renderer.

The feature remains local/read-only, using the same services/API v1/receipt-time anchor. New metadata
and encoding libraries are Java-only with bounded I/O and included notices; no cloud source, all-files
permission, audio/tag writes, native ABI, extra runtime or unrelated navigation redesign is included.
MPEG-frame SYLT is plain text, not invented milliseconds. Additional containers/fields and
ambiguous encoding handling must stay evidence-based, not inferred from Poweramp's decoder list.
See [PROJECT.md](PROJECT.md#local-lyrics--unreleased-2026-11-05) for source/licensing choices,
implementation and the complete format/encoding/synchronization/evidence matrix.

### Additional Queue control — essential, separate API investigation

Remove, Clear, Reorder, and Play Next are definite high-priority goals, retained regardless of
external demand. They are not the immediate implementation task: re-audit the current public
Poweramp API and verified device behavior first. The earlier audit confirmed Add to Queue but no
supported external contract for these other mutations. Record the result for each operation
separately. Do not implement guessed database writes, hidden intents, MediaSession queue mutations,
or UI automation as a substitute for a supported contract.

### Repeat controls — lower priority

Add remote repeat-mode selection and confirmed state, including repeat track/category and the
documented single-track-then-pause mode where supported. The maintainer does not normally use
repeat, so this is useful completeness work rather than a prerequisite for the near-term UI or
lyrics features. Recheck the public `REPEAT`/`RepeatMode` contract and device behavior when scoped.

### Sleep timer — optional, low priority

Retain a remote sleep timer as a later completeness feature. It is not central to the walking use
case: the player is usually within reach at bedtime. Prefer the public Poweramp `SLEEP_TIMER`
operation, including its finish-current-track option, rather than a timer owned by the Phone;
verify settings/state reporting and restart/disconnect semantics before implementation.

### Interface and everyday interaction — ongoing

Improve navigation, readability, touch targets, accessibility, and routine actions as concrete
friction or maintainer ideas emerge. Fix observed defects and regressions; new diagnostics or
large compatibility projects are not prerequisites for useful product work. Preserve the stable
single-service architecture and existing playback/Library/Search/Queue behavior.

## Deferred or on demand

### Scoped Search

Retained for later, with no immediate implementation planned. Global Search covers the current
primary use case. A future scope-specific search must cover the whole Artist/Album/Folder/Playlist
before paging, define direct-folder versus recursive behavior, and preserve stale-result gates.
Never restore the crashing `/search?flt` route.

### Transport encryption — useful, not urgent

Investigate application-layer encryption later, retaining API `v1` and embedded Web UI behavior.
The current authenticated local HTTP/WebSocket trust model remains documented in `PROJECT.md`.

### Multiple players and Server-side client management — demand-driven

Saved multi-player collections, active-player selection, Server-side paired-client lists, and
per-client revocation are not on the near-term plan. Revisit when the maintainer has a concrete
multi-device need or a user request justifies them. Dedicated expansion of diagnostics and
Android/OEM coverage is likewise driven by observed issues rather than a scheduled feature phase.
