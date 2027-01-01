package yuru;

import static yuru.Y.*;
import java.util.function.Consumer;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import yuru.api.YuruAddon.*;

final class Controls {
  final Accounts.Slot slot;
  final ClientPlayerEntity actor;
  final String source;
  final Consumer<Control> callback;
  boolean using, sprinting;

  Controls(Accounts.Slot s, String id, Consumer<Control> fn) {
    slot = s;
    actor = s.player;
    source = id;
    callback = fn;
  }

  static boolean start(Accounts.Slot slot, String id, Consumer<Control> fn) {
    if (fn!=null && Combat.live.containsKey(slot)) clear(slot,"アドオンへ切り替え");
    if (!Addons.ready(slot) || slot == Accounts.active || slot.control != null
        || !slot.player.isAlive() || fn == null) return false;
    Accounts.scope(slot, () -> Jobs.execute("stop"));
    slot.control = new Controls(slot, id, fn);
    return true;
  }

  static void clear(Accounts.Slot s) { clear(s,"別の操作へ切り替え"); }

  static void clear(Accounts.Slot s,String reason) {
    Controls c = s.control;
    if (c == null) return;
    s.control = null;
    Combat.ended(s,reason);
    if (c.sprinting || c.source.equals("Combat")) c.actor.setSprinting(false);
    if (c.using && c.actor.isUsingItem() && s.ready() && s.player == c.actor)
      Accounts.scope(s, () -> { s.manager.stopUsingItem(c.actor); return null; });
  }

  static void tick(Accounts.Slot s) {
    Controls c = s.control;
    if (c == null) { mc().world.tickEntities(); return; }
    if (!Addons.ready(s) || s == Accounts.active || s.player != c.actor || !s.player.isAlive()) {
      clear(s,!c.actor.isAlive()?"サブ死亡":s.player!=c.actor?"ディメンション変更":"サブ切断");
      mc().world.tickEntities();
      return;
    }
    var frame = c.new Frame();
    try {
      c.callback.accept(frame);
    } catch (RuntimeException | LinkageError | AssertionError e) {
      Addons.log.log(System.Logger.Level.ERROR, c.source + " / " + s.user, e);
      clear(s,"内部エラー");
    } finally {
      frame.open = false;
    }
    if (s.control != c) { mc().world.tickEntities(); return; }
    Input original = c.actor.input;
    c.actor.input = frame.input;
    try {
      c.actor.setSprinting(frame.sprint);
      c.sprinting = frame.sprint;
      mc().world.tickEntities();
    } finally {
      try {if(s.bedrock!=null)s.bedrock.frame();} finally {c.actor.input = original;}
    }
  }

  static final class Movement extends Input {
    float forward, left;
    @Override public void tick(boolean slow, float factor) {
      pressingForward = forward > 0;
      pressingBack = forward < 0;
      pressingLeft = left > 0;
      pressingRight = left < 0;
      movementForward = forward * (slow ? factor : 1);
      movementSideways = left * (slow ? factor : 1);
    }
  }

  final class Frame implements Control {
    final Movement input = new Movement();
    boolean open = true, sprint;
    void check() {
      if (!open || !mc().isOnThread() || Accounts.current != slot || slot.control != Controls.this)
        throw new IllegalStateException("Expired control frame");
    }
    public Player self() { check(); return Addons.snapshot(actor); }
    public String activeName() { check(); return Accounts.active.user; }
    public int tick() { check(); return ticks; }
    public <T> T minecraft(Class<T> type) { check(); return type.cast(mc()); }
    public void stop() { check(); clear(slot); }
    public void move(float forward, float left, boolean jump, boolean sneak, boolean run) {
      check();
      if (!Float.isFinite(forward) || !Float.isFinite(left)) throw new IllegalArgumentException();
      input.forward = MathHelper.clamp(forward,-1,1);
      input.left = MathHelper.clamp(left,-1,1);
      input.jumping = jump;
      input.sneaking = sneak;
      sprint = run && !sneak && forward > 0;
    }
    public void look(float yaw, float pitch) {
      check();
      if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) throw new IllegalArgumentException();
      actor.setYaw(yaw);
      actor.setPitch(MathHelper.clamp(pitch,-90,90));
      mc().gameRenderer.updateTargetedEntity(1);
    }
    public void lookAt(double x, double y, double z) {
      check();
      var eye = actor.getEyePos();
      double dx = x-eye.x, dz = z-eye.z;
      look((float)Math.toDegrees(Math.atan2(-dx,dz)),
           (float)Math.toDegrees(Math.atan2(eye.y-y,Math.hypot(dx,dz))));
    }
    public int aimedEntity() {
      check();
      return mc().crosshairTarget instanceof EntityHitResult h ? h.getEntity().getId() : -1;
    }
    public float cooldown() { check(); return actor.getAttackCooldownProgress(.5f); }
    public boolean attack(int id) {
      check();
      if (id < 0 || aimedEntity() != id || actor.isSpectator() || actor.isUsingItem()) return false;
      var target = slot.world.getEntityById(id);
      if (target == null || target == actor || !target.isAlive()) return false;
      slot.manager.attackEntity(actor, target);
      actor.swingHand(Hand.MAIN_HAND);
      return true;
    }
    public boolean use(boolean offHand) {
      check();
      var hand = offHand ? Hand.OFF_HAND : Hand.MAIN_HAND;
      var result = slot.manager.interactItem(actor, hand);
      if (result.shouldSwingHand()) actor.swingHand(hand);
      using = actor.isUsingItem();
      return result.isAccepted();
    }
    public void releaseUse() {
      check();
      if (actor.isUsingItem()) slot.manager.stopUsingItem(actor);
      using = false;
    }
    public void hotbar(int index) {
      check();
      if (index < 0 || index > 8) throw new IllegalArgumentException("hotbar");
      actor.getInventory().selectedSlot = index;
    }
  }
}
