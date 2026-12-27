package yuru.api;

import java.util.List;
import java.util.function.Consumer;

/** Fabric entrypoint "yuru". All callbacks run on the client thread. */
public interface YuruAddon {
  void register(Registry api);

  interface Registry {
    void altAction(String label, String description, Consumer<Alt> callback);

    /** Registered under Modules / Other. Runs while enabled, once per world tick. */
    void module(String name, String description, boolean advanced, Consumer<Client> callback);
  }

  record Player(String name, String dimension, double x, double y, double z,
                float health, int food) {}

  interface Client {
    Player player();
    List<Player> alts();
    int tick();
    void notice(String text);
  }

  interface Alt extends Client {
    Player target();
    boolean chat(String message);
    void select();
    String baritone(String command);
  }
}
