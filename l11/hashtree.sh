#!/usr/bin/env bash
# usage: tools_hashtree.sh DIR  -> sorted "sha256  path" of every file (build/ and original/ ignored)
cd "$1" && find . -type f ! -path './build/*' ! -path './original/*' -print0 | sort -z | xargs -0 sha256sum
