# Current project status

## Release candidate

Server `0.12.0` (15) and Phone `0.9.0` (18) share backward-compatible API `v1`.
Both APKs change. Server reads local lyrics and supplies playback timing. Phone uses
a Compose interface, an expandable player, a Queue sheet and synchronized lyrics.
Final device verification and publication are pending.

- [Release procedure](RELEASING.md) · [Release text](RELEASE_NOTES.md)
- [Architecture](PROJECT.md) · [Format support](PROJECT.md#formats-encodings-and-evidence)
- [Phone behavior and parity](docs/compose-ui.md) · [Planned work](ROADMAP.md)

## Signed build · 2026-12-14

Use tag `server-v0.12.0_phone-v0.9.0` at `e0290fab3475b359978c827259dbba24c529d3b8`.
Both release APKs embed that revision. The later verification record only updates documentation.
The local bundle is `outputs/release-0.12.0_phone-0.9.0/`.

| APK | Bytes | SHA-256 |
| --- | ---: | --- |
| Server 0.12.0 | 3,023,351 | `e152ab471fc7fbf5bd8b25ab7de5d185392157a3d7b234e9b3d8d65e89600019` |
| Phone 0.9.0 | 10,248,489 | `5f6867d9f9957b26d2d920c6071b53bdf8be54801c947a348dc479492aedd815` |

- `python3 scripts/prepare_release.py` completed a clean wrapper build with JDK 21, SDK 36
  and Build Tools 36.0.0. Gradle ran 218 tasks and reported three up to date.
- Debug and release each passed Server 179/179 (33 suites) and Phone 286/286 (57 suites).
  All 930 executions passed without errors, failures or skips.
- Lint passed for both variants. Each variant reported six version warnings per app and one
  additional Phone KTX hint. Build output also flagged SDK XML compatibility, Gradle and
  `getAllNetworks()` deprecations, and unstripped AndroidX Graphics Path binaries.
- Both variants passed ID, version, minimum SDK 26, target/compile SDK 36, foreground service,
  signature and 16 KiB ZIP alignment checks. Both release APKs passed v2 verification with the
  previous public certificate. The requested permission sets match the preceding release.
- Both final APK checksums passed. The two notice files and all four entries in `licenses.zip`
  match the repository. Server also embeds the notices and license files. No device install
  or publication was performed during preparation.

## Draft release tooling

The [macOS launcher and CLI](RELEASING.md#upload-a-github-draft) prepare a GitHub draft
from an existing signed folder. Offline validation of the current pair selected `e0290fa`
and six assets. Five mocked tests passed for draft creation, retry, conflict handling,
target checks and digest verification. Both AppleScript dialogs compiled and the shell
syntax passed. GitHub sign-in, a live upload and the interactive UI remain untested.
This tooling does not change the APKs or their tag target.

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
