package yuru;

import static yuru.Y.*;

import com.sun.jna.platform.win32.Crypt32Util;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.session.Session;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.encryption.NetworkEncryptionUtils;
import net.minecraft.network.packet.c2s.login.LoginKeyC2SPacket;
import net.minecraft.network.packet.s2c.login.LoginHelloS2CPacket;
import net.minecraft.text.Text;
import yuru.internal.auth.MinecraftAuth;
import yuru.internal.auth.java.JavaAuthManager;
import yuru.internal.auth.msa.model.MsaDeviceCode;
import yuru.internal.auth.msa.service.impl.DeviceCodeMsaAuthService;

final class Microsoft {
  static final Map<String, JavaAuthManager> sessions = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final Set<String> joining = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  static String message = "未ログイン", code = "", url = "";
  static boolean busy;
  static int generation;
  static Future<?> pending;
  static final ExecutorService worker =
      Executors.newCachedThreadPool(
          r -> {
            var t = new Thread(r, "Yuru Microsoft");
            t.setDaemon(true);
            return t;
          });

  static final boolean WINDOWS = com.sun.jna.Platform.isWindows();

  static Path vault(String name) {
    if (!name.matches("[a-zA-Z0-9_]{1,16}")) throw new IllegalArgumentException();
    return path.resolveSibling("yuru-sessions")
        .resolve("ms-" + name.toLowerCase(Locale.ROOT) + ".bin");
  }

  static final Set<String> retry = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

  static boolean available(String name) {
    return sessions.containsKey(name)
        || WINDOWS
            && !retry.contains(name)
            && name.matches("[a-zA-Z0-9_]{1,16}")
            && Files.isRegularFile(vault(name));
  }

