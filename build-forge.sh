#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
minecraft_version=1.20.1

cd "$root_dir/mtr"
./gradlew :fabric:setupWebsiteFiles -PminecraftVersion="$minecraft_version"
npm ci --prefix website
npm run build --prefix website
./gradlew :fabric:setupFiles -PminecraftVersion="$minecraft_version"
./gradlew :forge:setupFiles -PminecraftVersion="$minecraft_version"
./gradlew :forge:build -PminecraftVersion="$minecraft_version"
