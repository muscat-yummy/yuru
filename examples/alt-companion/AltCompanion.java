package example;

import java.util.HashSet;
import java.util.Set;
import yuru.api.YuruAddon;

public final class AltCompanion implements YuruAddon {
  private final Set<String> warned = new HashSet<>();

  private static int block(double value) {
    return (int) Math.floor(value);
  }

  private static String position(Player p) {
    return block(p.x()) + " " + block(p.y()) + " " + block(p.z());
  }

  @Override
  public void register(Registry api) {
    api.altAction("現在地と体力", "座標・体力・満腹度を自分だけに表示", alt -> {
      Player p = alt.target();
      alt.notice(p.name() + "  " + p.dimension() + "  " + position(p)
          + "  HP " + p.health() + "  満腹度 " + p.food());
    });

    api.altAction("ここに呼ぶ", "操作中のキャラの現在地まで歩かせる", alt -> {
      Player p = alt.player();
      if (p.name().equalsIgnoreCase(alt.target().name())) {
        alt.notice("このキャラを操作中です");
      } else if (!p.dimension().equals(alt.target().dimension())) {
        alt.notice("別のディメンションにいます");
      } else {
        alt.notice(alt.baritone("goto " + position(p)));
      }
    });

    api.altAction("作業を停止", "このサブの Baritone を停止", alt ->
        alt.notice(alt.baritone("stop")));

    api.module("Alt Health", "サブの体力がハート3個以下になると通知", true, client -> {
      if (client.tick() % 10 != 0) return;
      var low = new HashSet<String>();
      for (Player p : client.alts()) {
        if (p.health() <= 6 && p.health() > 0) {
          low.add(p.name());
          if (warned.add(p.name())) client.notice(p.name() + "  HP " + p.health());
        }
      }
      warned.retainAll(low);
    });
  }
}
