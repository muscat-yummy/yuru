package yuru;

import static yuru.Y.*;

import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

public class Panel extends Screen {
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
  double shown;
  int clipTop = -1, clipBottom;
  Object previousList;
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
              case 4 -> "サブ名 または サブ名 メッセージ";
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
    Intro.cancel(this);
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
    if (clipTop >= 0) {
      int bound = Math.min(y + h, clipBottom);
      y = Math.max(y, clipTop);
      h = bound - y;
      if (h <= 0) return;
    }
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
            case 4 -> "サブ名 または サブ名 メッセージ";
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
    double a = Math.min(1, (now - start) / (1e9 * Math.max(.05, num("fade", .3))));
    alpha = a * a * (3 - 2 * a);
    if (end != 0) {
      double v = Math.min(1, (now - end) / (1e9 * Math.max(.05, num("fade", .3))));
      alpha *= 1 - v * v * (3 - 2 * v);
      if (v >= 1) {
        client.setScreen(parent);
        return;
      }
    }
    theme =
        Math.max(
            0, Math.min(1, theme + (dark ? 1 : -1) * dt / Math.max(.05, num("transition", .3))));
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
    accent = color(colors[palette()][0], colors[palette()][1]);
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
            until = 0;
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
    int headingX = page == 0 ? 148 : 148 + Math.max(0, W - 974) / 2;
    title(headings[page], headingX, 24, 1.82f);
    text(
        new String[] {
              "クライアントの機能（Mod）を管理します",
              "メニューの配色と動き、ゲーム画面の残像を調整します",
              "起動時のモードとメニューの操作を設定します",
              "よく使う操作やコマンドをひとつのキーにまとめます",
              "同じウィンドウでアカウントを切り替え、サブに作業を依頼します",
              "バージョンと実行環境、よく使うコマンドを確認できます"
            }
            [page],
        headingX,
        51,
        muted);
    if (page == 0) {
      modules();
      if (System.nanoTime() < until) {
        int w = Ui.width(notice, 8.6f, false) + 32;
        round((W - w) / 2, H - 41, w, 28, 7, ink);
        center(notice, (W - w) / 2, H - 32, w, bg);
      }
    } else other();
    m.pop();
    Intro.draw(ctx);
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
    if (!list.equals(previousList)) {
      shown = scroll;
      previousList = list;
    }
    shown += (scroll - shown) * step;
    if (Math.abs(shown - scroll) < .004) shown = scroll;
    if (list.isEmpty()) {
      text("一致するモジュールがありません", left, 126, muted);
      return;
    }
    if (!list.contains(selected)) selected = list.get(0);
    clipTop = 112;
    clipBottom = 112 + rows * 38;
    g.enableScissor(
        (int) (left * scale),
        (int) (clipTop * scale),
        (int) Math.ceil((left + rw) * scale),
        (int) Math.ceil(clipBottom * scale));
    for (int i = (int) shown; i < Math.min(list.size(), (int) shown + rows + 1); i++) {
      Mod o = list.get(i);
      String n = o.name();
      int y = 112 + (int) Math.round(38 * (i - shown));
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
    g.disableScissor();
    clipTop = -1;
    if (limit > 0)
      round(split - 7, 113 + (int) ((rows * 38 - 26) * shown / limit), 2, 24, 1, muted);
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
    if (n.equals("Criticals")) {
      String[] labels = {"Packet", "Jump", "Mini Jump"};
      String[] help = {
        "ジャンプせず攻撃時だけ位置を調整", "ジャンプ後の下降中に攻撃", "小さく跳んで下降中に攻撃"
      };
      int mode = Impact.mode();
      for (int i = 0; i < 3; i++) {
        int id = i;
        button(labels[i], x + i * 74, y + 6, 72, mode == i, () -> put("v.critMode", id));
      }
      text(help[mode], x, y + 40, muted);
      text("KillAura のみ", x, y + 63, ink);
      toggle("critAuraOnly", x + 192, y + 60, flag("critAuraOnly"), () -> flip("critAuraOnly"));
      text("攻撃のクールダウン回復時に発動", x, y + 86, muted);
      y += 103;
    }
    if (n.equals("NoFall")) {
      boolean pulse = flag("fallPulse");
      button("Packet", x, y + 6, 108, !pulse, () -> put("fallPulse", false));
      button("Pulse", x + 112, y + 6, 108, pulse, () -> put("fallPulse", true));
      text(pulse ? "短い落下は通常のままにする" : "下降中の移動に合わせて落下を保護", x, y + 40, ink);
      text("滑空中・乗り物・水中は対象外", x, y + 60, muted);
      text("サーバーの設定によっては効きません", x, y + 77, muted);
      y += 96;
    }
    if (n.equals("Fly")) {
      text("Anti Kick", x, y + 9, ink);
      toggle("kick", x + 192, y + 6, !flag("noKickGuard"), () -> flip("noKickGuard"));
      y += 30;
      text("Packet", x, y + 9, ink);
      toggle("packet", x + 192, y + 6, flag("flyPacket"), () -> flip("flyPacket"));
      y += 30;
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

  int left = 147, right, lw, rw;
  String notice = "";
  long until;

  void note(String s) {
    notice = s;
    until = System.nanoTime() + 2400000000L;
  }

  String fit(String s, int w) {
    if (Ui.width(s, 8.6f, false) <= w) return s;
    int lo = 0, hi = s.length();
    while (lo + 1 < hi) {
      int m = (lo + hi) / 2;
      if (Ui.width(s.substring(0, m) + "…", 8.6f, false) <= w) lo = m;
      else hi = m;
    }
    return s.substring(0, lo) + "…";
  }

  void center(String s, int x, int y, int w, int c) {
    text(s, x + (w - Ui.width(s, 8.6f, false)) / 2, y, c);
  }

  void panel(int x, int y, int w, int h, String name) {
    round(x, y, w, h, 8, card);
    title(name, x + 15, y + 14, 1.12f);
  }

  void pill(String s, int x, int y, int w) {
    round(x, y, w, 19, 9, mix(card, accent, .15));
    center(s, x, y + 5, w, color(0x225385, 0xbcd6ff));
  }

  void action(String s, int x, int y, int w, boolean primary, Runnable a) {
    boolean hot = over(x, y, w, 24);
    int fill = primary ? accent : mix(card, raised, .68);
    round(x, y, w, 24, 5, hot ? mix(fill, primary ? 0xffffff : accent, .18) : fill);
    center(s, x, y + 8, w, primary ? color(0xffffff, 0x101926) : ink);
    hit(x, y, w, 24, a);
  }

  void row(String name, String description, int x, int y) {
    title(name, x, y, 1);
    text(description, x, y + 16, muted);
  }

  void badgeIcon(int id, int x, int y) {
    round(x, y, 30, 30, 7, mix(card, accent, .14));
    symbol(x + 7, y + 7, id);
  }

  void logo(int x, int y, int size) {
    if (Ui.logo == null) return;
    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
    com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, (float) alpha);
    g.drawTexture(Ui.logo, x, y, size, size, 0f, 0f, 256, 256, 256, 256);
    com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    com.mojang.blaze3d.systems.RenderSystem.disableBlend();
  }

  void other() {
    int total = Math.min(W - 164, 810);
    left = 147 + (W - 164 - total) / 2;
    rw = Math.round(total * .435f);
    lw = total - rw - 10;
    right = left + lw + 10;
    limit = 0;
    switch (page) {
      case 1 -> appearance();
      case 2 -> settings();
      case 3 -> bindings();
      case 4 -> accounts();
      case 5 -> about();
    }
    if (System.nanoTime() < until) {
      int w = Ui.width(notice, 8.6f, false) + 32, x = left + (total - w) / 2;
      round(x, H - 41, w, 28, 7, ink);
      center(notice, x, H - 32, w, bg);
    }
  }

  static final int[][] colors = {
    {0x3676d5, 0x639ffd},
    {0x097d75, 0x54d1be},
    {0x427a2d, 0x9ad479},
    {0xb95816, 0xffb363},
    {0xb83e63, 0xff91a9},
    {0x605dcc, 0xafa6ff}
  };

  int palette() {
    return Math.max(0, Math.min(colors.length - 1, (int) num("palette", 0)));
  }

  void appearance() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    panel(left, 73, lw, 130, "アクセントカラー");
    String[] names = {"ブルー", "ミント", "リーフ", "アンバー", "ローズ", "ラベンダー"};
    pill(names[palette()], left + lw - 82, 83, 68);
    text("選択枠やスイッチの色を変更します", x, 109, muted);
    for (int i = 0; i < colors.length; i++) {
      int j = i, u = x + i * (w - 34) / 5, c = color(colors[i][0], colors[i][1]);
      round(u, 140, 34, 34, 17, i == palette() ? ink : over(u, 140, 34, 34) ? edge : card);
      round(u + 2, 142, 30, 30, 15, card);
      round(u + 4, 144, 26, 26, 13, c);
      if (i == palette()) {
        line(u + 12, 157, u + 16, 161, bg);
        line(u + 16, 161, u + 23, 153, bg);
      }
      hit(u, 140, 34, 34, () -> put("v.palette", j));
    }
    panel(left, 213, lw, 127, "アニメーション");
    text("起動時に表示", left + lw - 119, 229, muted);
    toggle("intro", left + lw - 44, 226, !flag("skipIntro"), () -> flip("skipIntro"));
    slider("fade", "メニューのフェード時間（秒）", x, 252, w, .05, .6, .3);
    slider("transition", "モードの切り替え時間（秒）", x, 296, w, .05, .6, .3);
    action(
        "外観を初期値に戻す",
        left,
        352,
        lw - 125,
        false,
        () -> {
          for (String k : new String[] {"palette", "fade", "transition", "Motion Blur"})
            cfg.remove("v." + k);
          cfg.remove("on.Motion Blur");
          cfg.remove("skipIntro");
          note("外観を初期値に戻しました");
        });
    action("起動プレビュー", left + lw - 117, 352, 117, false, () -> Intro.play(this));
    panel(right, 73, rw, 174, "プレビュー");
    pill(dark ? "Advanced" : "Standard", right + rw - 83, 83, 69);
    round(r, 111, b, 120, 6, bg);
    for (int i = 0; i < 2; i++) {
      int y = 121 + i * 51;
      String n = i == 0 ? "Fullbright" : "Zoom";
      round(r + 9, y, b - 18, 47, 6, i == 0 ? accent : card);
      round(r + 10, y + 1, b - 20, 45, 5, i == 0 ? mix(card, accent, .11) : card);
      moduleIcon(r + 19, y + 15, mods.get(n));
      row(n, mods.get(n).desc(), r + 44, y + 10);
      round(r + b - 48, y + 16, 28, 15, 7, i == 0 ? accent : edge);
      round(r + b - (i == 0 ? 33 : 46), y + 18, 11, 11, 5, 0xffffff);
    }
    panel(right, 257, rw, 119, "Motion Blur");
    toggle("blur", right + rw - 44, 269, on("Motion Blur"), () -> flip("on.Motion Blur"));
    text("直前のフレームを重ねて残像を作ります", r, 294, muted);
    slider("Motion Blur", "残像の強さ", r, 326, b, .05, .85, .32);
  }

