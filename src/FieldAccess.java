package yuru.mix;

import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextFieldWidget.class)
public interface FieldAccess {
  @Accessor(value = "field_2101", remap = false)
  int yuruSelectionEnd();
}
