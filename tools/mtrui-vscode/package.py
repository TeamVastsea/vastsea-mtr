#!/usr/bin/env python3
"""Package the dependency-free MTR UI extension into a VSIX."""
import argparse
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile
from xml.sax.saxutils import escape


def package(destination: Path) -> None:
    root = Path(__file__).resolve().parent
    metadata = json.loads((root / "package.json").read_text())
    identity = escape(metadata["publisher"] + "." + metadata["name"])
    version = escape(metadata["version"])
    publisher = escape(metadata["publisher"])
    title = escape(metadata["displayName"])
    description = escape(metadata["description"])
    manifest = f'''<?xml version="1.0" encoding="utf-8"?>
<PackageManifest Version="2.0.0" xmlns="http://schemas.microsoft.com/developer/vsx-schema/2011" xmlns:d="http://schemas.microsoft.com/developer/vsx-schema-design/2011">
  <Metadata>
    <Identity Language="en-US" Id="{identity}" Version="{version}" Publisher="{publisher}"/>
    <DisplayName>{title}</DisplayName>
    <Description xml:space="preserve">{description}</Description>
    <Categories>Programming Languages</Categories>
    <GalleryFlags>Public</GalleryFlags>
    <Properties><Property Id="Microsoft.VisualStudio.Code.Engine" Value="{escape(metadata["engines"]["vscode"])}"/></Properties>
  </Metadata>
  <Installation><InstallationTarget Id="Microsoft.VisualStudio.Code"/></Installation>
  <Dependencies/>
  <Assets>
    <Asset Type="Microsoft.VisualStudio.Code.Manifest" Path="extension/package.json" Addressable="true"/>
    <Asset Type="Microsoft.VisualStudio.Services.Content.Details" Path="extension/README.md" Addressable="true"/>
  </Assets>
</PackageManifest>'''
    content_types = '''<?xml version="1.0" encoding="utf-8"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="json" ContentType="application/json"/>
  <Default Extension="js" ContentType="application/javascript"/>
  <Default Extension="md" ContentType="text/markdown"/>
  <Default Extension="html" ContentType="text/html"/>
  <Default Extension="css" ContentType="text/css"/>
  <Default Extension="vsixmanifest" ContentType="text/xml"/>
</Types>'''
    selected = [root / "package.json", root / "README.md", root / "extension.js", root / "boards.js", root / "language-configuration.json"]
    selected += sorted((root / "syntaxes").glob("*.json"))
    selected += sorted((root / "media").glob("*"))
    selected += sorted((root / "test-fixtures").glob("*.json"))
    destination.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(destination, "x", ZIP_DEFLATED) as archive:
        archive.writestr("[Content_Types].xml", content_types)
        archive.writestr("extension.vsixmanifest", manifest)
        for file in selected:
            archive.write(file, "extension/" + file.relative_to(root).as_posix())
    print(destination)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path)
    package(parser.parse_args().destination)
