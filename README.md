# Poweramp Remote

Poweramp Remote is an independent, open-source remote control for Poweramp on Android. It keeps
music playback on the player device while a second Android phone, a browser, Android system media
controls, or a compatible Wear OS controller operates it over a local connection.

| App | This revision | Install on |
| --- | --- | --- |
| Server | `0.12.0` (15) | Android player running Poweramp |
| Phone Client | `0.9.0` (18) | Your phone |

[Download the latest published release](https://github.com/nixxxxen/poweramp-remote-control/releases/latest) ·
[Setup](#installation-and-pairing) · [Local lyrics](#local-lyrics) · [Screenshots](#screenshots)

Server and Phone have independent versions and share local API `v1`.

The Phone Client discovers `_poweramp-remote._tcp` over LAN and Wi-Fi Direct. Settings lets you use
LAN only, prefer LAN with Direct fallback (the default), or prefer Direct with LAN fallback.
Player devices also provides manual transport switching. Android and OEM connection approval
dialogs are always respected.

## Features

- **Playback and volume.** Control Poweramp, seek, shuffle, rate tracks and adjust the player's
  volume from your phone. Android media controls also work on compatible Wear OS devices.
- **Player.** Tap the mini-player to expand it without losing your place in the library.
  Swipe left or right to change tracks. The full player takes its colors from the cover.
- **Local lyrics.** Follow timed lines or individual words, read plain text and tap a timed line
  to seek. Lyrics come from your music folder.
- **Library and search.** Browse and sort tracks, artists, albums, folders and playlists.
  Search groups results by type and supports typos and `artist - title` queries.
- **Queue.** Play a specific entry even when a song appears twice. Add one track or up to
  100 selected tracks in order.
- **Web UI.** Control playback and volume in a browser on the same trusted network.

## Screenshots

| App | Screens |
| --- | --- |
| Server | [Now playing](docs/screenshots/server-now-playing.png) · [Pairing](docs/screenshots/server-pairing.png) |
| Phone Client | [Now playing](docs/screenshots/phone-now-playing.jpg) · [Library](docs/screenshots/phone-library.jpg) · [Search](docs/screenshots/phone-search.jpg) · [Player devices](docs/screenshots/phone-player-devices.jpg) |

## Requirements

- Android 8.0 (API 26) or newer on both devices;
- Poweramp installed on the Server/player device;
- Wi-Fi connectivity for LAN operation; Wi-Fi Direct support on both devices for fallback;
- notification and nearby-device permissions where requested;
- Location permission and Location Mode may be required for Wi-Fi Direct on Android 8–12L;
- a camera only for QR scanning—manual Bearer pairing remains available without one.

Wi-Fi Direct behavior varies by Android version and OEM. The Server/player device must become the
group owner for the current fallback connection to work.

## Installation and pairing

Download the Server and Phone APKs from the [same release](https://github.com/nixxxxen/poweramp-remote-control/releases/latest).
Verify both downloads against `SHA256SUMS.txt`. For local lyrics, use Server `0.12.0` and Phone
`0.9.0` together. Update both public apps in place to keep pairing and preferences.
An old build signed with a different certificate requires a fresh install and re-pairing.

1. Install the Server APK on the Android device that runs Poweramp. Open it, grant the requested
   permissions, and start the Server.
2. Install the Phone Client APK on the controlling phone and grant its requested permissions.
3. Keep both devices on the same LAN, open **Player devices**, choose **Pair new player**, and scan
   the QR code shown by the Server.
4. If QR scanning is unavailable, use the Server's explicit credential-copy action, choose
   **Enter token manually** on the Phone, and paste the Bearer token. Manual pairing discovers and
   verifies the Server on the LAN.

After successful pairing, the Phone Client stores the Server identity and credential in its private,
backup-excluded app storage and reconnects automatically using the saved transport policy. Confirm
any system dialogs shown on either device when Direct is allowed.

## Using the player

Library, Search and Settings share a mini-player. Tap it to expand the player. Swipe down on
the cover to collapse it. The Queue button in the lower controls opens the Queue from below.
Open **Player devices** from the connection indicator or Settings. Settings also includes
language selection and optional **Developer mode** with the last 100 connection events in memory.

### Local lyrics

1. On Server, choose **Request Poweramp library access** if needed and approve it in Poweramp.
2. Select **Choose music folder for lyrics** and grant read access to a local music folder
   on internal storage or an SD card. Play a track and use **Check current track lyrics**.
3. On Phone, swipe up on the cover or tap the lyrics button. Scroll to read ahead, tap
   **Current line** to return or wait three seconds after scrolling stops. Swipe down from
   the top to return to the cover.

Server looks for a matching file such as `Song.lrc` beside `Song.flac`. If it is missing or
empty, Server checks supported tags in MP3/ID3, FLAC, M4A/MP4, Ogg Vorbis and Opus files.
Word highlighting needs Enhanced LRC timestamps. For ambiguous legacy files choose the
LRC encoding on Server. [Supported fields and limits](PROJECT.md#formats-encodings-and-evidence).

### Connections

Under Direct preference, a healthy Direct connection stays active when LAN returns. Player devices
can temporarily override the preference; switching to LAN asks for confirmation. If the preferred
transport cannot connect within its bounded attempt, the allowed alternative can take over. A
healthy LAN fallback is retained to avoid repeated switching.

For browser control, open `http://<SERVER-IP>:8765/` from a device on the same trusted LAN and log
in with the credential copied through the Server's explicit Web UI credential action.

## Security

Poweramp Remote uses a local connection without a cloud service. The QR code contains the stable Server ID,
API version, and a short-lived one-time pairing secret; it does not contain the persistent Bearer
credential or an IP address. A successful exchange invalidates the one-time secret.

The local API uses Bearer authentication, but HTTP and WebSocket traffic is not encrypted with TLS.
Use the project only on networks you trust. Do not port-forward the Server, expose port `8765` to
the internet, publish credentials or QR codes, or include pairing data in bug reports. Forget or
re-pair the player if a credential may have been exposed.

## Known limitations

- Audio stays on the player device; this project is a controller, not an audio-streaming client.
- Queue removal, clearing, reordering, and Play Next are not implemented because the audited public
  Poweramp API does not document those mutations.
- Persistence currently targets one paired Server; full multi-player selection is not implemented.
- Wi-Fi Direct depends on platform/OEM support, permissions, Location Mode on older Android, group
  owner selection, and user-approved system prompts.
- Wear OS support is provided through the Phone Client's Android MediaSession; there is no separate
  Wear app.
- Some optional metadata depends on the installed Poweramp version and the current track.
- Local HTTP/WebSocket traffic is authenticated but unencrypted.

See the [roadmap](ROADMAP.md) for planned work and explicit non-goals.

## Development

The Phone UI uses Kotlin and Jetpack Compose. Both modules use the Gradle Wrapper, JDK 21 and Android SDK 36. The wrapper selects a locally
installed JDK 21 for the build daemon, independently of the shell's launcher JDK. In Android Studio
you can also set Gradle JDK to JDK 21. The Android minimum remains API 26.
A full local verification run is:

```shell
./gradlew clean \
  :app:testDebugUnitTest :phone:testDebugUnitTest \
  :app:lintDebug :phone:lintDebug \
  :app:assembleDebug :phone:assembleDebug
```

OpenAI Codex is used as the primary coding agent for this project. Architecture, requirements,
product decisions, and real-device validation are directed and performed by a human; much of the
implementation, tests, refactoring, and documentation is produced collaboratively with Codex and
reviewed against those human-defined requirements.

Release APKs must use a permanent release signing key stored outside the repository. Maintainer
instructions and the fresh-install implications of the first public key are documented in
[`RELEASING.md`](RELEASING.md).

## License and attribution

Original Poweramp Remote code is available under the [MIT License](LICENSE). Poweramp API-derived
portions and bundled dependencies retain their own terms; see
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and the [`licenses`](licenses/) directory.

Poweramp Remote is an independent open-source project. It is not affiliated with, endorsed by,
sponsored by, or supported by Poweramp or Max MP. Poweramp and related names and logos are the
property of their respective owners and are used only to describe compatibility.

> Google Play Protect may classify a sideloaded release as an “Uncommon” app. This warning does not
> by itself indicate a detected malware category. Download APKs only from this repository and verify
> them against `SHA256SUMS.txt` before installation.
