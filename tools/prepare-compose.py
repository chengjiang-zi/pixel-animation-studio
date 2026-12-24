"""Stage prebuilt artifacts only. Does not build, pull, start, or read credentials."""
import argparse
import hashlib
from pathlib import Path
import re
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--jar", type=Path, required=True, help="Spring Boot package built without -Pdemo")
parser.add_argument("--dist", type=Path, required=True, help="Vite build output")
parser.add_argument("--out", type=Path, required=True, help="A new, nonexistent output directory")
args = parser.parse_args()
jar, dist = args.jar.resolve(strict=True), args.dist.resolve(strict=True)
out = args.out.resolve()
if out.exists():
    parser.error("Output already exists. Choose a new directory.")
with zipfile.ZipFile(jar) as archive:
    files = archive.namelist()
    for item in ("schema.sql", "data.sql", "application.yml", "cn/pixelstudio/PixelStudioApplication.class",
                 "cn/pixelstudio/LiveController.class", "cn/pixelstudio/AssetRepository.class"):
        if "BOOT-INF/classes/" + item not in files:
            parser.error("Missing " + item)
    if not any(name.startswith("BOOT-INF/lib/mysql-connector-j-") for name in files):
        parser.error("Connector/J is missing.")
    if "BOOT-INF/classes/static/index.html" in files:
        parser.error("Use a backend-only JAR to avoid packaging the Vue application twice.")
    if archive.testzip() is not None:
        parser.error("Corrupt JAR")
index = dist / "index.html"
assets = re.findall(r'(?:href|src)="(/assets/[\w.-]+)"', index.read_text(encoding="utf-8"))
if not any(name.endswith(".js") for name in assets) or not any(name.endswith(".css") for name in assets):
    parser.error("Expected the project's Vite JS and CSS entrypoints")
source_files = {name: root / "deploy/compose" / name for name in ("compose.yaml","default.conf","Ready.java")}
source_files.update({"runtime/pixel.jar": jar, "runtime/www/index.html": index})
# These two public assets are used from Vue templates / CSS, not directly by index.html.
samples = ("/assets/four.png", "/assets/flying-cat.png")
for asset in [*assets, *samples]:
    source_files["runtime/www" + asset] = dist / asset.lstrip("/")
for name, file in source_files.items():
    if not file.is_file() or file.is_symlink() or not file.stat().st_size:
        parser.error(f"Missing, symlinked or empty input: {name}")
for sample in samples:
    if (dist / sample[1:]).read_bytes() != (root / "frontend/public" / sample[1:]).read_bytes():
        parser.error("The bundled sample differs from the source. Rebuild the frontend.")
out.mkdir(parents=True, exist_ok=False)
checksums = []
for name, file in source_files.items():
    target = out / name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(file, target)
    checksums.append(hashlib.sha256(target.read_bytes()).hexdigest() + "  " + name)
(out / "SHA256SUMS").write_text("\n".join(checksums) + "\n", encoding="ascii")
print("PASS: staged", len(source_files), "files; no containers started")
