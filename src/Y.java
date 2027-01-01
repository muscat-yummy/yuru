package yuru;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.*;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;

public class Y {
  public static MinecraftClient mc() {
    return MinecraftClient.getInstance();
  }

  public static final Properties cfg = new Properties();
  public static final Path path =
      FabricLoader.getInstance().getConfigDir().resolve("yuru.properties");
  public static final Map<String, Mod> mods = new LinkedHashMap<>();

  record Mod(
      String name,
      int cat,
      String desc,
      boolean advanced,
      String label,
      double min,
      double max,
      double def,
      boolean targets) {
    double value() {
      return num(name, def);
    }
  }

  public static void add(
      String n, int c, String d, boolean a, String l, double lo, double hi, double v, boolean t) {
    mods.put(n, new Mod(n, c, d, a, l, lo, hi, v, t));
  }

  public static boolean dark;

  static {
    try (var in = Files.newBufferedReader(path)) {
      cfg.load(in);
    } catch (IOException ignored) {
    }
    dark = flag("startup") || System.getProperty("yuru.join") != null;
    add("KillAura", 1, "周囲の対象を自動で攻撃", true, "攻撃範囲", 1, 6, 3.2, true);
    add("SilentAim", 1, "攻撃時だけ照準を対象に合わせる", true, "視野角", 5, 180, 45, true);
    add("Speed", 2, "地上での移動速度を変更", true, "速度 / tick", .1, 1, .38, false);
    add("Creative Fly", 2, "ジャンプを2回押して飛行・解除", true, "飛行速度", .1, 1.5, .5, false);
    add("Fly", 2, "ジャンプで上昇、スニークで下降", true, "速度 / tick", .1, 1.5, .5, false);
    add("Bhop", 2, "移動中に連続で跳ねる", true, "水平速度", .1, .8, .34, false);
    add("ESP", 3, "対象の位置を枠で表示", true, "距離", 5, 128, 64, true);
    add("Chams", 3, "対象のモデルを壁越しに着色", true, "距離", 5, 128, 48, true);
    add("XRay", 3, "近くの鉱石を透視表示", true, "半径", 3, 24, 12, false);
    add("Fullbright", 3, "暗い場所を明るく表示", false, "", 0, 0, 0, false);
    add("AutoTool", 4, "採掘に適した道具を自動選択", false, "", 0, 0, 0, false);
    add("Radar", 4, "範囲に入った対象を手元に通知", true, "半径", 3, 96, 24, true);
    add("Projectile ESP", 3, "弓や投擲物の軌道と着弾点", true, "予測 tick", 10, 160, 90, false);
    add("Prediction", 3, "現在の速度から移動先を予測", true, "予測 tick", 1, 20, 5, true);
    add("Money ESP", 3, "公開スコアの残高を頭上に表示", false, "距離", 4, 96, 32, false);
    add("Motion Blur", 3, "直前の描画を重ねて残像を作る", false, "残像の強さ", .05, .92, .64, false);
    add("Zoom", 3, "視野を拡大", false, "倍率", 1.2, 8, 3, false);
    add("Sprint", 2, "前進中に自動でダッシュ", false, "", 0, 0, 0, false);
    add("Travel HUD", 4, "座標・方角・移動速度を表示", false, "", 0, 0, 0, false);
    add("Durability", 4, "手持ちの耐久値低下を警告", false, "残り %", 1, 50, 10, false);
    Extra.register();
    Basics.register();
  }

  public static boolean flag(String k) {
    return Boolean.parseBoolean(cfg.getProperty(k, "blurMove".equals(k) ? "true" : "false"));
  }

  public static double num(String k, double def) {
    try {
      return Double.parseDouble(cfg.getProperty("v." + k));
    } catch (Exception e) {
      return def;
    }
  }

  public static boolean on(String n) {
    return (dark || !mods.get(n).advanced) && flag("on." + n);
  }

  public static void put(String k, Object v) {
    if (Boolean.TRUE.equals(v)) {
      if (k.equals("on.Fly")) cfg.setProperty("on.Creative Fly", "false");
      if (k.equals("on.Creative Fly")) cfg.setProperty("on.Fly", "false");
    }
    cfg.setProperty(k, String.valueOf(v));
  }

  public static void flip(String k) {
    put(k, !flag(k));
  }

  public static void save() {
    try {
      Files.createDirectories(path.getParent());
      try (var w = Files.newBufferedWriter(path)) {
        cfg.store(w, "Yuru Client");
      }
    } catch (IOException e) {
      say("保存失敗 " + e.getMessage());
    }
  }

  public static void say(String msg) {
    if (mc().inGameHud != null)
      mc().inGameHud.getChatHud().addMessage(Text.literal("§bYuru §7› §f" + msg));
  }

  public static int menu() {
    return (int) num("menu", 261);
  }

