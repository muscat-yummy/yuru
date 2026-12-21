package yuru;

import static yuru.Overlay.*;
import static yuru.Y.*;

import java.util.*;
import net.minecraft.block.entity.*;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.entity.*;
import net.minecraft.item.*;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.chunk.ChunkStatus;

final class Extra {
  static void reg(String n, int cat, String desc, boolean advanced) {
    add(n, cat, desc, advanced, "", 0, 0, 0, false);
  }

  static void register() {
    add("TriggerBot", 1, "照準に入った対象を攻撃", true, "クールダウン %", 10, 100, 95, true);
    add("AutoClick", 1, "攻撃キー長押しで対象を連打", true, "毎秒の攻撃回数", 1, 20, 8, true);
    add("AutoTotem", 1, "体力低下時にトーテムを左手へ", true, "体力 HP", 1, 20, 10, false);
    add("Step", 2, "段差を歩いて登る", true, "高さ", .6, 2.5, 1.1, false);
    reg("AutoWalk", 2, "自動で前進。後退で一時停止", true);
    add("AutoSwim", 2, "水中で自動浮上。スニークで潜水", true, "浮上速度", .03, .35, .12, false);
    reg("NoBob", 3, "歩行時の画面の揺れを抑える", false);
    reg("NoFire", 3, "炎上時に視界を遮る炎を隠す", true);
    reg("NoHurtCam", 3, "被ダメージ時の画面の傾きを抑える", false);
    add("Item ESP", 3, "落ちているアイテム名と個数", true, "距離", 3, 64, 18, false);
    add("Storage ESP", 3, "チェスト・樽・シュルカーを表示", true, "距離", 4, 64, 24, false);
    add("Tracers", 3, "画面中央から対象へ線を引く", true, "距離", 3, 96, 32, true);
    add("Health Tags", 3, "対象の頭上に現在 HP を表示", true, "距離", 3, 80, 24, true);
    reg("Death Point", 3, "最後に死亡した地点を表示", false);
    reg("Waypoint", 3, "*mark 名前 で現在地を記録", false);
    reg("FPS Ping", 4, "描画 FPS と通信遅延", false);
    reg("Armor HUD", 4, "装備の残り耐久値を一覧表示", false);
    reg("Potion HUD", 4, "効果の強さと残り時間", false);
    reg("Target HUD", 4, "照準の相手の HP と距離", false);
    reg("Clock", 4, "ワールド内の時刻と日数", false);
    reg("Chunk HUD", 4, "チャンク番号とチャンク内座標", false);
    add("AutoRespawn", 4, "死亡画面から自動リスポーン", true, "待ち時間（秒）", .5, 10, 2, false);
    add("AutoEat", 4, "ホットバーの安全な食料を使う", true, "空腹度", 1, 19, 14, false);
  }

  static Object owner;
  static int eating = -1, restore, death, foodTimeout;
  static boolean walking, stepping;
  static float oldStep;
  static long next;
  static final List<BlockPos> storage = new ArrayList<>();

  static String dimension() {
    var c = mc();
    String server =
        c.getServer() != null ? c.getServer().getSaveProperties().getLevelName() : Alt.server();
    return "mark." + server + "." + c.world.getRegistryKey().getValue();
  }

  static void mark(String name) {
    if (mc().player == null) return;
    var p = mc().player.getBlockPos();
    if (name.equalsIgnoreCase("clear")) {
      cfg.remove(dimension());
      say("マーカーを削除");
      return;
    }
    put(
        dimension(),
        p.getX() + " " + p.getY() + " " + p.getZ() + " " + (name.isBlank() ? "Waypoint" : name));
    put("on.Waypoint", true);
    say("記録 " + p.toShortString());
  }

