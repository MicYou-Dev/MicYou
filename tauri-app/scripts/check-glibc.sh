#!/usr/bin/env bash
# Inspect the shipped binaries, including both independently built sidecars.
set -euo pipefail
export LC_ALL=C
baseline=2.35
if [[ $# != 1 || ! -f "$1" ]]; then
    echo 'Usage: check-glibc.sh <MicYou.deb>' >&2
    exit 1
fi

root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
dpkg-deb -x "$1" "$root"
failed=0
for name in micyou micyou-cli micyou-tui; do
    required=$(readelf --version-info --wide "$root/usr/bin/$name" |
        sed -nE 's/.*Name: GLIBC_([0-9.]+) .*/\1/p' | sort -V | tail -n 1)
    echo "$name requires glibc ${required:-unknown}"
    if [[ -z "$required" ]] || ! printf '%s\n' "$required" "$baseline" | sort -VC; then
        echo "::error::$name must run with glibc $baseline" >&2
        failed=1
    fi
done
exit "$failed"
