package yuru.mix;

import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Keyboard.class)
public interface KeyAccess {
  @Invoker(value = "method_1466", remap = false)
  void yuruKey(long win, int key, int scan, int action, int mods);

  @Invoker(value = "method_1457", remap = false)
  void yuruChar(long win, int ch, int mods);
}
