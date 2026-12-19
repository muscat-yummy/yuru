package yuru;

import static yuru.Y.*;

import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

class Panel extends Screen {
  final Screen parent;
  final long start = System.nanoTime();
  long end, frame = start;
  double theme = dark ? 1 : 0, alpha;
  final String[] pages = {"Modules", "Appearance", "Settings", "Keybinds", "Alt Tool", "About"};
  final String[] headings = {"モジュール", "外観", "設定", "キー割り当て", "Alt Tool", "情報"};
  final String[] categories = {"すべて", "戦闘", "移動", "描画", "その他"};
  int page, category, scroll, limit, listen, pending = -1;
  int W, H, mx, my, ink, muted, card, raised, bg, accent, edge;
  float scale;
  boolean fav;
  Mod selected = mods.get(dark ? "KillAura" : "Fullbright");
  TextFieldWidget field;
  DrawContext g;

  record Hit(int x, int y, int w, int h, Runnable action) {}

  List<Hit> hits = new ArrayList<>();
  DoubleConsumer drag;
  Map<String, Double> animations = new HashMap<>();

  Panel(Screen p) {
    super(Text.literal("Yuru Client"));
    parent = p;
  }

  protected void init() {
    scale = Math.min(width / 760f, height / 412f);
    W = Math.round(width / scale);
    H = Math.round(height / scale);
    Ui.init();
    input();
  }

  void input() {
    field = new TextFieldWidget(textRenderer, 0, 0, 260, 12, Text.empty());
    field.setDrawsBackground(false);
    field.setMaxLength(500);
    field.setChangedListener(s -> scroll = 0);
    field.setPlaceholder(
        Text.literal(
            switch (page) {
              case 3 -> "*toggle Fly,Speed または /home";
              case 4 -> "名前 または 名前 mine diamond_ore";
              default -> "モジュールを検索…";
            }));
  }

  public boolean shouldPause() {
    return false;
  }

  public void close() {
    if (end == 0) {
      end = System.nanoTime();
      field.setFocused(false);
      save();
    }
  }

  public void removed() {
    save();
  }

  int mix(int a, int b, double v) {
    int out = 0;
    for (int i = 0; i < 24; i += 8)
      out |= (int) Math.round(((a >> i) & 255) * (1 - v) + ((b >> i) & 255) * v) << i;
    return out;
  }

  int color(int a, int b) {
    return mix(a, b, theme);
  }

  int tint(int c) {
    return c | ((int) (255 * alpha) << 24);
  }

  void box(int x, int y, int w, int h, int c) {
    g.fill(x, y, x + w, y + h, tint(c));
  }

  void round(int x, int y, int w, int h, int r, int c) {
    if (r == 0) box(x, y, w, h, c);
    else Edges.shape(g, x, y, w, h, Math.min(r + .5f, Math.min(w, h) / 2f), tint(c), pixel);
  }

  float pixel;

  void text(String s, int x, int y, int c) {
    if (alpha > .02) Ui.draw(g, s, x, y, tint(c), 8.6f, false);
  }

  void title(String s, int x, int y, float size) {
    if (alpha > .02) Ui.draw(g, s, x, y, tint(ink), 9.9f * size, true);
  }

  boolean over(int x, int y, int w, int h) {
    return mx >= x && my >= y && mx < x + w && my < y + h;
  }

  void hit(int x, int y, int w, int h, Runnable a) {
    hits.add(new Hit(x, y, w, h, a));
  }

  void button(String s, int x, int y, int w, boolean active, Runnable a) {
    round(x, y, w, 24, 5, active ? raised : over(x, y, w, 24) ? mix(card, raised, .55) : card);
    text(s, x + (w - Ui.width(s, 8.6f, false)) / 2, y + 8, active ? ink : muted);
    hit(x, y, w, 24, a);
  }

  void toggle(String id, int x, int y, boolean state, Runnable a) {
    double v = animations.getOrDefault(id, state ? 1d : 0d);
    v += ((state ? 1 : 0) - v) * step;
    animations.put(id, v);
    round(x, y, 28, 15, 7, mix(color(0xbac4d1, 0x48515b), accent, v));
    round(x + 2 + (int) (13 * v), y + 2, 11, 11, 5, 0xffffff);
    hit(x - 3, y - 4, 34, 23, a);
  }

