package yuru;

import static yuru.Extra.reg;
import static yuru.Y.*;

import net.minecraft.block.*;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.*;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.screen.*;
import net.minecraft.screen.slot.*;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;

public final class Basics {
  static int credit, lastMine = -2;
  static Vec3d camera, previous;
  static Object cameraWorld;

  public static void view(net.minecraft.client.render.Camera cam) {
    var c = mc();
    if (!on("Freecam")
        || c.player == null
        || cam.getFocusedEntity() != c.player
        || c.world != cameraWorld
        || camera == null) return;
    var v = previous.lerp(camera, c.getTickDelta());
    ((yuru.mix.CameraAccess) cam).yuruPosition(v.x, v.y, v.z);
  }

  public static void move(net.minecraft.client.input.Input i) {
    var c = mc();
    var p = c.player;
    if (p == null || p.input != i || !on("Freecam")) {
      if (p == null || p.input == i) camera = null;
      return;
    }
    if (cameraWorld != c.world || camera == null) {
      cameraWorld = c.world;
      camera = p.getEyePos();
    }
    previous = camera;
    if (playing()) {
      var direction =
          new Vec3d(
                  i.movementSideways, (i.jumping ? 1 : 0) - (i.sneaking ? 1 : 0), i.movementForward)
              .normalize()
              .rotateY(-p.getYaw() * MathHelper.RADIANS_PER_DEGREE);
      camera =
          camera.add(
              direction.multiply(
                  num("Freecam", .55)
                      * (flag("cameraFast") && c.options.sprintKey.isPressed() ? 2 : 1)));
    }
    i.movementForward = i.movementSideways = 0;
    i.jumping =
        i.sneaking = i.pressingForward = i.pressingBack = i.pressingLeft = i.pressingRight = false;
  }

  static int resumeAt;
  static net.minecraft.client.network.ServerInfo server;

  static void reconnect() {
    var c = mc();
    if (!on("AutoReconnect")) {
      server = null;
      resumeAt = 0;
      return;
    }
    if (c.player != null) {
      server = c.getCurrentServerEntry();
      resumeAt = 0;
      return;
    }
    if (!(c.currentScreen instanceof net.minecraft.client.gui.screen.DisconnectedScreen)) {
      resumeAt = 0;
      server = null;
      return;
    }
    if (server == null) return;
    if (flag("cancelSneak") && net.minecraft.client.gui.screen.Screen.hasShiftDown()) {
      server = null;
      resumeAt = 0;
      return;
    }
    if (resumeAt == 0) resumeAt = ticks + (int) (num("AutoReconnect", 10) * 20);
    if (ticks >= resumeAt) {
      var info = server;
      server = null;
      resumeAt = 0;
      net.minecraft.client.gui.screen.multiplayer.ConnectScreen.connect(
          new net.minecraft.client.gui.screen.TitleScreen(),
          c,
          net.minecraft.client.network.ServerAddress.parse(info.address),
          info,
          false);
    }
  }

