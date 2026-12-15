#!/usr/bin/env bash
# Nightly backup of everything that cannot be re-downloaded (spec §20). Models are NOT
# copied (they are re-downloadable); their source + sha256 are recorded instead.
set -euo pipefail
D=/opt/shakhbat; B=$D/backups; mkdir -p $B; umask 077
ts=$(date +%Y%m%d-%H%M)
( cd $D && for f in models/*.gguf; do [ -f "$f" ] && sha256sum "$f"; done ) > $D/models.sha256 2>/dev/null || true
tar -C $D -czf $B/shakhbat-$ts.tar.gz --exclude=models --exclude=backups --exclude=tmp --exclude=llama --exclude=src \
    --exclude=api.key --exclude=tg.token .
ls -1t $B/shakhbat-*.tar.gz | tail -n +8 | while read -r f; do rm -f -- "$f"; done   # keep 7
echo "backup $B/shakhbat-$ts.tar.gz $(du -h $B/shakhbat-$ts.tar.gz | cut -f1)"