  void slider(String key, String name, int x, int y, int w, double min, double max, double def) {
    double v = num(key, def);
    int len = w - 52;
    text(name, x, y, ink);
    round(x, y + 18, len, 3, 1, edge);
    int a = (int) (len * Math.max(0, Math.min(1, (v - min) / (max - min))));
    round(x, y + 18, a, 3, 1, accent);
    round(x + a - 4, y + 15, 9, 9, 4, ink);
    round(x + len + 9, y + 10, 43, 18, 4, raised);
    text(String.format(Locale.ROOT, "%.2f", v), x + len + 15, y + 15, ink);
    hit(
        x - 4,
        y + 10,
        len + 8,
        18,
        () -> {
          drag =
              z -> {
                double t = Math.max(0, Math.min(1, (z - x) / len));
                put("v." + key, Math.round((min + t * (max - min)) * 100) / 100d);
              };
          drag.accept(mx);
        });
  }

  void drawField(int x, int y, int w) {
    round(x, y, w, 24, 5, field.isFocused() ? accent : edge);
    round(x + 1, y + 1, w - 2, 22, 4, card);
    field.setX(x + 10);
    field.setY(y + 8);
    field.setWidth(w - 20);
    field.setEditableColor(ink | 0xff000000);
    if (field.getText().isEmpty() && !field.isFocused()) {
      text(
          switch (page) {
            case 3 -> "*toggle Fly,Speed または /home";
            case 4 -> "名前 または 名前 mine diamond_ore";
            default -> "モジュールを検索…";
          },
          x + 10,
          y + 8,
          muted);
    } else if (alpha > .5) field.render(g, mx, my, 0);
    hit(
        x,
        y,
        w,
        24,
        () -> {
          field.setFocused(true);
          field.mouseClicked(mx, my, 0);
        });
  }

  void line(int x, int y, int a, int b, int c) {
    var m = g.getMatrices();
    m.push();
    m.translate(x + .5f, y + .5f, 0);
    m.multiply(
        net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation((float) Math.atan2(b - y, a - x)));
    Edges.shape(g, -.5f, -.5f, (float) Math.hypot(a - x, b - y) + 1, 1, .5f, tint(c), pixel);
    m.pop();
  }

  void stroke(float x, float y, float a, float b, float thickness) {
    var m = g.getMatrices();
    m.push();
    m.translate(x, y, 0);
    m.multiply(
        net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation((float) Math.atan2(b - y, a - x)));
    float r = thickness * .5f;
    Edges.shape(
        g, -r, -r, (float) Math.hypot(a - x, b - y) + thickness, thickness, r, tint(ink), pixel);
    m.pop();
  }

  void path(float... p) {
    for (int i = 2; i < p.length; i += 2) stroke(p[i - 2], p[i - 1], p[i], p[i + 1], 1.12f);
  }

  void arc(float x, float y, float r, double start, double end) {
    int count = Math.max(4, (int) Math.ceil(Math.abs(end - start) * r / 1.6));
    float a = x + r * (float) Math.cos(start), b = y + r * (float) Math.sin(start);
    for (int i = 1; i <= count; i++) {
      double angle = start + (end - start) * i / count;
      float u = x + r * (float) Math.cos(angle), v = y + r * (float) Math.sin(angle);
      stroke(a, b, u, v, 1.08f);
      a = u;
      b = v;
    }
  }

  void dot(float x, float y, float r) {
    Edges.shape(g, x - r, y - r, r * 2, r * 2, r, tint(ink), pixel);
  }