  static void register() {
    reg("Criticals", 1, "近接攻撃でクリティカルを狙う", true);
    add("Freecam", 3, "移動キーで視点を移動", true, "速度", .1, 2, .55, false);
    reg("Surround", 1, "手持ちブロックで四方を囲う", true);
    add("Nuker", 4, "攻撃長押しで周囲を採掘", true, "半径", 1, 4, 2, false);
    add("AutoReconnect", 4, "切断画面から一度だけ再接続", false, "待ち時間（秒）", 3, 60, 10, false);

    add("Nametags", 3, "名前と距離を頭上に表示", true, "距離", 4, 128, 48, true);
    add("Spawner ESP", 3, "スポナーの位置を表示", true, "距離", 4, 64, 32, false);
    reg("AutoArmor", 4, "空いている防具枠に装備", true);
    add("AutoReplenish", 4, "同じアイテムで手元を補充", true, "残り個数", 1, 32, 8, false);
    add("Chest Stealer", 4, "開いたコンテナから順に回収", true, "間隔 tick", 1, 15, 3, false);
    reg("SafeWalk", 2, "足場の端で移動を止める", true);
    reg("NoFall", 2, "高い場所からの落下ダメージを防ぐ", true);
    reg("Jesus", 2, "水面を歩く。スニークで潜る", true);
    add("Elytra Fly", 2, "滑空中に視線方向へ飛ぶ", true, "速度", .2, 2, .85, false);
    add("BoatFly", 2, "ボートを上下に移動", true, "上下速度", .1, 1, .35, false);
    reg("Scaffold", 4, "手持ちのブロックで足場を延長", true);
    reg("AutoMine", 4, "照準のブロックを採掘", true);
    reg("AutoFarm", 4, "成熟した作物を収穫して植え直す", true);
    reg("Fast Use", 4, "右クリックの待ち時間を短縮", true);
    add("AutoLog", 4, "体力低下時に切断", true, "体力 HP", 1, 18, 5, false);
    reg("AutoShield", 1, "近くの敵に盾を構える", true);
    reg("AutoFish", 4, "浮きが沈むと回収して再投下", true);
    reg("Tool Saver", 4, "壊れそうな道具での採掘を止める", false);
    reg("AutoJump", 2, "壁に接触するとジャンプ", false);
    reg("Compass HUD", 3, "方角と角度を表示", false);
    reg("Speed HUD", 3, "水平速度を表示", false);
    reg("Biome HUD", 3, "現在のバイオームを表示", false);
    reg("Light HUD", 3, "足元のブロック光を表示", false);
    reg("Nether Coords", 3, "対応する異世界の座標を表示", false);
  }

  static ClientPlayerEntity owner;
  static boolean guard, breaking, shield;
  static int reel;
  static BlockPos farm;

  static double flyY(double y) {
    if (!flag("noKickGuard")
        && (!owner.getAbilities().allowFlying || owner == pilot)
        && !owner.hasVehicle()
        && !owner.isOnGround()
        && !owner.isTouchingWater()) {
      if (guard) {
        guard = false;
        return y == 0 ? .05 : y;
      }
      if (ticks % (int) num("guardTime", 30) == 0
          && y >= 0
          && owner.getWorld().isSpaceEmpty(owner, owner.getBoundingBox().offset(0, -.05, 0))) {
        if (flag("flyPacket")) {
          owner.networkHandler.sendPacket(
              new PlayerMoveC2SPacket.PositionAndOnGround(
                  owner.getX(), owner.getY() - .05, owner.getZ(), false));
          owner.networkHandler.sendPacket(
              new PlayerMoveC2SPacket.PositionAndOnGround(
                  owner.getX(), owner.getY(), owner.getZ(), false));
          return y;
        }
        guard = true;
        return -.05;
      }
    } else guard = false;
    return y;
  }

  static void hud() {
    var p = mc().player;
    var w = p.getWorld();
    var pos = p.getBlockPos();
    if (on("Compass HUD"))
      Extra.row(
          p.getHorizontalFacing() + "  " + Math.round(MathHelper.wrapDegrees(p.getYaw())) + "°",
          !flag("side.Compass HUD"),
          -1);
    if (on("Speed HUD"))
      Extra.row(
          String.format(
              java.util.Locale.ROOT,
              flag("km") ? "%.2f km/h" : "%.2f m/s",
              (flag("km") ? 72 : 20) * Math.hypot(p.getX() - p.prevX, p.getZ() - p.prevZ)),
          !flag("side.Speed HUD"),
          -1);
    if (on("Biome HUD"))
      w.getBiome(pos)
          .getKey()
          .ifPresent(k -> Extra.row(k.getValue().getPath(), !flag("side.Biome HUD"), 0xffa4ffbe));
    if (on("Light HUD"))
      Extra.row(
          "Light "
              + w.getLightLevel(net.minecraft.world.LightType.BLOCK, pos)
              + (flag("sky")
                  ? "  Sky " + w.getLightLevel(net.minecraft.world.LightType.SKY, pos)
                  : ""),
          !flag("side.Light HUD"),
          0xffffda88);
    if (on("Nether Coords") && w.getRegistryKey() != net.minecraft.world.World.END) {
      double k =
          w.getDimension().coordinateScale()
              / (w.getRegistryKey() == net.minecraft.world.World.NETHER ? 1 : 8);
      Extra.row(
          (k > 1 ? "Overworld " : "Nether ")
              + MathHelper.floor(p.getX() * k)
              + " / "
              + MathHelper.floor(p.getZ() * k),
          !flag("side.Nether Coords"),
          0xffffafa1);
    }
  }

