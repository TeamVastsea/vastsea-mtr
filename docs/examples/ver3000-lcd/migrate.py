#!/usr/bin/env python3
"""Create a separate native LCD test pack using the supplied VER3000 resources."""
import argparse
import json
import re
from pathlib import Path
from zipfile import ZipFile

MANIFEST = "assets/mtr/mtr_custom_resources.json"
CONFIG = "assets/mtr/ver3000/lcd/config.js"
UI_PREFIX = "assets/vastsea_ver3000/ui/"
UI_ID = "vastsea_ver3000:ui/screen.mtrui"


def migrate(source: Path, destination: Path) -> None:
    if source.resolve() == destination.resolve():
        raise ValueError("The destination must be a new resource pack")
    with ZipFile(source) as original:
        manifest = json.loads(original.read(MANIFEST))
        config = original.read(CONFIG).decode("utf-8")
        match = re.search(r"var\s+eriduDisplayConfig\s*=\s*", config)
        if match is None:
            raise ValueError("Missing VER3000 LCD geometry")
        geometry, _ = json.JSONDecoder().raw_decode(config[match.end():])
        if geometry.get("texSize") != [2726, 240] or len(geometry.get("slots", [])) != 2:
            raise ValueError("Unexpected VER3000 LCD geometry")
        vehicles = [
            vehicle["id"] for vehicle in manifest["vehicles"]
            if vehicle.get("id", "").startswith("ver3000_")
        ]
        if not vehicles:
            raise ValueError("Missing VER3000 vehicle definitions")
        existing = manifest.setdefault("vehicleUis", [])
        if any(ui.get("vehicleId") in vehicles for ui in existing):
            raise ValueError("The input already has native VER3000 LCD bindings")
        existing.extend({
            "vehicleId": vehicle,
            "ui": UI_ID,
            "texSize": geometry["texSize"],
            "modelYOffset": 1,
            "slots": geometry["slots"],
        } for vehicle in vehicles)
        # Keep the entry points expected by the original pantograph/gangway scripts.
        disabled, count = re.subn(
            r'include\s*\(\s*Resources\.id\(\s*["\']mtr:ver3000/lcd/ui/(?:main|vehicle)\.js["\']\s*\)\s*\)\s*;',
            "",
            config,
        )
        if count == 0:
            raise ValueError("Could not identify the original LCD script entry")
        disabled = re.sub(
            r'(var\s+eriduDisplayConfig\s*=\s*\{[\s\S]*?\}\s*;)',
            r'\1\nfunction create(ctx, state, vehicle) {}\nfunction render(ctx, state, vehicle) {}\nfunction dispose(ctx, state, vehicle) {}',
            disabled,
            count=1,
        )
        replacements = {
            MANIFEST: json.dumps(manifest, ensure_ascii=False, indent=2).encode("utf-8"),
            CONFIG: disabled.encode("utf-8"),
        }
        marker = "// Wrap the LCD callback before JCM captures it from this script location."
        if marker in disabled:
            replacements[CONFIG] = disabled.split(marker, 1)[0].encode("utf-8")
        pages = {
            UI_PREFIX + page.name: page.read_bytes()
            for page in sorted(Path(__file__).with_name("ui").glob("*.mtrui"))
        }
        if set(pages).intersection(original.namelist()):
            raise ValueError("The native UI resources already exist")
        with ZipFile(destination, "x") as migrated:
            for entry in original.infolist():
                migrated.writestr(entry, replacements.get(entry.filename, original.read(entry.filename)))
            for name, contents in pages.items():
                migrated.writestr(name, contents)
    print(f"Created {destination} with {len(vehicles)} native LCD vehicle bindings")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    migrate(args.source, args.destination)
