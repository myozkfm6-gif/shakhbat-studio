#!/usr/bin/env bash
# Installs llama.cpp and the brain models as services. Run as root.
# Inputs (env): BRAIN_API_KEY, MODEL_A (hf repo:quant), MODEL_B (hf repo:quant)
set -euo pipefail
: "${BRAIN_API_KEY:?missing}" "${MODEL_A:?missing}" "${MODEL_B:?missing}"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq curl unzip ca-certificates python3 libgomp1 >/dev/null
D=/opt/shakhbat; mkdir -p $D/models $D/bin
# 1) llama.cpp prebuilt CPU build for Ubuntu x64 (official GitHub release)
url=$(curl -s https://api.github.com/repos/ggml-org/llama.cpp/releases/latest | python3 -c 'import sys,json
d=json.load(sys.stdin); a=[x["browser_download_url"] for x in d["assets"] if "bin-ubuntu-x64" in x["name"] and x["name"].endswith(".zip")]; print(a[0] if a else "")')
if [ -n "$url" ]; then
  rm -rf $D/llama && mkdir -p $D/llama && curl -sL "$url" -o /tmp/llama.zip && unzip -q -o /tmp/llama.zip -d $D/llama
  srv=$(find $D/llama -name llama-server -type f | head -1)
fi
if [ -z "${srv:-}" ]; then
  echo "prebuilt not found, building from source"
  apt-get install -y -qq build-essential cmake git libcurl4-openssl-dev >/dev/null
  rm -rf $D/src && git clone -q --depth 1 https://github.com/ggml-org/llama.cpp $D/src
  cmake -S $D/src -B $D/src/build -DCMAKE_BUILD_TYPE=Release -DLLAMA_CURL=ON >/dev/null
  cmake --build $D/src/build --target llama-server -j2 >/dev/null
  srv=$D/src/build/bin/llama-server
fi
chmod +x "$srv"; ln -sf "$srv" $D/bin/llama-server
echo "llama-server: $srv"; $D/bin/llama-server --version 2>&1 | tail -1 || true
# 2) secret key file (readable by root only)
umask 077; printf '%s' "$BRAIN_API_KEY" > $D/api.key; umask 022
# 3) one systemd service per model. -hf downloads model + vision projector.
mk() { # name port model ctx
cat > /etc/systemd/system/shakhbat-$1.service <<UNIT
[Unit]
Description=Shakhbat brain $1 ($3)
After=network-online.target
[Service]
Environment=LLAMA_CACHE=$D/models
Environment=LD_LIBRARY_PATH=$(dirname "$srv")
ExecStart=$D/bin/llama-server -hf $3 --host 0.0.0.0 --port $2 -c $4 -t 2 --api-key-file $D/api.key --jinja -np 1 --cache-type-k q8_0 --cache-type-v q8_0 -fa on --no-webui
Restart=on-failure
RestartSec=10
MemoryMax=5G
[Install]
WantedBy=multi-user.target
UNIT
}
mk a 8080 "$MODEL_A" 8192
mk b 8081 "$MODEL_B" 8192
systemctl daemon-reload
systemctl enable -q shakhbat-a shakhbat-b
systemctl restart shakhbat-a; systemctl restart shakhbat-b
# 4) wait for model downloads + load
for port in 8080 8081; do
  for i in $(seq 1 90); do
    code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:$port/health || true)
    [ "$code" = 200 ] && { echo "port $port ready"; break; }; sleep 10
  done
done
systemctl --no-pager --lines=0 status shakhbat-a shakhbat-b | grep -E "Active|Memory" || true
free -m
