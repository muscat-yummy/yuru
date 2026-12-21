package yuru.mix;

import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.hud.*;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.render.*;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import yuru.*;

@Mixin(MinecraftClient.class)
abstract class Loop {
  @Inject(method = "method_20539", at = @At("HEAD"), cancellable = true)
  private void preventFocusPause(boolean pause, CallbackInfo ci) {
    if (!Y.mc().isWindowFocused() && Y.backgroundWork()) ci.cancel();
  }

  @Inject(method = "method_15995", at = @At("TAIL"))
  private void releaseInput(boolean focused, CallbackInfo ci) {
    if (!focused && Y.backgroundWork()) net.minecraft.client.option.KeyBinding.unpressAll();
  }

  @Inject(method = "method_16009", at = @At("RETURN"), cancellable = true)
  private void cap(CallbackInfoReturnable<Integer> ci) {
    int limit = Bridge.cap();
    if (limit > 0) ci.setReturnValue(Math.min(limit, ci.getReturnValue()));
  }

  @Inject(method = "method_1523", at = @At("HEAD"))
  private void before(boolean tick, CallbackInfo ci) {
    Bridge.before();
  }

  @Inject(method = "method_1569", at = @At("HEAD"), cancellable = true)
  private void focus(CallbackInfoReturnable<Boolean> ci) {
    if (Bridge.live()) ci.setReturnValue(true);
  }

  @Inject(method = "method_1574", at = @At("TAIL"))
  private void yuruTick(CallbackInfo ci) {
    Y.tick();
  }
}

@Mixin(Keyboard.class)
abstract class Keys {
  @Inject(method = "method_1457", at = @At("HEAD"), cancellable = true)
  private void typed(long w, int ch, int mods, CallbackInfo ci) {
    if (Bridge.chars(ch, mods)) ci.cancel();
  }

  @Inject(method = "method_1466", at = @At("HEAD"), cancellable = true)
  private void key(long w, int key, int scan, int action, int mods, CallbackInfo ci) {
    if (action == 1 && Intro.skip()) {
      ci.cancel();
      return;
    }
    if (key == 297 && action == 1 && Accounts.cycle((mods & 1) != 0)) {
      ci.cancel();
      return;
    }
    if (Bridge.key(key, scan, action, mods) || action == 1 && Y.key(key)) ci.cancel();
  }
}

@Mixin(ChatScreen.class)
abstract class Chat {
  @Inject(method = "method_25394", at = @At("TAIL"))
  private void suggest(DrawContext g, int x, int y, float t, CallbackInfo ci) {
    Commands.suggest((ChatScreen) (Object) this, g, 0, false);
  }

  @Inject(method = "method_25404", at = @At("HEAD"), cancellable = true)
  private void complete(int key, int scan, int mods, CallbackInfoReturnable<Boolean> ci) {
    if (Commands.suggest((ChatScreen) (Object) this, null, key, (mods & 1) != 0))
      ci.setReturnValue(true);
  }

  @Inject(method = "method_44056", at = @At("HEAD"), cancellable = true)
  private void send(String msg, boolean history, CallbackInfoReturnable<Boolean> ci) {
    if (msg.stripLeading().startsWith("*")) {
      ci.setReturnValue(true);
      if (history) Y.mc().inGameHud.getChatHud().addToMessageHistory(msg);
      Y.run(msg.strip());
    }
  }
}

@Mixin(InGameHud.class)
abstract class Hud {
  @Inject(method = "method_1753", at = @At("HEAD"))
  private void blur(DrawContext d, float f, CallbackInfo ci) {
    yuru.Overlay.blur(d);
  }

  @Inject(method = "method_1753", at = @At("TAIL"))
  private void draw(DrawContext d, float f, CallbackInfo ci) {
    yuru.Overlay.draw(d, f);
    Accounts.fade(d);
  }
}

