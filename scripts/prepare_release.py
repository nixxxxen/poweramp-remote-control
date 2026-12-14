"""Build a signed pair from a clean checkout using the project's Gradle wrapper."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
CERT = "c609934dae5ac333ca9f585c2078761d032b0a1d22e6a60348de34f8d28362f4"
APPS = {
    "app": ("Server", "dev.r4remote.poweramp", "RemotePlaybackService", "0x10"),
    "phone": ("Phone", "dev.r4remote.poweramp.phone", "PhoneConnectionService", "0x12"),
}


def output(*args):
    return subprocess.check_output(args, text=True).strip()


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def checkout():
    require(not output("git", "status", "--porcelain"), "Commit changes before packaging.")
    return output("git", "rev-parse", "HEAD")


def version(source):
    name = re.search(r"(?m)^\s*versionName '(\d+\.\d+\.\d+)'$", source)
    code = re.search(r"(?m)^\s*versionCode (\d+)$", source)
    require(name and code, "Expected literal versionName and versionCode in module build.gradle.")
    return name[1], int(code[1])


def verify(tools, module, variant, expected, revision):
    label, package, service, flags = APPS[module]
    apk = Path(module, "build/outputs/apk", variant, f"{module}-{variant}.apk")
    name, code = expected
    badging = output(tools / "aapt", "dump", "badging", apk)
    for field in [f"name='{package}' versionCode='{code}' versionName='{name}'",
                  "sdkVersion:'26'", "targetSdkVersion:'36'", "compileSdkVersion='36'"]:
        require(field in badging, f"{apk}: missing {field}")
    manifest = output(tools / "aapt", "dump", "xmltree", apk, "AndroidManifest.xml")
    require(service in manifest and re.search(
        rf"(?m)foregroundServiceType\(.*\)=\(type 0x11\){flags}$", manifest),
        f"{apk}: check foreground service")
    signers = output(tools / "apksigner", "verify", "--print-certs", apk)
    subprocess.run([tools / "zipalign", "-c", "-P", "16", "4", apk], check=True)
    if variant == "release":
        require("application-debuggable" not in badging, f"{apk}: debuggable")
        require(re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", signers) == [CERT],
                f"{apk}: unexpected release certificate")
        with ZipFile(apk) as archive:
            info = archive.read("META-INF/version-control-info.textproto").decode()
            require(f'revision: "{revision}"' in info, f"{apk}: incorrect source revision")
            if module == "app":
                for path in notices():
                    require(archive.read("assets/" + str(path)) == path.read_bytes(),
                            f"Server notice mismatch: {path}")
    print(f"Verified {label} {name} ({code}) {variant}", flush=True)
    return apk


def notices():
    return [Path("THIRD_PARTY_NOTICES.md")] + [
        Path(p) for p in output("git", "ls-files", "licenses/").splitlines()
    ]


def main():
    os.chdir(ROOT)
    revision = checkout()
    signing = os.environ.get("POWERAMP_REMOTE_SIGNING_PROPERTIES")
    require(signing and Path(signing).is_file(), "Set POWERAMP_REMOTE_SIGNING_PROPERTIES.")
    local = Path("local.properties")
    sdk = os.environ.get("ANDROID_HOME") or next(
        (line[8:] for line in (local.read_text().splitlines() if local.exists() else [])
         if line.startswith("sdk.dir=")), "")
    tools = Path(sdk) / "build-tools/36.0.0"
    require((tools / "apksigner").is_file(), "Set ANDROID_HOME or sdk.dir for SDK 36.")
    versions = {m: version(Path(m, "build.gradle").read_text()) for m in APPS}
    server, phone = (versions[m][0] for m in ("app", "phone"))
    tag = f"server-v{server}_phone-v{phone}"
    target = Path("outputs", f"release-{server}_phone-{phone}")
    require(not target.exists(), f"Refusing to overwrite {target}")
    previous = output("git", "describe", "--tags", "--abbrev=0", "--match", "server-v*_phone-v*")
    notes = Path("RELEASE_NOTES.md").read_text()
    for module, (name, code) in versions.items():
        old, old_code = version(output("git", "show", f"{previous}:{module}/build.gradle"))
        require(code > old_code and name != old,
                f"{module}: this command requires two new versions. Reuse unchanged public APKs.")
        require(f"Poweramp-Remote-{APPS[module][0]}-v{name}.apk" in notes,
                "Update APK names in RELEASE_NOTES.md.")
    tasks = [f":{m}:{action}" for v in ("Debug", "Release") for m in APPS
             for action in (f"test{v}UnitTest", f"lint{v}", f"assemble{v}")]
    subprocess.run(["./gradlew", "clean", *tasks], check=True)
    target.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        stage = Path(temp) / "bundle"
        stage.mkdir()
        hashes = []
        for module, (label, *_) in APPS.items():
            verify(tools, module, "debug", versions[module], revision)
            apk = verify(tools, module, "release", versions[module], revision)
            filename = f"Poweramp-Remote-{label}-v{versions[module][0]}.apk"
            shutil.copyfile(apk, stage / filename)
            hashes.append(f"{hashlib.sha256(apk.read_bytes()).hexdigest()}  {filename}\n")
        (stage / "SHA256SUMS.txt").write_text("".join(hashes))
        for filename in ("LICENSE", "THIRD_PARTY_NOTICES.md"):
            shutil.copyfile(filename, stage / filename)
        with ZipFile(stage / "licenses.zip", "w", ZIP_DEFLATED) as archive:
            for path in notices()[1:]:
                archive.write(path)
        subprocess.run(["shasum", "-a", "256", "-c", "SHA256SUMS.txt"], cwd=stage, check=True)
        require(checkout() == revision, "HEAD changed during build.")
        stage.rename(target)
    print(f"Bundle: {target}\nTag: {tag}\nCommit: {revision}")


if __name__ == "__main__":
    main()
