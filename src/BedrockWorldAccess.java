package yuru.mix;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayNetworkHandler.class)
public interface BedrockWorldAccess {
  @Accessor(value="field_3699",remap=false)
  void yuruSetBedrockWorld(ClientWorld world);
}
