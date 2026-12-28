package yuru;

import static yuru.Y.*;

import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.network.ClientPlayerEntity;
import yuru.api.YuruAddon;
import yuru.api.YuruAddon.*;

public final class Addons implements ClientModInitializer {
  record Action(String source, String label, String description, Consumer<YuruAddon.Alt> run) {}
  record Module(String source, String name, String description, boolean advanced,
                Consumer<Client> run) {}

  static final List<Action> actions = new ArrayList<>();
  static final List<Module> modules = new ArrayList<>();
  static final List<String> loaded = new ArrayList<>();

  static final System.Logger log = System.getLogger("Yuru/Addons");

  private static String check(String s, int limit) {
    if (s.isBlank() || s.length() > limit || !s.equals(s.strip())
        || s.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException(s);
    return s;
  }

  private static final class Registration implements Registry {
    final String id;
    final List<Action> buttons = new ArrayList<>();
    final List<Module> entries = new ArrayList<>();
    boolean closed;

    Registration(String id) { this.id = id; }

    public void altAction(String label, String description, Consumer<YuruAddon.Alt> callback) {
      if (closed || buttons.stream().anyMatch(a -> a.label.equals(label)))
        throw new IllegalArgumentException(label);
      buttons.add(new Action(id, check(label, 30), check(description, 80),
          Objects.requireNonNull(callback)));
    }

    public void module(String name, String description, boolean advanced, Consumer<Client> callback) {
      if (closed || !name.matches("[A-Za-z][A-Za-z0-9 _-]{0,23}") || !name.equals(name.strip())
          || mods.keySet().stream().anyMatch(name::equalsIgnoreCase)
          || entries.stream().anyMatch(m -> name.equalsIgnoreCase(m.name)))
        throw new IllegalArgumentException("Invalid or duplicate module " + name);
      entries.add(new Module(id, name, check(description, 38), advanced,
          Objects.requireNonNull(callback)));
    }
  }

  @Override
  public void onInitializeClient() {
    for (var container : FabricLoader.getInstance().getEntrypointContainers("yuru", YuruAddon.class)) {
      String id = container.getProvider().getMetadata().getId();
      var batch = new Registration(id);
      try {
        container.getEntrypoint().register(batch);
        for (var m : batch.entries)
          add(m.name, 4, m.description, m.advanced, "", 0, 0, 0, false);
        modules.addAll(batch.entries);
        actions.addAll(batch.buttons);
        loaded.add(id);
        log.log(System.Logger.Level.INFO, "Loaded " + id);
      } catch (RuntimeException | LinkageError | AssertionError e) {
        log.log(System.Logger.Level.ERROR, "Registration failed: " + id, e);
      } finally {
        batch.closed = true;
      }
    }
  }

  static Player snapshot(ClientPlayerEntity p) {
    return new Player(p.getGameProfile().getName(), p.getWorld().getRegistryKey().getValue().toString(),
        p.getX(), p.getY(), p.getZ(), p.getHealth(), p.getHungerManager().getFoodLevel());
  }

  static boolean ready(Accounts.Slot s) {
    return dark && s != null && s != Accounts.root && s.ready() && !s.canceled;
  }

  static class Context implements Client {
    public Player player() { return snapshot(mc().player); }
    public int tick() { return ticks; }
    public void notice(String text) { say(text); }
    public List<Player> alts() {
      return Accounts.slots.values().stream().filter(Addons::ready)
          .map(s -> snapshot(s.player)).toList();
    }
  }

  static final class Selected extends Context implements YuruAddon.Alt {
    private final Accounts.Slot slot;
    final String source;
    boolean open = true;
    Selected(Accounts.Slot slot, String source) { this.slot = slot; this.source = source; }

    public boolean control(Consumer<Control> driver) {
      validate();
      return Controls.start(slot, source, driver);
    }
    public boolean stopControl() {
      validate();
      if (!source.equals(controller())) return false;
      Controls.clear(slot);
      return true;
    }
    public String controller() {
      validate();
      return slot.control == null ? "" : slot.control.source;
    }
    public <T> void withMinecraft(Class<T> type, Consumer<T> work) {
      validate();
      Accounts.scope(slot, () -> { work.accept(type.cast(mc())); return null; });
    }

    private void validate() {
      if (!open || !mc().isOnThread() || !ready(slot) || Accounts.slots.get(slot.user) != slot)
        throw new IllegalStateException("Disconnected");
    }
    public Player target() { validate(); return snapshot(slot.player); }
    public boolean chat(String message) { validate(); return Accounts.chat(slot.user + " " + message); }
    public void select() { validate(); Accounts.pending = slot.user; }
    public String baritone(String command) {
      validate();
      if (!command.strip().equalsIgnoreCase("status")) Controls.clear(slot);
      return Accounts.scope(slot, () -> Jobs.execute(command));
    }
  }

  static String invoke(Action action, String name) {
    var slot = Accounts.slots.get(name);
    if (!ready(slot)) return "参加中のサブを選んでください";
    var selection = new Selected(slot, action.source);
    var before = slot.control;
    try {
      action.run.accept(selection);
      return name + "  /  " + action.label;
    } catch (RuntimeException | LinkageError | AssertionError e) {
      if (slot.control != before) Controls.clear(slot);
      log.log(System.Logger.Level.ERROR, action.source + " / " + action.label, e);
      return action.source + " でエラー";
    } finally {
      selection.open = false;
    }
  }

  static final Context context = new Context();
  static void tickModules() {
    for (var m : modules) {
      if (!on(m.name)) continue;
      try {
        m.run.accept(context);
      } catch (RuntimeException | LinkageError | AssertionError e) {
        put("on." + m.name, false);
        log.log(System.Logger.Level.ERROR, m.source + " / " + m.name, e);
        say(m.name + " でエラー。オフにしました");
      }
    }
  }
}
