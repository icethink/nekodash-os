# chroot 方式（ブートローダーをアンロックできない端末向け）

docomo 版 **SO-03E** のように「Bootloader unlock allowed: No」の端末では自作カーネルを起動できない。
そこで **Android のカーネルと起動の仕組みはそのまま使い、root 権限で Android の画面を止めて、
その上で Alpine Linux（chroot）から Xorg + Firefox ESR でダッシュボードを全画面表示する**。

```
電源ON → Android 起動 → init.qcom.post_boot.sh → boot-hook.sh（起動完了＋20秒待つ）
      → start.sh: `stop` で Android の画面(zygote/SurfaceFlinger)を停止
      → chroot /data/nekodash/rootfs → Xorg(fbdev: /dev/graphics/fb0) → Firefox ESR --kiosk
```

Wi‑Fi は Android 側で接続したものをそのまま使う（DNS は `getprop net.dns1` から引き継ぐ）。
adb は動き続けるので、いつでも PC から操作できる。

## 1. root 化（SO-03E / ビルド 10.1.E.0.244）

- **ソフトウェア更新はしないこと**（10.1.E.0.244 は root 化実績あり。更新すると root 化できなくなる）
- XDA Developers の「**Root with Restore by Bin4ry**」を使う（adb のバックアップ復元の穴を使う方式）
  1. タブレット：開発者向けオプション → USB デバッグ ON、セキュリティ → 提供元不明のアプリ ON
  2. PC：ツールを展開して `RunMe.bat` → `1) Normal Mode`
  3. タブレットに「データを復元」画面が出たら **「データを復元する」** を押す（パスワード欄は空のまま）
  4. 自動で再起動し、「SuperSU / Superuser」アプリが入っていれば成功

## 2. nekodash を入れる

このフォルダ（`busybox`, `nekodash-rootfs.tar.gz`, `android\`, `install.bat`）を PC の同じ場所に置き、
`adb.exe` に PATH を通して `install.bat` を実行。タブレットに root 許可の画面が出たら「許可」。

- いますぐ試す: `adb shell su -c "sh /data/nekodash/start.sh"`
- Android に戻す: `adb shell su -c "sh /data/nekodash/stop.sh"`
- 自動起動を止める: `adb shell su -c "touch /data/nekodash/disable"`
- ログ: `adb shell su -c "cat /data/nekodash/rootfs/var/log/nekodash.log"`

## 設定

- 表示するページ: `/data/nekodash/rootfs/etc/nekodash.conf` の `DASHBOARD_URL`
- 画面の向き: `/data/nekodash/rootfs/etc/X11/xorg.conf.d/10-fbdev.conf` の `Rotate`

## rootfs の作り方

Alpine v3.24 armv7 に `alpine-base xorg-server xf86-video-fbdev xf86-input-evdev xinit xset firefox-esr
font-noto-cjk font-noto-emoji unclutter-xfixes busybox-static ca-certificates tzdata` を apk で入れ、
postmarketOS の `msm-fb-refresher` と `rootfs-overlay/` を重ねて tar.gz にしたもの。
