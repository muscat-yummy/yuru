package yuru.mix;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class CombatDamage {
  @Inject(method="method_49034",at=@At("TAIL"))
  private void combatDamage(EntityDamageS2CPacket packet, CallbackInfo ci) {
    yuru.Combat.damage(this,packet);
  }
}
