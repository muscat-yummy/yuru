package yuru;

import java.util.*;

final class Options {
  record Setting(String key, String title, double min, double max, double def) {}

  static Map<String, List<Setting>> all = new HashMap<>();

  static void add(String module, String key, String label, double min, double max, double def) {
    all.computeIfAbsent(module, n -> new ArrayList<>()).add(new Setting(key, label, min, max, def));
  }

  static void flag(String module, String key, String label) {
    add(module, key, label, 0, 0, 0);
  }

  static {
    add("TriggerBot", "triggerRange", "攻撃範囲", 1, 4, 3);
    add("AutoEat", "injured", "体力が半分以下のときの空腹度", 1, 19, 18);
    add("AutoArmor", "armorDelay", "装備の間隔（tick）", 1, 20, 5);
    flag("AutoArmor", "stillArmor", "静止中だけ交換");
    flag("Storage ESP", "hideBarrel", "樽を除外");
    flag("Storage ESP", "hideEnder", "エンダーチェストを除外");
    flag("Storage ESP", "hideTrapped", "トラップチェストを除外");
    add("AutoFish", "fishRange", "浮きまでの最大距離", 3, 40, 32);
    flag("NoFall", "protectGlide", "滑空中にも適用");

    add("KillAura", "auraView", "視野角", 10, 360, 360);
    flag("KillAura", "lowFirst", "体力の少ない敵を優先");
    flag("KillAura", "weaponOnly", "剣・斧を持つときだけ");
    flag("KillAura", "skipHurt", "ダメージ直後の敵を除外");
    flag("SilentAim", "aimWeapon", "剣・斧を持つときだけ");
    add("SilentAim", "aimReach", "射程", 1, 4, 3);
    flag("Criticals", "groundOnly", "自動攻撃は着地まで待つ");
    for (String n : List.of("Fly", "Creative Fly")) {
      if (n.equals("Fly")) add(n, "vertical", "上下速度  /  0 で水平速度と同じ", 0, 1.5, 0);
      add(n, "guardTime", "Anti Kick の間隔（tick）", 10, 65, 30);
      if (n.equals("Fly")) flag(n, "slowSneak", "下降中は水平移動を減速");
    }
    flag("Speed", "speedForward", "前進中だけ加速");
    flag("Speed", "speedSneak", "スニーク中は通常速度");
    flag("Bhop", "hopSprint", "ダッシュ中だけ跳ぶ");
    flag("Bhop", "hopForward", "前進中だけ跳ぶ");
    flag("ESP", "boxHP", "体力に応じて枠の色を変える");
    flag("ESP", "boxSight", "見えている相手だけ");
    add("Chams", "opacity", "不透明度", .05, 1, .34);
    flag("Chams", "hiddenOnly", "壁の向こうの相手だけ");
    for (String id :
        List.of(
            "diamond",
            "gold",
            "iron",
            "coal",
            "copper",
            "redstone",
            "lapis",
            "emerald",
            "nether_quartz",
            "ancient_debris"))
      flag(
          "XRay",
          "hide." + id,
          switch (id) {
                case "diamond" -> "ダイヤ";
                case "gold" -> "金";
                case "iron" -> "鉄";
                case "coal" -> "石炭";
                case "copper" -> "銅";
                case "redstone" -> "レッドストーン";
                case "lapis" -> "ラピスラズリ";
                case "emerald" -> "エメラルド";
                case "nether_quartz" -> "ネザークォーツ";
                default -> "古代の残骸";
              }
              + "を隠す");
    add("Fullbright", "brightness", "明るさの下限", .1, 1, 1);
    flag("AutoTool", "toolSafe", "耐久値の低い道具を除外");
    flag("AutoTool", "toolReturn", "採掘後に持ち替えを戻す");
    flag("Radar", "tellExit", "範囲から離れた時も通知");
    flag("Radar", "radarXYZ", "座標を表示");
    flag("Projectile ESP", "impactOnly", "着弾点だけ表示");
    flag("Projectile ESP", "showTime", "着弾までの秒数を表示");
    flag("Prediction", "flatPredict", "水平方向だけ予測");
    flag("Money ESP", "hideZero", "残高ゼロを隠す");
    flag("Motion Blur", "blurMove", "移動・視点操作中だけ残像を表示");
    flag("Zoom", "zoomUse", "アイテム使用中だけ拡大");
    flag("Sprint", "sprintSafe", "食事・盾の使用中は解除");
    flag("Travel HUD", "xyzOnly", "座標だけ表示");
    flag("Durability", "durabilityChat", "残り回数も通知");
    flag("Freecam", "cameraFast", "ダッシュキーで移動速度を倍に");
    flag("Surround", "obsidian", "黒曜石だけ使用");
    add("Nuker", "nukerRate", "採掘上限（ブロック / 秒）", 1, 200, 20);
    flag("Nuker", "sameBlock", "照準と同じ種類だけ採掘");
    flag("Nuker", "flatMine", "足元と同じ高さだけ採掘");
    flag("AutoReconnect", "cancelSneak", "Shift を押して再接続を中止");
    flag("Nametags", "hideDistance", "距離を隠す");
    flag("Spawner ESP", "spawnDistance", "距離を表示");
    flag("AutoArmor", "upgrade", "防御力が高い防具へ交換");
    flag("AutoArmor", "enchanted", "防護エンチャントを評価");
    flag("AutoReplenish", "refillAll", "ホットバー全体を補充");
    flag("Chest Stealer", "stackOnly", "持っている種類だけ回収");
    flag("Chest Stealer", "closeEmpty", "空になったら閉じる");
    flag("SafeWalk", "blocksOnly", "ブロックを持つときだけ");
    flag("NoFall", "fallWarn", "落下時に保護の作動を通知");
    add("Jesus", "waterRise", "浮上速度", .05, .35, .12);
    flag("Elytra Fly", "elytraForward", "前進キーを押したときだけ");
    flag("BoatFly", "boatHover", "上下キーを離すと高度を維持");
    add("Scaffold", "bridgeRate", "設置間隔（tick）", 1, 10, 2);
    flag("AutoMine", "mineSneak", "スニーク中は停止");
    add("AutoFarm", "farmRange", "収穫範囲", 1, 4, 3);
    flag("AutoFarm", "noPlant", "収穫のみ");
    add("Fast Use", "useDelay", "使用間隔（tick）", 0, 4, 0);
    flag("Fast Use", "placeOnly", "ブロックを置くときだけ");
    flag("AutoLog", "ignoreAbsorb", "追加体力を除いて判定");
    add("AutoShield", "defendRange", "盾を構える距離", 1, 10, 4);
    add("AutoFish", "fishDelay", "投げ直すまで（tick）", 4, 60, 14);
    add("Tool Saver", "toolLimit", "残す耐久値", 1, 100, 2);
    flag("AutoJump", "jumpSprint", "ダッシュ中だけ跳ぶ");
    flag("TriggerBot", "triggerWeapon", "剣・斧を持つときだけ");
    flag("AutoClick", "clickCharged", "攻撃ゲージが満タンの時だけ");
    flag("AutoTotem", "totemCount", "所持数を表示");
    flag("Step", "stepSneak", "スニーク中は通常の高さ");
    flag("AutoWalk", "stopWall", "壁にぶつかったら停止");
    flag("AutoSwim", "swimAir", "空気が半分以下の時だけ浮上");
    flag("NoBob", "bobSprint", "ダッシュ中だけ抑える");
    flag("NoFire", "fireWarn", "炎上中の表示を HUD に残す");
    flag("NoHurtCam", "hurtLow", "体力が半分以下なら傾きを残す");
    add("Item ESP", "minStack", "最低個数", 1, 64, 1);
    flag("Item ESP", "itemDistance", "距離を表示");
    flag("Storage ESP", "storageType", "種類と距離を表示");
    flag("Storage ESP", "shulkerOnly", "シュルカーのみ");
    flag("Tracers", "bottom", "画面下端から線を引く");
    add("Tracers", "lineWidth", "線の太さ", .5, 4, 1.3);
    flag("Health Tags", "percent", "パーセント表示");
    flag("AutoEat", "saveFood", "満腹度を無駄にしない");
    flag("AutoRespawn", "deathXYZ", "死亡座標をチャットに記録");
    for (String n :
        List.of(
            "Compass HUD",
            "Speed HUD",
            "Biome HUD",
            "Light HUD",
            "Nether Coords",
            "Death Point",
            "Waypoint",
            "FPS Ping",
            "Armor HUD",
            "Potion HUD",
            "Target HUD",
            "Clock",
            "Chunk HUD")) flag(n, "side." + n, "左右の表示位置を入れ替える");
    flag("Light HUD", "sky", "空の明るさも表示");
    flag("Speed HUD", "km", "時速で表示");
    flag("Clock", "realTime", "現実の時刻を追加");
    flag("Armor HUD", "armorPercent", "残り耐久値をパーセントで表示");
    flag("Potion HUD", "timerWarn", "残り 10 秒で色を変える");
    flag("Chunk HUD", "border", "境界までの距離を表示");
    flag("Target HUD", "healthMax", "最大体力も表示");
    flag("FPS Ping", "lagWarn", "遅延が大きいとき色を変える");
  }
}
