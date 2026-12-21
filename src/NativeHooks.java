package yuru.mix;

import baritone.api.IBaritone;
import com.mojang.authlib.GameProfile;
import java.util.List;
import net.minecraft.client.*;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.session.*;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.*;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import yuru.Accounts;

@Mixin(NetworkThreadUtils.class)
abstract class OwnerDispatch {
  @Inject(method = "method_11072", at = @At("HEAD"), cancellable = true)
  private static void route(PacketListener listener, Packet<?> packet, CallbackInfo ci) {
    if (Accounts.route(listener, packet)) ci.cancel();
  }
}

@Mixin(ClientConnection.class)
abstract class OwnerClose {
  @Inject(method = "method_10768", at = @At("HEAD"), cancellable = true)
  private void disconnected(CallbackInfo ci) {
    if (Accounts.handlesClose((ClientConnection) (Object) this)) ci.cancel();
  }
}

@Mixin(MinecraftClient.class)
abstract class OwnerClient {
  @Inject(method = "method_1481", at = @At("HEAD"), cancellable = true)
  private void load(ClientWorld world, CallbackInfo ci) {
    if (Accounts.background()) {
      Accounts.backgroundWorld(world);
      ci.cancel();
    }
  }

  @Inject(method = "method_52703", at = @At("HEAD"), cancellable = true)
  private void reconfigure(Screen screen, CallbackInfo ci) {
    if (Accounts.background()) {
      Accounts.reconfigure();
      ci.cancel();
    }
  }

  @Inject(method = "method_1507", at = @At("HEAD"), cancellable = true)
  private void screen(Screen screen, CallbackInfo ci) {
    if (Accounts.background()) ci.cancel();
  }

  @Inject(method = "method_1548", at = @At("HEAD"), cancellable = true)
  private void session(CallbackInfoReturnable<Session> ci) {
    Session s = Accounts.identity();
    if (s != null) ci.setReturnValue(s);
  }

  @Inject(method = "method_53462", at = @At("HEAD"), cancellable = true)
  private void profile(CallbackInfoReturnable<GameProfile> ci) {
    Session s = Accounts.identity();
    if (s != null) ci.setReturnValue(new GameProfile(s.getUuidOrNull(), s.getUsername()));
  }

  @Inject(method = "method_43590", at = @At("HEAD"), cancellable = true)
  private void keys(CallbackInfoReturnable<ProfileKeys> ci) {
    var keys = Accounts.profileKeys();
    if (keys != null) ci.setReturnValue(keys);
  }

  @Inject(method = "method_18096", at = @At("HEAD"), cancellable = true)
  private void leave(Screen screen, CallbackInfo ci) {
    if (Accounts.background()) {
      ci.cancel();
      return;
    }
    Accounts.shutdown();
  }

  @Inject(method = "method_1490", at = @At("HEAD"))
  private void shutdown(CallbackInfo ci) {
    Accounts.shutdown();
  }
}

@Mixin(KeyboardInput.class)
abstract class IdleKeys {
  @Inject(method = "method_3129", at = @At("HEAD"), cancellable = true)
  private void idle(boolean slow, float factor, CallbackInfo ci) {
    if (Accounts.background()) {
      KeyboardInput i = (KeyboardInput) (Object) this;
      i.movementForward = i.movementSideways = 0;
      i.pressingForward =
          i.pressingBack = i.pressingLeft = i.pressingRight = i.jumping = i.sneaking = false;
      ci.cancel();
    }
  }
}

@Mixin(WorldRenderer.class)
abstract class IdleRenderer {
  @Inject(
      method = {
        "method_18145",
        "method_18146",
        "method_3292",
        "method_8569",
        "method_8570",
        "method_8571",
        "method_3295",
        "method_16037"
      },
      at = @At("HEAD"),
      cancellable = true)
  private void quiet(CallbackInfo ci) {
    if (Accounts.background()) ci.cancel();
  }
}

@Mixin(SoundManager.class)
abstract class IdleSounds {
  @Inject(
      method = {"method_4872", "method_4873"},
      at = @At("HEAD"),
      cancellable = true)
  private void quiet(CallbackInfo ci) {
    if (Accounts.background()) ci.cancel();
  }
}

@Mixin(value = baritone.BaritoneProvider.class, remap = false)
abstract class AgentProvider {
  @Inject(method = "getPrimaryBaritone", at = @At("HEAD"), cancellable = true, remap = false)
  private void selected(CallbackInfoReturnable<IBaritone> ci) {
    IBaritone agent = Accounts.agent();
    if (agent != null) ci.setReturnValue(agent);
  }

  @Inject(method = "getAllBaritones", at = @At("HEAD"), cancellable = true, remap = false)
  private void scoped(CallbackInfoReturnable<List<IBaritone>> ci) {
    IBaritone agent = Accounts.agent();
    if (agent != null) ci.setReturnValue(List.of(agent));
  }
}

@org.spongepowered.asm.mixin.Pseudo
@Mixin(targets = "baritone.fy", remap = false)
abstract class AgentWorld {
  @Inject(method = "player", at = @At("HEAD"), cancellable = true, remap = false)
  private void getPlayer(
      CallbackInfoReturnable<net.minecraft.client.network.ClientPlayerEntity> ci) {
    var p = Accounts.boundPlayer(this);
    if (p != null) ci.setReturnValue(p);
  }

  @Inject(method = "world", at = @At("HEAD"), cancellable = true, remap = false)
  private void getWorld(CallbackInfoReturnable<net.minecraft.world.World> ci) {
    var w = Accounts.boundWorld(this);
    if (w != null) ci.setReturnValue(w);
  }
}
