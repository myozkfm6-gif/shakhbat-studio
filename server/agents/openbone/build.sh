#!/usr/bin/env bash
# يحزم خادم OpenBone MCP الأصلي (openbone/upstream/packages/mcp، رخصة MIT) بملف واحد للسيرفر.
# الكود ما يتعدل؛ esbuild يجمعه، وتبقى 3 حزم خارجية تنصب بـ npm على السيرفر (canvas أصلية، esbuild، quickjs).
# usage: build.sh <repo-root>   (يحتاج Node 20+ و pnpm)
set -euo pipefail
R=$(cd "$1" && pwd); U=$R/openbone/upstream; O=$(cd "$(dirname "$0")" && pwd)
(cd "$U" && pnpm install --frozen-lockfile --filter "@openbone/mcp..." >/dev/null)
ESB=$(ls -d "$U"/node_modules/.pnpm/esbuild@*/node_modules/esbuild/bin/esbuild | head -1)
"$ESB" "$U/packages/mcp/src/bin.ts" --bundle --platform=node --format=esm --target=node20 --outfile="$O/openbone-mcp.mjs" \
  --external:@napi-rs/canvas --external:esbuild --external:quickjs-emscripten \
  --banner:js="import { createRequire as __cr } from 'module'; const require = __cr(import.meta.url);" --log-level=warning
cp "$U/LICENSE" "$O/LICENSE.openbone"
echo "openbone-mcp.mjs $(du -h "$O/openbone-mcp.mjs" | cut -f1)"
