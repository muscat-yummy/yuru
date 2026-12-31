package yuru.mix;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatInputSuggestor.class)
abstract class LocalSuggestions {
  @Shadow(remap=false) @Final private Screen field_21598;
  @Shadow(remap=false) @Final private TextFieldWidget field_21599;
  @Shadow(remap=false) @Final private List<?> field_21607;
  @Shadow(remap=false) private ParseResults<?> field_21610;
  @Shadow(remap=false) private CompletableFuture<Suggestions> field_21611;
  @Shadow(remap=false) private boolean field_21614;
  @Inject(method="method_23934",at=@At("HEAD"),cancellable=true,remap=false)
  private void yuruLocalRefresh(CallbackInfo ci) {
    String text=field_21599.getText();
    if(!(field_21598 instanceof ChatScreen) || !text.startsWith("*")) return;
    ci.cancel();
    if(field_21614) return;
    ChatInputSuggestor self=(ChatInputSuggestor)(Object)this;
    self.clearWindow();
    field_21599.setSuggestion(null);
    field_21607.clear();
    field_21610=null;
    int cursor=field_21599.getCursor();
    var results=cursor<1?Suggestions.empty():CompletableFuture.completedFuture(yuru.Commands.suggestions(text,cursor));
    field_21611=results;
    if(!results.join().isEmpty()) self.show(false);
  }
}
