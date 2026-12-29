package yuru.mix;

import baritone.api.pathing.goals.GoalComposite;
import baritone.api.process.PathingCommand;
import baritone.api.process.PathingCommandType;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yuru.Mining;

// Pinned baritone-api-fabric 1.10.2. The three List.stream calls in onTick
// are the failure blacklist, direct vertical shaft and final composite goals.
@Pseudo
@Mixin(targets="baritone.ej",remap=false)
abstract class MineHooks {
  @Inject(method="onTick",at=@At("HEAD"),cancellable=true,remap=false)
  private void yuruFinishBlock(boolean failed,boolean safe,CallbackInfoReturnable<PathingCommand> ci) {
    if(safe && yuru.DigTargets.hold(this))
      ci.setReturnValue(new PathingCommand(null,PathingCommandType.REQUEST_PAUSE));
  }

  @Redirect(method="onTick", at=@At(value="INVOKE",
      target="Ljava/util/List;stream()Ljava/util/stream/Stream;"), require=3, allow=3, remap=false)
  private Stream<BlockPos> yuruCandidates(List<BlockPos> candidates) {
    return Mining.candidates(this,candidates);
  }

  // Baritone reuses the boolean parameter slots for references before some returns.
  // Only capture the result to avoid emitting invalid ILOADs at those sites.
  @Inject(method="onTick",at=@At("RETURN"),cancellable=true,remap=false)
  private void yuruWait(CallbackInfoReturnable<PathingCommand> ci) {
    var command=ci.getReturnValue();
    if (command!=null && command.goal instanceof GoalComposite goals
        && goals.goals().length==0 && Mining.blocked(this)) {
      ci.setReturnValue(new PathingCommand(null,PathingCommandType.CANCEL_AND_SET_GOAL));
    }
  }

  @Inject(method="onLostControl",at=@At("HEAD"),remap=false)
  private void yuruRelease(CallbackInfo ci) { yuru.DigTargets.release(this); Mining.lost(this); }
}