  static boolean persist(String name, JavaAuthManager manager) {
    if (!WINDOWS || !seal(vault(name),JavaAuthManager.toJson(manager).toString()))return false;
    retry.remove(name);return true;
  }
  static boolean seal(Path dest,String json){
    if(!WINDOWS)return false;
    try {
      Files.createDirectories(dest.getParent());
      byte[] raw = json.getBytes(StandardCharsets.UTF_8);
      byte[] sealed;
      try {
        sealed = Crypt32Util.cryptProtectData(raw);
      } finally {
        Arrays.fill(raw, (byte) 0);
      }
      Path temp = Files.createTempFile(dest.getParent(), "session-", ".tmp");
      try {
        Files.write(temp, sealed);
        Files.move(temp, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } finally {
        Files.deleteIfExists(temp);
      }
      return true;
    } catch (Exception | LinkageError ex) {
      return false;
    }
  }

  static JavaAuthManager restore(String name) throws Exception {
    return JavaAuthManager.fromJson(MinecraftAuth.createHttpClient(),unseal(vault(name)));
  }
  static yuru.internal.gson.JsonObject unseal(Path file)throws Exception{
    if (!WINDOWS) throw new IllegalStateException();
    byte[] raw = Crypt32Util.cryptUnprotectData(Files.readAllBytes(file));
    try {
      return yuru.internal.gson.JsonParser.parseString(new String(raw, StandardCharsets.UTF_8))
              .getAsJsonObject();
    } finally {
      Arrays.fill(raw, (byte) 0);
    }
  }

  static void forget(String name) {
    sessions.remove(name);
    retry.remove(name);
    if (WINDOWS && name.matches("[a-zA-Z0-9_]{1,16}"))
      try {
        Files.deleteIfExists(vault(name));
      } catch (Exception ex) {
        Alt.report("ログイン情報を削除できませんでした");
      }
  }

  static void browse() {
    if (!busy || url.isBlank()) return;
    try {
      URI address = URI.create(url);
      if (!"https".equalsIgnoreCase(address.getScheme())
          || !Set.of(
                  "microsoft.com",
                  "www.microsoft.com",
                  "login.microsoftonline.com",
                  "login.live.com")
              .contains(address.getHost())) throw new IllegalArgumentException();
      net.minecraft.util.Util.getOperatingSystem().open(address);
    } catch (Exception ex) {
      message = "microsoft.com/link でコードを入力";
    }
  }

  static void clear() {
    busy = false;
    code = "";
    url = "";
    pending = null;
  }

  static void cancel() {
    generation++;
    if (pending != null) pending.cancel(true);
    clear();
    message = "認証を中断";
  }

  static void start(){start(false);}
  static void start(boolean bedrock) {
    if (busy) return;
    busy = true;
    int id = ++generation;
    message = "コードを取得中";
    pending =
        worker.submit(
            () -> {
              String phase = "Microsoft";
              try {
                java.util.function.Consumer<MsaDeviceCode> display =
                    device ->
                        mc().execute(
                                () -> {
                                  if (generation != id || !busy) return;
                                  code = device.getUserCode();
                                  url = device.getDirectVerificationUri();
                                  message = "ブラウザでログイン";
                                  browse();
                                });
                if(bedrock){
                  phase="Bedrock / Xbox";
                  Bedrock.login(display,id);
                  return;
                }
                var manager =
                    JavaAuthManager.create(MinecraftAuth.createHttpClient())
                        .login(DeviceCodeMsaAuthService::new, display);
                mc().execute(
                        () -> {
                          if (generation == id) {
                            code = "";
                            url = "";
                            message = "Java 版プロフィールを取得中";
                          }
                        });
                phase = "Minecraft";
                manager.getMinecraftToken().getUpToDate();
                phase = "Java 版プロフィール";
                var profile = manager.getMinecraftProfile().getUpToDate();
                String name = profile.getName();
                mc().execute(
                        () -> {
                          if (generation != id) return;
                          clear();
                          if (name.equalsIgnoreCase(Accounts.hostName())) {
                            message = "本体と別の名前を指定";
                            return;
                          }
                          if(Accounts.saved().stream().anyMatch(old->old.equalsIgnoreCase(name) && Bedrock.saved(old))){
                            message="同名の Bedrock サブが登録済み";return;
                          }
                          for (String old : Accounts.saved())
                            if (old.equalsIgnoreCase(name)) cfg.remove("alt." + old);
                          sessions.put(name, manager);
                          put("alt." + name, "ms");
                          cfg.remove("msClient");
                          save();
                          message = persist(name, manager) ? name + " を保存" : name + " は今回のみログイン";
                          Alt.status = message;
                        });
              } catch (Exception | LinkageError ex) {
                String failure = ex instanceof TimeoutException ? "コードの期限切れ" : phase + " で失敗";
                mc().execute(
                        () -> {
                          if (generation == id) {
                            clear();
                            message = failure;
                          }
                        });
              }
            });
  }

  static void join(String name) {
    var existing = sessions.get(name);
    if (!available(name)) {
      Alt.report("Microsoft に再ログインしてください");
      return;
    }
    var origin = mc().getNetworkHandler();
    if (origin == null) {
      Alt.report("ワールド参加後に実行");
      return;
    }
    if (Accounts.slots.containsKey(name) || !joining.add(name)) return;
    Alt.report(name + " の接続を開始");
    worker.submit(
        () -> {
          try {
            var auth = existing == null ? restore(name) : existing;
            String token = auth.getMinecraftToken().getUpToDate().getToken();
            var profile = auth.getMinecraftProfile().getUpToDate();
            if (!name.equalsIgnoreCase(profile.getName())) throw new IllegalStateException();
            var session =
                new Session(
                    profile.getName(),
                    profile.getId(),
                    token,
                    Optional.empty(),
                    Optional.empty(),
                    Session.AccountType.MSA);
            mc().execute(
                    () -> {
                      joining.remove(name);
                      if (sessions.get(name) != existing
                          || !"ms".equals(cfg.getProperty("alt." + name))) return;
                      sessions.put(name, auth);
                      persist(name, auth);
                      if (!dark || origin != mc().getNetworkHandler()) return;
                      try {
                        Accounts.connect(name, session);
                      } catch (Exception ex) {
                        Alt.report(name + " の接続に失敗");
                      }
                    });
          } catch (Exception | LinkageError ex) {
            mc().execute(
                    () -> {
                      joining.remove(name);
                      if (sessions.get(name) == existing) {
                        sessions.remove(name);
                        retry.add(name);
                        Alt.report("Microsoft に再ログインしてください");
                      }
                    });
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
            mc().execute(
                    () -> {
                      if (sessions.get(slot.user) == slot.login) sessions.remove(slot.user);
                    });
            slot.failure = "Microsoft に再ログインしてください";
            slot.connection.disconnect(Text.literal(slot.failure));
          }
        });
  }
}
