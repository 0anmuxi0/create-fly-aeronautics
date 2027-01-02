"""Export reviewed source paths into a new directory without copying Git history."""

import argparse
import shutil
import subprocess
from pathlib import Path, PurePosixPath


MODULES = {"aeronautics", "offroad", "simulated"}
ROOT_FILES = {
    ".gitignore", "CONTRIBUTING.md", "LICENSE.md", "README.md", "build.gradle",
    "changelog.md", "gradle.properties", "gradlew", "gradlew.bat", "settings.gradle.kts",
}
SUPPORT_FILES = {
    ".github/PULL_REQUEST_TEMPLATE.md", ".github/workflows/gametests.yml", ".github/workflows/release.yml",
    "docs/LOCAL-REGRESSION.md", "libs/README.md", "tools/check_reference_data.py",
    "tools/fetch_dev_dependencies.py", "tools/github_snapshot.py",
}
SOURCE_EXTENSIONS = {".java", ".json", ".snbt", ".classtweaker", ".accesswidener", ".properties", ".mcmeta"}


def allowed(path: PurePosixPath) -> bool:
    name = path.as_posix()
    parts = path.parts
    if name in ROOT_FILES or name in SUPPORT_FILES:
        return True
    if parts[0] == "gradle":
        return path.suffix == ".gradle" or name in {
            "gradle/wrapper/gradle-wrapper.properties", "gradle/wrapper/gradle-wrapper.jar",
        }
    if parts[0] not in MODULES:
        return False
    if len(parts) == 2:
        return path.name in {"build.gradle", "gradle.properties"}
    if len(parts) < 5 or parts[1] != "src" or parts[2] not in {"main", "generated", "gametest", "test"}:
        return False
    if "assets" in parts or any(part.startswith(".") for part in parts):
        return False
    if parts[3] not in {"java", "resources"}:
        return False
    return path.suffix in SOURCE_EXTENSIONS or parts[4:6] == ("META-INF", "services")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path, help="A new directory; existing paths are not modified.")
    parser.add_argument("--source", type=Path, default=Path.cwd())
    args = parser.parse_args()
    source = args.source.resolve(strict=True)
    destination = args.destination.resolve()
    paths = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=source,
    ).decode("utf-8").split("\0")
    candidates = sorted({PurePosixPath(raw) for raw in paths if raw and allowed(PurePosixPath(raw))})
    files = []
    for relative in candidates:
        file = source.joinpath(*relative.parts)
        if not file.exists():
            continue
        if file.is_symlink() or not file.is_file() or not file.resolve().is_relative_to(source):
            parser.error(f"Expected a regular file in the source tree: {relative}")
        if file.stat().st_size > 2 * 1024 * 1024:
            parser.error(f"Unexpectedly large source file: {relative}")
        files.append((relative, file))
    if not ROOT_FILES.issubset({str(p) for p, _ in files}):
        parser.error("The snapshot is missing required root files.")
    destination.mkdir(parents=True, exist_ok=False)
    for relative, file in files:
        result = destination.joinpath(*relative.parts)
        result.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(file, result)
    print(f"Exported {len(files)} source files to {destination}")


if __name__ == "__main__":
    main()
