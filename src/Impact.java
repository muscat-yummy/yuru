package yuru;

import static yuru.Y.*;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.*;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.util.Hand;

/** Coordinates fall protection with both manual and automated melee attacks. */
public final class Impact {
  private Impact() {}

  private record Jump(
      ClientPlayerEntity player,
      LivingEntity victim,
      int started,
      int mode,
      boolean aura,
      int slot) {}

  private static int warned = -100;
  private static Jump pending;
  private static boolean releasing, fromAura;
  private static ClientPlayerEntity restore;

  public static int mode() {
    return Math.max(0, Math.min(2, (int) num("critMode", 0)));
  }

  private static boolean enabled(ClientPlayerEntity p) {
    return p != null
        && p.isAlive()
        && !p.isSpectator()
        && !p.hasVehicle()
        && (!p.isFallFlying() || flag("protectGlide"))
        && !p.getAbilities().flying
        && !p.isTouchingWater()
        && !p.isInLava()
        && !p.isClimbing()
        && !Accounts.background();
  }

  // Only replace outbound player movement. Never reset client physics or touch another connection.
  public static Packet<?> movement(Object connection, Packet<?> original) {
    if (!(original instanceof PlayerMoveC2SPacket move)
        || !move.changesPosition()
        || move.isOnGround()
        || !on("NoFall")) return original;
    var c = mc();
    if (!c.isOnThread()) return original;
    var p = c.player;
    if (!enabled(p)
        || connection != p.networkHandler
        || p.isOnGround()
        || p.getVelocity().y > 0
        || p.fallDistance < .85f) return original;
    if (flag("fallPulse") && p.fallDistance < 1.5f) return original;
    double x = move.getX(p.getX()), y = move.getY(p.getY()), z = move.getZ(p.getZ());
    if (flag("fallPulse") && p.fallDistance < 2.4f && p.age % 2 != 0) return original;
    if (flag("fallWarn") && ticks - warned > 20) {
      warned = ticks;
      say("NoFall 作動");
    }
    if (move.changesLook())
      return new PlayerMoveC2SPacket.Full(
          x, y, z, move.getYaw(p.getYaw()), move.getPitch(p.getPitch()), true);
    return new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, true);
  }

  private static boolean eligible(ClientPlayerEntity p) {
    return enabled(p)
        && !p.isFallFlying()
        && !p.hasStatusEffect(StatusEffects.BLINDNESS)
        && !on("Freecam")
        && (!flight() || p.isOnGround())
        && !p.isUsingItem()
        && !p.getAbilities().creativeMode;
  }

  public static boolean locked() {
    return pending != null;
  }

  public static boolean waitForPower(boolean aura) {
    return on("Criticals")
        && (aura || !flag("critAuraOnly"))
        && eligible(mc().player)
        && (flag("groundOnly") && !mc().player.isOnGround()
            || locked()
            || mc().player.getAttackCooldownProgress(0) < 1);
  }

  static void attack(Entity target, boolean aura) {
    fromAura = aura;
    try {
      var c = mc();
      c.interactionManager.attackEntity(c.player, target);
      if (!locked()) c.player.swingHand(Hand.MAIN_HAND);
    } finally {
      fromAura = false;
    }
  }

  private static void stopSprint(ClientPlayerEntity p) {
    if (p.isSprinting() || fromAura) {
      p.setSprinting(false);
      p.networkHandler.sendPacket(
          new ClientCommandC2SPacket(p, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
    }
  }

  private static void position(ClientPlayerEntity p, double offset, boolean ground) {
    p.networkHandler.sendPacket(
        new PlayerMoveC2SPacket.PositionAndOnGround(p.getX(), p.getY() + offset, p.getZ(), ground));
  }

  public static boolean before(PlayerEntity source, Entity target) {
    if (releasing
        || !on("Criticals")
        || source != mc().player
        || Accounts.background()
        || !(target instanceof LivingEntity victim)
        || !victim.isAlive()
        || victim.isSpectator()
        || flag("critAuraOnly") && !fromAura) return false;
    var p = mc().player;
    if (!eligible(p) || p.getAttackCooldownProgress(0) < 1) return false;
    if (pending != null) {
      if (pending.victim == victim) return true;
      pending = null;
    }
    if (!p.isOnGround()) {
      if (p.fallDistance > 0) stopSprint(p);
      return false;
    }
    int mode = mode();
    double height = mode == 0 ? .065 : mode == 1 ? 1.26 : .26;
    if (!p.getWorld().isSpaceEmpty(p, p.getBoundingBox().stretch(0, height, 0))) return false;
    stopSprint(p);
    if (mode == 0) {
      position(p, .065, false);
      position(p, .012, false);
      restore = p;
      return false;
    }
    pending = new Jump(p, victim, ticks, mode, fromAura, p.getInventory().selectedSlot);
    if (mode == 1) p.jump();
    else p.setVelocity(p.getVelocity().withAxis(net.minecraft.util.math.Direction.Axis.Y, .16));
    return true;
  }

  public static void after(PlayerEntity player) {
    if (restore == player) {
      restore = null;
      position((ClientPlayerEntity) player, 0, true);
    }
  }

  static void tick() {
    restore = null;
    var move = pending;
    if (move == null) return;
    var c = mc();
    var p = c.player;
    var v = move.victim;
    if (!on("Criticals")
        || p != move.player
        || !eligible(p)
        || !v.isAlive()
        || v.isRemoved()
        || v.getWorld() != c.world
        || !p.canSee(v)
        || p.getInventory().selectedSlot != move.slot
        || mode() != move.mode
        || ticks - move.started > 14
        || !playing()
        || move.aura && !on("KillAura")
        || !move.aura && flag("critAuraOnly")) {
      pending = null;
      return;
    }
    if (p.isOnGround() || p.fallDistance <= 0 || p.getVelocity().y >= 0) return;
    pending = null;
    double reach = move.aura ? Math.min(3, num("KillAura", 3)) : 3;
    if (v.getBoundingBox().squaredMagnitude(p.getEyePos()) > reach * reach
        || p.getAttackCooldownProgress(0) < 1) return;
    stopSprint(p);
    releasing = true;
    try {
      c.interactionManager.attackEntity(p, v);
      p.swingHand(Hand.MAIN_HAND);
    } finally {
      releasing = false;
    }
  }
}