  public static boolean key(int k) {
    var c = mc();
    if (k < 0 || c.currentScreen != null && !(c.currentScreen instanceof TitleScreen)) return false;
    if (k == menu()) {
      c.setScreen(new Panel(c.currentScreen));
      return true;
    }
    if (c.player == null) return false;
    String macro = cfg.getProperty("key." + k);
    if (macro != null) {
      run(macro);
      return true;
    }
    return false;
  }

  public static void switchMode() {
    dark = !dark;
    if (!dark) {
      Alt.pending = null;
      Bedrock.stopAll();
      Accounts.suspendTools();
    }
  }

  public static void run(String line) {
    if (line.regionMatches(true, 0, "*chat ", 0, 6)) {
      Accounts.chat(line.substring(6));
      return;
    }
    for (String raw : line.split(";")) {
      String[] a = raw.strip().split("\\s+", 2);
      String arg = a.length > 1 ? a[1] : "";
      try {
        switch (a[0].toLowerCase(Locale.ROOT)) {
          case "*toggle", "*on", "*off" -> {
            for (String s : arg.split(",")) {
              var m =
                  mods.values().stream()
                      .filter(x -> x.name.equalsIgnoreCase(s.trim()))
                      .findFirst()
                      .orElseThrow();
              if (m.advanced && !dark) {
                say("Advanced で利用可能");
                continue;
              }
              put(
                  "on." + m.name,
                  a[0].equalsIgnoreCase("*toggle") ? !on(m.name) : a[0].equalsIgnoreCase("*on"));
              say(m.name + (on(m.name) ? " ON" : " OFF"));
            }
          }
          case "*trust" -> Trust.command(arg);
          case "*line" -> LineUp.command(arg);
          case "*dance" -> Dance.command(arg);
          case "*pvp" -> Combat.command(arg);
          case "*chat" -> Accounts.chat(arg);
          case "*config" -> Profiles.command(arg);
          case "*preset" -> Commands.preset(arg);
          case "*active" -> say(Commands.active().isEmpty() ? "すべてオフ" : Commands.active());
          case "*coords" -> {
            if (mc().player != null) {
              var pos = mc().player.getBlockPos();
              mc().keyboard.setClipboard(pos.getX() + " " + pos.getY() + " " + pos.getZ());
              say("座標をコピー " + pos.toShortString());
            }
          }
          case "*help" -> say(Commands.normal + (dark ? Commands.advanced : ""));
          case "*mark" -> Extra.mark(arg);
          case "*mode" -> switchMode();
          case "*bind" -> {
            String[] b = arg.split(" ", 2);
            int k = Integer.parseInt(b[0]);
            put("key." + k, b[1] + line.substring(raw.length()));
            save();
            return;
          }
          case "*unbind" -> cfg.remove("key." + Integer.parseInt(arg));
          case "*money" -> put("objective", arg);
          case "*change", "*join", "*bot", "*offline", "*alts", "*leave", "*process" ->
              Alt.command(a[0].toLowerCase(Locale.ROOT), arg);
          default -> {
            if (raw.strip().startsWith("/") && mc().player != null)
              mc().player.networkHandler.sendChatCommand(raw.strip().substring(1));
            else
              say(
                  dark
                      ? "*toggle Fly,Speed / *bind 82 *toggle ESP / *change 名前 / *alts"
                      : "*toggle Zoom / *bind 82 *toggle Zoom / *mode");
          }
        }
      } catch (Exception e) {
        if (a[0].equalsIgnoreCase("*join"))
          Alt.report(e.getMessage() == null ? "参加できません" : e.getMessage());
        else say(e.getMessage() == null ? "入力を確認" : e.getMessage());
      }
    }
    save();
  }

  public static final String[] kinds = {"プレイヤー", "敵対", "その他", "透明"};

  public static boolean filter(String n, int i) {
    return Boolean.parseBoolean(cfg.getProperty(n + "." + i, "" + (i < 2)));
  }

  public static boolean target(Entity e, String n) {
    var p = mc().player;
    if (p == null
        || !(e instanceof LivingEntity)
        || e == p
        || !e.isAlive()
        || e.isSpectator()
        || e.isTeammate(p)) return false;
    if (e.isInvisible() && !filter(n, 3)) return false;
    return filter(n, e instanceof PlayerEntity ? 0 : e instanceof Monster ? 1 : 2)
        && (!n.equals("Chams") || p.distanceTo(e) <= num(n, 48));
  }

  public static Set<UUID> near = new HashSet<>();
  public static long attack;
  public static boolean flying, low;
  public static Object world;
  public static int ticks;

  static final Map<UUID, String> radarNames = new HashMap<>();
  static int oldTool = -1, newTool = -1;

