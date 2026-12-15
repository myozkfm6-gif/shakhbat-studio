#!/usr/bin/env python3
"""HTTPS address for the brain without open ports: a Cloudflare quick tunnel (outbound only).
The address can change when the tunnel restarts; every new address is saved to host.txt and sent
to the owner's Telegram (the API key only once). Nothing secret is printed to the journal."""
import os, re, subprocess, sys, time
sys.path.insert(0, os.path.dirname(__file__))
from tg import send
D = os.environ.get("SHAKHBAT_HOME", "/opt/shakhbat")
URL = re.compile(r"https://[a-z0-9-]+\.trycloudflare\.com")

def main():
    p = subprocess.Popen(["/usr/local/bin/cloudflared", "tunnel", "--no-autoupdate", "--protocol", "http2", "--url", "http://127.0.0.1:8090"],
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    for line in p.stdout:
        if "ERR" in line or "INF Registered" in line or "error" in line.lower():
            print(URL.sub("https://<host>.trycloudflare.com", line.strip())[:220], flush=True)
        m = URL.search(line)
        if not m: continue
        host = m.group(0).replace("https://", "")
        last = open(f"{D}/host.txt").read().strip() if os.path.exists(f"{D}/host.txt") else ""
        open(f"{D}/host.txt", "w").write(host)
        if host == last: continue
        print("tunnel address changed", flush=True)
        msg = "🔗 عنوان عقل شخبط" + (" الجديد (تغيّر بعد إعادة تشغيل):" if last else ":") + "\nhttps://" + host + "/v1"
        if not os.path.exists(f"{D}/.key_sent"):
            msg += "\nالمفتاح (لا تشاركه):\n" + open(f"{D}/api.key").read().strip()
            open(f"{D}/.key_sent", "w").write(str(int(time.time())))
        msg += "\nبالتطبيق: النماذج والاتصال ← «عقل شخبط (سيرفرك)» ← الصق العنوان" + (" والمفتاح" if "المفتاح" in msg else "") + ". بعدها امسح هذه الرسالة."
        for _ in range(5):
            try: send(msg); break
            except Exception: time.sleep(10)
    return p.wait()

if __name__ == "__main__":
    sys.exit(main())
