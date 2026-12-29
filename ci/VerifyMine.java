package check;

import java.util.Arrays;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

public final class VerifyMine implements PreLaunchEntrypoint {
  @Override
  public void onPreLaunch() {
    try {
      // Load through Knot after Mixin transformation, without starting a game or logging in.
      Class<?> mine = Class.forName("baritone.ej", false, getClass().getClassLoader());
      var methods = Arrays.stream(mine.getDeclaredMethods()).map(m -> m.getName()).toList();
      for (String hook : new String[]{"yuruCandidates", "yuruWait", "yuruRelease"}) {
        if (methods.stream().noneMatch(n -> n.contains(hook))) throw new AssertionError(hook + methods);
      }
      System.out.println("Verified transformed MineProcess on Java " + Runtime.version());
      System.exit(0);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }
}
