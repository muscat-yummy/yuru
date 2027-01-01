package yuru;

import static yuru.Alt.*;
import static yuru.Y.*;

import baritone.api.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

final class Jobs {
  static final Map<String, String> states = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final AtomicLong sequence = new AtomicLong();
  static boolean paused;
  static String lastState = "";
  static Object player;

  static String state() {
    if (mc().player == null) return "未接続";
    try {
      IBaritone b = BaritoneAPI.getProvider().getPrimaryBaritone();
      var delivery=Delivery.jobs.get(Accounts.current);
      if(delivery!=null)return paused?"回収・一時停止":delivery.status;
      if (paused) return "一時停止";
      var dig=Excavation.get(b);
      if(dig!=null && dig.isActive()) return dig.displayName0();
      if (b.getMineProcess().isActive()) return Mining.waiting() ? "鉱脈待ち" : "採掘中";
      if (b.getFollowProcess().isActive()) return "追跡中";
      if (b.getBuilderProcess().isActive()) return "建築中";
      if (b.getPathingBehavior().isPathing()) return "移動中";
      if (b.getPathingBehavior().getInProgress().isPresent()) return "経路計算中";
      return b.getPathingControlManager()
          .mostRecentInControl()
          .filter(p -> p.isActive())
          .map(p -> p.displayName())
          .orElse("待機中");
    } catch (LinkageError | RuntimeException e) {
      return "Baritone API エラー";
    }
  }

  static String execute(String input) {
    if (mc().player == null) return "未接続";
    String cmd = input.strip().replaceFirst("^#", "").strip();
    if (cmd.isEmpty() || cmd.equalsIgnoreCase("status")) return state();
    if (cmd.length() > 500 || cmd.contains("\n") || cmd.contains("\r")) return "入力エラー";

    try {
      var b = BaritoneAPI.getProvider().getPrimaryBaritone();
      var manager = b.getCommandManager();
      String key = cmd.split(" ", 2)[0].toLowerCase(Locale.ROOT);
      if (key.equals("stop") || key.equals("cancel")) {
        Delivery.cancel(Accounts.current);
        if (paused) manager.execute("resume");
        paused = false;
        Mining.release(Accounts.current);
        b.getPathingBehavior().cancelEverything();
        return "停止を要求";
      }
      if (key.equals("mine") && cmd.indexOf(' ') == -1) return "mine の後に鉱石名を指定";
      if (manager.getCommand(key) == null) return "不明なコマンド " + key;
      if (!key.equals("pause") && !key.equals("resume")) Delivery.cancel(Accounts.current);
      if (!manager.execute(cmd)) return "受付失敗 " + key;
      if (key.equals("mine")) DigTargets.command(b,cmd);
      if (key.equals("pause") || key.equals("mine")) Mining.release(Accounts.current);
      if (key.equals("pause")) paused = true;
      if (key.equals("resume")) paused = false;
      return "受付 " + key + " / " + state();
    } catch (RuntimeException | LinkageError e) {
      return "Baritone エラー " + e.getClass().getSimpleName();
    }
  }

  static void store(String file, String data) throws IOException {
    Path tmp = Files.createTempFile(dir, "job-", ".tmp");
    try {
      Files.writeString(tmp, data);
      try {
        Files.move(
            tmp,
            dir.resolve(file),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ex) {
        Files.move(tmp, dir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  static void message(String to, String suffix, String data) throws IOException {
    String id =
        String.format(
            Locale.ROOT,
            "%013d-%012d-%s",
            System.currentTimeMillis(),
            sequence.incrementAndGet(),
            UUID.randomUUID());
    store(to + "-" + id + suffix, name() + "\n" + data);
  }

  static void issue(String user, String cmd) throws IOException {
    int count = 0;
    boolean all = user.equalsIgnoreCase("all");
    for (String n : peers.keySet()) {
      if (Accounts.slots.containsKey(n)
          || n.equalsIgnoreCase(name())
          || !n.matches("[a-zA-Z0-9_]{1,16}")) continue;
      if (!all && !n.equalsIgnoreCase(user)) continue;
      if (all && peers.get(n).isEmpty()) continue;
      message(n, ".job", cmd);
      count++;
    }
    report(count == 0 ? "連携先が見つからない" : user + "  応答待ち (" + count + ")");
  }

  static void poll() throws IOException {
    if (Accounts.root == null && player != mc().player) {
      player = mc().player;
      paused = false;
    }
    if (!name().matches("[a-zA-Z0-9_]{1,16}")) return;
    try (var files = Files.list(dir)) {
      String prefix = name() + "-";
      for (Path p :
          files
              .filter(
                  f -> {
                    String s = f.getFileName().toString();
                    return s.startsWith(prefix) && (s.endsWith(".job") || s.endsWith(".ack"));
                  })
              .sorted()
              .limit(32)
              .toList()) {
        long age = System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis();
        if (age > 15000 || Files.size(p) > 4096) {
          Files.deleteIfExists(p);
          continue;
        }
        String[] parts = Files.readString(p).split("\n", 2);
        if (!Files.deleteIfExists(p)
            || parts.length != 2
            || !parts[0].matches("[a-zA-Z0-9_]{1,16}")) continue;
        if (p.toString().endsWith(".ack")) report(parts[0] + "  " + parts[1]);
        else message(parts[0], ".ack", execute(parts[1]));
      }
    }
    String now = state();
    if (!now.equals(lastState) || ticks % 20 == 0) {
      store(name() + ".bot", now);
      lastState = now;
    }
    if (ticks % 20 == 0) {
      states.clear();
      for (String n : peers.keySet()) {
        Path f = dir.resolve(n + ".bot");
        if (Files.isRegularFile(f)
            && System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis() < 5000)
          states.put(n, Files.readString(f));
      }
    }
  }
}
