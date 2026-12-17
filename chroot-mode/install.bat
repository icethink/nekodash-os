@echo off
rem nekodash（chroot 方式）を SO-03E に入れる。adb と root 化済みが前提。
rem 使い方: このフォルダに adb.exe を置くか PATH を通して、install.bat を実行
adb wait-for-device
adb shell mkdir -p /data/local/tmp/nekodash
adb push busybox /data/local/tmp/nekodash/
adb push android\start.sh /data/local/tmp/nekodash/
adb push android\stop.sh /data/local/tmp/nekodash/
adb push android\boot-hook.sh /data/local/tmp/nekodash/
adb push android\setup.sh /data/local/tmp/nekodash/
adb push nekodash-rootfs.tar.gz /data/local/tmp/nekodash/
echo タブレットに「スーパーユーザー」の許可画面が出たら「許可」を押してください
adb shell su -c "sh /data/local/tmp/nekodash/setup.sh autostart"
echo.
echo 準備完了。いますぐ試すには: adb shell su -c "sh /data/nekodash/start.sh"
echo Android に戻すには:       adb shell su -c "sh /data/nekodash/stop.sh"
pause
