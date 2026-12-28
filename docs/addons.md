# Yuru Addons

Fabric 1.20.4 · Java 17 · Yuru Client 0.6.3

## 導入

Yuru 本体の jar と使いたいアドオンの jar を同じ `mods` フォルダに置いて起動する。Delete → About → Addons で読み込んだ数を確認できる。ボタンを押すと ID がローカルチャットに出る。

アドオンは通常の Fabric Mod と同じ権限で動く。信頼できる jar だけを入れる。削除はゲームを閉じて対象の jar を外す。Meteor 用の jar とは互換性がない。

## アドオンを作る

JDK 17 以上と配布版の Yuru 本体を用意する。以下は Alt Tool にボタンを登録する最小構成。空の作業フォルダに本体の jar と次の2ファイルを置く。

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
    "yuru": ">=0.6.3 <0.7.0",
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
javac --release 17 -encoding UTF-8 -proc:none -cp Yuru-0.6.3-1.20.4.jar -d classes FoodCheck.java
jar --create --file food_check-1.0.0.jar fabric.mod.json -C classes example
```

生成した jar を本体と一緒に導入し、Advanced → Alt Tool で参加中のサブの名前を押す。

公開するときは自分の Mod ID とパッケージ名に変える。エントリーポイントにはパッケージを含むクラス名を書く。通常の Fabric プロジェクトでも同じ登録方法を使える。Minecraft のクラスを直接参照する場合は Loom 等でマッピングと remap を設定する。

## API

[公開インターフェース全文](../src/YuruAddon.java)

登録は起動時の `register` 内で完了する。ボタンとモジュールは複数登録できる。

| 登録メソッド | 表示先と動作 |
|---|---|
| `altAction(label, description, callback)` | Alt Tool → Addons で選んだ参加中のサブに対してクリック時に実行。ラベル30文字、説明80文字まで |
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

## 表示されないとき

- About に ID がない場合は jar 直下の fabric.mod.json、クラス名、重複 ID、依存バージョンを確認。登録エラーは logs/latest.log で `Registration failed` を探す。
- Alt Tool の Addons はボタンを登録した場合だけ表示される。別ウィンドウ連携のサブは対象外。
- モジュールが例外を投げると、そのモジュールをオフにする。原因はログで Mod ID とモジュール名から探せる。
