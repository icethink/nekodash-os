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

# 自動起動：Android の起動完了時に root で動く /system/etc/init.qcom.post_boot.sh に1行足す
# （Sony の SO-03E には install-recovery.sh が無いため）
if [ "$1" = "autostart" ]; then
	f=/system/etc/init.qcom.post_boot.sh
	if [ ! -f $f ]; then
		echo "$f が無いので自動起動は設定しない（手動で start.sh を実行）"
	elif $BB grep -q nekodash $f; then
		echo "自動起動は設定済み"
	else
		$BB mount -o remount,rw /system
		$BB cp -p $f $f.nekodash-orig
		# 最後に exit がある場合でも動くよう、2行目に差し込む
		$BB sed -i '1a /data/nekodash/busybox setsid /system/bin/sh /data/nekodash/boot-hook.sh </dev/null >/dev/null 2>&1 \& # nekodash' $f
		$BB mount -o remount,ro /system
		echo "自動起動を設定した（元のファイルは $f.nekodash-orig）"
	fi
fi
$BB rm -rf $T
