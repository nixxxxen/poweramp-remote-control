"""Upload a verified release folder as an unpublished GitHub draft."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from zipfile import BadZipFile, ZipFile

sys.dont_write_bytecode = True
from prepare_release import APPS, CERT, ROOT, output, require, version

REPO = "nixxxxen/poweramp-remote-control"
NOTES = ROOT / "RELEASE_NOTES.md"


def git(*args):
    return output("git", "-C", ROOT, *args)


def sdk_tools():
    local = ROOT / "local.properties"
    sdk = os.environ.get("ANDROID_HOME") or next(
        (line[8:] for line in (local.read_text().splitlines() if local.exists() else [])
         if line.startswith("sdk.dir=")), "")
    tools = Path(sdk) / "build-tools/36.0.0"
    require((tools / "apksigner").is_file(), "Set ANDROID_HOME or sdk.dir for SDK 36.")
    return tools


def inspect_apk(apk, package, name, tools):
    certs = output(tools / "apksigner", "verify", "--print-certs", apk)
    require(re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", certs) == [CERT],
            f"Wrong signer: {apk.name}")
    info = output(tools / "aapt", "dump", "badging", apk)
    match = re.match(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info)
    require(match and match[1] == package and match[3] == name and "application-debuggable" not in info,
            f"Wrong package, version or build type: {apk.name}")
    with ZipFile(apk) as archive:
        data = archive.read("META-INF/version-control-info.textproto").decode()
    revisions = re.findall(r'revision: "([a-f0-9]{40})"', data)
    require(len(revisions) == 1, f"Missing or ambiguous source commit: {apk.name}")
    return revisions[0], int(match[2])


def prepare(folder, stage, notes):
    """Snapshot only the six named assets, even if Finder left extra files."""
    require(folder.is_dir(), f"Missing release folder: {folder}")
    names = ["SHA256SUMS.txt", "LICENSE", "THIRD_PARTY_NOTICES.md", "licenses.zip"]
    versions = {}
    for module, (label, *_) in APPS.items():
        pattern = rf"Poweramp-Remote-{label}-v(\d+\.\d+\.\d+)\.apk"
        matches = [m for f in folder.iterdir() if (m := re.fullmatch(pattern, f.name))]
        require(len(matches) == 1, f"Expected exactly one {label} release APK.")
        filename, versions[module] = matches[0][0], matches[0][1]
        require(filename in notes, f"Check RELEASE_NOTES.md for {filename}")
        names.append(filename)
    for name in names:
        src = folder / name
        require(src.is_file() and not src.is_symlink(), f"Expected regular file: {name}")
        shutil.copyfile(src, stage / name)
    digests = {name: "sha256:" + hashlib.sha256((stage / name).read_bytes()).hexdigest()
               for name in names}
    expected = [f"{digests[name][7:]}  {name}" for name in names[-2:]]
    require(sorted((stage / names[0]).read_text().splitlines()) == sorted(expected),
            "APK checksum or filename mismatch.")
    tools = sdk_tools()
    revisions = []
    for module, filename in zip(APPS, names[-2:]):
        sha, code = inspect_apk(stage / filename, APPS[module][1], versions[module], tools)
        require(version(git("show", f"{sha}:{module}/build.gradle")) == (versions[module], code),
                f"{filename} does not match the source version.")
        revisions.append(sha)
    # A single-app release may reuse the other app from an ancestor commit.
    base = git("merge-base", *revisions)
    require(base in revisions, "APK revisions have diverged.")
    target = revisions[1] if base == revisions[0] else revisions[0]
    for module, name in versions.items():
        require(version(git("show", f"{target}:{module}/build.gradle"))[0] == name,
                f"Wrong {module} version for {target}.")
    for name in names[1:3]:
        require((stage / name).read_bytes() == (ROOT / name).read_bytes(), f"Check {name}")
    with ZipFile(stage / "licenses.zip") as archive:
        paths = git("ls-files", "licenses/").splitlines()
        require(sorted(archive.namelist()) == sorted(paths), "Unexpected license archive contents.")
        for path in paths:
            require(archive.read(path) == (ROOT / path).read_bytes(), f"Check {path}")
    return f"server-v{versions['app']}_phone-v{versions['phone']}", target, digests


def api(path, pages=False):
    args = ["gh", "api", "--hostname", "github.com", f"repos/{REPO}/{path}"]
    if pages:
        result = json.loads(output(*args, "--paginate", "--slurp"))
        return [item for page in result for item in page]
    return json.loads(output(*args))


def find_release(tag):
    matches = [r for r in api("releases?per_page=100", pages=True) if r["tag_name"] == tag]
    require(len(matches) <= 1, "Multiple releases for this tag. Check GitHub.")
    return matches[0] if matches else None


def pending(release, tag, target, title, notes, digests):
    require(release and release["draft"] and release["tag_name"] == tag,
            "No matching draft. Published releases cannot be changed.")
    require(release["target_commitish"] == target and release["name"] == title
            and (release["body"] or "").replace("\r\n", "\n").strip() == notes.strip(),
            "Draft commit, title or notes differ. Review it on GitHub.")
    missing = dict(digests)
    for asset in release["assets"]:
        name = asset["name"]
        require(name in missing and asset["state"] == "uploaded"
                and asset.get("digest") == missing[name],
                f"Unexpected or incomplete asset: {name}. Check the draft on GitHub.")
        del missing[name]
    return list(missing)


def upload(stage, tag, target, title, notes, digests):
    require(shutil.which("gh"), "Install GitHub CLI: brew install gh")
    result = api(f"compare/{target}...main?per_page=1")
    require(result["status"] in ("ahead", "identical"),
            f"Merge and push {target} to main first.")
    for ref in api("tags?per_page=100", pages=True):
        if ref["name"] == tag:
            require(ref["commit"]["sha"] == target, "Existing remote tag points elsewhere.")
    repo = ["--repo", f"github.com/{REPO}"]
    release = find_release(tag)
    if release is None:
        subprocess.run(["gh", "release", "create", tag, *repo, "--draft", "--target", target,
                        "--title", title, "--notes-file", "-"], input=notes, text=True, check=True)
        release = find_release(tag)
    missing = pending(release, tag, target, title, notes, digests)
    if missing:
        subprocess.run(["gh", "release", "upload", tag, *repo, *missing], cwd=stage, check=True)
        release = api(f"releases/{release['id']}")
        require(not pending(release, tag, target, title, notes, digests),
                "Upload incomplete. Retry with the same folder and title.")
    return release["html_url"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--title", required=True)
    parser.add_argument("--dry-run", action="store_true", help="Local checks only, no GitHub calls")
    parser.add_argument("--open", action="store_true", help="Open the verified draft in a browser")
    args = parser.parse_args()
    title = args.title.strip()
    require(title and "\n" not in title and "\r" not in title, "Enter a one-line title.")
    notes = NOTES.read_text(encoding="utf-8")
    with tempfile.TemporaryDirectory() as temp:
        stage = Path(temp)
        tag, target, digests = prepare(args.folder.expanduser(), stage, notes)
        print(f"{REPO}\n{title}\n{tag} @ {target}\n{NOTES}", *digests, sep="\n", flush=True)
        if args.dry_run:
            print("Local checks passed. No GitHub requests.")
            return
        url = upload(stage, tag, target, title, notes, digests)
        print(f"Draft verified. Review and publish on GitHub:\n{url}")
        if args.open and url.startswith(f"https://github.com/{REPO}/"):
            import webbrowser
            webbrowser.open(url)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, BadZipFile, subprocess.CalledProcessError) as error:
        sys.exit(f"Could not finish the draft: {error}")
