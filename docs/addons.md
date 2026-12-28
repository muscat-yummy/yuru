# Yuru Addons

Fabric 1.20.4 · Java 17 · Yuru Client 0.6.5

## 導入

Yuru 本体の jar と使いたいアドオンの jar を同じ `mods` フォルダに置いて起動する。Delete → Addons を開く。左でアドオン名や Mod ID を検索し、右で機能を使う。モジュールのオン・オフは Modules と共通。

サブを使う場合は Advanced に切り替え、Alt Tool で参加させる。Addons に戻り、アドオンを選んで「サブを選択」→ 対象の名前 →「実行」の順に押す。「変更」で対象を切り替える。継続操作を止めるには操作中のサブを選び「停止」を押す。

0.6.4 の登録 API はそのまま使える。既存の altAction と module は Mod ID ごとに自動でまとまる。

アドオンは通常の Fabric Mod と同じ権限で動く。信頼できる jar だけを入れる。削除はゲームを閉じて対象の jar を外す。Meteor 用の jar とは互換性がない。

## アドオンを作る

JDK 17 以上と配布版の Yuru 本体を用意する。以下は Addons にサブ操作ボタンを登録する最小構成。空の作業フォルダに本体の jar と次の2ファイルを置く。

### fabric.mod.json

```json
{
  "schemaVersion": 1,
  "id": "food_check",
  "version": "1.0.0",
  "name": "Food Check",
  "environment": "client",
  "entrypoints": { "yuru": ["example.FoodCheck"] },
  "depends": {
    "yuru": ">=0.6.4 <0.7.0",
    "fabricloader": ">=0.15.0",
    "minecraft": "1.20.4",
    "java": ">=17"
  }
}
```

### FoodCheck.java

```java
package example;

import yuru.api.YuruAddon;

public final class FoodCheck implements YuruAddon {
  @Override
  public void register(Registry api) {
    api.altAction("満腹度", "選んだサブの満腹度を確認", alt -> {
      Player p = alt.target();
      alt.notice(p.name() + "  満腹度 " + p.food() + " / 20");
    });
  }
}
```

### ビルド

作業フォルダで次を実行する。

```sh
javac --release 17 -encoding UTF-8 -proc:none -cp Yuru-0.6.5-1.20.4.jar -d classes FoodCheck.java
jar --create --file food_check-1.0.0.jar fabric.mod.json -C classes example
```

生成した jar を本体と一緒に導入し、Advanced → Addons → Food Check で参加中のサブを選ぶ。

公開するときは自分の Mod ID とパッケージ名に変える。エントリーポイントにはパッケージを含むクラス名を書く。通常の Fabric プロジェクトでも同じ登録方法を使える。Minecraft のクラスを直接参照する場合は Loom 等でマッピングと remap を設定する。

## API

[公開インターフェース全文](../src/YuruAddon.java)

登録は起動時の `register` 内で完了する。ボタンとモジュールは複数登録できる。

| 登録メソッド | 表示先と動作 |
|---|---|
| `altAction(label, description, callback)` | Addons で選んだ参加中のサブに対してクリック時に実行。ラベル30文字、説明80文字まで |
| `module(name, description, advanced, callback)` | Modules → その他に追加。有効かつワールド参加中に毎クライアントtick実行。advanced が true なら Advanced 限定。説明38文字まで |

モジュール名は半角英字で始め、英数字・半角スペース・ハイフン・下線の24文字以内にする。既存名との重複は大文字小文字を区別せずエラーになる。名前は設定とキーバインドにも使うため公開後は変更に注意。短い説明のほうが小さい画面で読みやすい。

| Client と Alt で共通 | 戻り値・用途 |
|---|---|
| `player()` | 操作中のキャラ。本体とは限らない |
| `alts()` | 同一プロセスで参加中のサブ一覧。Standard では空 |
| `notice(text)` | 自分だけのチャット欄に表示 |
| `tick()` | クライアントの tick カウンター |

