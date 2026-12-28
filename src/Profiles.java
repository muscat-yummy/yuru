package yuru;

import static yuru.Y.*;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

final class Profiles {
  static final Path dir = path.resolveSibling("yuru-configs");
  static final Gson gson = new GsonBuilder().setPrettyPrinting().create();
  static final Map<String, double[]> limits = new HashMap<>();
  static final Set<String> flags = new HashSet<>();

  static {
    flags.addAll(List.of("critAuraOnly", "fallPulse", "flyPacket", "noKickGuard", "skipIntro"));
    for (var m : mods.values()) {
      String n = m.name();
      flags.add("on." + n);
      flags.add("fav." + n);
      if (m.max() > 0) limits.put("v." + n, new double[] {m.min(), m.max()});
      if (m.targets()) for (int j = 0; j < 4; j++) flags.add(n + "." + j);
    }
    limits.put("v.cps", new double[] {0, 20});
    limits.put("v.critMode", new double[] {0, 2});
    limits.put("v.palette", new double[] {0, 10});
    for (String k : List.of("fade", "transition")) limits.put("v." + k, new double[] {.05, .6});
    for (var opt : Options.all.values())
      for (var item : opt)
        if (item.max() == 0) flags.add(item.key());
        else limits.put("v." + item.key(), new double[] {item.min(), item.max()});
  }

  static boolean combatMode(String k) { return k.matches("duelMode\\.[A-Za-z0-9_]{1,16}"); }

  static Map<String, String> snapshot() {
    var out = new TreeMap<String, String>();
    for (String k : cfg.stringPropertyNames())
      if (flags.contains(k) || limits.containsKey(k) || Combat.setting(k)>=0 || combatMode(k)) out.put(k, cfg.getProperty(k));
    return out;
  }

  static String json() {
    JsonObject o = new JsonObject();
    o.addProperty("yuru", 1);
    o.add("settings", gson.toJsonTree(snapshot()));
    return gson.toJson(o);
  }

  static Map<String, String> parse(String data) {
    if (data.length() > 131072) throw new IllegalArgumentException();
    var o = JsonParser.parseString(data).getAsJsonObject();
    if (!o.has("yuru") || !o.get("yuru").getAsString().equals("1") || o.size() != 2)
      throw new IllegalArgumentException();
    var out = new TreeMap<String, String>();
    for (var e : o.getAsJsonObject("settings").entrySet()) {
      String k = e.getKey(), v = e.getValue().getAsJsonPrimitive().getAsString();
      if (combatMode(k)) {
        Combat.Mode.valueOf(v);
      } else if (flags.contains(k)) {
        if (!v.equals("true") && !v.equals("false")) throw new IllegalArgumentException();
      } else {
        int i=Combat.setting(k);
        var bounds = i<0?limits.get(k):new double[]{Combat.min[i],Combat.max[i]};
        double x = Double.parseDouble(v);
        if (bounds == null || !Double.isFinite(x) || x < bounds[0] || x > bounds[1])
          throw new IllegalArgumentException();
        v = Double.toString(x);
      }
      out.put(k, v);
    }
    if ("true".equals(out.get("on.Fly")) && "true".equals(out.get("on.Creative Fly")))
      throw new IllegalArgumentException();
    return out;
  }

  static Map<String, String> undo;

  static void apply(Map<String, String> values) {
    undo = snapshot();
    flags.forEach(cfg::remove);
    limits.keySet().forEach(cfg::remove);
    cfg.stringPropertyNames().stream().filter(k->Combat.setting(k)>=0 || combatMode(k)).forEach(cfg::remove);
    cfg.putAll(values);
    save();
  }

  static Path file(String name) {
    if (!name.matches("[\\p{L}\\p{N} _-]{1,48}") || name.isBlank())
      throw new IllegalArgumentException();
    return dir.resolve(name + ".json");
  }

  static void write(String name, String data, boolean overwrite) throws Exception {
    parse(data);
    Files.createDirectories(dir);
    var target = file(name);
    if (!overwrite) {
      Files.writeString(target, data, StandardOpenOption.CREATE_NEW);
      return;
    }
    var tmp = Files.createTempFile(dir, "profile", ".tmp");
    try {
      Files.writeString(tmp, data);
      Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  static List<String> names() {
    try (var files = Files.list(dir)) {
      return files
          .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
          .map(p -> p.getFileName().toString())
          .filter(n -> n.endsWith(".json"))
          .map(n -> n.substring(0, n.length() - 5))
          .sorted()
          .toList();
    } catch (Exception e) {
      return List.of();
    }
  }

  static void command(String arg) throws Exception {
    var a = arg.split(" ", 2);
    if (arg.equals("list")) {
      say(String.join(", ", names()));
      return;
    }
    if (arg.equals("undo") && undo != null) {
      apply(undo);
      undo = null;
      say("元に戻しました");
      return;
    }
    if (a.length == 2) {
      if (a[0].equals("load")) {
        apply(parse(read(a[1])));
        say("設定を適用 " + a[1]);
        return;
      }
      if (a[0].equals("save")) {
        if (names().contains(a[1])) {
          say("上書きは Configs から");
          return;
        }
        write(a[1], json(), false);
        say("設定を保存 " + a[1]);
        return;
      }
    }
    say("*config save 名前 / load 名前 / list / undo");
  }

  static String read(String name) throws Exception {
    return readFile(file(name));
  }

  static String readFile(Path p) throws Exception {
    if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
        || !p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
      throw new IllegalArgumentException();
    if (Files.isSymbolicLink(p) || Files.size(p) > 131072) throw new IllegalArgumentException();
    try (var in = Files.newInputStream(p, LinkOption.NOFOLLOW_LINKS)) {
      byte[] bytes = in.readNBytes(131073);
      if (bytes.length > 131072) throw new IllegalArgumentException();
      return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }
  }
}