  static void tick() {
    var c = mc();
    var p = c.player;
    if (owner != p) {
      if (walking) c.options.forwardKey.setPressed(false);
      if (eating != -1) c.options.useKey.setPressed(false);
      owner = p;
      walking = stepping = false;
      eating = -1;
      death = 0;
      storage.clear();
    }
    if (p == null || c.world == null) return;
    boolean active = playing() && p.isAlive() && !p.isSpectator();
    if (c.currentScreen instanceof DeathScreen
        && on("AutoRespawn")
        && !c.world.getLevelProperties().isHardcore()) {
      if (death == 0 && flag("deathXYZ")) say("死亡地点 " + p.getBlockPos().toShortString());
      if (++death >= num("AutoRespawn", 2) * 20) {
        death = 0;
        p.requestRespawn();
        c.setScreen(null);
      }
    } else death = 0;
    if (active && on("Step") && (!flag("stepSneak") || !p.isSneaking())) {
      if (!stepping) oldStep = p.getStepHeight();
      stepping = true;
      p.setStepHeight((float) num("Step", 1.1));
    } else if (stepping) {
      p.setStepHeight(oldStep);
      stepping = false;
    }
    if (active && on("AutoWalk") && flag("stopWall") && p.horizontalCollision) {
      put("on.AutoWalk", false);
      say("壁の前で停止");
    }
    boolean forward = active && on("AutoWalk") && !c.options.backKey.isPressed();
    if (walking || forward) c.options.forwardKey.setPressed(forward);
    walking = forward;
    if (active
        && on("AutoSwim")
        && (!flag("swimAir") || p.getAir() <= p.getMaxAir() / 2)
        && p.isTouchingWater()
        && !p.isSneaking()
        && !p.hasVehicle()) {
      var v = p.getVelocity();
      p.setVelocity(v.x, Math.max(v.y, num("AutoSwim", .12)), v.z);
    }
    var inv = p.getInventory();
    if (eating >= 0) {
      if (!active
          || !on("AutoEat")
          || inv.selectedSlot != eating
          || !p.isUsingItem()
          || --foodTimeout <= 0) {
        c.options.useKey.setPressed(false);
        if (inv.selectedSlot == eating) inv.selectedSlot = restore;
        eating = -1;
      }
    }
    if (!active || c.interactionManager == null || p.isUsingItem()) return;
    if (on("AutoTotem")
        && ticks % 5 == 0
        && p.getHealth() + p.getAbsorptionAmount() <= num("AutoTotem", 10)
        && !p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
        && p.currentScreenHandler == p.playerScreenHandler
        && p.currentScreenHandler.getCursorStack().isEmpty()) {
      for (int i = 0; i < 36; i++)
        if (inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
          c.interactionManager.clickSlot(
              p.playerScreenHandler.syncId, i < 9 ? i + 36 : i, 40, SlotActionType.SWAP, p);
          return;
        }
    }
    if (on("AutoEat")
        && ticks % 10 == 0
        && !c.options.attackKey.isPressed()
        && !c.options.useKey.isPressed()
        && p.getHungerManager().getFoodLevel()
            <= (p.getHealth() <= p.getMaxHealth() * .5 ? num("injured", 18) : num("AutoEat", 14))) {
      for (int i = 0; i < 9; i++) {
        var stack = inv.getStack(i);
        if (!stack.isFood()
            || flag("saveFood")
                && p.getHungerManager().getFoodLevel()
                        + stack.getItem().getFoodComponent().getHunger()
                    > 20
            || !stack.getItem().getFoodComponent().getStatusEffects().isEmpty()
            || stack.isOf(Items.CHORUS_FRUIT)
            || stack.isOf(Items.SUSPICIOUS_STEW)
            || stack.isOf(Items.GOLDEN_APPLE)
            || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) continue;
        restore = inv.selectedSlot;
        inv.selectedSlot = i;
        if (c.interactionManager.interactItem(p, Hand.MAIN_HAND).isAccepted()) {
          eating = i;
          foodTimeout = 50;
          c.options.useKey.setPressed(true);
          return;
        }
        inv.selectedSlot = restore;
      }
    }
    if (!on("KillAura")
        && c.crosshairTarget instanceof EntityHitResult hit
        && System.nanoTime() >= next) {
      var e = hit.getEntity();
      boolean auto =
          on("AutoClick")
              && (!flag("clickCharged") || p.getAttackCooldownProgress(0) >= 1)
              && c.options.attackKey.isPressed()
              && target(e, "AutoClick");
      boolean trigger =
          on("TriggerBot")
              && p.distanceTo(e) <= num("triggerRange", 3)
              && (!flag("triggerWeapon") || weapon())
              && target(e, "TriggerBot")
              && p.getAttackCooldownProgress(.5f) * 100 >= num("TriggerBot", 95);
      if ((auto || trigger) && p.canSee(e) && !Impact.waitForPower(false)) {
        Impact.attack(e, false);
        next = System.nanoTime() + (long) (1e9 / (auto ? num("AutoClick", 8) : 20));
      }
    }
  }

  static int left, right;

  static void row(String s, boolean r, int color) {
    var t = mc().textRenderer;
    int width = t.getWidth(s), x = r ? w - 8 - width : 7, y = r ? right : left;
    d.fill(x - 3, y - 2, x + width + 3, y + 10, 0x9b151c25);
    d.drawText(t, s, x, y, color, false);
    if (r) right += 13;
    else left += 13;
  }

  static void pin(BlockPos block, String name, int color, boolean rightSide) {
    var pos = block.toCenterPos();
    int dist = (int) eye.distanceTo(pos);
    var point = project(pos);
    if (point != null && point.x() > 0 && point.x() < w && point.y() > 0 && point.y() < h)
      label(point, name + " " + dist + "m", color);
    else row(name + "  " + dist + "m  " + block.toShortString(), rightSide, color);
  }

