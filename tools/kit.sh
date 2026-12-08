#!/usr/bin/env bash
# Unpacks GroupCounter-Research-Kit.zip into build/kit/ (not committed).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/build/kit"
if [ ! -f "$dest/GroupCounter-Research-Kit/README.md" ]; then
  mkdir -p "$dest"
  unzip -q -o "$root/GroupCounter-Research-Kit.zip" -d "$dest"
fi
(cd "$dest/GroupCounter-Research-Kit" && sha256sum --quiet -c SHA256SUMS)
echo "$dest/GroupCounter-Research-Kit"
