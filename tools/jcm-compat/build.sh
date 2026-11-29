#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 3 ]]; then
  echo "Usage: $0 <upstream-jcm.jar> <upstream-license.txt> <output.jar>" >&2
  exit 2
fi

tool_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
work_dir="$(mktemp -d)"
trap 'rm -r -- "$work_dir"' EXIT

asm_version=9.10.1
asm_base=https://repo.maven.apache.org/maven2/org/ow2/asm
for module in asm asm-tree; do
  curl --fail --silent --show-error --location --retry 3 \
    "$asm_base/$module/$asm_version/$module-$asm_version.jar" -o "$work_dir/$module.jar"
done

(
  cd "$work_dir"
  shasum -a 256 --check <<'CHECKSUMS'
ed825d10ab1399c8c0cb669e688cf0c8c82629b4c8399b58352b68e92ca10fcb  asm.jar
3dfb0d5b6a106cd40b5b250e39935fbf2f927f4477546a5369a3ac609cf0506b  asm-tree.jar
CHECKSUMS
)

classpath="$work_dir/asm.jar:$work_dir/asm-tree.jar"
javac --release 17 -cp "$classpath" -d "$work_dir" "$tool_dir/Adapt.java"
java -cp "$classpath:$work_dir" Adapt "$1" "$work_dir/compatible.jar" "$2"
mv -- "$work_dir/compatible.jar" "$3"
