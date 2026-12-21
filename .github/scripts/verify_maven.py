"""Check the three Action Limits releases before deploying a Maven site."""
import argparse
import hashlib
from pathlib import Path
import xml.etree.ElementTree as ET
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("site", type=Path)
parser.add_argument("--preflight", action="store_true")
args = parser.parse_args()
props = dict(line.split("=", 1) for line in Path("gradle.properties").read_text().splitlines() if "=" in line)
version = props["mod_version"]
group = props["maven_group"]
for module in ("common", "fabric", "neoforge"):
    artifact = f"{props['archives_name'].lower()}-{module}-{props['minecraft_version']}"
    root = args.site / group.replace(".", "/") / artifact
    release = root / version
    if args.preflight:
        if release.exists():
            raise SystemExit(f"Version already published: {release}")
        continue

    base = release / f"{artifact}-{version}"
    jar = Path(f"{base}.jar")
    sources = Path(f"{base}-sources.jar")
    pom = Path(f"{base}.pom")
    metadata = root / "maven-metadata.xml"
    for path in (jar, sources, pom, metadata):
        if hashlib.sha256(path.read_bytes()).hexdigest() != Path(f"{path}.sha256").read_text().strip():
            raise SystemExit(f"Checksum mismatch: {path}")
    if version not in [v.text for v in ET.parse(metadata).findall("versioning/versions/version")]:
        raise SystemExit(f"Missing version in {metadata}")
    model = ET.parse(pom)
    for field, value in (("groupId", group), ("artifactId", artifact), ("version", version)):
        if model.findtext("{*}" + field) != value:
            raise SystemExit(f"Invalid {field} in {pom}")
    for path, ext in ((jar, "class"), (sources, "java")):
        with ZipFile(path) as z:
            z.getinfo(f"com/tozyx/actionlimits/api/craft/CraftLimitsApi.{ext}")
            z.getinfo("LICENSE")
    print(f"Verified {group}:{artifact}:{version}")
