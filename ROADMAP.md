# Poweramp Remote Roadmap

Server and Phone Client have independent version numbers. This branch targets Server `0.12.0` (15)
and Phone `0.9.0` (18). Local API `v1` remains backward-compatible.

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

### Server 0.11.0 / Phone 0.7.0 — Library, Search, and Queue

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

### Server 0.11.0 / Phone 0.8.0 — connection policy and recovery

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

## Server 0.12.0 / Phone 0.9.0 — release candidate

- [x] Move Phone to one Compose host. Keep Library, Search and Settings as destinations.
  Expand the mini-player with shared artwork and preserve the original browse position.
- [x] Add read-only local lyrics on Server and a Bearer-only API v1 route. Support matching
  LRC files and embedded ID3, FLAC, MP4 and Ogg lyrics. See the [format matrix](PROJECT.md#formats-encodings-and-evidence).
- [x] Prefetch the current track, retain lyrics across rebind, highlight lines and Enhanced LRC
  words, and seek on timed-row taps using the shared playback anchor.
- [x] Add artwork-driven colors, scrolling metadata, a Queue sheet and player gestures.
  Animate the return to the current line after manual scrolling and keep the active row sharp.
- [x] Implement the five follow-up fixes for paused blur, return scrolling, cover dismissal,
  the Current line control and live mini-player title motion. See [UI details](docs/compose-ui.md).
- [x] Build and verify both signed APKs from `e0290fa` and package the checksums and licenses.
- [ ] Verify in-place updates and final device behavior using the [candidate checklist](STATUS.md#device-checks).
- [ ] Publish the signed pair after verification.

## Next priorities

The main use case is controlling a player in a pocket while walking. Prioritize actions that
save a trip to the player. Broaden real-file, timing, accessibility and device coverage as
issues arise.

### Exact Album and Artist from the current track — separate capability

Open a track's Album or Artist from the player or row menu where verified provider identities
are available. Resolve exact IDs including multi-artist membership. Search Artist and Album
results already carry exact browse identities and continue to open those containers. Direct
links for other tracks need their own supported contract.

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
repeat, so this is a lower-priority enhancement. Recheck the public `REPEAT`/`RepeatMode` contract and device behavior when scoped.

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
