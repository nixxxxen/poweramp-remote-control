# Preparing a release

## Server 0.12.0 and Phone 0.9.0

Build both apps. The older Server 0.11.0 lacks the lyrics route. Use version codes 15 and 18
respectively and keep API v1 and both application IDs. See [STATUS.md](STATUS.md) for the
candidate's source revision, device checks and publication status.

## Local build

1. Set the independent versions and codes in the module build files. Update the README,
   release notes and project documents. Commit all inputs on the release branch.
2. Use JDK 21, SDK 36 with Build Tools 36.0.0, Python 3.9+ and `shasum`. Set `ANDROID_HOME`
   or `sdk.dir` in ignored `local.properties`. Keep the previous release tag available locally.
3. Set the path to the external signing properties file. Never copy signing material into the
   checkout, upload it or pass passwords on the command line. The file provides `storeFile`,
   `storePassword`, `keyAlias` and `keyPassword`. Retain the permanent key and protected backups.

```sh
export POWERAMP_REMOTE_SIGNING_PROPERTIES="$HOME/Documents/PowerampRemoteSigning/signing.properties"
python3 scripts/prepare_release.py
```

The script uses the pinned wrapper for a clean build with unit tests, lint and packaging for
debug and release in both modules. Gradle signs the release APKs. The script checks IDs, versions,
SDK levels, foreground services, signatures, ZIP alignment, Server notices, the embedded release
revisions and checksums. It refuses to overwrite a candidate. It never tags, pushes or publishes.

The permanent signing certificate SHA-256 is
`c609934dae5ac333ca9f585c2078761d032b0a1d22e6a60348de34f8d28362f4`.
Changing certificates prevents an in-place upgrade. Uninstalling removes private app data.

**Single-app updates.** The script handles releases where both versions change. If only one
app changes, reuse the exact unchanged APK from its published bundle and confirm its hash.
Run the wrapper's clean debug tests, lint and builds for both modules and the changed module's
release unit tests, lint and assemble tasks. Verify the changed APK with the same checks.
Use the changed app's embedded revision for the tag. Regenerate checksums for the final pair.

## Bundle and publication

The upload directory is `outputs/release-0.12.0_phone-0.9.0/`. Include only these six files.

- `Poweramp-Remote-Server-v0.12.0.apk`
- `Poweramp-Remote-Phone-v0.9.0.apk`
- `SHA256SUMS.txt`
- `LICENSE`
- `THIRD_PARTY_NOTICES.md`
- `licenses.zip` containing the complete tracked `licenses/` directory

Run `shasum -a 256 -c SHA256SUMS.txt` inside the bundle. Keep the notes in
[RELEASE_NOTES.md](RELEASE_NOTES.md) for the release body. Replace screenshots under
`docs/screenshots/` using the linked names. Hide pairing secrets, credentials and private details.

1. Complete [device checks](STATUS.md#device-checks) on these exact signed files. Record results.
   If a build input changes, commit the fix and prepare a fresh pair. Keep the old bundle separate.
2. Integrate the release branch into `main` preserving the source commit. Prefer fast-forward
   when possible. Push after approval. Keep the embedded revision reachable from `main`.
3. Create the draft as described below. Inspect the assets and text, then click **Publish
   release** on GitHub. Update STATUS and ROADMAP after publication.

## Upload a GitHub draft

On macOS, double-click [GitHub Release.command](scripts/GitHub%20Release.command) in Finder.
Install [GitHub CLI](https://cli.github.com/) with `brew install gh` once if needed.
The launcher offers a browser sign-in if GitHub CLI has no active account. Use an account with
release access to `nixxxxen/poweramp-remote-control`. Choose the signed bundle folder and edit
the proposed title. **Загрузить черновик** starts the upload and opens the verified draft.
Cancelling either dialog leaves GitHub unchanged.

The command-line equivalent from the repository root is:

```sh
python3 scripts/draft_release.py outputs/release-0.12.0_phone-0.9.0 \
  --title "Poweramp Remote 0.12.0 / 0.9.0 — New Player & Local Lyrics" --open
```

Add `--dry-run` for offline checks. The command uses the current [RELEASE_NOTES.md](RELEASE_NOTES.md)
as the body and requires both APK filenames in it. It snapshots just the six release files,
verifies the APKs and licenses, derives the tag from the versions, and reads the commit from
the APKs. If one app is reused, the later commit must contain both versions. The commit must
already be reachable from GitHub's `main`.

For this pair the draft requests `server-v0.12.0_phone-v0.9.0` at `e0290fa`. No manual tag
or separate tag push is needed. A conflicting remote tag stops the upload. The script uses
[gh release create](https://cli.github.com/manual/gh_release_create) with `--draft` and an
explicit target. It never pushes branches or publishes.

After a connection failure, rerun with the same folder, title and notes. The script checks
the existing draft and uploads only missing files. It checks all six GitHub asset digests
against local SHA-256 values. If an asset is incomplete or different, inspect the draft on
GitHub before retrying. No assets are deleted or overwritten. Published releases are left alone.
