#!/usr/bin/env bash
# Read-only diagnosis of load: virtualization, steal time, processes, signs of intrusion. Changes nothing.
set -u
echo "== virtualization"; systemd-detect-virt 2>/dev/null; systemd-detect-virt -c 2>/dev/null
[ -e /proc/user_beancounters ] && echo "OpenVZ beancounters present"
grep -qa container= /proc/1/environ 2>/dev/null && echo "container env: $(tr '\0' '\n' </proc/1/environ | grep container=)"
echo "kernel: $(uname -r)"; lscpu | grep -E "^CPU\(s\)|Hypervisor|Virtualization type|Model name|^Thread|^Core|^Socket"
echo "== cgroup cpu limit"; cat /sys/fs/cgroup/cpu.max 2>/dev/null || cat /sys/fs/cgroup/cpu/cpu.cfs_quota_us 2>/dev/null
echo "== loadavg (running/total tasks)"; cat /proc/loadavg
echo "== vmstat 1s x6 (us sy id wa st)"; vmstat 1 6
echo "== top cpu processes"; ps -eo pid,user,pcpu,pmem,etime,stat,comm --sort=-pcpu | head -15
echo "== process count by state"; ps -eo stat= | cut -c1 | sort | uniq -c
echo "== D-state (uninterruptible) processes"; ps -eo pid,stat,wchan:30,comm | awk '$2 ~ /^D/' | head
echo "== users with shell"; awk -F: '$7 !~ /(nologin|false)$/ {print $1, $3, $7}' /etc/passwd
echo "== authorized_keys"; for f in /root/.ssh/authorized_keys /home/*/.ssh/authorized_keys; do [ -f "$f" ] && echo "$f: $(wc -l <"$f") keys"; done
echo "== cron"; ls -la /etc/cron.d 2>/dev/null; crontab -l -u root 2>/dev/null | grep -v '^#' ; ls /var/spool/cron/crontabs 2>/dev/null
echo "== listening + established"; ss -tnp state established 2>/dev/null | head -15; ss -ltnup | head -20
echo "== recent logins"; last -n 15 -a 2>/dev/null | head -17
echo "== failed ssh attempts (24h)"; journalctl -u ssh --since "24 hours ago" --no-pager 2>/dev/null | grep -c "Failed password\|Invalid user"
echo "== suspicious names"; ps -eo pid,comm,args | grep -iE "xmrig|kdevtmpfs|kinsing|minerd|cryptonight|\.x86_64|/tmp/|/dev/shm/" | grep -v grep | head
ls -la /tmp /dev/shm 2>/dev/null | head -20
echo "== systemd services enabled"; systemctl list-unit-files --state=enabled --no-pager | head -40
