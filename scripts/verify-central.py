"""Check the Central bundle against this checkout and a pinned signing identity."""
import hashlib
import io
from pathlib import Path
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

FINGERPRINT = "01497E4A0A2DD6C763E81909639F09D4A77BBFA9"
DIGESTS = ("md5", "sha1", "sha256", "sha512")
ARTIFACTS = {
    ".pom": None,
    ".jar": "dev/toolcallcheck/ToolCallCheck.class",
    "-sources.jar": "dev/toolcallcheck/ToolCallCheck.java",
    "-javadoc.jar": "dev/toolcallcheck/ToolCallCheck.html",
}


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def verify(bundle, public_key):
    pom = Path("pom.xml").read_bytes()
    version = ET.fromstring(pom).findtext("{http://maven.apache.org/POM/4.0.0}version")
    base = f"io/github/algorithm-zh/toolcallcheck/{version}/toolcallcheck-{version}"
    expected = {base + suffix + ext for suffix in ARTIFACTS
                for ext in ("", ".asc", *("." + alg for alg in DIGESTS))}
    with tempfile.TemporaryDirectory() as home, zipfile.ZipFile(bundle) as archive:
        names = [item.filename for item in archive.infolist() if not item.is_dir()]
        require(len(names) == len(expected) and set(names) == expected, "Unexpected bundle contents")
        gpg = ["gpg", "--homedir", Path(home).as_posix(), "--batch", "--no-autostart"]
        subprocess.run(gpg + ["--import", public_key], check=True)
        for suffix, member in ARTIFACTS.items():
            name = base + suffix
            data = archive.read(name)
            if member:
                with zipfile.ZipFile(io.BytesIO(data)) as jar:
                    require(jar.read(member) and jar.testzip() is None, "Invalid JAR " + name)
            else:
                require(data.replace(b"\r\n", b"\n") == pom.replace(b"\r\n", b"\n"), "POM mismatch")
            for alg in DIGESTS:
                digest = hashlib.new(alg, data).hexdigest()
                require(digest == archive.read(name + "." + alg).decode().strip(), "Bad " + alg + " for " + name)
            signature = Path(home) / "signature.asc"
            signature.write_bytes(archive.read(name + ".asc"))
            result = subprocess.run(gpg + ["--status-fd", "1", "--verify", signature.as_posix(), "-"],
                                    input=data, stdout=subprocess.PIPE, check=True)
            require(f"[GNUPG:] VALIDSIG {FINGERPRINT} " in result.stdout.decode(), "Unexpected signing key")
            print("Verified", name, hashlib.sha256(data).hexdigest())


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("Usage: python scripts/verify-central.py BUNDLE.zip PUBLIC_KEY.asc")
    verify(*sys.argv[1:])
