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

  @Inject(method = "method_27022", at = @At("HEAD"), cancellable = true)
  private void outline(Entity e, CallbackInfoReturnable<Boolean> ci) {
    if (Y.on("Chams") && Y.target(e, "Chams")) ci.setReturnValue(true);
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
    if (key == 297 && action == 1 && Accounts.back()) {
      ci.cancel();
      return;
    }
    if (Bridge.key(key, scan, action, mods) || action == 1 && Y.key(key)) ci.cancel();
  }
}

@Mixin(ChatScreen.class)
abstract class Chat {
  @Inject(method = "method_44056", at = @At("HEAD"), cancellable = true)
  private void send(String msg, boolean history, CallbackInfoReturnable<Boolean> ci) {
    if (msg.stripLeading().startsWith("*")) {
      ci.setReturnValue(true);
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
  @Inject(method = "method_23284", at = @At("HEAD"), cancellable = true)
  private static void bright(CallbackInfoReturnable<Float> ci) {
    if (Y.on("Fullbright")) ci.setReturnValue(1f);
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
    if (Y.on("NoHurtCam")) ci.cancel();
  }

  @Inject(method = "method_3186", at = @At("HEAD"), cancellable = true)
  private void bob(CallbackInfo ci) {
    if (Y.on("NoBob")) ci.cancel();
  }

  @Inject(method = "method_3196", at = @At("RETURN"), cancellable = true)
  private void lens(
      Camera camera, float delta, boolean changing, CallbackInfoReturnable<Double> ci) {
    if (Y.on("Zoom")) ci.setReturnValue(ci.getReturnValue() / Y.num("Zoom", 3));
    if (changing) yuru.Overlay.fov = ci.getReturnValue();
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