  static void tick() {
    reconnect();
    var c = mc();
    var p = c.player;
    var im = c.interactionManager;
    if (owner != p) {
      lastMine = -2;
      owner = p;
      breaking = shield = guard = false;
      farm = null;
      reel = 0;
    }
    if (p == null || im == null || p.isSpectator() || !p.isAlive()) return;
    if (!flight()) guard = false;
    else if (p == pilot && hovering) {
      var v = p.getVelocity();
      double dy = flyY(v.y);
      if (dy != v.y) p.setVelocity(v.x, dy, v.z);
    }
    if (on("AutoLog")
        && p.getHealth() + (flag("ignoreAbsorb") ? 0 : p.getAbsorptionAmount()) <= num("AutoLog", 5)
        && !c.isInSingleplayer()) {
      server = null;
      put("on.AutoReconnect", false);
      p.networkHandler.getConnection().disconnect(net.minecraft.text.Text.literal("Yuru AutoLog"));
      return;
    }
    var handler = p.currentScreenHandler;
    if (c.currentScreen instanceof net.minecraft.client.gui.screen.ingame.GenericContainerScreen
        && handler instanceof GenericContainerScreenHandler chest
        && on("Chest Stealer")
        && ticks % Math.max(1, (int) num("Chest Stealer", 3)) == 0
        && handler.getCursorStack().isEmpty()) {
      boolean empty = true;
      for (int i = 0; i < chest.getRows() * 9; i++) {
        var stack = chest.getSlot(i).getStack();
        if (!stack.isEmpty()) empty = false;
        if (flag("stackOnly") && p.getInventory().getOccupiedSlotWithRoomForStack(stack) == -1)
          continue;
        if (!stack.isEmpty()
            && (p.getInventory().getEmptySlot() != -1
                || p.getInventory().getOccupiedSlotWithRoomForStack(stack) != -1)) {
          im.clickSlot(chest.syncId, i, 0, SlotActionType.QUICK_MOVE, p);
          break;
        }
      }
      if (empty && flag("closeEmpty")) p.closeHandledScreen();
    }
    boolean active = playing();
    boolean defend =
        active
            && on("AutoShield")
            && p.getOffHandStack().isOf(Items.SHIELD)
            && !c.options.attackKey.isPressed()
            && c.world
                    .getOtherEntities(
                        p,
                        p.getBoundingBox().expand(num("defendRange", 4)),
                        e ->
                            e instanceof net.minecraft.entity.mob.HostileEntity
                                && e.isAlive()
                                && p.canSee(e))
                    .size()
                > 0;
    if (shield && !defend && p.isBlocking() && !c.options.useKey.isPressed()) im.stopUsingItem(p);
    shield = defend;
    if (defend && !p.isUsingItem()) im.interactItem(p, Hand.OFF_HAND);
    var hand = p.getMainHandStack();
    boolean worn =
        on("Tool Saver")
            && hand.isDamageable()
            && hand.getMaxDamage() - hand.getDamage() <= num("toolLimit", 2);
    boolean mine =
        active
            && on("AutoMine")
            && (!flag("mineSneak") || !p.isSneaking())
            && !worn
            && !p.isUsingItem()
            && c.crosshairTarget instanceof BlockHitResult
            && c.crosshairTarget.getType() == HitResult.Type.BLOCK;
    if (breaking && !mine) im.cancelBlockBreaking();
    breaking = mine;
    if (!active || on("Freecam")) return;
    if (on("BoatFly")
        && p.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity boat
        && boat.getControllingPassenger() == p) {
      var v = boat.getVelocity();
      boat.setVelocity(
          v.x,
          p.input.jumping
              ? num("BoatFly", .35)
              : c.options.sprintKey.isPressed()
                  ? -num("BoatFly", .35)
                  : flag("boatHover") ? .04 : 0,
          v.z);
    }
    if (!flight() && !p.hasVehicle()) {
      if (on("Elytra Fly")
          && p.isFallFlying()
          && (!flag("elytraForward") || p.input.movementForward > 0))
        p.setVelocity(p.getRotationVec(1).multiply(num("Elytra Fly", .85)));
      if (on("AutoJump")
          && (!flag("jumpSprint") || p.isSprinting())
          && p.horizontalCollision
          && p.isOnGround()
          && p.input.movementForward > 0) p.jump();
      if (on("Jesus")
          && !p.isSneaking()
          && !p.isSubmergedInWater()
          && c.world
              .getFluidState(BlockPos.ofFloored(p.getX(), p.getY() - .12, p.getZ()))
              .isIn(net.minecraft.registry.tag.FluidTags.WATER)) {
        var v = p.getVelocity();
        p.setVelocity(
            v.x, p.input.jumping ? .35 : p.isTouchingWater() ? num("waterRise", .12) : .0, v.z);
      }
    }
    if (p.isUsingItem() || handler != p.playerScreenHandler || !handler.getCursorStack().isEmpty())
      return;
    if (on("Fast Use")
        && (!flag("placeOnly") || hand.getItem() instanceof BlockItem)
        && c.options.useKey.isPressed())
      ((yuru.mix.UseAccess) c).yuruDelay((int) num("useDelay", 0));
    if (ticks % 5 == 0 || ticks % (int) num("armorDelay", 5) == 0) {
      var inv = p.getInventory();
      if (on("AutoArmor")
          && ticks % (int) num("armorDelay", 5) == 0
          && (!flag("stillArmor") || p.getVelocity().horizontalLength() < .01))
        for (int slot = 0; slot < 4; slot++) {
          var equipped = inv.armor.get(slot);
          if (!equipped.isEmpty()
              && (!flag("upgrade")
                  || !(equipped.getItem() instanceof ArmorItem)
                  || EnchantmentHelper.hasBindingCurse(equipped)
                  || inv.getEmptySlot() < 0)) continue;
          int best = -1, score = armorScore(equipped);
          for (int j = 0; j < 36; j++) {
            var s = inv.getStack(j);
            if (s.getItem() instanceof ArmorItem a
                && a.getSlotType().getEntitySlotId() == slot
                && !EnchantmentHelper.hasBindingCurse(s)
                && armorScore(s) > score) {
              best = j;
              score = armorScore(s);
            }
          }
          if (best >= 0) {
            im.clickSlot(
                handler.syncId,
                !equipped.isEmpty() ? 8 - slot : best < 9 ? best + 36 : best,
                0,
                SlotActionType.QUICK_MOVE,
                p);
            return;
          }
        }
      if (on("AutoReplenish") && ticks % 5 == 0)
        for (int slot = 0; slot < 9; slot++) {
          if (!flag("refillAll") && slot != inv.selectedSlot) continue;
          var refill = inv.getStack(slot);
          if (refill.isStackable() && refill.getCount() <= num("AutoReplenish", 8)) {
            for (int i = 9; i < 36; i++) {
              var s = inv.getStack(i);
              if (s.getCount() > refill.getCount() && ItemStack.canCombine(refill, s)) {
                im.clickSlot(handler.syncId, i, slot, SlotActionType.SWAP, p);
                return;
              }
            }
          }
        }
    }
    if (on("AutoFish") && hand.isOf(Items.FISHING_ROD)) {
      if (reel > 0 && ticks >= reel) {
        if (p.fishHook == null) im.interactItem(p, Hand.MAIN_HAND);
        reel = 0;
      } else if (reel == 0
          && p.fishHook != null
          && p.distanceTo(p.fishHook) <= num("fishRange", 32)
          && p.fishHook.isTouchingWater()
          && p.fishHook.getVelocity().y < -.19
          && p.fishHook.age > 30) {
        im.interactItem(p, Hand.MAIN_HAND);
        reel = ticks + (int) num("fishDelay", 14);
      }
    } else reel = 0;
    if (on("AutoFarm") && ticks % 4 == 0 && !worn) {
      if (!flag("noPlant")
          && farm != null
          && hand.getItem() instanceof AliasedBlockItem
          && c.world.isAir(farm)
          && p.squaredDistanceTo(farm.toCenterPos()) < 16) {
        place(farm.down(), Direction.UP);
        farm = null;
        return;
      }
      for (var pos :
          BlockPos.iterateOutwards(
              p.getBlockPos(), (int) num("farmRange", 3), 1, (int) num("farmRange", 3))) {
        var state = c.world.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock crop
            && crop.isMature(state)
            && p.getEyePos().squaredDistanceTo(pos.toCenterPos()) < 16) {
          im.attackBlock(pos, Direction.UP);
          farm = pos.toImmutable();
          return;
        }
      }
    }
    if (on("Surround")
        && (!flag("obsidian") || hand.isOf(Items.OBSIDIAN))
        && hand.getItem() instanceof BlockItem
        && ticks % 3 == 0) {
      for (Direction side : Direction.Type.HORIZONTAL) {
        var base = p.getBlockPos().offset(side).down();
        if (c.world.getBlockState(base.up()).isReplaceable()
            && c.world.getBlockState(base).isSolidBlock(c.world, base)) {
          place(base, Direction.UP);
          return;
        }
      }
    }
    if (on("Nuker") && !worn && c.options.attackKey.isPressed()) {
      int rate = MathHelper.clamp((int) Math.round(num("nukerRate", 20)), 1, 200);
      credit = (lastMine == ticks - 1 ? credit : 0) + rate;
      lastMine = ticks;
      int budget = credit / 20;
      credit %= 20;
      int radius = (int) num("Nuker", 2);
      var target =
          c.crosshairTarget instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK
              ? c.world.getBlockState(h.getBlockPos()).getBlock()
              : null;
      for (var pos : BlockPos.iterateOutwards(p.getBlockPos(), radius, radius, radius)) {
        var state = c.world.getBlockState(pos);
        if (flag("flatMine") && pos.getY() != p.getBlockY()
            || flag("sameBlock") && (target == null || !state.isOf(target))
            || pos.getY() < p.getBlockY()
            || state.isAir()
            || state.getHardness(c.world, pos) < 0
            || state.getOutlineShape(c.world, pos).isEmpty()
            || p.getEyePos().squaredDistanceTo(pos.toCenterPos()) > 16) continue;
        if (!p.isCreative() && state.calcBlockBreakingDelta(p, c.world, pos) < 1) {
          im.updateBlockBreakingProgress(pos.toImmutable(), Direction.UP);
          return;
        }
        if (budget <= 0) return;
        var fixed = pos.toImmutable();
        if (!im.attackBlock(fixed, Direction.UP) || c.world.getBlockState(fixed).equals(state))
          return;
        if (--budget == 0
            || !p.isCreative()
                && (hand.isEmpty()
                    || on("Tool Saver")
                        && hand.isDamageable()
                        && hand.getMaxDamage() - hand.getDamage() <= num("toolLimit", 2))) return;
      }
    }
    if (on("Scaffold")
        && hand.getItem() instanceof BlockItem
        && ticks % (int) num("bridgeRate", 2) == 0) {
      var pos = p.getBlockPos().down();
      if (c.world.getBlockState(pos).isReplaceable())
        for (Direction side : Direction.values()) {
          var anchor = pos.offset(side);
          if (c.world.getBlockState(anchor).isSolidBlock(c.world, anchor)) {
            place(anchor, side.getOpposite());
            return;
          }
        }
    }
    if (mine
        && c.crosshairTarget instanceof BlockHitResult hit
        && im.updateBlockBreakingProgress(hit.getBlockPos(), hit.getSide()))
      p.swingHand(Hand.MAIN_HAND);
  }

  static int armorScore(ItemStack s) {
    return s.getItem() instanceof ArmorItem a
        ? a.getProtection() * 2
            + (flag("enchanted")
                ? EnchantmentHelper.getLevel(net.minecraft.enchantment.Enchantments.PROTECTION, s)
                : 0)
        : -1;
  }

  static void place(BlockPos pos, Direction side) {
    var hit =
        new BlockHitResult(
            pos.toCenterPos().add(Vec3d.of(side.getVector()).multiply(.5)), side, pos, false);
    if (mc().interactionManager.interactBlock(mc().player, Hand.MAIN_HAND, hit).isAccepted())
      mc().player.swingHand(Hand.MAIN_HAND);
  }
}
