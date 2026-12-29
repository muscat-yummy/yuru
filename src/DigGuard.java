package yuru.mix;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
abstract class DigGuard {
  @Inject(method={"method_2910","method_2902"},at=@At("HEAD"),cancellable=true,remap=false)
  private void yuruCheckDig(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> ci) {
    if (!yuru.DigTargets.allow(this,pos)) ci.setReturnValue(false);
  }
}