| Alt 専用 | 動作 |
|---|---|
| `target()` | 選んだサブ。Player の name、dimension、x、y、z、health、food を各アクセサーで取得 |
| `baritone(command)` | サブの Baritone に指示し、受付結果を文字列で返す。例は `status`、`goto 10 64 -5`、`stop` |
| `select()` | 次の切り替え処理でそのキャラを操作 |
| `chat(message)` | 選んだサブからサーバーに通常チャットを送信する。成功時 true。スラッシュコマンドは不可 |

コールバックはクライアントスレッドで動く。長い処理や通信待ちは避ける。Client と Alt はコールバック中だけ使い、記録には不変の Player を使う。API は認証トークンを提供しない。

## サブを毎 tick 操作する（0.6.4 以降）

Addons のサブ操作ボタン内で `alt.control(callback)` を呼ぶと、選んだサブのワールド更新直前に毎 tick コールバックが動く。メニューを閉じても継続する。複数のサブにそれぞれ別の処理を登録できる。状態は登録するコールバックごとに持つ。

- 戻り値は開始できたときだけ true。操作中のキャラ、死亡中、他の操作が登録済みのサブは開始できない。開始時はそのサブの Baritone を止める。
- `alt.controller()` は操作中の Mod ID。空文字は未使用。`alt.stopControl()` は自分の操作を解除する。Addons の「停止」でも解除できる。
- F8 などでそのサブに操作を切り替えたとき、切断時、死亡時、Standard への切替時、別の Baritone 作業の指示時、コールバックの例外時に解除する。
- コールバックに渡る `Control` はその tick 専用。元の Alt や前の tick の Control を使い回さない。

| Control | 動作 |
|---|---|
| `self()` / `activeName()` / `tick()` | サブの状態、手動操作中のキャラ名、tick 番号 |
| `move(forward, left, jump, sneak, sprint)` | 前後と左右は -1～1。前と左が正。後ろ3つは boolean。入力は毎 tick クリアされる |
| `look(yaw, pitch)` / `lookAt(x, y, z)` | 度数またはワールド座標で視点を指定し、照準を更新 |
| `aimedEntity()` / `cooldown()` | 照準先のエンティティ ID（なしは -1）、攻撃の回復度（0～1） |
| `attack(entityId)` | 照準先と指定 ID が一致したら通常の攻撃操作を実行。戻り値は操作を行ったかどうか。命中やダメージの確定はサーバー側 |
| `hotbar(index)` / `use(offHand)` / `releaseUse()` | スロット 0～8 の選択、手に持ったアイテムの使用（true でオフハンド）、使用終了 |
| `stop()` | 操作を解除。呼び出したらコールバックから戻る |

### Minecraft の機能を直接使う

Yarn と Fabric Loom で開発する場合、ボタン内の `alt.withMinecraft(MinecraftClient.class, callback)` と、毎 tick の `control.minecraft(MinecraftClient.class)` から MinecraftClient を取得できる。実行中の player、world、interactionManager は選択したサブのもの。周囲のエンティティ、ブロック、装備、インベントリを通常の Minecraft API で操作できる。Minecraft のクラスを使う場合は配布前に remapJar を実行する。

クライアント自体と描画、キー設定は共有される。グローバルなキー状態の変更は本体にも影響するので、移動には move を使う。非同期処理にクライアントやプレイヤーの参照を渡さない。コールバック終了時には本体が操作対象を復元する。

## 表示されないとき

- About に ID がない場合は jar 直下の fabric.mod.json、クラス名、重複 ID、依存バージョンを確認。登録エラーは logs/latest.log で `Registration failed` を探す。
- サブ選択欄は Advanced で altAction を登録したアドオンを選んだ場合だけ表示される。別ウィンドウ連携のサブは対象外。
- モジュールが例外を投げると、そのモジュールをオフにする。原因はログで Mod ID とモジュール名から探せる。
