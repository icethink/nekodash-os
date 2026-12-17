# nekodash-os 🐾

昔の **Sony Xperia Tablet Z** に軽い Linux（postmarketOS / Nura ベース）を入れて、
電源を入れたら **ダッシュボード（時計・日付・天気・カレンダー）だけを全画面表示する専用機** にするプロジェクト。

| モデル | コードネーム | pmaports のデバイス名 |
|---|---|---|
| SGP311 / SGP312（Wi‑Fi 版） | pollux_windy | `sony-pollux_windy` |
| SGP321 / **SO-03E（docomo）**（LTE 版） | pollux | `sony-pollux` |

> ⚠️ **docomo 版 SO-03E はブートローダーのアンロックが禁止されている個体が多い。**
> 先に `*#*#7378423#*#*` →「サービス情報」→「設定」で **Bootloader unlock allowed: Yes** を確認すること。
> No の場合、この OS は起動できない → **`chroot-mode/`**（root 化して Android の上で Alpine Linux を動かす方式）を使う。

## 中身

| 場所 | 内容 |
|---|---|
| `dashboard/index.html` | ダッシュボード画面。PC のブラウザで開けば見た目を確認できる。設定は先頭の `CONFIG` |
| `pmaports/device/testing/linux-sony-pollux*/` | カーネル（LineageOS の apq8064 カーネル 3.4.113 ＋ postmarketOS 用設定） |
| `pmaports/device/testing/device-sony-pollux*/` | 機種パッケージ（起動イメージのアドレス、カーネル引数など） |
| `pmaports/device/testing/firmware-sony-fusion3/` | Wi‑Fi ファームウェア（pmaports の archived から復活） |
| `pmaports/main/dashboard-kiosk/` | 起動すると Xorg(fbdev) ＋ Firefox ESR のキオスクでダッシュボードを開くパッケージ |
| `chroot-mode/` | アンロック不可の端末向け：root 化した Android の画面を止めて Alpine Linux からダッシュボードを出す方式 |
| `android-kiosk/` | 予備案：Android のまま使う「ダッシュボード専用ホームアプリ」のソース |

## 仕組み

- カーネルは **メーカー由来の 3.4 系**（postmarketOS の downstream 方式）。本家 Linux にはこの機種の対応が無いため。
  pmaports の `archived/linux-sony-yuga-downstream`（Xperia Z、同じ fusion3 プラットフォーム）のパッチで
  新しい GCC でもビルドできるようにしてある。
- 3.4 カーネルは systemd 非対応なので **OpenRC** を使う。
- 画面は `/dev/fb0`（`msm-fb-refresher` で定期更新）に Xorg の fbdev ドライバで描き、Firefox ESR を `--kiosk` 表示。
  （Alpine の armv7 には Chromium が無い）
- 内部ストレージは書き換えず、**microSD に OS を入れて USB から一時起動** して試せる。

## ビルド手順（Linux PC）

```sh
git clone https://gitlab.nura.eco/nura/pmbootstrap.git
git clone https://gitlab.nura.eco/nura/pmaports.git
cp -r nekodash-os/pmaports/device/testing/* pmaports/device/testing/
cp -r nekodash-os/pmaports/main/dashboard-kiosk pmaports/main/
rm -rf pmaports/device/archived/firmware-sony-fusion3   # testing 側と重複するため

./pmbootstrap/pmbootstrap.py init
#   pmaports の場所 = 上の pmaports
#   vendor = sony, device = pollux（LTE/SO-03E）または pollux_windy（Wi‑Fi）
#   user interface = console, service manager = openrc
./pmbootstrap/pmbootstrap.py checksum linux-sony-pollux device-sony-pollux firmware-sony-fusion3 dashboard-kiosk
./pmbootstrap/pmbootstrap.py install --add dashboard-kiosk --sdcard=/dev/sdX   # microSD に直接書く
./pmbootstrap/pmbootstrap.py export                                             # boot.img を取り出す
```

ビルド済みイメージを使う場合は、`nekodash-<device>-sdcard.img.xz` を
[Raspberry Pi Imager](https://www.raspberrypi.com/software/) や balenaEtcher で microSD に書き込めばよい。

## タブレット側の手順

1. **ブートローダーのアンロック**（元に戻しにくい・内部データは全部消える）
   - 上の「Bootloader unlock allowed」が **Yes** であることを確認
   - Sony の公式アンロックページでコードを取得し、`fastboot oem unlock 0x<コード>`
2. 電源を切った状態で **音量＋を押しながら USB をつなぐ** → 青ランプで fastboot モード
3. microSD を挿して `fastboot boot boot.img`（内部には書き込まない一時起動）
4. 数十秒〜数分でダッシュボードが出れば成功。うまく動いたら `fastboot flash boot boot.img` で常用化

初期ユーザー: `user` / パスワード `147147`（**必ず変更すること**。USB でつなぐと `ssh user@172.16.42.1` で入れる）

## 設定の変更

- 表示するページを Web 上のものにしたい: `/etc/conf.d/dashboard-kiosk` の `DASHBOARD_URL`
- 画面の向き: `/etc/X11/xorg.conf.d/10-fbdev.conf` の `Option "Rotate"`
- 天気の地点など: `/usr/share/dashboard/index.html` の `CONFIG`

## まだ分かっていないこと（実機で確認）

- 画面の向き・タッチの座標
- Wi‑Fi（WCNSS ファームウェアは同梱済み）が動くか
- Firefox がソフトウェア描画で重すぎないか
