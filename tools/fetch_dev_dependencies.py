"""Install verified Fabric build dependencies without replacing existing local JARs."""

import hashlib
import tempfile
import urllib.request
from pathlib import Path


RELEASE = "https://github.com/0anmuxi0/sable-fly/releases/download/dev-deps-26x/"
DEPENDENCIES = {
    "create-fly-26.2-6.0.9-2.jar": (
        "84c0d70c5d9c63d5d14a9539a5be9857045d8dd9b96315b1739c100fa1619144",
        "https://cdn.modrinth.com/data/dKvj0eNn/versions/FV8OvjTb/create-fly-26.2-6.0.9-2.jar",
    ),
    "ForgeConfigAPIPort-v26.2.1-mc26.2.x-Fabric.jar": (
        "1b4b17fc4150481447201152604688c74726d6631c9a626dd21f2c5e2b3df1ac",
        "https://cdn.modrinth.com/data/ohNO6lps/versions/rSd3GiG8/ForgeConfigAPIPort-v26.2.1-mc26.2.x-Fabric.jar",
    ),
    "sable-fabric-26.2-3.0.0.jar": (
        "25d50aa6b25ba1d8ab88df113667e40d40f272b5b31552afea92464a1ad34945",
        RELEASE + "sable-fabric-26.2-3.0.0.jar",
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
