#!/usr/bin/env bash
# Downloads the pronunciation data the engine needs, pinned to one upstream commit.
set -euo pipefail
cd "$(dirname "$0")/.."
BASE="https://huggingface.co/amkyawdev/nara-voice-engine/resolve/807b842936a12bc4edb263f833785ef15eb5185a/python/nara_engine"
OUT="app/src/main/assets/nara"
mkdir -p "$OUT"
get() { curl -fL --retry 3 -o "$OUT/$2" "$BASE/$1"; test -s "$OUT/$2"; }
get frontend/lexicon_exceptions.tsv lexicon_exceptions.tsv
get frontend/mined_rules.tsv mined_rules.tsv
get data/CMUDICT-LICENSE.txt CMUDICT-LICENSE.txt
get data/en_dict.tsv.gz en_dict.tsv.gz
gunzip -f "$OUT/en_dict.tsv.gz"
cp third_party/nara/LICENSE third_party/nara/NOTICE "$OUT/"
echo "Assets ready in $OUT"