  void symbol(int x, int y, int id) {
    var m = g.getMatrices();
    m.push();
    m.translate(x, y, 0);
    double pi = Math.PI;
    switch (id) {
      case 0 -> {
        for (int dx : new int[] {1, 9})
          for (int dy : new int[] {1, 9}) {
            m.push();
            m.translate(dx, dy, 0);
            path(1, 0, 5, 0, 6, 1, 6, 5, 5, 6, 1, 6, 0, 5, 0, 1, 1, 0);
            m.pop();
          }
      }
      case 1 -> {
        arc(8, 8, 7, .02, 1.53 + pi * 1.99);
        path(
            8.3f, 15, 9.6f, 14.6f, 10, 13.5f, 9.1f, 12, 9.1f, 10.8f, 10.4f, 9.8f, 13, 9.8f, 14.5f,
            9.2f, 15, 8);
        dot(4, 9, 1);
        dot(5, 5.5f, 1);
        dot(8.5f, 4, 1);
        dot(12, 6, 1);
      }
      case 2 -> {
        arc(8, 8, 2.65f, 0, 2 * pi);
        float lastX = 0, lastY = 0;
        for (int i = 0; i <= 48; i++) {
          int k = i % 6;
          double t = i * pi / 24;
          float r = k == 0 || k == 1 || k == 5 ? 5.7f : 7.4f;
          float a = 8 + r * (float) Math.cos(t), b = 8 + r * (float) Math.sin(t);
          if (i > 0) stroke(lastX, lastY, a, b, 1.05f);
          lastX = a;
          lastY = b;
        }
      }
      case 3 -> {
        path(
            1.7f, 3, 14.3f, 3, 15.5f, 4.2f, 15.5f, 12, 14.5f, 13, 1.5f, 13, .5f, 12, .5f, 4.2f,
            1.7f, 3);
        for (int i = 0; i < 5; i++) {
          dot(3 + i * 2.5f, 5.7f, .65f);
          dot(3 + i * 2.5f, 8.2f, .65f);
        }
        path(5, 10.9f, 11, 10.9f);
      }
      case 4 -> {
        arc(6, 5, 3, 0, 2 * pi);
        arc(6, 15, 5.3f, pi, 2 * pi);
        arc(11, 5, 2.6f, -pi / 2, pi / 2);
        arc(11, 14.5f, 4.3f, -1.36, 0);
      }
      case 5 -> {
        arc(8, 8, 7, 0, 2 * pi);
        dot(8, 4.6f, .85f);
        path(7, 7.6f, 8, 7.6f, 8, 11.6f);
        path(6.9f, 11.6f, 9.1f, 11.6f);
      }
    }
    m.pop();
  }

  void moduleIcon(int x, int y, Mod mod) {
    var m = g.getMatrices();
    m.push();
    m.translate(x, y, 0);
    double pi = Math.PI;
    switch (mod.name()) {
      case "SilentAim" -> {
        arc(8, 8, 5.6f, 0, 2 * pi);
        dot(8, 8, 1);
        path(8, 0, 8, 4);
        path(8, 12, 8, 16);
        path(0, 8, 4, 8);
        path(12, 8, 16, 8);
      }
      case "Sprint", "Speed" -> {
        arc(8, 10, 7, pi, 2 * pi);
        path(1, 10, 1, 12, 15, 12, 15, 10);
        path(8, 10, 12, 5.7f);
        dot(8, 10, 1.1f);
      }
      case "Bhop" -> {
        path(1, 13, 3, 9, 5, 6, 7, 5, 9, 6, 11, 9, 13, 13);
        path(9, 12, 13, 13, 14, 9);
        path(1, 15, 15, 15);
      }
      case "Fullbright" -> {
        arc(8, 8, 3.5f, 0, 2 * pi);
        for (int i = 0; i < 8; i++) {
          float a = (float) Math.cos(i * pi / 4), b = (float) Math.sin(i * pi / 4);
          path(8 + 5.6f * a, 8 + 5.6f * b, 8 + 7.6f * a, 8 + 7.6f * b);
        }
      }
      case "Motion Blur" -> {
        path(1, 4, 9, 4);
        path(3, 8, 6, 8);
        path(0, 12, 9, 12);
        arc(11.6f, 8, 3.5f, 0, 2 * pi);
      }
      case "Zoom" -> {
        arc(6.5f, 6.5f, 5.5f, 0, 2 * pi);
        path(10.5f, 10.5f, 15, 15);
        path(4, 6.5f, 9, 6.5f);
        path(6.5f, 4, 6.5f, 9);
      }
      case "Money ESP" -> {
        arc(8, 8, 7, 0, 2 * pi);
        path(11, 5, 6, 5, 5, 6.5f, 6, 8, 10, 8, 11, 9.5f, 10, 11, 5, 11);
        path(8, 3, 8, 13);
      }
      case "Travel HUD" -> {
        arc(8, 8, 7, 0, 2 * pi);
        path(11.5f, 4.5f, 9, 9, 4.5f, 11.5f, 7, 7, 11.5f, 4.5f);
      }
      case "XRay" -> {
        path(1, 14, 10, 5, 11, 6, 2, 15, 1, 14);
        path(5, 1, 9, 2, 13, 5, 15, 11, 11, 7, 8, 4, 5, 1);
      }
      case "Chams" -> {
        path(0, 8, 3, 4.5f, 8, 3, 13, 4.5f, 16, 8, 13, 11.5f, 8, 13, 3, 11.5f, 0, 8);
        arc(8, 8, 2.8f, 0, 2 * pi);
      }
      default -> icon(0, 0, mod.cat());
    }
    m.pop();
  }

