#!/usr/bin/env bash
# Installs the new bot + gateway files, links the channel, and self-tests (no model reinstall).
set -euo pipefail
D=/opt/shakhbat
cp -f /root/up/brain/brain.py $D/brain/; cp -f /root/up/ops/*.py $D/ops/; chmod +x $D/ops/*.py
umask 077; echo "-1002627009415" > $D/tg.channel; umask 022
systemctl restart shakhbat-brain shakhbat-bot; sleep 5
systemctl is-active shakhbat-brain shakhbat-bot
python3 $D/ops/bot_selftest.py
