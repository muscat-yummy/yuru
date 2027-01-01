> **Bedrock 試験版**　[0.8.5-beta.2 をダウンロード](https://github.com/muscat-yummy/yuru/releases/download/v0.8.5-beta.2/Yuru-0.8.5-beta.2-1.20.4.jar) · [接続条件と使い方](docs/bedrock.md)  
> Alt Tool で Bedrock 26.50 / RakNet の接続と本体周辺での操作を試せるブランチ。以下の通常版リンクは安定版用。

<p align="center">
  <img src="res/assets/yuru/icon.png" width="112" alt="Yuru Client">
</p>

<h1 align="center">Yuru Client</h1>

<p align="center">描画、移動、戦闘、サブアカウントの操作をひとつのメニューにまとめた Minecraft Fabric Mod。</p>

<p align="center">
  <img alt="Minecraft 1.20.4" src="https://img.shields.io/badge/Minecraft-1.20.4-689762">
  <a href="https://fabricmc.net/use/installer/"><img alt="Fabric Loader" src="https://img.shields.io/badge/Loader-Fabric-c7b89b"></a>
  <img alt="Java 17+" src="https://img.shields.io/badge/Java-17%2B-e69552">
  <a href="https://github.com/muscat-yummy/yuru/actions/workflows/build.yml"><img alt="Build" src="https://github.com/muscat-yummy/yuru/actions/workflows/build.yml/badge.svg"></a>
</p>

<p align="center">
  <a href="https://github.com/muscat-yummy/yuru/releases/download/v0.8.4/Yuru-0.8.4-1.20.4.jar"><strong>Download v0.8.4 (.jar)</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/muscat-yummy/yuru/releases">Releases</a> &nbsp;·&nbsp;
  <a href="docs/guide.md">使い方</a> &nbsp;·&nbsp;
  <a href="https://github.com/muscat-yummy/yuru/issues">Issues</a>
</p>

## Installation

1. Minecraft Java Edition **1.20.4** に [Fabric Loader](https://fabricmc.net/use/installer/) をインストールします。
2. [Releases](https://github.com/muscat-yummy/yuru/releases/latest) の **Assets** から `.jar` をダウンロードし、ゲームディレクトリの `mods` に入れます。
3. Fabric で起動し、タイトル画面またはワールド内で <kbd>Delete</kbd> を押します。

Java 17 以上が必要です。Fabric API は不要です。Baritone は同梱されているため、旧版の Yuru と単体の Baritone は外してください。

## Usage

初回は **Standard** で起動します。左下のスイッチで **Advanced** に切り替えると、拡張モジュールと Alt Tool、Baritone が使えます。

- **Modules** で機能名を検索し、行を選ぶと右側に設定が開きます。よく使う機能は ☆ でお気に入りに登録できます。
- **Keybinds** では、たとえば `*toggle Zoom,Fullbright` を登録すると、ひとつのキーで両方を切り替えられます。
- **Configs** で設定に名前を付けて JSON で共有できます。受け取ったファイルは Configs にドロップして内容を確認できます。
- **Alt Tool** で Microsoft にログインするかオフライン名を保存し、「参加」を押すと同じワールドに接続します。「操作」で切り替え、<kbd>F8</kbd> でTab順に巡回します。逆順は Shift＋F8 です。
- **[Baritone](docs/guide.md#baritone)** で複数の鉱石をまとめて採掘し、サブから本体へ回収できます。範囲の掘削・設置と設計図の建築は、ワールドに表示した枠を確認してから開始します。
- チャットで `*` を入力するとMinecraft 標準の候補欄が開きます。<kbd>↑</kbd> <kbd>↓</kbd> で選んで <kbd>Tab</kbd> で補完します。

[モジュールとコマンドのガイド](docs/guide.md) · [Alt Tool の使い方](docs/guide.md#alt-tool)

## Combat

Advanced の **Alt Tool** でサブを参加させ、**Combat** の左でサブ、中央でモードを選び、右で設定と開始・停止を操作します。Duel は操作中のキャラと対戦、Target は名前で相手を指定、Counter は攻撃されたときに反撃します。

「ボディーガード」は本体を追い、「ALSOK」はサブの開始地点を巡回します。攻撃対象と半径はサブごとに選べます。仲間は `*trust add 名前` で両方の対象から外せます。

`*line` で待機中のサブが本体から見て左から名前の末尾の番号順に、2ブロック間隔で並びます。整列したら `*dance` で人数に合わせたステップやターンを楽しめます。もう一度 `*dance` で停止します。

Panda Duel を使っていた場合は起動前に旧 `panda_duel-*.jar` を外してください。[操作方法とコマンド](docs/guide.md#combat)

## Addons

アドオンの jar を Yuru と一緒に `mods` に入れて再起動すると、**Addons** に機能が並びます。サブを操作する場合は Advanced で Alt Tool から参加させ、Addons 内で対象を選びます。

[アドオンの作り方](docs/addons.md) · [Java API](src/YuruAddon.java)

## Building

Python 3.10 以上、Maven 3.9、JDK 17 以上を用意し、リポジトリ直下で実行します。

```sh
python build.py
python ci/verify.py
```

ビルドした jar はリポジトリ直下に出力されます。[開発者向けガイド](docs/development.md)

## Bugs & Suggestions

[Issues](https://github.com/muscat-yummy/yuru/issues) に不具合や機能の提案を投稿できます。不具合の場合は Yuru と Fabric Loader のバージョン、併用 Mod、再現手順を添えてください。