  void icon(int x, int y, int i) {
    int[][] paths =
        switch (i) {
          case 1 ->
              new int[][] {
                {1, 14, 4, 11, 3, 10, 12, 1, 15, 1, 15, 4, 6, 13, 5, 12, 2, 15}, {1, 9, 7, 15}
              };
          case 2 -> new int[][] {{0, 7, 15, 1, 10, 15, 7, 9, 0, 7}, {7, 9, 15, 1, 5, 12, 5, 9}};
          case 3 ->
              new int[][] {
                {1, 4, 8, 0, 15, 4, 15, 12, 8, 16, 1, 12, 1, 4, 8, 8, 15, 4}, {8, 8, 8, 16}
              };
          case 4 -> new int[][] {{1, 13, 10, 4, 10, 1, 15, 1, 15, 6, 12, 6, 3, 15, 1, 13}};
          default ->
              new int[][] {
                {1, 1, 6, 1, 6, 6, 1, 6, 1, 1},
                {10, 1, 15, 1, 15, 6, 10, 6, 10, 1},
                {1, 10, 6, 10, 6, 15, 1, 15, 1, 10},
                {10, 10, 15, 10, 15, 15, 10, 15, 10, 10}
              };
        };
    for (int[] p : paths)
      for (int j = 2; j < p.length; j += 2)
        line(x + p[j - 2], y + p[j - 1], x + p[j], y + p[j + 1], ink);
  }

  double step;