  void settings() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    panel(left, 73, lw, 155, "起動モード");
    text("次回の起動時に使用するモードを選択", x, 109, muted);
    for (int i = 0; i < 2; i++) {
      boolean adv = i == 1, chosen = flag("startup") == adv;
      int u = x + i * ((w + 8) / 2), d = (w - 8) / 2;
      round(u, 134, d, 77, 6, chosen ? accent : over(u, 134, d, 77) ? muted : edge);
      round(u + 1, 135, d - 2, 75, 5, adv ? 0x1b222b : 0xeef3fa);
      int fg = adv ? 0xf0f5ff : 0x1e2b39;
      round(u + 12, 146, 12, 12, 6, chosen ? accent : 0x95a2b3);
      round(u + 15, 149, 6, 6, 3, chosen ? 0xffffff : adv ? 0x1b222b : 0xeef3fa);
      Ui.draw(g, adv ? "Advanced" : "Standard", u + 12, 167, tint(fg), 11, true);
      text(adv ? "拡張機能を含む" : "通常機能のみ", u + 12, 187, fg);
      hit(u, 134, d, 77, () -> put("startup", adv));
    }
    panel(left, 238, lw, 139, "メニュー操作");
    row("メニューの開閉", "ボタンを押してからキーを入力", x, 280);
    action(
        listen == 1 ? "キーを入力…" : fit(keyName(menu()), 88),
        left + lw - 116,
        281,
        101,
        true,
        () -> listen = 1);
    box(x, 321, w, 1, edge);
    action("Delete に戻す", x, 337, 106, false, () -> assign(261, 1));
    text("Esc で入力をキャンセル", x + 120, 345, muted);
    panel(right, 73, rw, 168, "操作ガイド");
    String[] keys = {"Esc", "Enter", "F8"};
    String[] tips = {"入力を解除 / メニューを閉じる", "テキストの入力を終了", "サブから本体に戻る"};
    for (int i = 0; i < (dark ? 3 : 2); i++) {
      int y = 114 + i * 39;
      round(r, y, 46, 23, 5, raised);
      center(keys[i], r, y + 7, 46, ink);
      text(tips[i], r + 56, y + 7, muted);
    }
    if (!dark) text("左下のスイッチでモードを変更", r, 198, muted);
    panel(right, 251, rw, 126, "設定ファイル");
    text("メニューを閉じると自動保存されます", r, 288, muted);
    text("config/yuru.properties", r, 309, ink);
    action("保存先のパスをコピー", r, 337, b, false, () -> copy(path.toAbsolutePath().toString()));
  }

  void copy(String s) {
    client.keyboard.setClipboard(s);
    note("クリップボードにコピーしました");
  }

  boolean serverMacro(String s) {
    return Arrays.stream(s.split(";"))
        .anyMatch(
            t ->
                t.strip().startsWith("/")
                    || t.strip().toLowerCase(Locale.ROOT).startsWith("*chat "));
  }

  boolean validMacro(String s) {
    return Arrays.stream(s.split(";", -1))
        .allMatch(
            t ->
                t.strip().length() > 1 && (t.strip().startsWith("*") || t.strip().startsWith("/")));
  }

  void assign(int k, int kind) {
    if (k < 0 || k == 256) return;
    if (k == 297 || kind != 1 && k == menu()) {
      note("このキーは予約されています");
      return;
    }
    String cmd = kind == 3 ? "*toggle " + selected.name() : field.getText().strip();
    if (cfg.containsKey("key." + k) && (kind == 1 || !cmd.equals(cfg.getProperty("key." + k)))) {
      note("使用中のキーです。Keybinds から解除できます");
      return;
    }
    if (kind == 1) put("v.menu", k);
    else if (validMacro(cmd)) {
      put("key." + k, cmd);
      if (kind == 2) field.setText("");
    } else {
      note("操作は * または / で始めてください");
      return;
    }
    note(keyName(k) + " に設定しました");
  }

  void bindings() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    panel(left, 73, lw, 140, "新しい割り当て");
    drawField(x, 110, w);
    String cmd = field.getText().strip();
    boolean remote = serverMacro(cmd);
    text(
        remote ? "サーバー送信を含みます" : "*chat はサーバー送信",
        x,
        151,
        remote ? color(0x944307, 0xffbf79) : muted);
    action(
        listen == 2 ? "キーを入力…" : "キーを指定",
        left + lw - 118,
        143,
        103,
        true,
        () -> {
          if (validMacro(field.getText())) listen = 2;
          else note("操作を入力するか、右の例を選択してください");
        });
    text(listen == 2 ? "Esc でキャンセル" : "複数の操作は ; で区切ります", x, 184, muted);
    var keys =
        cfg.stringPropertyNames().stream()
            .filter(k -> k.matches("key[.][0-9]{1,3}"))
            .sorted()
            .toList();
    int bottom = Math.max(378, H - 32);
    panel(left, 223, lw, bottom - 223, "登録済み");
    pill(keys.size() + " 件", left + lw - 67, 233, 52);
    int count = (bottom - 266) / 33;
    limit = Math.max(0, keys.size() - count);
    scroll = Math.min(scroll, limit);
    if (keys.isEmpty()) {
      badgeIcon(3, left + lw / 2 - 15, 270);
      center("まだキーが登録されていません", left, 313, lw, ink);
      center("上の入力欄から最初の操作を追加", left, 333, lw, muted);
    }
    for (int i = scroll; i < Math.min(keys.size(), scroll + count); i++) {
      String k = keys.get(i), v = cfg.getProperty(k);
      int y = 261 + 33 * (i - scroll);
      round(x, y, 58, 24, 4, raised);
      center(fit(keyName(Integer.parseInt(k.substring(4))), 50), x, y + 8, 58, ink);
      text(fit(v, w - 124), x + 66, y + 8, serverMacro(v) ? color(0x914300, 0xffbd76) : ink);
      hit(x, y, w - 54, 24, () -> field.setText(v));
      action("解除", left + lw - 63, y, 48, false, () -> cfg.remove(k));
    }
    panel(right, 73, rw, 189, "入力例");
    text("選択すると入力欄に反映されます", r, 108, muted);
    String[] examples = {
      dark ? "*toggle Fly,Speed" : "*toggle Zoom,Fullbright", "*on Zoom;*off Sprint", "/home"
    };
    for (int i = 0; i < 3; i++) {
      String s = examples[i];
      int y = 130 + i * 40;
      round(r, y, b, 33, 5, over(r, y, b, 33) ? raised : bg);
      text(s, r + 10, y + 12, ink);
      text(i == 2 ? "送信" : "挿入", r + b - 31, y + 12, i == 2 ? color(0x914300, 0xffbd76) : muted);
      hit(r, y, b, 33, () -> field.setText(s));
    }
    panel(right, 272, rw, 106, "コマンドの種類");
    pill("*", r, 309, 30);
    text("ローカル操作（*chat は送信）", r + 40, 314, ink);
    pill("/", r, 339, 30);
    text("サーバーにコマンドを送信", r + 40, 344, ink);
  }

  void accounts() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    panel(left, 73, lw, 118, "アカウント");
    pill("F8   本体に戻る", left + lw - 107, 83, 92);
    drawField(x, 110, w);
    String value = field.getText().strip(), user = value.split(" ", 2)[0];
    int third = (w - 12) / 3;
    String[] names = {"サブ追加", "切り替え", "同じ鯖へ"};
    for (int i = 0; i < 3; i++) {
      String cmd = new String[] {"*offline ", "*change ", "*join "}[i];
      action(
          names[i],
          x + i * (third + 6),
          148,
          third,
          i == 0,
          () -> {
            if (!user.matches("[a-zA-Z0-9_]{1,16}")) note("アカウント名を入力してください");
            else run(cmd + user);
          });
    }
    int bottom = Math.max(388, H - 25);
    panel(left, 201, lw, bottom - 201, "アカウント一覧");
    pill(Alt.peers.size() + " 件", left + lw - 68, 211, 53);
    int count = (bottom - 267) / 40;
    limit = Math.max(0, Alt.peers.size() - count);
    scroll = Math.min(scroll, limit);
    if (Alt.peers.isEmpty()) {
      badgeIcon(4, left + lw / 2 - 15, 245);
      center("接続中のサブはありません", left, 287, lw, ink);
      center("オフライン名を入力して「サブ追加」を選択", left, 307, lw, muted);
      center("同じウィンドウ内で操作を切り替えられます", left, 324, lw, muted);
    }
    int index = 0;
    for (var e : Alt.peers.entrySet()) {
      if (index++ < scroll) continue;
      if (index > scroll + count) break;
      String n = e.getKey();
      int y = 238 + 40 * (index - scroll - 1);
      boolean managed = Accounts.slots.containsKey(n),
          active = managed && Accounts.slots.get(n) == Accounts.active;
      round(x, y, w, 36, 5, n.equalsIgnoreCase(user) || over(x, y, w, 36) ? raised : bg);
      title(fit(n, w - 136), x + 8, y + 5, .96f);
      text(
          fit(Jobs.states.getOrDefault(n, e.getValue().isEmpty() ? "待機中" : e.getValue()), w - 136),
          x + 8,
          y + 20,
          muted);
      hit(x, y, w, 36, () -> field.setText(n));
      action(
          active ? "操作中" : "操作する",
          x + w - 121,
          y + 6,
          64,
          !active,
          () -> {
            if (!active) run("*change " + n);
          });
      if (managed && Accounts.slots.get(n) != Accounts.root)
        action("退出", x + w - 52, y + 6, 46, false, () -> run("*leave " + n));
    }
    text(fit(Alt.status.isBlank() ? "一覧の名前を選ぶと操作対象に設定されます" : Alt.status, w), x, bottom - 22, muted);
    panel(right, 73, rw, 170, "Baritone");
    pill(user.isEmpty() ? "対象未選択" : fit(user, 90), right + rw - 118, 83, 103);
    String[] labels = {"採掘開始", "一時停止", "再開", "停止", "状態", "全員停止"};
    String[] commands = {
      "mine diamond_ore deepslate_diamond_ore", "pause", "resume", "stop", "status", "stop"
    };
    for (int i = 0; i < 6; i++) {
      int j = i;
      action(
          labels[i],
          r + (i % 3) * ((b + 6) / 3),
          111 + 31 * (i / 3),
          (b - 12) / 3,
          false,
          () -> {
            if (user.isEmpty() && j != 5) note("先にアカウントを選択してください");
            else run("*bot " + (j == 5 ? "all" : user) + " " + commands[j]);
          });
    }
    text("左に「名前 本文」または「名前 mine stone」", r, 177, muted);
    action(
        "チャット送信",
        r + b / 2 + 3,
        202,
        b / 2 - 3,
        true,
        () -> {
          if (Accounts.chat(field.getText())) field.setText(user + " ");
        });
    action(
        "指示を実行",
        r,
        202,
        b / 2 - 3,
        false,
        () -> {
          if (!value.contains(" ")) note("名前の後に指示を入力してください");
          else run("*bot " + value);
        });
    panel(right, 253, rw, 135, "接続設定");
    text("外部連携", r, 295, ink);
    toggle("link", r + b - 29, 292, Alt.linked(), () -> flip("link"));
    text("AuthMe 自動登録・ログイン", r, 323, ink);
    toggle("auth", r + b - 29, 320, flag("auth"), () -> flip("auth"));
    text("専用パスワードは .yuru-client に平文保存", r, 348, color(0x914300, 0xffbe80));
    text("信頼できる環境でのみ有効にしてください", r, 364, muted);
  }

  void about() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    int total = lw + rw + 10;
    round(left, 73, total, 91, 8, mix(card, accent, .09));
    logo(x + 3, 90, 56);
    title("Yuru Client", x + 76, 96, 1.72f);
    text("Minecraft Java Edition   /   Fabric", x + 76, 126, muted);
    pill("v0.5.1", right + rw - 92, 94, 74);
    action(
        "バージョンをコピー",
        right + rw - 137,
        123,
        120,
        false,
        () -> copy("Yuru Client 0.5.1 / Fabric 1.20.4"));
    panel(left, 174, lw, 210, "コマンドガイド");
    text("クリックでコピー", left + lw - 94, 190, muted);
    String[] cmds = {
      dark ? "*toggle Fly,Speed" : "*toggle Zoom,Sprint",
      "*money balance",
      "*mode",
      dark ? "*change 名前" : "*on Fullbright",
      dark ? "*bot 名前 mine diamond_ore" : "*off Zoom"
    };
    String[] labels = {
      "一括切り替え", "残高スコアを指定", "モード変更", dark ? "操作対象を変更" : "明るさを上げる", dark ? "採掘を指示" : "ズーム解除"
    };
    for (int i = 0; i < cmds.length; i++) {
      String s = cmds[i];
      int y = 212 + 32 * i;
      if (over(x - 5, y, w + 10, 29)) round(x - 5, y, w + 10, 29, 4, raised);
      text(s, x, y + 10, ink);
      text(labels[i], x + w - Ui.width(labels[i], 8.6f, false), y + 10, muted);
      hit(x - 5, y, w + 10, 29, () -> copy(s));
    }
    panel(right, 174, rw, 210, "実行環境");
    String[] keys = {"Minecraft", "Fabric Loader", "Java", "モード", "有効なモジュール"};
    var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
    String[] values = {
      "1.20.4",
      loader
          .getModContainer("fabricloader")
          .map(m -> m.getMetadata().getVersion().getFriendlyString())
          .orElse("–"),
      System.getProperty("java.version"),
      dark ? "Advanced" : "Standard",
      mods.keySet().stream().filter(Y::on).count()
          + " / "
          + mods.values().stream().filter(m -> dark || !m.advanced()).count()
    };
    for (int i = 0; i < keys.length; i++) {
      int y = 222 + 32 * i;
      text(keys[i], r, y, muted);
      text(values[i], r + b - Ui.width(values[i], 8.6f, false), y, ink);
      if (i < 4) box(r, y + 19, b, 1, edge);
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
      assign(k, listen);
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
