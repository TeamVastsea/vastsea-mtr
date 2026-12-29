#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
minecraft_version=1.20.1
native_args=()
if [[ ${1:-} == --release ]]; then
    if [[ $# != 2 || ! -d $2 ]]; then
        echo "Usage: $0 --release <all-platform-native-resources-directory>" >&2
        exit 2
    fi
    native_directory="$(cd -- "$2" && pwd)"
    native_args=(-PmeshOptimizerNativesDirectory="$native_directory" -PmeshOptimizerRequireAllPlatforms=true)
elif [[ $# != 0 ]]; then
    echo "Usage: $0 [--release <all-platform-native-resources-directory>]" >&2
    exit 2
fi

cd "$root_dir"
if [[ ${#native_args[@]} -gt 0 ]]; then
    "$root_dir/gradlew" :mtr:forge:verifyMeshOptimizerBundle "${native_args[@]}" -PminecraftVersion="$minecraft_version"
fi
"$root_dir/gradlew" :mtr:fabric:setupWebsiteFiles -PminecraftVersion="$minecraft_version"
npm ci --prefix "$root_dir/mtr/website"
npm run build --prefix "$root_dir/mtr/website"
"$root_dir/gradlew" :mtr:fabric:setupFiles -PminecraftVersion="$minecraft_version"
"$root_dir/gradlew" :mtr:forge:setupFiles -PminecraftVersion="$minecraft_version"
"$root_dir/gradlew" :mtr:forge:build -PminecraftVersion="$minecraft_version" ${native_args[@]:+"${native_args[@]}"}
