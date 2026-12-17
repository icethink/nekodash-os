#!/system/bin/sh
# Android（root）から呼ぶ：Android の画面を止めて、Alpine Linux のダッシュボードに切り替える
N=/data/nekodash
BB=$N/busybox
R=$N/rootfs
[ -f $N/disable ] && { echo "nekodash disabled ($N/disable)"; exit 0; }

# DNS を Android から引き継ぐ（Wi‑Fi は Android 側で繋いだまま使う）
d1=$(getprop net.dns1); d2=$(getprop net.dns2)
: > $R/etc/resolv.conf
[ -n "$d1" ] && echo "nameserver $d1" >> $R/etc/resolv.conf
[ -n "$d2" ] && echo "nameserver $d2" >> $R/etc/resolv.conf
$BB grep -q nameserver $R/etc/resolv.conf || echo "nameserver 8.8.8.8" > $R/etc/resolv.conf

# 眠らないようにする
echo nekodash > /sys/power/wake_lock 2>/dev/null

# Android の画面（SurfaceFlinger / zygote）を止める。adb はそのまま使える
stop
sleep 2

# 画面の明るさ
for b in /sys/class/leds/*backlight*/brightness /sys/class/leds/lcd*/brightness; do
	[ -f "$b" ] && echo 200 > "$b"
done

# chroot の準備
for m in dev proc sys; do
	$BB mountpoint -q $R/$m || $BB mount -o bind /$m $R/$m
done
$BB mountpoint -q $R/dev/pts || $BB mount -t devpts devpts $R/dev/pts
$BB mountpoint -q $R/tmp || $BB mount -t tmpfs tmpfs $R/tmp
$BB mountpoint -q $R/run || $BB mount -t tmpfs tmpfs $R/run
$BB mkdir -p $R/dev/shm
$BB mountpoint -q $R/dev/shm || $BB mount -t tmpfs tmpfs $R/dev/shm

$BB chroot $R /usr/bin/nekodash-session &
echo "nekodash started"
