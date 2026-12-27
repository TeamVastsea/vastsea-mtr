#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
minecraft_version=1.20.1

cd "$root_dir"
"$root_dir/gradlew" :mtr:fabric:setupWebsiteFiles -PminecraftVersion="$minecraft_version"
npm ci --prefix "$root_dir/mtr/website"
npm run build --prefix "$root_dir/mtr/website"
"$root_dir/gradlew" :mtr:fabric:setupFiles -PminecraftVersion="$minecraft_version"
"$root_dir/gradlew" :mtr:forge:setupFiles -PminecraftVersion="$minecraft_version"
"$root_dir/gradlew" :mtr:forge:build -PminecraftVersion="$minecraft_version"