  static void draw(float delta) {
    var c = mc();
    var p = c.player;
    left = on("Travel HUD") ? 20 : 7;
    right = 7;
    Basics.hud();
    if (on("AutoTotem") && flag("totemCount"))
      row("Totem × " + p.getInventory().count(Items.TOTEM_OF_UNDYING), true, 0xffffde82);
    if (on("NoFire") && flag("fireWarn") && p.isOnFire()) row("炎上中", true, 0xffff8959);
    if (on("FPS Ping")) {
      var info = p.networkHandler.getPlayerListEntry(p.getUuid());
      row(
          c.getCurrentFps() + " fps   " + (info == null ? "—" : info.getLatency() + " ms"),
          flag("side.FPS Ping"),
          flag("lagWarn") && info != null && info.getLatency() > 150 ? 0xffff9271 : 0xff9ce5ff);
    }
    if (on("Clock")) {
      long t = c.world.getTimeOfDay();
      if (flag("realTime"))
        row(
            java.time.LocalTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")),
            flag("side.Clock"),
            -1);
      row(
          String.format(
              Locale.ROOT,
              "Day %d   %02d:%02d",
              t / 24000 + 1,
              (t / 1000 + 6) % 24,
              t % 1000 * 60 / 1000),
          flag("side.Clock"),
          -1);
    }
    if (on("Chunk HUD")) {
      var b = p.getBlockPos();
      if (flag("border"))
        row(
            "Edge  "
                + Math.min(
                    Math.min(b.getX() & 15, 15 - (b.getX() & 15)),
                    Math.min(b.getZ() & 15, 15 - (b.getZ() & 15)))
                + " m",
            flag("side.Chunk HUD"),
            -1);
      row(
          "Chunk  "
              + (b.getX() >> 4)
              + "  "
              + (b.getZ() >> 4)
              + "   /   "
              + (b.getX() & 15)
              + "  "
              + (b.getZ() & 15),
          flag("side.Chunk HUD"),
          -1);
    }
    if (on("Target HUD") && c.targetedEntity instanceof LivingEntity e)
      row(
          String.format(
              Locale.ROOT,
              "%s   %.1f"
                  + (flag("healthMax") ? " / " + Math.round(e.getMaxHealth()) : "")
                  + " HP   %.1f m",
              e.getName().getString(),
              e.getHealth(),
              p.distanceTo(e)),
          flag("side.Target HUD"),
          0xffffb6ac);
    if (on("Armor HUD"))
      for (int i = 3; i >= 0; i--) {
        var s = p.getInventory().armor.get(i);
        if (!s.isDamageable()) continue;
        int val = s.getMaxDamage() - s.getDamage();
        row(
            s.getName().getString()
                + "   "
                + (flag("armorPercent")
                    ? Math.round(100f * val / s.getMaxDamage()) + "%"
                    : val + " / " + s.getMaxDamage()),
            !flag("side.Armor HUD"),
            val * 5 < s.getMaxDamage() ? 0xffff8474 : 0xffd7eaff);
      }
    if (on("Potion HUD"))
      for (var effect : p.getStatusEffects()) {
        int t = effect.getDuration() / 20;
        row(
            effect.getEffectType().getName().getString()
                + " "
                + (effect.getAmplifier() + 1)
                + "   "
                + (effect.isInfinite()
                    ? "∞"
                    : String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60)),
            !flag("side.Potion HUD"),
            flag("timerWarn") && t < 10 && !effect.isInfinite() ? 0xffff9060 : 0xffa0f0c5);
      }
    if (on("Death Point"))
      p.getLastDeathPos()
          .filter(q -> q.getDimension().equals(c.world.getRegistryKey()))
          .ifPresent(q -> pin(q.getPos(), "Death", 0xffff8787, flag("side.Death Point")));
    if (on("Waypoint")) {
      String key = dimension();
      String point = cfg.getProperty(key);
      if (point != null)
        try {
          String[] v = point.split(" ", 4);
          pin(
              new BlockPos(Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2])),
              v[3],
              0xff8bd4ff,
              flag("side.Waypoint"));
        } catch (RuntimeException ignored) {
        }
    }
    if (on("Storage ESP") || on("Spawner ESP")) {
      int range = (int) Math.max(num("Storage ESP", 24), num("Spawner ESP", 32));
      if (ticks - lastScan >= 12 || lastScan < 0) {
        lastScan = ticks;
        storage.clear();
        int rad = 1 + range / 16;
        for (int x = -rad; x <= rad; x++)
          for (int z = -rad; z <= rad; z++) {
            var chunk =
                c.world
                    .getChunkManager()
                    .getChunk(
                        p.getChunkPos().x + x, p.getChunkPos().z + z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            for (var e : chunk.getBlockEntities().values())
              if (e instanceof MobSpawnerBlockEntity
                  || e instanceof ChestBlockEntity
                  || e instanceof BarrelBlockEntity
                  || e instanceof ShulkerBoxBlockEntity
                  || e instanceof EnderChestBlockEntity) storage.add(e.getPos());
          }
      }
      int count = 0;
      for (var b : storage)
        if (b.isWithinDistance(eye, range)) {
          boolean spawn = c.world.getBlockState(b).isOf(net.minecraft.block.Blocks.SPAWNER);
          if (spawn
              ? !on("Spawner ESP") || !b.isWithinDistance(eye, num("Spawner ESP", 32))
              : !on("Storage ESP") || !b.isWithinDistance(eye, num("Storage ESP", 24))) continue;
          var q = project(b.toCenterPos());
          if (spawn) {
            label(
                q,
                "Spawner"
                    + (flag("spawnDistance")
                        ? " " + Math.round(eye.distanceTo(b.toCenterPos())) + "m"
                        : ""),
                0xffdd8eff);
            continue;
          }
          if (q != null) {
            var storageBlock = c.world.getBlockState(b);
            if (flag("hideBarrel") && storageBlock.isOf(net.minecraft.block.Blocks.BARREL)
                || flag("hideEnder") && storageBlock.isOf(net.minecraft.block.Blocks.ENDER_CHEST)
                || flag("hideTrapped")
                    && storageBlock.isOf(net.minecraft.block.Blocks.TRAPPED_CHEST)) continue;
            if (flag("shulkerOnly")
                && !(c.world.getBlockEntity(b) instanceof ShulkerBoxBlockEntity)) continue;
            if (flag("storageType"))
              label(
                  q,
                  c.world.getBlockState(b).getBlock().getName().getString()
                      + " "
                      + Math.round(eye.distanceTo(b.toCenterPos()))
                      + "m",
                  0xffffba62);
            else d.drawBorder(q.x() - 4, q.y() - 4, 9, 9, 0xffffba62);
            if (++count > 200) break;
          }
        }
    }
    if (!on("Nametags") && !on("Item ESP") && !on("Tracers") && !on("Health Tags")) return;
    int count = 0, lines = 0;
    for (var e : c.world.getEntities()) {
      if (e == p || !e.isAlive()) continue;
      double dist = p.distanceTo(e);
      if (on("Item ESP")
          && e instanceof ItemEntity item
          && dist < num("Item ESP", 18)
          && item.getStack().getCount() >= (int) num("minStack", 1)
          && count < 48) {
        var q = project(e.getLerpedPos(delta).add(0, .5, 0));
        if (q != null) {
          count++;
          label(
              q,
              item.getStack().getName().getString()
                  + " ×"
                  + item.getStack().getCount()
                  + (flag("itemDistance") ? "  " + Math.round(dist) + "m" : ""),
              0xffffde92);
        }
      }
      if (!(e instanceof LivingEntity living)) continue;
      if (on("Nametags") && dist < num("Nametags", 48) && target(e, "Nametags"))
        label(
            project(e.getLerpedPos(delta).add(0, e.getHeight() + .15, 0)),
            e.getName().getString() + (flag("hideDistance") ? "" : "  " + Math.round(dist) + " m"),
            0xffb1deff);
      if (on("Health Tags") && dist < num("Health Tags", 24) && target(e, "Health Tags"))
        label(
            project(e.getLerpedPos(delta).add(0, e.getHeight() + .32, 0)),
            flag("percent")
                ? Math.round(100 * living.getHealth() / living.getMaxHealth()) + "%"
                : Math.round(living.getHealth()) + " HP",
            0xff94efb6);
      if (on("Tracers") && lines < 24 && dist < num("Tracers", 32) && target(e, "Tracers")) {
        var q = project(e.getLerpedPos(delta).add(0, e.getHeight() * .5, 0));
        if (q == null) continue;
        lines++;
        float x = w * .5f, y = flag("bottom") ? h - 2 : h * .5f;
        float stroke = (float) num("lineWidth", 1.3);
        float length = (float) Math.hypot(q.x() - x, q.y() - y);
        if (length < 5) continue;
        var m = d.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotation((float) Math.atan2(q.y() - y, q.x() - x)));
        Edges.shape(
            d,
            4,
            -stroke / 2,
            length - 4,
            stroke,
            .6f,
            0xeaffcf77,
            (float) (1 / mc().getWindow().getScaleFactor()));
        m.pop();
      }
    }
  }

  static int lastScan = -1;
}
