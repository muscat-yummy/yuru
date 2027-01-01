# Alt Tool で Bedrock のサブを参加させる

Fabric 1.20.4 用の試験版。Java 版の本体と同じウィンドウで、Bedrock 側の接続を管理する。外部のプロキシやスマホは不要。

## 接続条件

- **Bedrock 26.50（プロトコル 2193）を RakNet で受け付けるサーバー**が対象。Geyser の場合、管理者に Bedrock 用のホスト名と UDP ポートを確認する。Java 側とは別のアドレスになっている場合がある。
- Bedrock アカウントだけで参加するには、Geyser 側が [Floodgate](https://geysermc.org/wiki/floodgate/) などでの参加を許可している必要がある。Java アカウントへの追加ログインを要求するサーバー、NetherNet 専用サーバー、必須リソースパックには未対応。
- このビルドでは接続、待機、通常チャット、退出を扱う。F8 での操作、インベントリ、移動、Baritone、Combat、整列、ダンスは Java 版サブ用。

## 手順

1. 本体でワールドに入り、Advanced → Alt Tool → Bedrock を開く。
2. 「Bedrock でログイン」を押し、自分のブラウザでサブの Microsoft アカウントを選ぶ。コードや認証情報は他人に渡さない。成功すると左にサブが追加される。この時点では接続しない。
3. 「Bedrock 接続先」に、例として `play.example.org:19132` のようにポート付きで指定し「保存」を押す。初期値は本体と同じホストの UDP 19132。接続先は本体のサーバーごとに記憶する。
4. 左の「参加」を押す。「参加中」になったら「チャット」から発言できる。「退出」で切断。本体の切断時と Standard に戻したときも終了する。

コマンドは `*join サブ名`、`*chat サブ名 本文`、`*leave サブ名`。空白を含むゲーマータグは一覧上の名前にアンダースコアを使用する。同名の場合は末尾に番号が付く。サーバーでの表示名は認証したゲーマータグやサーバー設定に従う。

## 保存と検証範囲

設定には表示名、ローカル名、Xbox の識別子と接続先を記録する。Windows ではユーザーごとの DPAPI で認証情報を保護して保存。それ以外の環境では再起動後に再認証が必要。削除するには接続を終了してから一覧の「削除」を押す。

[Cloudburst Protocol](https://github.com/CloudburstMC/Protocol) と [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) を利用。通信部分は Minecraft 側の Netty と干渉しないように別のクラスローダーで実行する。パケットの参考資料は [Mojang の仕様](https://github.com/Mojang/bedrock-protocol-docs) と [Geyser 対応版一覧](https://geysermc.org/wiki/geyser/supported-versions/)。

CI ではローカル UDP サーバーとテスト用の認証データを使う。Microsoft での実認証と外部 Geyser サーバーへの参加は検査に含まない。
