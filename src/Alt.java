package yuru;

import static yuru.Y.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.*;

public class Alt {
  static final Path dir = Path.of(System.getProperty("user.home"), ".yuru-client");
  static final Map<String, String> peers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static String status = "", last = "", origin = System.getProperty("yuru.join", "");
  static long authTime;
  static boolean sent, configured;

  static String name() {
    return Accounts.hostName();
  }

  static String server() {
    var s = mc().getCurrentServerEntry();
    return s == null ? "" : s.address;
  }

  static boolean linked() {
    return dark && (flag("link") || System.getProperty("yuru.join") != null);
  }

  static void report(String s) {
    status = s;
    say(s);
  }

  static void poll() {
    if (!linked()) return;
    try {
      Files.createDirectories(dir);
      if (!configured) {
        mc().options.pauseOnLostFocus = false;
        configured = true;
      }
      if (!origin.isEmpty()
          && mc().currentScreen instanceof TitleScreen
          && mc().isFinishedLoading()) {
        String address = origin;
        origin = "";
        connect(address);
      }
      if (mc().player == null) {
        sent = false;
        last = "";
      } else if (!server().equals(last)) {
        last = server();
        sent = false;
        authTime = System.currentTimeMillis();
      }
      if (ticks % 20 == 0) {
        if (ticks % 1200 == 0)
          try (var old = Files.newDirectoryStream(dir, "*.view")) {
            for (Path f : old)
              if (System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis() > 86400000L)
                try {
                  Files.deleteIfExists(f);
                } catch (IOException ignored) {
                }
          }
        Files.writeString(dir.resolve(name() + ".live"), server());
        peers.clear();
        try (var files = Files.newDirectoryStream(dir, "*.live")) {
          for (Path p : files)
            if (System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis() < 5500)
              peers.put(p.getFileName().toString().replace(".live", ""), Files.readString(p));
        }
      }
      if (Accounts.root == null) Jobs.poll();
      else
        Accounts.scope(
            Accounts.root,
            () -> {
              try {
                Jobs.poll();
              } catch (IOException e) {
                status = e.toString();
              }
              return null;
            });
      var file = dir.resolve(name() + ".task");
      if (!Files.exists(file)) return;
      String line = Files.readString(file);
      long age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
      Files.delete(file);
      if (age > 10000) return;
      if (line.startsWith("view ")) Bridge.attach(line.substring(5));
      else if (line.startsWith("join ") && mc().currentScreen instanceof TitleScreen)
        connect(line.substring(5));
      else if (line.startsWith("bot ") && mc().player != null) Jobs.execute(line.substring(4));
    } catch (Exception e) {
      status = e.toString();
    }
  }

  static void connect(String address) {
    var info = new ServerInfo("Yuru", address, ServerInfo.ServerType.OTHER);
    ConnectScreen.connect(new TitleScreen(), mc(), ServerAddress.parse(address), info, false);
  }

  static void command(String action, String args) throws Exception {
    if (!dark) {
      report("Alt Tool は Advanced で利用可能");
      return;
    }
    if (Accounts.command(action, args)) return;
    if (action.equals("*leave")) throw new IllegalArgumentException("接続中のサブ名を指定");
    if (action.equals("*bot") && args.split(" ", 2)[0].equalsIgnoreCase(name())) {
      report(Jobs.execute(args.contains(" ") ? args.substring(args.indexOf(' ') + 1) : "status"));
      return;
    }
    if (!linked()) {
      report("Alt Tool で連携を有効にしてね");
      return;
    }
    if (action.equals("*alts")) {
      report(String.join(", ", peers.keySet()));
      return;
    }
    String[] parts = args.split(" ", 2);
    String user = parts[0];
    if (!user.matches("[a-zA-Z0-9_]{1,16}")) throw new IOException("名前");
    if (action.equals("*bot")) {
      Jobs.issue(user, parts.length == 2 ? parts[1] : "status");
      return;
    }
    if (action.equals("*process")) {
      launch(user);
      return;
    }
    if (action.equals("*change")) {
      if (Bridge.publishing != null || user.equalsIgnoreCase(name())) {
        Bridge.change(user);
        return;
      }
      if (!peers.containsKey(user)) throw new IOException("連携先が見つからない");
      pending = peers.keySet().stream().filter(user::equalsIgnoreCase).findFirst().orElseThrow();
      return;
    }
    String key = peers.keySet().stream().filter(user::equalsIgnoreCase).findFirst().orElseThrow();
    String task =
        switch (action) {
          case "*join" -> {
            if (server().isBlank() || !peers.get(key).isEmpty())
              throw new IOException("接続先とタイトル画面を確認");
            yield "join " + server();
          }

          default -> throw new IOException("操作");
        };
    send(key, task);
    report(key + " に転送 " + task);
  }

