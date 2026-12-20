package trial.mixin;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(MinecraftClient.class)
public class Trial {
  @Inject(method="method_1574",at=@At("TAIL"))
  private void trial(CallbackInfo ci){trial.Driver.tick();}
}