  public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
    long now = System.nanoTime();
    double dt = (now - frame) / 1e9;
    frame = now;
    step = 1 - Math.exp(-dt * 17);
    double a = Math.min(1, (now - start) / 3e8);
    alpha = a * a * (3 - 2 * a);
    if (end != 0) {
      double v = Math.min(1, (now - end) / 3e8);
      alpha *= 1 - v * v * (3 - 2 * v);
      if (v >= 1) {
        client.setScreen(parent);
        return;
      }
    }
    theme = Math.max(0, Math.min(1, theme + (dark ? 1 : -1) * dt / .30));
    mx = (int) (mouseX / scale);
    my = (int) (mouseY / scale);
    g = ctx;
    pixel = (float) (1 / (scale * client.getWindow().getScaleFactor()));
    hits.clear();
    ink = color(0x172232, 0xf2f5fa);
    muted = color(0x506077, 0xbdc7d4);
    card = color(0xffffff, 0x252c34);
    raised = color(0xdce7f7, 0x414e5e);
    edge = color(0xcdd6e2, 0x414a54);
    accent = color(0x3676d5, 0x639ffd);
    bg = color(0xedf1f6, 0x151b20);
    var m = g.getMatrices();
    m.push();
    m.scale(scale, scale, 1);
    g.fill(0, 0, W + 2, H + 2, (int) (alpha * 223) << 24 | bg);
    round(0, 0, 132, H, 0, color(0xf9fbfe, 0x1e252b));
    box(131, 0, 1, H, edge);
    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
    com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, (float) alpha);
    if (Ui.logo != null) g.drawTexture(Ui.logo, 13, 18, 30, 30, 0f, 0f, 256, 256, 256, 256);
    com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    title("Yuru Client", 50, 27, 1.24f);
    if (!dark && page == 4) {
      page = 0;
      listen = scroll = 0;
      input();
    }
    int row = 0;
    for (int i = 0; i < pages.length; i++) {
      if (i == 4 && !dark) continue;
      int y = 70 + row++ * 31, id = i;
      if (page == i || over(9, y, 114, 27)) round(9, y, 114, 27, 5, page == i ? raised : card);
      symbol(18, y + 5, i);
      Ui.draw(g, pages[i], 43, y + 9, tint(ink), 9.55f, page == i);
      hit(
          9,
          y,
          114,
          27,
          () -> {
            page = id;
            listen = scroll = 0;
            input();
          });
    }
    text(dark ? "Advanced" : "Standard", 13, H - 27, ink);
    toggle(
        "theme",
        91,
        H - 31,
        dark,
        () -> {
          switchMode();
          if (!dark && page == 4) {
            page = 0;
            listen = 0;
            input();
          }
          scroll = 0;
          category = 0;
        });
    title(headings[page], 148, 24, 1.82f);
    text(
        new String[] {
              "クライアントの機能（Mod）を管理します",
              "表示と起動時のテーマ",
              "操作と起動設定",
              "複数の操作は ; で区切れます",
              "アカウント切替   /   F8 で本体に戻る   ·   追加接続は同一 JVM",
              "Minecraft 1.20.4  /  Fabric"
            }
            [page],
        148,
        51,
        muted);
    if (page == 0) modules();
    else other();
    m.pop();
  }

  void modules() {
    int split = W - 264, left = 147, rw = split - left - 10;
    drawField(left, 72, rw - 36);
    button(
        fav ? "★" : "☆",
        split - 40,
        72,
        30,
        fav,
        () -> {
          fav = !fav;
          scroll = 0;
        });
    var available =
        mods.values().stream()
            .filter(o -> dark || !o.advanced())
            .filter(o -> !fav || flag("fav." + o.name()))
            .filter(
                o ->
                    o.name()
                            .toLowerCase(Locale.ROOT)
                            .contains(field.getText().toLowerCase(Locale.ROOT))
                        || o.desc().contains(field.getText()))
            .toList();
    for (int i = 0; i < 5; i++) {
      int k = i;
      long count = available.stream().filter(o -> k == 0 || o.cat() == k).count();
      button(
          categories[i] + " " + count,
          split + i * 50,
          72,
          49,
          category == i,
          () -> {
            category = k;
            scroll = 0;
          });
    }
    var list = available.stream().filter(o -> category == 0 || o.cat() == category).toList();
    int rows = (H - 122) / 38;
    limit = Math.max(0, list.size() - rows);
    scroll = Math.min(limit, scroll);
    if (list.isEmpty()) {
      text("一致するモジュールがありません", left, 126, muted);
      return;
    }
    if (!list.contains(selected)) selected = list.get(0);
    for (int i = 0; i < rows && i + scroll < list.size(); i++) {
      Mod o = list.get(i + scroll);
      String n = o.name();
      int y = 112 + 38 * i;
      boolean active = selected == o;
      round(left, y, rw, 36, 6, active ? accent : edge);
      round(
          left + 1,
          y + 1,
          rw - 2,
          34,
          5,
          active ? mix(card, raised, .67) : over(left, y, rw, 36) ? mix(card, raised, .35) : card);
      moduleIcon(left + 11, y + 10, o);
      title(n, left + 43, y + 6, 1.02f);
      text(categories[o.cat()], left + 53 + Ui.width(n, 10.1f, true), y + 7, muted);
      text(o.desc(), left + 43, y + 21, muted);
      hit(left, y, rw, 36, () -> selected = o);
      text(
          flag("fav." + n) ? "★" : "☆",
          left + rw - 59,
          y + 13,
          flag("fav." + n) ? 0xffb640 : muted);
      hit(left + rw - 65, y + 5, 21, 25, () -> flip("fav." + n));
      toggle("row" + n, left + rw - 36, y + 10, on(n), () -> flip("on." + n));
    }
    if (limit > 0) round(split - 7, 113 + (rows * 38 - 26) * scroll / limit, 2, 24, 1, muted);
    int x = split + 14, y = 218;
    String n = selected.name();
    round(split, 109, 249, H - 125, 7, card);
    round(x, 120, 31, 31, 5, raised);
    moduleIcon(x + 7, 127, selected);
    title(n, x + 41, 128, 1.32f);
    text(selected.desc(), x, 157, ink);
    text(
        categories[selected.cat()] + "   /   " + (selected.advanced() ? "Advanced" : "Standard"),
        x,
        177,
        muted);
    box(x, 197, 221, 1, edge);
    title("設定", x, 205, 1.05f);
    if (selected.max() > 0) {
      slider(n, selected.label(), x, y + 6, 220, selected.min(), selected.max(), selected.def());
      y += 37;
    }
    if (n.equals("KillAura") || n.equals("SilentAim")) {
      slider("cps", "攻撃速度 (CPS)", x, y + 6, 220, 1, 20, 8);
      y += 38;
    }
    if (selected.targets()) {
      text("対象", x, y + 7, ink);
      for (int i = 0; i < 4; i++) {
        int k = i, z = x + i * 55;
        boolean checked = filter(n, i);
        round(z, y + 23, 10, 10, 2, checked ? accent : edge);
        if (checked) {
          line(z + 2, y + 28, z + 4, y + 30, 0xffffff);
          line(z + 4, y + 30, z + 8, y + 25, 0xffffff);
        }
        text(kinds[i], z + 12, y + 24, muted);
        hit(z, y + 18, 54, 21, () -> put(n + "." + k, !checked));
      }
      y += 43;
    }
    button(
        listen == 3 ? "キーを押して割り当て…" : "キー割り当て   " + binding(n),
        x,
        y + 6,
        220,
        false,
        () -> listen = 3);
    button(
        on(n) ? "有効   •   オフにする" : "無効   •   オンにする", x, y + 34, 220, on(n), () -> flip("on." + n));
  }

  String keyName(int key) {
    return InputUtil.fromKeyCode(key, 0).getLocalizedText().getString();
  }

  String binding(String n) {
    for (String k : cfg.stringPropertyNames())
      if (k.startsWith("key.") && cfg.getProperty(k).equals("*toggle " + n))
        return keyName(Integer.parseInt(k.substring(4)));
    return "未設定";
  }

  void other() {
    int x = 165;
    round(147, 75, W - 164, H - 94, 8, card);
    limit = 0;
    switch (page) {
      case 1, 2 -> {
        text("起動時に Advanced を使う", x, 101, ink);
        toggle("startup", x + 240, 97, flag("startup"), () -> flip("startup"));
        text("Standard では通常機能だけが動作します", x, 127, muted);
        button(
            listen == 1 ? "キーを押して変更…" : "メニューキー   " + keyName(menu()),
            x,
            159,
            220,
            true,
            () -> listen = 1);
        text("現在のモードは左下で切り替えられます", x, 205, muted);
        if (page == 1) {
          slider("Motion Blur", "Motion Blur", x, 244, 245, .05, .85, .32);
          toggle("blur", x + 273, 252, on("Motion Blur"), () -> flip("on.Motion Blur"));
        }
      }
      case 3 -> {
        drawField(x, 95, 350);
        button(
            listen == 2 ? "キーを押す" : "割り当て",
            x + 360,
            95,
            100,
            true,
            () -> {
              field.setFocused(false);
              listen = 2;
            });
        text("例   *toggle Fly,Speed;*on ESP     /home はサーバーに送信", x, 133, muted);
        var keys =
            cfg.stringPropertyNames().stream().filter(k -> k.startsWith("key.")).sorted().toList();
        limit = Math.max(0, keys.size() - (H - 190) / 28);
        scroll = Math.min(scroll, limit);
        for (int i = scroll; i < keys.size() && i < scroll + (H - 190) / 28; i++) {
          String k = keys.get(i);
          int y = 155 + (i - scroll) * 28;
          text(keyName(Integer.parseInt(k.substring(4))), x, y + 8, ink);
          text(textRenderer.trimToWidth(cfg.getProperty(k), 285), x + 80, y + 8, muted);
          button("削除", x + 380, y, 70, false, () -> cfg.remove(k));
        }
      }
      case 4 -> {
        text("外部連携", x, 97, ink);
        toggle("link", x + 90, 93, Alt.linked(), () -> flip("link"));
        text("AuthMe 自動登録・ログイン", x + 165, 97, ink);
        toggle("auth", x + 314, 93, flag("auth"), () -> flip("auth"));
        text("専用パスワードは .yuru-client に平文保存。信頼できる環境でのみ有効化", x, 117, muted);
        drawField(x, 137, 290);
        text("サブ追加はオフライン名を使用", x + 298, 145, muted);
        String[] labels = {"切り替え", "同じ鯖へ", "サブ追加", "Baritone"};
        for (int j = 0; j < 4; j++) {
          int k = j;
          button(
              labels[j],
              x + j * 104,
              169,
              100,
              true,
              () ->
                  run(
                      new String[] {"*change ", "*join ", "*offline ", "*bot "}[k]
                          + field.getText()));
        }
        text(textRenderer.trimToWidth(Alt.status, 490), x, 205, accent);
        String[] actions = {"採掘開始", "一時停止", "再開", "停止", "状態", "全員停止"};
        String[] cmds = {
          "mine diamond_ore deepslate_diamond_ore", "pause", "resume", "stop", "status", "stop"
        };
        for (int i = 0; i < actions.length; i++) {
          int idx = i;
          button(
              actions[i],
              x + i * 79,
              220,
              75,
              idx == 0,
              () -> {
                String user = idx == 5 ? "all" : field.getText().strip().split(" ", 2)[0];
                if (user.isEmpty()) {
                  Alt.status = "先にアカウントを選択";
                  return;
                }
                run("*bot " + user + " " + cmds[idx]);
              });
        }
        int y = 246;
        limit = Math.max(0, Alt.peers.size() - (H - 275) / 26);
        scroll = Math.min(scroll, limit);
        int skip = scroll;
        for (var entry : Alt.peers.entrySet()) {
          if (skip-- > 0) continue;
          if (y > H - 51) break;
          String n = entry.getKey();
          button(n, x, y, 122, false, () -> field.setText(n));
          text(
              textRenderer.trimToWidth(
                  entry.getValue().isEmpty() && !Accounts.slots.containsKey(n)
                      ? "待機中"
                      : Jobs.states.getOrDefault(n, entry.getValue()),
                  213),
              x + 135,
              y + 8,
              muted);
          boolean managed = Accounts.slots.containsKey(n);
          boolean selected = managed && Accounts.slots.get(n) == Accounts.active;
          button(selected ? "操作中" : "操作する", x + 354, y, 65, !selected, () -> run("*change " + n));
          if (managed && Accounts.slots.get(n) != Accounts.root)
            button("退出", x + 423, y, 46, false, () -> run("*leave " + n));
          y += 26;
        }
      }
      case 5 -> {
        title("Yuru Client   0.4.2", x, 102, 1.45f);
        String[] lines = {
          "*toggle Fly,Speed     複数モジュールの切り替え",
          "*money balance     残高スコアの名前を指定",
          "*change 名前     同じ画面で操作  /  F8 で戻る",
          "*bot 名前 mine diamond_ore     Baritone に指示",
          "* で始まる入力はローカルで処理します",
          "設定ファイル   config/yuru.properties"
        };
        int lineY = 150;
        for (String line : lines) {
          if (!dark && (line.startsWith("*change") || line.startsWith("*bot"))) continue;
          text(line, x, lineY, muted);
          lineY += 27;
        }
      }
    }
  }

  public boolean mouseClicked(double x, double y, int b) {
    mx = (int) (x / scale);
    my = (int) (y / scale);
    field.setFocused(false);
    listen = 0;
    for (int i = hits.size() - 1; i >= 0; i--) {
      var h = hits.get(i);
      if (over(h.x, h.y, h.w, h.h)) {
        h.action.run();
        return true;
      }
    }
    return false;
  }

  public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
    if (drag != null) drag.accept(x / scale);
    return true;
  }

  public boolean mouseReleased(double x, double y, int b) {
    drag = null;
    return true;
  }

  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    scroll = Math.max(0, Math.min(limit, scroll - (int) Math.signum(dy)));
    return true;
  }

  public boolean charTyped(char c, int mods) {
    return field.isFocused() && field.charTyped(c, mods);
  }

  public boolean keyPressed(int k, int scan, int mods) {
    if (listen > 0) {
      if (k >= 0 && k != 256) {
        if (listen == 1) put("v.menu", k);
        else if (k != menu()) {
          String s = listen == 3 ? "*toggle " + selected.name() : field.getText().strip();
          if (s.startsWith("*") || s.startsWith("/")) put("key." + k, s);
        }
      }
      listen = 0;
      return true;
    }
    if (field.isFocused()) {
      if (k == 256 || k == 257) field.setFocused(false);
      else field.keyPressed(k, scan, mods);
      return true;
    }
    if (k == menu() || k == 256) {
      close();
      return true;
    }
    return false;
  }
}
