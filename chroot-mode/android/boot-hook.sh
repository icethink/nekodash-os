#!/system/bin/sh
# 起動時に自動でダッシュボードへ切り替える（install-recovery.sh から呼ばれる）
# 止めたいとき: adb shell su -c "touch /data/nekodash/disable; reboot"
[ -f /data/nekodash/disable ] && exit 0
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
sleep 20   # Wi‑Fi がつながるのを待つ
/system/bin/sh /data/nekodash/start.sh
