# Yuru Client 0.4.2

Minecraft Java 1.20.4 / Fabric Loader 0.16.10 / Java 17 以上。配布するのは Yuru-0.4.2-1.20.4.jar のみ。Fabric のゲームフォルダの mods に入れる。Fabric API は不要。Baritone API Fabric 1.10.2 を同梱。別途 Baritone を入れないこと。サーバー別の利用制限は設けていない。

## 表示モード

Standard はライトテーマ、Advanced はダークテーマ。Alt Tool のタブ、専用コマンド、外部連携は Advanced のみ。外部連携に使う別クライアントでも Advanced を有効にする。Standard に戻すと同一 JVM のサブは接続を維持し、本体に操作が戻る。作業中のサブには一時停止を要求する。再開は Advanced で行う。別プロセスの作業は切り替える前にそのクライアントで停止する。

## 1つのウィンドウで操作する

シングルプレイ、またはオフライン名で参加できるマルチプレイで使える。Delete → 左下を Advanced に変更 → Alt Tool に移動し、名前を入力して「サブ追加」を押す。外部連携はオフのままでよい。一覧に表示されたら「操作する」で切り替え、F8 で本体に戻る。「退出」でサブだけを切断できる。

接続、ワールド、所持品、HUD、視点、Baritone のインスタンスをアカウントごとに保持する。通常のサブ追加では JVM を増やさず、操作中のワールドだけを直接描画する。解像度や FPS に映像転送用の上限はかからない。切り替え時にチャンクを再描画するため一時的に負荷が上がることがある。裏のワールドも通信とシミュレーションを続けるため、アカウント数と描画距離に応じて CPU とメモリが必要。Yuru のモジュール設定と Baritone のグローバル設定は共通。

オンライン認証が要求されるサーバーでは追加のオフライン名による接続を終了する。Mod 内 Microsoft OAuth は未実装。既存の Microsoft アカウントを別ランチャーで使う方法は下記の外部連携を参照。

## Baritone

接続したサブ垢の名前をクリックし、採掘開始を選ぶと通常と深層のダイヤ鉱石を対象に採掘を依頼する。任意の指示は入力欄に「名前 コマンド」を入力して Baritone ボタンを押す。例は YuruSub goto 100 64 200。実行中に F8 で戻っても停止指示は送らない。同じ JVM 内では対象の接続に直接指示を渡す。

- `*bot YuruSub mine diamond_ore deepslate_diamond_ore` で採掘を依頼。
- `*bot YuruSub pause` と `*bot YuruSub resume` で一時停止と再開。
- `*bot YuruSub status` で状態を照会。
- `*bot YuruSub stop` で中止を要求。
- `*bot all stop` の対象は操作元以外の連携中かつサーバー接続済みのクライアント。
- 自分のユーザー名を指定すると手元でも実行できる。

受付表示はコマンド処理に渡した段階を示す。引数のエラーや経路探索失敗は対象側のチャットも確認する。作業状態は約1秒ごとに更新。外部連携での指示は15秒で期限切れになる。連続した複数の採掘指示は Baritone 側で後の目標に切り替わる。順次完了を待つ機能はない。Baritone 操作と AutoWalk、Fly、Speed は競合しうるので同時使用を避ける。

