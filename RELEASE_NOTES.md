# Poweramp Remote — a new player and local lyrics

**Server 0.12.0 (15) and Phone 0.9.0 (18)** · Android 8.0+ · Local API v1

Update **both apps** over Server 0.11.0 and Phone 0.8.0. The package IDs and signing key
stay the same so you can keep your pairing and preferences. The new Server reads the lyrics
on the player device. Audio stays there too.

## A new Phone interface

- Browse Library, Search and Settings with a shared mini-player. Tap it to expand the full
  player and swipe down on the artwork to return to the same list and scroll position.
- Swipe the mini-player left or right to change tracks. The title follows your finger.
  Long titles, artist names and albums scroll across one line.
- The player adapts its colors to the cover. The Queue opens from the lower controls.

## Read and follow lyrics

1. On Server, approve Poweramp library access if prompted. Select **Choose music folder for lyrics**
   and grant read access to the local folder containing your tracks.
2. Start a track. Server looks for a matching `.lrc` beside it, then for embedded lyrics
   in supported ID3, FLAC, M4A/MP4, Ogg Vorbis and Opus tags. Use **Check current track lyrics**
   on Server to diagnose missing text.
3. On Phone, swipe up on the cover or tap the lyrics button. Tap a timed line to seek.
   Scroll freely and tap **Current line** to return, or let the player resume following
   after three seconds. Swipe down from the top to close lyrics.

Enhanced LRC can highlight individual words. Plain lyrics remain readable without timestamps.
The Phone preloads the current track's lyrics and keeps them in memory across screen locks.
Timing depends on the source timestamps and Poweramp's position updates.

## Downloads

- `Poweramp-Remote-Server-v0.12.0.apk` for the device running Poweramp
- `Poweramp-Remote-Phone-v0.9.0.apk` for the controlling phone
- `SHA256SUMS.txt` to verify both APKs
- `LICENSE`, `THIRD_PARTY_NOTICES.md` and `licenses.zip` with the full license directory

Use a trusted local network. HTTP and WebSocket traffic is authenticated but unencrypted.
Poweramp Remote is independent of Poweramp and Max MP.