@Mixin(LightmapTextureManager.class)
abstract class Light {
  @Inject(method = "method_23284", at = @At("RETURN"), cancellable = true)
  private static void bright(CallbackInfoReturnable<Float> ci) {
    if (Y.on("Fullbright"))
      ci.setReturnValue(Math.max(ci.getReturnValue(), (float) Y.num("brightness", 1)));
  }
}

@Mixin(GameRenderer.class)
abstract class Lens {
  @Inject(method = "method_3192", at = @At("RETURN"))
  private void capture(float f, long time, boolean tick, CallbackInfo ci) {
    Bridge.capture();
  }

  @Inject(method = "method_3198", at = @At("HEAD"), cancellable = true)
  private void hurt(CallbackInfo ci) {
    if (Y.on("NoHurtCam")
        && (!Y.flag("hurtLow")
            || Y.mc().player != null
                && Y.mc().player.getHealth() > Y.mc().player.getMaxHealth() / 2)) ci.cancel();
  }

  @Inject(method = "method_3186", at = @At("HEAD"), cancellable = true)
  private void bob(CallbackInfo ci) {
    if (Y.on("NoBob")
        && (!Y.flag("bobSprint") || Y.mc().player != null && Y.mc().player.isSprinting()))
      ci.cancel();
  }

  @Inject(method = "method_3196", at = @At("RETURN"), cancellable = true)
  private void lens(
      Camera camera, float delta, boolean changing, CallbackInfoReturnable<Double> ci) {
    if (Y.on("Zoom")
        && (!Y.flag("zoomUse") || Y.mc().player != null && Y.mc().player.isUsingItem()))
      ci.setReturnValue(ci.getReturnValue() / Y.num("Zoom", 3));
  }
}

@Mixin(net.minecraft.client.network.ClientPlayNetworkHandler.class)
abstract class Auth {
  @Inject(method = "method_43596", at = @At("TAIL"))
  private void prompt(
      net.minecraft.network.packet.s2c.play.GameMessageS2CPacket packet, CallbackInfo ci) {
    if (MinecraftClient.getInstance().isOnThread()) Alt.prompt(packet.content().getString());
  }
}

@Mixin(Mouse.class)
abstract class Pointer {
  @Inject(method = "method_1600", at = @At("HEAD"), cancellable = true)
  private void pointer(long w, double x, double y, CallbackInfo ci) {
    if (Bridge.cursor(x, y)) ci.cancel();
  }

  @Inject(method = "method_1601", at = @At("HEAD"), cancellable = true)
  private void button(long w, int b, int a, int mods, CallbackInfo ci) {
    if (a == 1 && Intro.skip()) {
      ci.cancel();
      return;
    }
    if (Bridge.click(b, a, mods)) ci.cancel();
  }

  @Inject(method = "method_1598", at = @At("HEAD"), cancellable = true)
  private void wheel(long w, double x, double y, CallbackInfo ci) {
    if (Bridge.wheel(x, y)) ci.cancel();
  }
}

@Mixin(InGameOverlayRenderer.class)
abstract class Fire {
  @Inject(method = "method_23070", at = @At("HEAD"), cancellable = true)
  private static void fire(CallbackInfo ci) {
    if (Y.on("NoFire")) ci.cancel();
  }
}

@Mixin(TitleScreen.class)
abstract class Welcome {
  @Inject(method = "method_25394", at = @At("TAIL"))
  private void welcome(DrawContext context, int x, int y, float delta, CallbackInfo ci) {
    Intro.title(context);
  }
}

@Mixin(WorldRenderer.class)
abstract class Frame {
  @Inject(method = "method_22710", at = @At("HEAD"))
  private void yuruBegin(
      net.minecraft.client.util.math.MatrixStack stack,
      float dt,
      long time,
      boolean outline,
      Camera camera,
      GameRenderer renderer,
      LightmapTextureManager lights,
      org.joml.Matrix4f projection,
      CallbackInfo ci) {
    Scene.begin(stack, camera, projection);
  }

  @Inject(method = "method_22710", at = @At("RETURN"))
  private void yuruEnd(CallbackInfo ci) {
    Scene.finish();
  }
}

