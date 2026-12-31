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
      for (String hook : new String[]{"yuruFinishBlock","yuruCandidates", "yuruWait", "yuruRelease"}) {
        if (methods.stream().noneMatch(n -> n.contains(hook))) throw new AssertionError(hook + methods);
      }
      Class<?> manager=Class.forName("net.minecraft.class_636",false,getClass().getClassLoader());
      if(Arrays.stream(manager.getDeclaredMethods()).noneMatch(m->m.getName().contains("yuruCheckDig")))
        throw new AssertionError("DigGuard");
      Class<?> chat = Class.forName("net.minecraft.class_4717",false,getClass().getClassLoader());
      if(Arrays.stream(chat.getDeclaredMethods()).noneMatch(m->m.getName().contains("yuruLocalRefresh")))
        throw new AssertionError("LocalSuggestions");
      for(String name : new String[]{"Patrol","Dance","Trust"})
        Class.forName("yuru."+name,false,getClass().getClassLoader()).getDeclaredMethods();
      Class<?> job = Class.forName("yuru.Excavation",false,getClass().getClassLoader());
      if (job.getDeclaredMethods().length==0) throw new AssertionError("Excavation");
      System.out.println("Verified transformed MineProcess on Java " + Runtime.version());
      System.exit(0);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }
}
