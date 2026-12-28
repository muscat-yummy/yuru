# Yuru Addons

Fabric 1.20.4 · Java 17 · Yuru Client 0.6.3

## サンプルを使う

1. [Releases](https://github.com/muscat-yummy/yuru/releases/tag/v0.6.3) から本体と `alt_companion-1.0.0.jar` を入手する。
2. 遊ぶインスタンスの `mods` に両方の jar を置く。旧版の Yuru は外して Minecraft を起動し直す。
3. Delete → About → Addons で読み込んだ数を確認する。押すと ID がローカルチャットに出る。
4. Advanced → Alt Tool でサブを参加させ、左の名前を押す。右に表示された対象を確認して「現在地と体力」を押す。表示された座標はサーバーには送られない。
5. Modules で `Alt Health` を検索してオンにすると、サブの体力がハート3個以下になったときに通知する。

「ここに呼ぶ」は同じディメンションで操作中のキャラの現在地を目的地にする。実行中の Baritone の指示が変わるので、採掘を続けたい場合は「現在地と体力」で確認する。

アドオンは通常の Fabric Mod と同じ権限で動く。信頼できる jar だけを入れる。削除はゲームを閉じて対象の jar を外す。Meteor 用の jar とは互換性がない。

## 初めて作る

[サンプル一式](../examples/alt-companion) をコピーする。必要なものは JDK 17 以上と Python 3.10 以上、配布版 Yuru の jar。Fabric API や Gradle を追加せずに、Yuru が公開する Java API だけで作れる。

サンプルのフォルダに本体の jar を置き、そのフォルダで次を実行する。

```sh
python build.py Yuru-0.6.3-1.20.4.jar
```

`alt_companion-1.0.0.jar` が同じ場所にできる。ビルドは毎回空の一時フォルダで行う。本体のクラスは配布物に含めない。

## 自作のボタンを1個追加する

コピーしたフォルダの AltCompanion.java を消し、次の2ファイルとサンプルの [build.py](../examples/alt-companion/build.py) を置く。上と同じコマンドで `food_check-1.0.0.jar` ができる。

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

公開するときは自分の Mod ID とパッケージ名に変える。エントリーポイントにはパッケージを含むクラス名を書く。通常の Fabric プロジェクトでも同じ登録方法を使える。Minecraft のクラスを直接参照する場合は Loom 等でマッピングと remap を設定する。

## API

[公開インターフェース全文](../src/YuruAddon.java) · [Alt Companion の実装](../examples/alt-companion/AltCompanion.java)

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
