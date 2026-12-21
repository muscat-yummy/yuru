# 開発者向けガイド

[README](../README.md) · [回帰テスト](../qa/README.md)

## CI とビルド

Python 3.10 以上、Maven 3.9、JDK 17 以上を PATH に入れて、リポジトリ直下で python build.py を実行。Windows は py -3 build.py でも可。初回は依存ファイルをダウンロードし SHA-256 で照合する。Minecraft 本体は同梱しない。MinecraftAuth 5.0.2 と依存ライブラリは auth/pom.xml で名前空間を分けて同梱する。auth/Check.java は配布 jar だけで Java 版の認証ビルダーと端末コードのリンクをオフライン確認する。Yarn の named でコンパイルし Tiny Remapper で intermediary に変換。Mixin の対象メソッドは 1.20.4 の intermediary 名で固定している。他バージョン向けにバージョン文字列だけを書き換えないこと。

GitHub Actions の Fabric 1.20.4 ジョブはビルド後に `python ci/verify.py` でクラス・画像・同梱ライブラリを検査し、jar と SHA-256 を成果物にまとめる。ゲーム起動テストは CI に含めていない。Baritone の公式 jar はビルド時に取得する。設定済みの検証値は dependencies.json にある。手元の改変版を使う場合は同じ場所に置き、検証値も合わせる。

起動画面とメニューの半角英数字・記号は Jost（Regular 400・Bold 700）、日本語は M PLUS Rounded 1c（Regular 400・Bold 700）、未収録文字には Noto Sans CJK JP の文字画像を同梱。追加のフォント導入は不要。生成元は art/MakeAtlas.java、ライセンスは res/licenses を参照。文字画像にない文字列は Minecraft のフォントで表示する。

起動画面の Yuru には Jost Bold の専用画像を使用。再生成する場合は `art/Word.java` に `Jost_700Bold.ttf` のパスを渡す。

## 動作確認の範囲

0.6.0 開発中の Fabric 1.20.4 内蔵サーバーで、次の動作を確認した。

- サブの名前だけ保存したときはログイン人数に変化なし。2人の参加後は本体を含め3人。Baritone で2人を選び、各自の近くのダイヤ鉱石が両方とも消えたことをサーバー側で確認した。
- KillAura と Criticals の Packet を併用し、Yuru のメニュー表示中に素手で牛に与えたダメージは 1.5。NoFall と SilentAim も有効にした。
- Creative Fly をジャンプ2回で開始し、フォーカス喪失をシミュレートした5秒後とメニュー表示中に高度を確認した。
- JSON の保存、適用、取り消し、サブからのチャット、ブロック名の Tab 補完。

配布版のビルドではクラス、リソース、Mixin、同梱ライブラリを CI が検査する。全設定の組み合わせ、実際の Microsoft 認証、外部マルチプレイ、AuthMe、他の描画 Mod との組み合わせは未検証。リソースパックや HUD 拡張など、クライアント全体で共有される機能はアカウントごとに分離されない。

## 設定を追加するとき

`Options.java` に詳細設定を定義する。数値には範囲と初期値を指定する。詳細設定は Profiles の JSON 共有対象になるため、個人情報、認証情報、コマンドなどの入力欄には使わない。JSON の設定項目は許可リスト方式で、未知の項目や範囲外の値は適用前に拒否する。
