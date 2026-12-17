#!/system/bin/sh
# 起動時に自動でダッシュボードへ切り替える（init.qcom.post_boot.sh から呼ばれる）
# 止めたいとき: adb shell su -c "/data/nekodash/busybox touch /data/nekodash/disable"; adb reboot
[ -f /data/nekodash/disable ] && exit 0
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
sleep 20   # Wi‑Fi がつながるのを待つ
/system/bin/sh /data/nekodash/start.sh
