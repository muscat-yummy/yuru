package yuru;

import static yuru.Y.*;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.session.Session;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.encryption.NetworkEncryptionUtils;
import net.minecraft.network.packet.c2s.login.LoginKeyC2SPacket;
import net.minecraft.network.packet.s2c.login.LoginHelloS2CPacket;
import net.minecraft.text.Text;

final class Microsoft {
  static final Map<String, Session> sessions = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static volatile String message = "未ログイン", code = "";
  static volatile boolean busy;
  static final String oauth = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
  static final String api = "https://api.minecraftservices.com/";
  static final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  static JsonObject request(String url, String data, String bearer) throws Exception {
    var req =
        HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(20))
            .header("Accept", "application/json");
    if (bearer != null) req.header("Authorization", "Bearer " + bearer);
    if (data != null)
      req.header(
              "Content-Type",
              data.startsWith("{") ? "application/json" : "application/x-www-form-urlencoded")
          .POST(HttpRequest.BodyPublishers.ofString(data));
    var res = client.send(req.build(), HttpResponse.BodyHandlers.ofString());
    if (res.statusCode() != 200 && !(url.equals(oauth + "token") && res.statusCode() == 400))
      throw new IllegalStateException("HTTP " + res.statusCode());
    return JsonParser.parseString(res.body()).getAsJsonObject();
  }

  static void start(String id) {
    if (busy) return;
    if (!id.matches("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) {
      message = "登録したアプリの ID が必要";
      return;
    }
    put("msClient", id);
    save();
    busy = true;
    code = "";
    CompletableFuture.runAsync(
        () -> {
          String phase = "Microsoft";
          try {
            message = "コードを取得中";
            var d =
                request(oauth + "devicecode", "client_id=" + id + "&scope=XboxLive.signin", null);
            code = d.get("user_code").getAsString();
            message = "ブラウザでコードを入力";
            int delay = d.has("interval") ? Math.max(1, d.get("interval").getAsInt()) : 5;
            long end = System.nanoTime() + 1000000000L * d.get("expires_in").getAsInt();
            String access = null;
            while (System.nanoTime() < end) {
              Thread.sleep(1000L * delay);
              var t =
                  request(
                      oauth + "token",
                      "client_id="
                          + id
                          + "&grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Adevice_code&device_code="
                          + URLEncoder.encode(
                              d.get("device_code").getAsString(), StandardCharsets.UTF_8),
                      null);
              if (t.has("access_token")) {
                access = t.get("access_token").getAsString();
                break;
              }
              String error = t.get("error").getAsString();
              if (error.equals("slow_down")) delay += 5;
              else if (!error.equals("authorization_pending")) {
                message = "認証を中断";
                return;
              }
            }
            if (access == null) {
              message = "コードの期限切れ";
              return;
            }
            code = "";
            phase = message = "Xbox Live";
            var gson = new Gson();
            var u =
                request(
                    "https://user.auth.xboxlive.com/user/authenticate",
                    gson.toJson(
                        Map.of(
                            "Properties",
                            Map.of(
                                "AuthMethod",
                                "RPS",
                                "SiteName",
                                "user.auth.xboxlive.com",
                                "RpsTicket",
                                "d=" + access),
                            "RelyingParty",
                            "http://auth.xboxlive.com",
                            "TokenType",
                            "JWT")),
                    null);
            phase = message = "Xbox XSTS";
            var x =
                request(
                    "https://xsts.auth.xboxlive.com/xsts/authorize",
                    gson.toJson(
                        Map.of(
                            "Properties",
                            Map.of(
                                "SandboxId",
                                "RETAIL",
                                "UserTokens",
                                List.of(u.get("Token").getAsString())),
                            "RelyingParty",
                            "rp://api.minecraftservices.com/",
                            "TokenType",
                            "JWT")),
                    null);
            String hash =
                x.getAsJsonObject("DisplayClaims")
                    .getAsJsonArray("xui")
                    .get(0)
                    .getAsJsonObject()
                    .get("uhs")
                    .getAsString();
            phase = message = "Minecraft";
            String token =
                request(
                        api + "authentication/login_with_xbox",
                        gson.toJson(
                            Map.of(
                                "identityToken",
                                "XBL3.0 x=" + hash + ";" + x.get("Token").getAsString())),
                        null)
                    .get("access_token")
                    .getAsString();
            phase = message = "Java 版プロフィール";
            var profile = request(api + "minecraft/profile", null, token);
            String name = profile.get("name").getAsString();
            UUID uuid =
                UUID.fromString(
                    profile
                        .get("id")
                        .getAsString()
                        .replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
            var session =
                new Session(
                    name, uuid, token, Optional.empty(), Optional.of(id), Session.AccountType.MSA);
            mc().execute(
                    () -> {
                      for (String n : Accounts.saved())
                        if (n.equalsIgnoreCase(name)) cfg.remove("alt." + n);
                      sessions.put(name, session);
                      put("alt." + name, "ms");
                      save();
                      message = name + " を保存";
                    });
          } catch (Exception ex) {
            message =
                phase
                    + " で失敗"
                    + (ex instanceof IllegalStateException
                            && String.valueOf(ex.getMessage()).matches("HTTP [0-9]+")
                        ? " " + ex.getMessage()
                        : "");
          } finally {
            busy = false;
            code = "";
          }
        });
  }

  static void hello(Accounts.Slot slot, LoginHelloS2CPacket packet) {
    CompletableFuture.runAsync(
        () -> {
          try {
            var key = NetworkEncryptionUtils.generateSecretKey();
            var pub = packet.getPublicKey();
            var hash =
                new java.math.BigInteger(
                        NetworkEncryptionUtils.computeServerId(packet.getServerId(), pub, key))
                    .toString(16);
            var response = new LoginKeyC2SPacket(key, pub, packet.getNonce());
            var decrypt = NetworkEncryptionUtils.cipherFromKey(2, key);
            var encrypt = NetworkEncryptionUtils.cipherFromKey(1, key);
            mc().getSessionService()
                .joinServer(slot.session.getUuidOrNull(), slot.session.getAccessToken(), hash);
            if (!slot.canceled && slot.connection.isOpen())
              slot.connection.send(
                  response,
                  PacketCallbacks.always(() -> slot.connection.setupEncryption(decrypt, encrypt)));
          } catch (Exception e) {
            slot.failure = "Microsoft に再ログインしてください";
            slot.connection.disconnect(Text.literal(slot.failure));
          }
        });
  }
}