@Mixin(net.minecraft.client.render.entity.LivingEntityRenderer.class)
abstract class Silhouette {
  @Inject(method = "method_4055", at = @At("HEAD"), cancellable = true)
  private void yuruLabel(net.minecraft.entity.LivingEntity e, CallbackInfoReturnable<Boolean> ci) {
    var c = MinecraftClient.getInstance();
    if (Y.on("Nametags")
        && !c.options.hudHidden
        && Y.target(e, "Nametags")
        && c.player.distanceTo(e) < Y.num("Nametags", 48)
        && !(c.currentScreen instanceof yuru.Panel)) ci.setReturnValue(false);
  }

  @Inject(
      method = "method_4054",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/class_4587;method_22909()V", ordinal = 0))
  private void yuruTint(
      net.minecraft.entity.LivingEntity e,
      float yaw,
      float dt,
      net.minecraft.client.util.math.MatrixStack m,
      VertexConsumerProvider v,
      int light,
      CallbackInfo ci) {
    Scene.tint(
        e,
        m,
        ((net.minecraft.client.render.entity.LivingEntityRenderer<?, ?>) (Object) this).getModel());
  }
}

@Mixin(net.minecraft.entity.player.PlayerEntity.class)
abstract class Ledge {
  @Inject(method = "method_21825", at = @At("HEAD"), cancellable = true)
  private void yuruLedge(CallbackInfoReturnable<Boolean> ci) {
    if ((Object) this == MinecraftClient.getInstance().player
        && Y.on("SafeWalk")
        && (!Y.flag("blocksOnly")
            || Y.mc().player.getMainHandStack().getItem() instanceof net.minecraft.item.BlockItem))
      ci.setReturnValue(true);
  }
}

@Mixin(net.minecraft.client.network.ClientPlayerInteractionManager.class)
abstract class Mining {
  @Inject(
      method = {"method_2902", "method_2910"},
      at = @At("HEAD"),
      cancellable = true)
  private void yuruProtect(CallbackInfoReturnable<Boolean> ci) {
    var p = MinecraftClient.getInstance().player;
    if (p != null && Y.on("Tool Saver")) {
      var s = p.getMainHandStack();
      if (s.isDamageable() && s.getMaxDamage() - s.getDamage() <= Y.num("toolLimit", 2))
        ci.setReturnValue(false);
    }
  }
}

@Mixin(Camera.class)
abstract class FreeView {
  @Inject(method = "method_19321", at = @At("RETURN"))
  private void yuruView(CallbackInfo ci) {
    yuru.Basics.view((Camera) (Object) this);
  }
}

@Mixin(net.minecraft.client.input.KeyboardInput.class)
abstract class FreeInput {
  @Inject(method = "method_3129", at = @At("RETURN"))
  private void yuruMove(CallbackInfo ci) {
    yuru.Basics.move((net.minecraft.client.input.Input) (Object) this);
  }
}

@Mixin(net.minecraft.client.network.ClientCommonNetworkHandler.class)
abstract class FallMovement {
  @ModifyVariable(method = "method_52787", at = @At("HEAD"), argsOnly = true)
  private net.minecraft.network.packet.Packet<?> yuruGround(
      net.minecraft.network.packet.Packet<?> packet) {
    return Impact.movement(this, packet);
  }
}

@Mixin(net.minecraft.client.network.ClientPlayerInteractionManager.class)
abstract class Melee {
  @Inject(method = "method_2918", at = @At("HEAD"), cancellable = true)
  private void yuruBefore(net.minecraft.entity.player.PlayerEntity p, Entity e, CallbackInfo ci) {
    if (Impact.before(p, e)) ci.cancel();
  }

  @Inject(method = "method_2918", at = @At("RETURN"))
  private void yuruAfter(net.minecraft.entity.player.PlayerEntity p, Entity e, CallbackInfo ci) {
    Impact.after(p);
  }
}