  static boolean weapon() {
    var item = mc().player.getMainHandStack().getItem();
    return item instanceof net.minecraft.item.SwordItem
        || item instanceof net.minecraft.item.AxeItem;
  }

  static boolean hovering;
  static PlayerEntity pilot;
  static float oldSpeed;

  static void releaseFlight() {
    if (pilot != null) {
      var a = pilot.getAbilities();
      if (!pilot.isCreative() && !pilot.isSpectator()) {
        a.allowFlying = false;
        a.flying = false;
      }
      a.setFlySpeed(oldSpeed);
      pilot = null;
    }
    hovering = false;
  }

  public static boolean backgroundWork() {
    return mc().player != null
        && (flight() || Accounts.slots.size() > 1 || mods.keySet().stream().anyMatch(Y::on));
  }

  static boolean playing() {
    return mc().currentScreen == null
        || mc().currentScreen instanceof Panel
        || mc().currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen
            && !mc().isWindowFocused();
  }

  static boolean flight() {
    return on("Creative Fly") ? hovering : on("Fly");
  }

  static void updateFlight() {
    var p = mc().player;
    boolean allowed =
        on("Creative Fly")
            && p != null
            && p.isAlive()
            && !p.isSpectator()
            && !p.isCreative()
            && !p.hasVehicle()
            && !on("Freecam");
    if (!allowed || pilot != p) releaseFlight();
    if (!allowed) return;
    var a = p.getAbilities();
    if (pilot == null && !a.allowFlying) {
      pilot = p;
      oldSpeed = a.getFlySpeed();
    }
    if (pilot == p) {
      a.allowFlying = true;
      a.setFlySpeed((float) (num("Creative Fly", .5) * .1));
    }
    hovering = a.flying;
  }