  static String pending;

  static void send(String key, String task) throws Exception {
    Files.createDirectories(dir);
    Path tmp = Files.createTempFile(dir, "msg", ".tmp");
    Files.writeString(tmp, task);
    Files.move(tmp, dir.resolve(key + ".task"), StandardCopyOption.REPLACE_EXISTING);
  }

  static void launch(String user) throws Exception {
    if (server().isBlank() || user.equalsIgnoreCase(name()) || peers.containsKey(user))
      throw new IOException("接続先・名前を確認");
    Path root = dir.resolve("profiles").resolve(user);
    Files.createDirectories(root.resolve("mods"));
    var source =
        FabricLoader.getInstance()
            .getModContainer("yuru")
            .orElseThrow()
            .getOrigin()
            .getPaths()
            .get(0);
    Files.copy(source, root.resolve("mods/yuru.jar"), StandardCopyOption.REPLACE_EXISTING);
    var args = Arrays.asList(ProcessHandle.current().info().arguments().orElse(new String[0]));
    String assets =
        args.contains("--assetsDir")
            ? args.get(args.indexOf("--assetsDir") + 1)
            : mc().runDirectory.toPath().resolve("assets").toAbsolutePath().toString();
    String index =
        args.contains("--assetIndex") ? args.get(args.indexOf("--assetIndex") + 1) : "12";
    String uuid =
        UUID.nameUUIDFromBytes(("OfflinePlayer:" + user).getBytes(StandardCharsets.UTF_8))
            .toString();
    var cmd =
        List.of(
            ProcessHandle.current().info().command().orElse("java"),
            "-Xmx2G",
            "-Dyuru.parent=" + ProcessHandle.current().pid(),
            "-Dyuru.join=" + server(),
            "-Djava.library.path=" + System.getProperty("java.library.path"),
            "-cp",
            System.getProperty("java.class.path"),
            "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "--width",
            "1280",
            "--height",
            "720",
            "--version",
            "1.20.4",
            "--gameDir",
            root.toString(),
            "--assetsDir",
            assets,
            "--assetIndex",
            index,
            "--username",
            user,
            "--uuid",
            uuid,
            "--accessToken",
            "0",
            "--userType",
            "legacy");
    new ProcessBuilder(cmd)
        .directory(root.toFile())
        .redirectErrorStream(true)
        .redirectOutput(root.resolve("launch.log").toFile())
        .start();
    report(user + " を起動中");
  }

  public static void prompt(String text) {
    if (!dark
        || !flag("auth")
        || (!linked() && Accounts.root == null)
        || sent
        || mc().player == null
        || server().isEmpty()) return;
    if (!server().equals(last)) {
      last = server();
      authTime = System.currentTimeMillis();
    }
    if (System.currentTimeMillis() - authTime > 60000) return;
    String s = text.toLowerCase(Locale.ROOT);
    boolean register = s.contains("/register ");
    if (!register && !s.contains("/login ")) return;
    try {
      Files.createDirectories(dir);
      Path file =
          dir.resolve(
              UUID.nameUUIDFromBytes(
                      (server() + "|" + mc().getSession().getUsername())
                          .getBytes(StandardCharsets.UTF_8))
                  + ".auth");
      if (register && !Files.exists(file)) {
        byte[] bytes = new byte[12];
        new SecureRandom().nextBytes(bytes);
        String password = HexFormat.of().formatHex(bytes);
        Files.writeString(file, password, StandardOpenOption.CREATE_NEW);
        if (Files.getFileStore(file).supportsFileAttributeView("posix"))
          Files.setPosixFilePermissions(
              file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
      }
      if (!Files.exists(file)) return;
      String password = Files.readString(file).trim();
      if (!password.matches("[a-f0-9]{24}")) return;
      sent = true;
      mc().player
          .networkHandler
          .sendChatCommand(
              register ? "register " + password + " " + password : "login " + password);
    } catch (IOException e) {
      report("AuthMe 保存失敗");
    }
  }
}
