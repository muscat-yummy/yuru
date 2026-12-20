# 開発者向けガイド

[README](../README.md) · [回帰テスト](../qa/README.md)

## CI とビルド

Python 3.10 以上と Java 17 以上を PATH に入れて、リポジトリ直下で python build.py を実行。Windows は py -3 build.py でも可。初回は依存ファイルをダウンロードし SHA-256 で照合する。Minecraft 本体や各ライブラリは同梱しない。Yarn の named でコンパイルし Tiny Remapper で intermediary に変換。Mixin の対象メソッドは 1.20.4 の intermediary 名で固定している。他バージョン向けにバージョン文字列だけを書き換えないこと。

GitHub Actions の Fabric 1.20.4 ジョブはビルド後に `python ci/verify.py` でクラス・画像・同梱ライブラリを検査し、jar と SHA-256 を成果物にまとめる。ゲーム起動テストは CI に含めていない。Baritone の公式 jar はビルド時に取得する。設定済みの検証値は dependencies.json にある。手元の改変版を使う場合は同じ場所に置き、検証値も合わせる。

起動画面とメニューの半角英数字・記号は Jost（Regular 400・Bold 700）、日本語は M PLUS Rounded 1c（Regular 400・Bold 700）、未収録文字には Noto Sans CJK JP の文字画像を同梱。追加のフォント導入は不要。生成元は art/MakeAtlas.java、ライセンスは res/licenses を参照。文字画像にない文字列は Minecraft のフォントで表示する。

起動画面の Yuru には Jost Bold の専用画像を使用。再生成する場合は `art/Word.java` に `Jost_700Bold.ttf` のパスを渡す。

## 動作確認の範囲

Java 21、Minecraft 1.20.4、Fabric Loader 0.16.10 のシングルプレイで2人同時参加、ツルハシを持つサブへの切り替え、元のプレイヤーへの復帰、ダイヤ鉱石の採掘、サブだけの切断を確認した。マルチプレイの実サーバー、AuthMe、外部連携、複数のサブを同時に動かす場合、他の描画 Mod との組み合わせは未検証。サーバーリソースパック や HUD 拡張など、クライアント全体で共有される機能はアカウント別に分離されない。