  public static void tick() {
    Accounts.tick();
    for(var s:Accounts.slots.values())if(s.bedrock!=null && s.control==null)s.bedrock.frame();
    Worksite.checkWorld();
    if(dark && mc().world!=null) Worksite.init();
    if(dark && Accounts.root!=null && flag("work.rule.11")) Delivery.autoCollect();
    if(!Delivery.jobs.isEmpty()) Delivery.tick();
    Combat.flush();
    var c = mc();
    var p = c.player;
    if (world != c.world) {
      attack = 0;
      world = c.world;
      near.clear();
      radarNames.clear();
      oldTool = -1;
      Overlay.reset();
      flying = false;
      low = false;
    }
    if (Alt.pending != null) {
      String name = Alt.pending;
      Alt.pending = null;
      try {
        Bridge.change(name);
      } catch (Exception e) {
        Alt.report(e.toString());
      }
    }
    if (++ticks % 5 == 0) {
      Alt.poll();
      if (dark) Accounts.list();
    }
    updateFlight();
    Impact.tick();
    Extra.tick();
    Basics.tick();
    if (p == null || c.world == null) return;
    Addons.tickModules();
    Overlay.scan();
    if (ticks % 5 == 0) {
      Set<UUID> now = new HashSet<>();
      if (on("Radar"))
        for (var e : c.world.getEntities())
          if (target(e, "Radar") && p.distanceTo(e) <= num("Radar", 24)) {
            now.add(e.getUuid());
            radarNames.put(e.getUuid(), e.getName().getString());
            if (!near.contains(e.getUuid()))
              say(
                  e.getName().getString()
                      + "  "
                      + Math.round(p.distanceTo(e))
                      + " m"
                      + (flag("radarXYZ") ? "  " + e.getBlockPos().toShortString() : ""));
          }
      if (on("Radar") && flag("tellExit"))
        for (var id : near) if (!now.contains(id)) say(radarNames.get(id) + " が範囲外に移動");
      radarNames.keySet().retainAll(now);
      near = now;
    }
    if (flying && !on("Fly")) {
      p.setVelocity(Vec3d.ZERO);
      flying = false;
    }
    if (p.isSpectator() || !p.isAlive()) return;
    if (!playing()) {
      if (on("Fly") && !p.hasVehicle() && !on("Freecam")) p.setVelocity(0, Basics.flyY(0), 0);
      return;
    }
    if (on("Freecam")) return;
    var stack = p.getMainHandStack();
    boolean warn =
        on("Durability")
            && stack.isDamageable()
            && 100d * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage()
                <= num("Durability", 10);
    if (warn && !low)
      say(
          stack.getName().getString()
              + " の耐久値が低下"
              + (flag("durabilityChat")
                  ? " 残り " + (stack.getMaxDamage() - stack.getDamage())
                  : ""));
    low = warn;
    boolean mining = c.options.attackKey.isPressed() || on("AutoMine");
    if (oldTool >= 0 && (!mining || !on("AutoTool") || p.getInventory().selectedSlot != newTool)) {
      if (p.getInventory().selectedSlot == newTool) p.getInventory().selectedSlot = oldTool;
      oldTool = -1;
    }
    if (on("AutoTool")
        && mining
        && c.crosshairTarget instanceof BlockHitResult h
        && h.getType() == HitResult.Type.BLOCK) {
      var state = c.world.getBlockState(h.getBlockPos());
      var inv = p.getInventory();
      float best = stack.getMiningSpeedMultiplier(state);
      for (int i = 0; i < 9; i++) {
        var tool = inv.getStack(i);
        if ((flag("toolSafe") || on("Tool Saver"))
            && tool.isDamageable()
            && tool.getMaxDamage() - tool.getDamage() <= num("toolLimit", 2)) continue;
        float speed = inv.getStack(i).getMiningSpeedMultiplier(state);
        if (speed > best) {
          if (flag("toolReturn") && oldTool < 0) oldTool = inv.selectedSlot;
          newTool = i;
          best = speed;
          inv.selectedSlot = i;
        }
      }
    }
    boolean manual = c.isWindowFocused() && c.currentScreen == null;
    double f = manual ? p.input.movementForward : on("AutoWalk") ? 1 : 0,
        s = manual ? p.input.movementSideways : 0;
    if (on("Sprint") && flag("sprintSafe") && p.isUsingItem()) p.setSprinting(false);
    else if (!Impact.locked() && on("Sprint") && f > 0 && !p.isSneaking()) p.setSprinting(true);
    boolean hop =
        on("Bhop") && (!flag("hopSprint") || p.isSprinting()) && (!flag("hopForward") || f > 0);
    boolean fast =
        on("Speed") && (!flag("speedForward") || f > 0) && (!flag("speedSneak") || !p.isSneaking());
    if (!p.getAbilities().flying
        && !p.hasVehicle()
        && (on("Fly") || ((f != 0 || s != 0) && (hop || fast && p.isOnGround())))) {
      flying = flight();
      if (!flying && hop && p.isOnGround()) p.jump();
      double v = flying ? num("Fly", .5) : fast ? num("Speed", .38) : num("Bhop", .34);
      double vertical = num("vertical", 0) > 0 ? num("vertical", 0) : v;
      if (flying && flag("slowSneak") && p.input.sneaking) v *= .35;
      var dir =
          new Vec3d(s, 0, f)
              .normalize()
              .rotateY(-p.getYaw() * MathHelper.RADIANS_PER_DEGREE)
              .multiply(v);
      p.setVelocity(
          dir.x,
          flying
              ? Basics.flyY(
                  vertical
                      * ((manual && p.input.jumping ? 1 : 0)
                          - (manual && p.input.sneaking ? 1 : 0)))
              : p.getVelocity().y,
          dir.z);
    }
    boolean aura = on("KillAura");
    if ((!aura
            && (!on("SilentAim")
                || !c.options.attackKey.isPressed()
                || c.crosshairTarget instanceof EntityHitResult))
        || p.isUsingItem()
        || System.nanoTime() < attack) return;
    if (flag(aura ? "weaponOnly" : "aimWeapon") && !weapon()) return;
    double best = aura ? num("KillAura", 3.2) : num("aimReach", 3);
    double health = Double.MAX_VALUE;
    boolean prioritize = aura && flag("lowFirst");
    Entity hit = null;
    float yaw = 0, pitch = 0;
    for (var e : c.world.getEntities()) {
      if (!target(e, aura ? "KillAura" : "SilentAim")
          || !p.canSee(e)
          || p.distanceTo(e) > best
          || aura && flag("skipHurt") && ((LivingEntity) e).hurtTime > 0) continue;
      var v = e.getBoundingBox().getCenter().subtract(p.getEyePos());
      double value = ((LivingEntity) e).getHealth();
      if (prioritize && value >= health) continue;
      if (v.normalize().dotProduct(p.getRotationVec(1))
          < Math.cos(Math.toRadians((aura ? num("auraView", 360) : num("SilentAim", 45)) / 2)))
        continue;
      yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
      pitch = (float) -Math.toDegrees(Math.atan2(v.y, v.horizontalLength()));
      hit = e;
      if (prioritize) health = value;
      else best = p.distanceTo(e);
    }
    if (hit != null) {
      if (num("cps", 0) < 1 && p.getAttackCooldownProgress(0) < 1 || Impact.waitForPower(aura))
        return;
      boolean aim = on("SilentAim");
      if (aim)
        p.networkHandler.sendPacket(
            new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, p.isOnGround()));
      Impact.attack(hit, aura);
      if (aim)
        p.networkHandler.sendPacket(
            new PlayerMoveC2SPacket.LookAndOnGround(p.getYaw(), p.getPitch(), p.isOnGround()));
      attack = System.nanoTime() + (num("cps", 0) < 1 ? 0 : (long) (1e9 / num("cps", 0)));
    }
  }
}
