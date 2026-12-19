package yuru.mix;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mouse.class)
public interface MouseAccess {
  @Invoker(value = "method_1601", remap = false)
  void yuruButton(long win, int key, int action, int mods);

  @Invoker(value = "method_1598", remap = false)
  void yuruWheel(long win, double x, double y);

  @Invoker(value = "method_1600", remap = false)
  void yuruPos(long win, double x, double y);
}
