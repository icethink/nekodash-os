#!/system/bin/sh
# ダッシュボードを止めて Android に戻す
N=/data/nekodash; BB=$N/busybox; R=$N/rootfs
$BB pkill -f nekodash-browser; $BB pkill firefox-esr; $BB pkill Xorg; $BB pkill msm-fb-refresher
sleep 2
for m in dev/shm dev/pts dev proc sys tmp run; do $BB umount -l $R/$m 2>/dev/null; done
echo nekodash > /sys/power/wake_unlock 2>/dev/null
start
