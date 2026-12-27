import java.util.*;
import java.util.function.Consumer;
import yuru.api.YuruAddon;
import yuru.api.YuruAddon.*;

class AddonCheck implements Registry, Alt {
  final List<Consumer<Alt>> actions = new ArrayList<>();
  final List<String> notices = new ArrayList<>();
  Consumer<Client> module;
  String command;
  float hp = 6;

  public void altAction(String label, String desc, Consumer<Alt> run) { actions.add(run); }
  public void module(String name, String desc, boolean advanced, Consumer<Client> run) { module = run; }
  public Player player() { return new Player("host", "world", -1.2, 70, 8, 20, 20); }
  public Player target() { return new Player("sub", "world", 1, 65, 2, hp, 18); }
  public List<Player> alts() { return List.of(target()); }
  public int tick() { return 10; }
  public void notice(String message) { notices.add(message); }
  public boolean chat(String message) { throw new AssertionError(); }
  public void select() { throw new AssertionError(); }
  public String baritone(String cmd) { return command = cmd; }

  public static void main(String[] args) throws Exception {
    var test = new AddonCheck();
    ((YuruAddon) Class.forName(args[0]).getConstructor().newInstance()).register(test);
    if (test.actions.size() != 3) throw new AssertionError();
    test.actions.get(0).accept(test);
    if (!test.notices.get(0).contains("1 65 2")) throw new AssertionError();
    test.actions.get(1).accept(test);
    if (!"goto -2 70 8".equals(test.command)) throw new AssertionError();
    test.actions.get(2).accept(test);
    if (!"stop".equals(test.command)) throw new AssertionError();
    test.notices.clear();
    for (int n : new int[]{6, 5, 10, 5}) {
      test.hp = n;
      test.module.accept(test);
    }
    if (test.notices.size() != 2) throw new AssertionError();
  }
}
