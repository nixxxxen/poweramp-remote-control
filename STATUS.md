# Current project status

## Release candidate

Server `0.12.0` (15) and Phone `0.9.0` (18) share backward-compatible API `v1`.
Both APKs change. Server reads local lyrics and supplies playback timing. Phone uses
a Compose interface, an expandable player, a Queue sheet and synchronized lyrics.
The tag is `server-v0.12.0_phone-v0.9.0`. Publication and final device verification are pending.

- [Release procedure](RELEASING.md) · [Release text](RELEASE_NOTES.md)
- [Architecture](PROJECT.md) · [Format support](PROJECT.md#formats-encodings-and-evidence)
- [Phone behavior and parity](docs/compose-ui.md) · [Planned work](ROADMAP.md)

## Device checks

Earlier builds confirmed basic LRC and embedded FLAC on the R4, readable artwork-derived
text, stable loading and no lag observed on the tracks tried. The maintainer confirmed the
initial gesture pass except for five issues. Commit `b8244b3` addresses those issues.
JVM checks cover viewport attachment and motion policies. GPU output still needs a device.

Check the final signed pair before publishing.

- [ ] Update over public Server 0.11.0 and Phone 0.8.0 without uninstalling. Check credentials,
  pairing, language, connection policy, search history and sorting preferences.
- [ ] Approve Poweramp library access and a local music folder. Try matching LRC, embedded,
  plain, missing and Enhanced LRC lyrics. Check timestamp taps, word timing, track changes,
  screen lock, reconnect and revoked access.
- [ ] With timed lyrics paused, collapse and reopen six times. Check inactive blur on Android
  12+, a sharp active line and the opacity fallback on older devices where available.
- [ ] Scroll far in both directions. Check animated return by button and after three idle
  seconds, interruption and the compact Current line target.
- [ ] Check cover dismissal, header-only lyric dismissal, free center scrolling and mini-player
  title motion on completed, reversed and cancelled swipes. Check tap and Play/Pause.
- [ ] Check Library, Search, Queue additions and duplicate playback, Back, volume, notification
  entry and lock-screen controls. Check LAN/Direct switching and recovery after a Server restart.
- [ ] Smoke-test QR/manual pairing separately, Web UI and layout with larger fonts and the IME.

Broader format, encoding and OEM coverage remains ongoing. Poweramp reports whole seconds.
Accuracy depends on the source timestamps and delivery latency.

## Published baseline

[Server 0.11.0 / Phone 0.8.0](https://github.com/nixxxxen/poweramp-remote-control/releases/tag/server-v0.11.0_phone-v0.8.0)
was confirmed published on 2026-11-04. Server uses `6bb22a8` and Phone uses `9616976`.
The earlier Library/Queue and connection-policy matrices apply to those versions.
The [preparation history](https://github.com/nixxxxen/poweramp-remote-control/blob/b8244b3460fdc0a249797f2c01f29f5da4f01255/STATUS.md)
retains earlier build results, device observations and limitations.
