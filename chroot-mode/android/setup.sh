#!/system/bin/sh
# adb で /data/local/tmp に送ったファイルを /data/nekodash に展開する（root で実行）
T=/data/local/tmp/nekodash
N=/data/nekodash
mkdir -p $N
chmod 755 $T/busybox
$T/busybox cp $T/busybox $N/busybox
BB=$N/busybox
$BB cp $T/start.sh $T/stop.sh $T/boot-hook.sh $N/; chmod 755 $N/*.sh
if [ ! -d $N/rootfs/usr ]; then
	echo "rootfs を展開中（数分かかる）..."
	mkdir -p $N/rootfs
	$N/busybox tar -xzf $T/nekodash-rootfs.tar.gz -C $N/rootfs
fi
echo "展開完了"

# 自動起動：/system/etc/install-recovery.sh から boot-hook を呼ぶ
if [ "$1" = "autostart" ]; then
	mount -o remount,rw /system
	f=/system/etc/install-recovery.sh
	if [ -f $f ] && ! $BB grep -q nekodash $f; then $BB cp $f $f.nekodash-orig; fi
	[ -f $f ] || echo '#!/system/bin/sh' > $f
	$BB grep -q nekodash $f || echo '/system/bin/sh /data/nekodash/boot-hook.sh &' >> $f
	chmod 755 $f
	mount -o remount,ro /system
	echo "自動起動を設定した"
fi
$BB rm -rf $T
