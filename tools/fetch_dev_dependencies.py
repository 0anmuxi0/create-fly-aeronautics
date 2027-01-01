"""Install verified Fabric build dependencies without replacing existing local JARs."""

import hashlib
import tempfile
import urllib.request
from pathlib import Path


RELEASE = "https://github.com/0anmuxi0/sable-fly/releases/download/dev-deps-26x/"
DEPENDENCIES = {
    "create-fly-26.3-6.0.9-2.jar": (
        "016b7a33a634b1964460d30c81f57aab9b4beae78673f1729f653cee3673e09e",
        RELEASE + "create-fly-26.3-6.0.9-2.jar",
    ),
    "forgeconfigapiport-fabric-26.3.1.jar": (
        "e8bdc3a1fff1c832437984911cdd3a51d8eda6b69400474088f856c2b3ea6f44",
        RELEASE + "forgeconfigapiport-fabric-26.3.1.jar",
    ),
    "sable-fabric-26.3-3.0.0.jar": (
        "e93003d24dcacf98d48488b23a5e5db04573b05d199489f2d1891ba192663f9a",
        RELEASE + "sable-fabric-26.3-3.0.0.jar",
    ),
}


def main() -> None:
    directory = Path(__file__).resolve().parents[1] / "libs"
    directory.mkdir(exist_ok=True)
    for name, (checksum, url) in DEPENDENCIES.items():
        target = directory / name
        if target.exists():
            with target.open("rb") as stream:
                digest = hashlib.file_digest(stream, "sha256").hexdigest()
            if digest != checksum:
                raise SystemExit(f"{target} does not match the pinned release; existing file left untouched.")
            continue
        print(f"Downloading {name}", flush=True)
        with tempfile.TemporaryDirectory(dir=directory) as temp:
            download = Path(temp) / name
            for attempt in range(2):
                try:
                    with urllib.request.urlopen(url, timeout=30) as response, download.open("wb") as stream:
                        while chunk := response.read(1 << 20):
                            stream.write(chunk)
                    break
                except OSError:
                    if attempt == 1:
                        raise
            with download.open("rb") as stream:
                digest = hashlib.file_digest(stream, "sha256").hexdigest()
            if digest != checksum:
                raise SystemExit(f"SHA-256 mismatch for {name}; JAR not installed.")
            download.rename(target)


if __name__ == "__main__":
    main()
