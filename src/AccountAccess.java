package yuru.mix;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface AccountAccess {
  @Mutable
  @Accessor(value = "field_1705", remap = false)
  void yuruHud(InGameHud hud);
}