同梱した未改変版の [Baritone のソース](https://github.com/cabaletta/baritone/tree/v1.10.2) とライセンスについては res/licenses も参照。
## 最初の操作

タイトル画面かワールドで Delete。左下のスイッチでStandard と Advanced を切り替える。Standard では拡張モジュールの設定を保持して動作を停止する。起動時モードとメニューキーは設定から変更。Esc またはメニューキーで閉じる。文字入力中は最初の Esc で入力解除。設定は config/yuru.properties に保存。キーがわからなくなったら終了して v.menu=261 に戻す。

一覧はホイールでスクロール。☆でお気に入り登録、検索欄横の☆で絞り込み。行を選択すると右側に設定が出る。スライダーはドラッグ可能。キー割り当て画面では入力後に「割り当て」を押し、キーを押す。同じキーは上書き。通常操作と競合するキーに注意。

## チャットとマクロ

先頭 * はローカルで消費する。セミコロン区切りで左から実行。/ で始まるマクロ内の項目と AuthMe のコマンドは実際にサーバーへ送る。通常の発言の自動送信は行わない。

| 入力 | 動作 |
|---|---|
| `*toggle Fly,Speed` | それぞれの状態を反転 |
| `*on ESP,Radar;*off Fly` | まとめて指定 |
| `*mark 拠点` | Waypoint を有効にし現在地を記録。*mark clear で削除 |
| `*mode` | 起動設定を変えずモード切り替え |
| `*bind 82 *toggle Zoom` | R に割り当て。番号は GLFW |
| `*unbind 82` | 割り当てを削除 |
| `*money balance` | スコアボードの残高 objective を変更 |
| `*alts` | 連携中の名前一覧 |
| `*offline YuruSub` | 同一 JVM にサブ接続を追加 |
| `*leave YuruSub` | サブの接続を終了 |
| `*process YuruSub` | 従来の別プロセス起動（外部連携） |
| `*join YuruSub` | タイトル画面で待機中の別クライアントを呼ぶ |
| `*change YuruSub` | 本体ウィンドウでサブを操作。F8 で本体に戻る |
| `*bot YuruSub mine diamond_ore` | 対象側の Baritone に採掘を依頼 |
| `*bot YuruSub stop` | 対象側の作業を停止 |

## 外部連携（任意・旧方式）

同じ OS ユーザーのホームにある .yuru-client でローカル連携する。別々のゲームフォルダを使うこと。連携中はフォーカス喪失時の自動一時停止をオフにする。必要なら連携を使い終えてから F3+P で戻す。本体側で *change 名前 を実行すると、相手のウィンドウを隠し、本体ウィンドウの中に映像を描画する。インベントリやメニュー、チャットもサブ側のものを使う。操作中の F8 は常に本体に戻るキー。サブ側チャットから *change 本体名 でも戻れる。別のサブに切り替えるには *change 別名 を使う。以前の jar は混在させず、双方とも 0.4.2 に更新すること。

これは複数プロセスのローカル画面転送。映像は最大 1280×720、30 fps を目標とし、画面全体に引き伸ばす。違う縦横比では歪みが出る場合がある。音声はプロセスごとに再生される。同時起動数に応じて RAM と GPU 使用量が増える。Offline 起動の子は初期化時に非表示になり、起動直後は一瞬表示される可能性がある。本体プロセス終了後は自動終了する。ランチャー経由で個別に起動したクライアントは操作中のみ非表示になり、戻ったあと再表示される。

画面・入力の共有には .yuru-client 内の一時ファイル（.view）をメモリにマップする。転送が途絶えたときは本体に戻す。異常終了時は映像や入力が一時ファイルに残る可能性がある。すべての Minecraft 終了後に残った .view は削除してよい。連携フォルダを他人に公開しない。

バックグラウンドでは Yuru の自動攻撃や移動を止める。Baritone の作業は別途停止指示が必要。

Microsoft ではランチャーで各アカウントにサインインし、別々のゲームフォルダにこの jar を入れて両方起動する。両方で「外部連携」をオンにし、サブ側はタイトル画面で待機。本体側で対象名を選び「同じ鯖へ」を押す。Mod 内 Microsoft OAuth は未実装。アカウントのトークンを別プロセスにコピーしない。

`*process` はオフライン名を受け付けるサーバー向け。正規認証が必要な接続には使えない。起動中の Java とクラスパスを使い、追加プロセスのヒープ上限は 2 GiB。独自ランチャーや相対クラスパス、Windows のコマンド長で起動できない場合は通常の別起動を利用。ログは .yuru-client/profiles/名前/launch.log。子の mods に Yuru をコピーする。旧版で子の mods に追加した Baritone は外しておく。

AuthMe は対象側で明示的にオンにする。初回自動参加時は既定でオフなので、必要ならオンにしてから再接続。接続直後のシステムメッセージで /register または /login と引数を検出した場合に一度応答する。登録形式はパスワード2回。既存の未知のパスワードには対応しない。生成した専用パスワードは接続アドレスとユーザー名ごとに .yuru-client/*.auth に平文保存する。フォルダを共有・配布しない。連携と自動登録は信頼できる端末と接続先でのみ有効にする。チャット形式、翻訳、追加認証によっては認識しない。

## 0.2.0 追加の23機能

| 分類 | 機能 |
|---|---|
| 戦闘 | TriggerBot（攻撃回復率指定）、AutoClick（攻撃長押し）、AutoTotem（体力しきい値指定） |
| 移動 | Step、AutoWalk、AutoSwim |
| 表示 | NoBob、NoFire、NoHurtCam、Item ESP、Storage ESP、Tracers、Health Tags、Death Point、Waypoint |
| その他 | FPS Ping、Armor HUD、Potion HUD、Target HUD、Clock、Chunk HUD、AutoRespawn、AutoEat |

KillAura が有効なときは TriggerBot と AutoClick は動かない。AutoTotem はインベントリからオフハンドへ交換。AutoEat はホットバー内を探す。AutoWalk は後退キーで一時停止。AutoRespawn はハードコアを除外。Storage ESP は受信済みのチェスト、樽、シュルカーボックスとエンダーチェストを対象にする。Death Point は現在の次元で最後に死亡した地点を表示。Waypoint は接続先と次元ごとに1か所。メニューからのオン・オフ、検索、お気に入り、キー割り当ては全42機能で共通。

## 以前からの19機能

- 通常機能は Fullbright、AutoTool、Money ESP、Motion Blur、Zoom、Sprint、Travel HUD、Durability。
- 拡張機能は KillAura、SilentAim、Speed、Fly、Bhop、ESP、Chams、XRay、Radar、Projectile ESP、Prediction。
- SilentAim は近接のみ。通常の照準がエンティティに重なっていない時の攻撃補助、または KillAura の攻撃時に向きを送る。サーバー側の移動、射程、攻撃間隔の判定は変わらない。
- Chams はバニラの発光輪郭、XRay は受信済みの鉱石の枠と照準付近の鉱石名。地形自体は消さない。残像は直前フレームの合成。シェーダーや描画変更 Mod との併用は未検証。
- Radar は範囲に入った時に一度だけ通知。対象はプレイヤー、敵対モブ、その他の生物、透明な対象の許可を選べる。Prediction は直近の変位を直線外挿。Projectile ESP は弓、クロスボウの通常矢、トライデント、雪玉、卵、パールの概算。水中や特殊弾、ランダムな散らばりは考慮しない。
- Money ESP はクライアントに公開された整数スコアを読む。標準で money、balance、coins、cash、所持金を探す。プラグイン内部だけの値や /balance の出力には未対応。

## CI とビルド

Python 3.10 以上と Java 17 以上を PATH に入れて、このフォルダで python build.py を実行。Windows は py -3 build.py でも可。初回は依存ファイルをダウンロードし SHA-256 で照合する。Minecraft 本体や各ライブラリは同梱しない。Yarn の named でコンパイルし Tiny Remapper で intermediary に変換。Mixin の対象メソッドは 1.20.4 の intermediary 名で固定している。他バージョン向けにバージョン文字列だけを書き換えないこと。

GitHub Actions の Fabric 1.20.4 ジョブはビルド後に `python ci/verify.py` でクラス・画像・同梱ライブラリを検査し、jar と SHA-256 を成果物にまとめる。ゲーム起動テストは CI に含めていない。Baritone の公式 jar はビルド時に取得する。設定済みの検証値は dependencies.json にある。手元の改変版を使う場合は同じ場所に置き、検証値も合わせる。

メニューの文字は Noto Sans CJK JP をもとにした同梱の文字画像を使用。生成元は art/MakeAtlas.java、ライセンスは res/licenses を参照。文字画像にない文字列は Minecraft のフォントで表示する。

## 動作確認の範囲

Java 21、Minecraft 1.20.4、Fabric Loader 0.16.10 のシングルプレイで2人同時参加、ツルハシを持つサブへの切り替え、元のプレイヤーへの復帰、ダイヤ鉱石の採掘、サブだけの切断を確認した。マルチプレイの実サーバー、AuthMe、外部連携、複数のサブを同時に動かす場合、他の描画 Mod との組み合わせは未検証。サーバーリソースパック や HUD 拡張など、クライアント全体で共有される機能はアカウント別に分離されない。
