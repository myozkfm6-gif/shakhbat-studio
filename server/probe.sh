#!/usr/bin/env bash
# Read-only look at the server and at which model files exist. Changes nothing.
set -u
echo "== system"; uname -a; . /etc/os-release; echo "$PRETTY_NAME"
echo "== cpu"; nproc; grep -m1 "model name" /proc/cpuinfo; grep -o -w -E 'avx2|avx512f|fma' /proc/cpuinfo | sort -u | tr '\n' ' '; echo
echo "== memory"; free -m
echo "== disk"; df -h /
echo "== listening ports"; ss -ltnp 2>/dev/null | awk 'NR>1{print $4}' | sort -u
echo "== models on Hugging Face"
for repo in ggml-org/gemma-4-E2B-it-GGUF unsloth/gemma-4-E2B-it-GGUF bartowski/google_gemma-4-E2B-it-GGUF \
            Qwen/Qwen3-VL-2B-Instruct-GGUF ggml-org/Qwen3-VL-2B-Instruct-GGUF unsloth/Qwen3-VL-2B-Instruct-GGUF; do
  files=$(curl -s -m 20 "https://huggingface.co/api/models/$repo" | python3 -c 'import sys,json
try:
  d=json.load(sys.stdin); print(" ".join(s["rfilename"] for s in d.get("siblings",[]) if s["rfilename"].endswith(".gguf")))
except Exception: print("")')
  if [ -n "$files" ]; then echo "OK  $repo: $files"; else echo "--  $repo (not found)"; fi
done
echo "== latest llama.cpp release"
curl -s -m 20 https://api.github.com/repos/ggml-org/llama.cpp/releases/latest | python3 -c 'import sys,json
d=json.load(sys.stdin); print(d.get("tag_name")); [print(" ",a["name"]) for a in d.get("assets",[]) if "ubuntu" in a["name"]]'
