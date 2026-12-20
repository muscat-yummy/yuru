package yuru.mix;

@org.spongepowered.asm.mixin.Mixin(net.minecraft.client.MinecraftClient.class)
public interface UseAccess {
  @org.spongepowered.asm.mixin.gen.Accessor("field_1752")
  void yuruDelay(int ticks);
}
