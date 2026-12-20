package yuru.mix;

@org.spongepowered.asm.mixin.Mixin(net.minecraft.client.render.Camera.class)
public interface CameraAccess {
  @org.spongepowered.asm.mixin.gen.Invoker("method_19327")
  void yuruPosition(double x, double y, double z);
}
