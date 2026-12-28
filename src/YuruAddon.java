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

  /** One frame, running in the selected background player's Minecraft context. */
  interface Control {
    Player self();
    String activeName();
    int tick();
    void move(float forward, float left, boolean jump, boolean sneak, boolean sprint);
    void look(float yaw, float pitch);
    void lookAt(double x, double y, double z);
    int aimedEntity();
    float cooldown();
    boolean attack(int entityId);
    boolean use(boolean offHand);
    void releaseUse();
    void hotbar(int index);
    void stop();
    <T> T minecraft(Class<T> type);
  }

  interface Alt extends Client {
    boolean control(Consumer<Control> controller);
    boolean stopControl();
    String controller();
    <T> void withMinecraft(Class<T> type, Consumer<T> callback);
    Player target();
    boolean chat(String message);
    void select();
    String baritone(String command);
  }
}
