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
  final String[] pages = {
    "Modules", "Appearance", "Settings", "Keybinds", "Alt Tool", "About", "Baritone", "Configs", "Addons", "Combat"
  };
  final String[] headings = {
    "モジュール", "外観", "設定", "キー割り当て", "Alt Tool", "情報", "Baritone", "Configs", "Addons", "対戦"
  };
  final String[] categories = {"すべて", "戦闘", "移動", "描画", "その他"};
  String details = "";
  static int lastPage, workTab;
  int page = lastPage, category, scroll, limit, listen, pending = -1;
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

  int fieldShift;

  int fieldIndex(double pixel) {
    String s = field.getText();
    for (int i = 0; i < s.length();) {
      int cp = s.codePointAt(i);
      float width = Ui.advance(cp, 8.6f, false);
      if (pixel < width / 2) return i;
      pixel -= width;
      i += Character.charCount(cp);
    }
    return s.length();
  }

  void input() {
    fieldShift = 0;
    field = new TextFieldWidget(textRenderer, 0, 0, 260, 12, Text.empty());
    field.setDrawsBackground(false);
    field.setMaxLength(500);
    editingSub="";
    field.setChangedListener(
        s -> {
          if (page==9) {
            if (!editingSub.isEmpty()) Combat.drafts.put(editingSub,s);
          } else if (page != 4) {
            scroll = 0;
            shown = 0;
          }
        });
    field.setPlaceholder(
        Text.literal(
            switch (page) {
              case 3 -> "*toggle Fly,Speed または /home";
              case 4 -> placeholder();
              case 6 -> navigate ? "X Y Z  例  120 64 -30" : "ブロック名・ID で検索";
              case 7 -> "設定の名前";
              case 8 -> "名前・Mod ID で検索";
              case 9 -> "対戦相手のユーザー名";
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
    lastPage = page;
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
    round(x, y, w, 24, 5, active || over(x, y, w, 24) ? accent : mix(edge, muted, .35));
    round(
        x + 1,
        y + 1,
        w - 2,
        22,
        4,
        active ? mix(card, accent, .22) : over(x, y, w, 24) ? raised : mix(card, raised, .5));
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
            case 4 -> placeholder();
            case 6 -> navigate ? "X Y Z  例  120 64 -30" : "ブロック名・ID で検索";
            case 7 -> "設定の名前";
              case 8 -> "名前・Mod ID で検索";
              case 9 -> "対戦相手のユーザー名";
            default -> "モジュールを検索…";
          },
          x + 10,
          y + 8,
          muted);
    } else {
      String value = field.getText();
      int cursor = Ui.width(value.substring(0, field.getCursor()), 8.6f, false);
      int room = Math.max(1, w - 21);
      fieldShift = Math.max(0, Math.min(fieldShift, Ui.width(value, 8.6f, false) - room));
      fieldShift = Math.max(cursor - room, Math.min(cursor, fieldShift));
      int origin = x + 10 - fieldShift;
      clip(x + 9, y + 2, w - 18, 20);
      if (field.isFocused()) {
        int anchor = ((yuru.mix.FieldAccess) field).yuruSelectionEnd();
        int endPx = Ui.width(value.substring(0, anchor), 8.6f, false);
        if (cursor != endPx)
          box(origin + Math.min(cursor, endPx), y + 5, Math.abs(cursor - endPx), 14, accent);
        else if ((System.nanoTime() / 500000000L & 1) == 0)
          box(origin + cursor, y + 6, 1, 12, ink);
      }
      text(value, origin, y + 8, ink);
      unclip();
    }
    hit(
        x,
        y,
        w,
        24,
        () -> {
          field.setFocused(true);
          field.setCursor(fieldIndex(mx - x - 10 + fieldShift), Screen.hasShiftDown());
          drag = z -> field.setCursor(fieldIndex(z - x - 10 + fieldShift), true);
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
      case 6 -> {
        path(1, 14, 11, 4, 13, 6, 3, 16, 1, 14);
        path(4, 1, 9, 1, 15, 7, 15, 12);
      }
      case 7 -> {
        path(1, 3, 6, 3, 8, 5, 15, 5, 15, 14, 1, 14, 1, 3);
      }
      case 9 -> {
        path(1,1,4,2,13,11,11,13,2,4,1,1);
        path(9,14,14,9); path(12,12,15,15);
        path(10,5,13,2,15,1,14,4,11,7); path(6,10,1,15); path(2,9,7,14);
      }
      case 8 -> {
        path(1,4,8,1,15,4,8,7,1,4);
        path(1,8,8,11,15,8);
        path(1,12,8,15,15,12);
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
    if (!dark && (page == 4 || page == 6 || page == 9)) {
      page = 0;
      listen = scroll = 0;
      input();
    }
    int row = 0;
    for (int i : new int[] {0, 1, 2, 3, 7, 8, 4, 6, 9, 5}) {
      if ((i == 4 || i == 6 || i == 9) && !dark) continue;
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
            if (id == 8) { openExtensions(); return; }
            page = id;
            if (id==9) detailMode(false);
            shown = 0;
            altView = 0;
            removeName = "";
            confirm = "";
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
          detailMode(false);
          if (!dark && (page == 4 || page == 6 || page == 9)) {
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
              "サブを保存して、遊んでいるワールドに参加させます",
              "バージョンと実行環境、よく使うコマンドを確認できます",
              "左で作業するキャラを選択。右で作業内容やルールを設定",
              "モジュールの設定を JSON で保存・共有します",
              "アドオンを選んで機能を使ったり、サブを操作したりできます",
              "サブを選んで戦い方を設定。護衛と巡回もここから開始できます"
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
      hit(
          left,
          y,
          rw,
          36,
          () -> {
            selected = o;
            details = "";
          });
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
    int x = split + 14, y = 213;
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
    var options = Options.all.getOrDefault(n, List.of());
    boolean basic =
        selected.max() > 0 || selected.targets() || n.equals("NoFall") || n.equals("Criticals");
    boolean expanded = !basic || details.equals(n);
    if (!options.isEmpty() && basic)
      action(
          expanded ? "基本設定に戻る" : "詳細設定",
          x + 130,
          168,
          90,
          false,
          () -> details = expanded ? "" : n);
    title(
        expanded && n.equals("XRay") ? "表示する鉱石" : expanded && basic ? "詳細設定" : "設定", x, 202, 1.05f);
    if (expanded) {
      int i = 0;
      for (var opt : options) {
        if (opt.key().equals("nukerRate")) continue;
        if (n.equals("XRay")) {
          int u = x + 112 * (i % 2), v = y + 1 + 24 * (i / 2);
          button(
              opt.title().replace("を隠す", ""), u, v, 106, !flag(opt.key()), () -> flip(opt.key()));
          i++;
          continue;
        }
        if (opt.max() > 0) {
          slider(opt.key(), opt.title(), x, y + 4, 220, opt.min(), opt.max(), opt.def());
          y += 35;
        } else {
          text(opt.title(), x, y + 9, ink);
          toggle(opt.key(), x + 191, y + 5, flag(opt.key()), () -> flip(opt.key()));
          y += 25;
        }
      }
      if (n.equals("XRay")) y += 121;
    } else {
      if (selected.max() > 0) {
        slider(n, selected.label(), x, y + 6, 220, selected.min(), selected.max(), selected.def());
        y += 34;
      }
      if (n.equals("Nuker")) {
        slider("nukerRate", "採掘上限（ブロック / 秒）", x, y + 6, 220, 1, 200, 20);
        y += 34;
      }
      if (n.equals("KillAura") || n.equals("SilentAim")) {
        slider("cps", "攻撃速度  /  0 で自動", x, y + 6, 220, 0, 20, 0);
        y += 33;
      }
      if (n.equals("Criticals")) {
        String[] labels = {"Packet", "Jump", "Mini Jump"};
        String[] help = {"ジャンプせず攻撃時だけ位置を調整", "ジャンプ後の下降中に攻撃", "小さく跳んで下降中に攻撃"};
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
        text(flag("protectGlide") ? "乗り物・水中は対象外" : "滑空中・乗り物・水中は対象外", x, y + 60, muted);
        text("サーバーの設定によっては効きません", x, y + 77, muted);
        y += 96;
      }
      if (n.equals("Fly") || n.equals("Creative Fly")) {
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
          int k = i, z = x + (i == 0 ? 0 : 62 + (i - 1) * 52);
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
    }
    y = H - 83;
    button(
        listen == 3 ? "キーを押して割り当て…" : "キー割り当て   " + binding(n),
        x,
        y + 6,
        220,
        false,
        () -> listen = 3);
    action(on(n) ? "オフにする" : "オンにする", x, y + 34, 220, true, () -> flip("on." + n));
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
    rw = (page == 8 || page == 9) ? total - Math.round(total * .345f) - 10 : Math.round(total * .435f);
    lw = total - rw - 10;
    right = left + lw + 10;
    limit = 0;
    switch (page) {
      case 1 -> appearance();
      case 2 -> settings();
      case 3 -> bindings();
      case 4 -> accounts();
      case 5 -> about();
      case 6 -> mining();
      case 7 -> configs();
      case 8 -> addons();
      case 9 -> combat();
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
          cfg.remove("blurMove");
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
    text("移動・視点操作中だけ残像を表示", r, 300, ink);
    toggle("blurMove", right + rw - 44, 297, flag("blurMove"), () -> flip("blurMove"));
    slider("Motion Blur", "残像の強さ", r, 326, b, .05, .92, .64);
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
    String[] tips = {"入力を解除 / メニューを閉じる", "テキストの入力を終了", "次のキャラへ / Shift で逆順"};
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
    String cmd =
        kind == 4
            ? "*config load " + configName
            : kind == 3 ? "*toggle " + selected.name() : field.getText().strip();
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
    listStart(x, 261, w, count, 33, keys.size());
    for (int i = (int) shown; i < Math.min(keys.size(), (int) shown + count + 1); i++) {
      String k = keys.get(i), v = cfg.getProperty(k);
      int y = 261 + (int) Math.round(33 * (i - shown));
      round(x, y, 58, 24, 4, raised);
      center(fit(keyName(Integer.parseInt(k.substring(4))), 50), x, y + 8, 58, ink);
      text(fit(v, w - 124), x + 66, y + 8, serverMacro(v) ? color(0x914300, 0xffbd76) : ink);
      hit(x, y, w - 54, 24, () -> field.setText(v));
      action("解除", left + lw - 63, y, 48, false, () -> cfg.remove(k));
    }
    unclip();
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

  int altView, workerScroll, workerLimit;
  double workerShown;
  String removeName = "";
  String chosen = "", block = cfg.getProperty("baritone.block", "diamond_ore"), configName = "";
  Set<String> workers = new LinkedHashSet<>(), remembered = new LinkedHashSet<>();
  String workerKey = "";

  void rememberWorkers() {
    put(workerKey, String.join(",", remembered));
    save();
  }

  String placeholder() {
    return switch (altView) {
      case 2 -> chosen + " から送るメッセージ";
      case 3 -> "例  play.example.com:19132";
      default -> "サブの名前";
    };
  }

  void view(int i) {
    altView = i;
    input();

    if(i==3)field.setText(Bedrock.address());
    if (i == 2) {
      field.setMaxLength(256);
      field.setFocused(true);
    }
  }

  void clip(int x, int y, int w, int h) {
    clipTop = y;
    clipBottom = y + h;
    g.enableScissor(
        (int) (x * scale),
        (int) (y * scale),
        (int) Math.ceil((x + w) * scale),
        (int) Math.ceil((y + h) * scale));
  }

  void unclip() {
    g.disableScissor();
    clipTop = -1;
  }

  double smooth(double now, int target) {
    return Math.abs(now - target) < .004 ? target : now + (target - now) * step;
  }

  void listStart(int x, int y, int width, int rows, int height, int size) {
    limit = Math.max(0, size - rows);
    scroll = Math.min(scroll, limit);
    shown = smooth(Math.min(shown, limit), scroll);
    clip(x, y, width, rows * height);
    if (limit > 0)
      round(x + width - 3, y + (int) (shown * (rows * height - 21) / limit), 2, 20, 1, muted);
  }

  record Extension(String id, String name, String version, List<Addons.Action> actions,
                   List<Addons.Module> modules) {}

  final List<Extension> extensions = Addons.loaded.stream().distinct().map(id -> {
    var meta = net.fabricmc.loader.api.FabricLoader.getInstance()
        .getModContainer(id).orElseThrow().getMetadata();
    return new Extension(id, meta.getName(), meta.getVersion().getFriendlyString(),
        Addons.actions.stream().filter(a -> a.source().equals(id)).toList(),
        Addons.modules.stream().filter(m -> m.source().equals(id)).toList());
  }).sorted(Comparator.comparing(Extension::name, String.CASE_INSENSITIVE_ORDER)).toList();

  static String extensionId = "";
  static final Map<String, String> targets = new HashMap<>();
  boolean picking;
  int detailScroll, detailLimit;
  double detailShown;

  void detailMode(boolean picker) {
    picking = picker;
    detailShown = detailScroll = detailLimit = 0;
  }

  void openExtensions() {
    page = 8;
    previousList = null;
    scroll = listen = 0;
    shown = until = 0;
    detailMode(false);
    input();
  }

  void detailList(int x, int y, int width, int count, int pitch) {
    int rows = Math.max(1, (H - 28 - y) / pitch);
    detailLimit = Math.max(0, count - rows);
    detailScroll = Math.min(detailScroll, detailLimit);
    detailShown = smooth(Math.min(detailShown, detailLimit), detailScroll);
    int height = rows * pitch;
    clip(x, y, width, height);
    if (detailLimit > 0) {
      int thumb = Math.max(16, height * rows / count);
      round(x + width - 3, y, 3, height, 1, edge);
      round(x + width - 3, y + (int)((height-thumb)*detailShown/detailLimit), 3, thumb, 1, accent);
    }
  }

  void addons() {
    int x = left + 13, w = lw - 26, r = right + 14, b = rw - 28;
    panel(left, 73, lw, H - 92, "Installed");
    pill("" + extensions.size(), x + w - 34, 83, 34);
    drawField(x, 111, w);
    String q = field.getText().strip().toLowerCase(Locale.ROOT);
    var visible = extensions.stream().filter(e ->
        (e.name() + " " + e.id()).toLowerCase(Locale.ROOT).contains(q)).toList();
    if (visible.isEmpty()) {
      center(extensions.isEmpty() ? "未インストール" : "該当するアドオンなし", x, 161, w, muted);
      panel(right, 73, rw, H - 92, "Addons");
      badgeIcon(8, r, 120);
      text(extensions.isEmpty() ? "アドオンの jar を mods に入れて再起動" : "名前や Mod ID で検索できます",
          r + 42, 131, ink);
      if (extensions.isEmpty())
        action("mods を開く", r, 168, 111, true, () ->
            net.minecraft.util.Util.getOperatingSystem().open(
                net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mods").toFile()));
      else action("検索をクリア", r, 168, 111, false, () -> field.setText(""));
      return;
    }
    Extension ext = visible.stream().filter(e -> e.id().equals(extensionId)).findFirst().orElse(visible.get(0));
    if (!ext.id().equals(extensionId)) {
      extensionId = ext.id();
      detailMode(false);
    }
    int rows = (H - 172) / 48;
    if (q.isEmpty() && previousList != extensions) {
      scroll = Math.min(visible.indexOf(ext), Math.max(0,visible.size()-rows));
      shown = scroll;
      previousList = extensions;
    }
    listStart(x, 145, w, rows, 48, visible.size());
    for (int i=(int)shown; i<Math.min(visible.size(), (int)shown+rows+1); i++) {
      var e = visible.get(i);
      int y = 145 + (int)Math.round((i-shown)*48);
      boolean selected = e == ext;
      round(x, y, w-6, 43, 6, selected ? accent : over(x,y,w-6,43) ? muted : edge);
      round(x+1, y+1, w-8, 41, 5, selected ? mix(card,accent,.17) : mix(card,raised,.5));
      round(x+8,y+8,27,27,6,selected ? accent : raised);
      center(e.id().substring(0,Math.min(2,e.id().length())).toUpperCase(Locale.ROOT),
          x+8,y+17,27,selected ? color(0xffffff,0x101926) : ink);
      title(fit(e.name(), (int)((w-58)*.78)), x+43, y+8, 1);
      text(fit(e.id(), w-57), x+43, y+25, muted);
      hit(x, y, w-6, 43, () -> { extensionId=e.id(); detailMode(false); });
    }
    unclip();
    round(right,73,rw,H-92,8,card);
    title(fit(ext.name(),(int)((b-85)*.64)),r,88,1.22f);
    pill(fit(ext.version(),66),r+b-80,85,80);
    text("操作  " + ext.actions().size() + "     /     モジュール  " + ext.modules().size(),r,110,muted);
    box(r,130,b,1,edge);
    int top=141;
    String name = targets.getOrDefault(ext.id(),"");
    var slot = Accounts.slots.get(name);
    boolean ready = Addons.ready(slot);
    if (!ext.actions().isEmpty() && dark) {
      var online = Accounts.slots.values().stream().filter(Addons::ready).toList();
      if (picking && !online.isEmpty()) {
        title("サブを選択",r,148,1);
        action("戻る",r+b-58,140,58,false,()->detailMode(false));
        detailList(r,176,b,online.size(),40);
        for (int i=(int)detailShown; i<online.size(); i++) {
          int y=176+(int)Math.round((i-detailShown)*40);
          if (y>=clipBottom) break;
          var s=online.get(i);
          boolean active = s == slot;
          round(r,y,b-6,35,5,active ? mix(card,accent,.22) : over(r,y,b-6,35) ? raised : mix(card,raised,.45));
          title(s.user,r+10,y+6,1);
          text(fit(s.control!=null ? s.control.source : s==Accounts.active ? "手動操作中" : "参加中", b-100),r+10,y+20,muted);
          action(active ? "選択中" : "選択",r+b-72,y+5,59,!active,()->{
            targets.put(ext.id(),s.user);
            detailMode(false);
          });
          hit(r,y,b-6,35,()->{ targets.put(ext.id(),s.user); detailMode(false); });
        }
        unclip();
        return;
      }
      picking=false;
      boolean controlled = ready && slot.control!=null;
      round(r,140,b,43,6,mix(card,raised,.5));
      text(controlled ? fit("操作中  /  "+slot.control.source,b-165) : "対象のサブ",r+10,147,muted);
      title(ready ? name : online.isEmpty() ? "参加中のサブなし" : "未選択",r+10,164,1);
      if (controlled) action("停止",r+b-133,149,45,false,()->Controls.clear(slot));
      if (online.isEmpty()) action("Alt Tool",r+b-81,149,73,true,()->{
        page=4; altView=scroll=0; shown=0; input();
      });
      else action(ready ? "変更" : "サブを選択",r+b-81,149,73,!ready,()->detailMode(true));
      top=194;
    } else if (!dark && (!ext.actions().isEmpty() || ext.modules().stream().anyMatch(Addons.Module::advanced))) {
      text("サブ操作や拡張機能は左下で Advanced に切り替え",r,148,muted);
      top=172;
    }
    int actions=dark ? ext.actions().size() : 0;
    var modules=ext.modules().stream().filter(m->dark || !m.advanced()).toList();
    int count=actions+modules.size();
    if (count==0) {
      text("このモードで使える機能はありません",r,top+10,muted);
      return;
    }
    String hoverText = "";
    detailList(r,top,b,count,48);
    for (int i=(int)detailShown; i<count; i++) {
      int y=top+(int)Math.round((i-detailShown)*48);
      if (y>=clipBottom) break;
      boolean isAction=i<actions;
      var a=isAction ? ext.actions().get(i) : null;
      var m=isAction ? null : modules.get(i-actions);
      boolean hot=over(r,y,b-6,43) && (!isAction || ready);
      round(r,y,b-6,43,6,hot ? raised : mix(card,raised,.38));
      title(fit(isAction ? a.label() : m.name(),(int)((b-94)*.8)),r+10,y+7,1);
      String description = isAction ? a.description() : m.description();
      String shortText = fit(description,b-94);
      text(shortText,r+10,y+25,muted);
      if (!description.equals(shortText) && over(r,y,b-6,43) && my>=top && my<clipBottom)
        hoverText = description;
      if (isAction) {
        if (ready) {
          Runnable run=()->note(fit(Addons.invoke(a,name),b));
          action("実行",r+b-71,y+9,56,true,run);
          hit(r,y,b-6,43,run);
        } else {
          round(r+b-71,y+9,56,24,5,edge);
          center("実行",r+b-71,y+17,56,muted);
        }
      } else {
        Runnable change=()->flip("on."+m.name());
        toggle("addon."+m.name(),r+b-48,y+14,on(m.name()),change);
        hit(r,y,b-6,43,change);
      }
    }
    unclip();
    if (!hoverText.isEmpty()) {
      List<String> lines = new ArrayList<>();
      while (!hoverText.isEmpty()) {
        int n = hoverText.length();
        while (n > 1 && Ui.width(hoverText.substring(0,n),8.6f,false) > b-20) n--;
        lines.add(hoverText.substring(0,n));
        hoverText = hoverText.substring(n);
      }
      int height = 14 + lines.size()*13;
      int y = my+height+20 < H ? my+14 : my-height-12;
      round(r,y,b,height,5,ink);
      for (int j=0;j<lines.size();j++) text(lines.get(j),r+10,y+9+j*13,bg);
    }
  }

  int combatTab;
  boolean showLast;
  String editingSub="";
  void modeMark(int x,int y,int index,int c){
    int[][] paths=switch(index){
      case 0 -> new int[][]{{1,1,4,2,15,13},{14,1,11,2,0,13},{1,9,5,13},{10,13,14,9}};
      case 1 -> new int[][]{{3,3,12,3,12,12,3,12,3,3},{8,0,8,5},{8,10,8,15},{0,8,5,8},{10,8,15,8}};
      case 2 -> new int[][]{{6,1,0,7,6,13},{1,7,10,7,14,10,14,14}};
      case 3 -> new int[][]{{1,3,8,0,15,3,14,10,8,15,2,10,1,3},{5,7,7,9,11,5}};
      default -> new int[][]{{0,7,8,0,16,7},{2,6,2,15,14,15,14,6},{6,15,6,9,10,9,10,15}};
    };
    for(int[] a:paths)for(int j=2;j<a.length;j+=2)line(x+a[j-2],y+a[j-1],x+a[j],y+a[j+1],c);
  }
  void combat(){
    int total=lw+rw+10;
    lw=Math.round(total*.27f);
    int mid=left+lw+8,mw=Math.round(total*.245f);
    right=mid+mw+8; rw=left+total-right;
    int x=left+9,w=lw-18,r=right+12,b=rw-24;
    var online=Combat.subs();
    if(!online.contains(Combat.chosen) && !online.isEmpty()){
      Combat.chosen=online.stream().filter(a->a!=Accounts.active).findFirst().orElse(online.get(0));
      editingSub="";
    }
    panel(left,73,lw,H-92,"サブ");
    pill(Combat.live.size()+" / "+online.size()+" 稼働",left+lw-84,83,74);
    int rows=Math.max(1,(H-176)/46);
    listStart(x,114,w,rows,46,online.size());
    for(int i=(int)shown;i<Math.min(online.size(),(int)shown+rows+1);i++){
      var sub=online.get(i);
      int y=114+(int)Math.round((i-shown)*46);
      boolean sel=Combat.chosen==sub;
      var job=Combat.live.get(sub);
      float hp=sub.player.getHealth();
      int col=hp<7?0xf17979:color(0x248465,0x70dcb7);
      round(x,y,w-5,42,6,sel?mix(card,accent,.23):over(x,y,w-5,42)?raised:mix(card,raised,.42));
      if(sel)round(x,y+6,3,30,1,accent);
      title(fit(sub.user,(int)((w-53)*.82)),x+9,y+5,.99f);
      text(Math.round(hp)+" HP",x+w-42,y+6,col);
      String state=sub==Accounts.active?"手動操作中":job==null?Combat.state(sub):job.mode+"  "+job.state();
      text(fit(state,w-22),x+9,y+20,job!=null?ink:muted);
      round(x+9,y+34,w-23,3,1,edge);
      int bar=Math.round((w-23)*Math.min(1,hp/sub.player.getMaxHealth()));
      if(bar>0)round(x+9,y+34,bar,3,1,col);
      hit(x,y,w-5,42,()->{Combat.chosen=sub;editingSub="";combatTab=0;showLast=false;detailMode(false);});
    }
    unclip();
    if(online.isEmpty())text("参加中のサブなし",x+7,126,muted);
    action("全員停止",x,H-53,w,false,Combat::stopAll);
    var s=Combat.chosen;
    if(!Addons.ready(s)){
      panel(mid,73,mw+rw+8,H-92,"サブを参加させよう");
      text("Alt Tool からサブを参加させると、ここで戦い方を選べます",mid+15,124,muted);
      action("Alt Tool を開く",mid+15,151,120,true,()->{page=4;altView=scroll=0;shown=0;input();});
      return;
    }
    String u=s.user;
    if(!u.equals(editingSub)){
      input();field.setMaxLength(16);editingSub=u;field.setText(Combat.drafts.getOrDefault(u,""));
    }
    var f=Combat.live.get(s);
    var mode=f==null?Combat.mode(u):f.mode;
    panel(mid,73,mw,H-92,"モード");
    String[] hints={"操作中の自分と対戦","名前を入力して対戦","攻撃されたら反撃","本体を追って守る","拠点の周りを巡回"};
    for(var m:Combat.Mode.values()){
      int i=m.ordinal(),y=114+i*49+(i>=3?9:0),a=mid+8;
      boolean pick=mode==m;
      if(i==3)box(a,y-7,mw-16,1,edge);
      round(a,y,mw-16,44,6,pick?accent:over(a,y,mw-16,44)?muted:edge);
      round(a+1,y+1,mw-18,42,5,pick?mix(card,accent,.19):mix(card,raised,.35));
      modeMark(a+8,y+14,i,pick?accent:muted);
      title(m.label,a+31,y+8,1);
      text(hints[i],a+31,y+25,pick?ink:muted);
      hit(a,y,mw-16,44,()->{
        if(f!=null){note("停止してからモードを変更");return;}
        combatTab=0;showLast=false;detailMode(false);
        put("duelMode."+u,m.name());save();
      });
    }
    panel(right,73,rw,H-92,fit(u,(int)((b-105)*.72)));
    boolean busy=s==Accounts.active || (s.control!=null && f==null);
    String caption=f!=null?"停止":busy?(s==Accounts.active?"手動操作中":Combat.state(s)):"開始";
    if(busy)pill(fit(caption,74),r+b-85,84,85);
    else action(caption,r+b-85,81,85,true,()->{
      if(f!=null)Combat.stop(s);else Combat.start(s,mode,Combat.drafts.getOrDefault(u,""));
      note(fit(Combat.last,b));
    });
    round(r,114,b,28,5,mix(card,accent,.11));
    round(r+9,125,6,6,3,f==null?muted:0x63dba9);
    text(fit(mode+"   /   "+(f==null?busy?caption:"待機中":f.state()+"   "+f.target),b-28),r+21,124,ink);
    if(mode.security()){
      boolean escort=mode==Combat.Mode.Bodyguard;
      String prefix=Patrol.key(u,mode);
      title(escort?"護衛する本体":"巡回の中心",r,155,1);
      text(fit(escort?Accounts.hostName():Worksite.xyz(f==null?s.player.getBlockPos():f.patrol.home),b-88),r+87,156,ink);
      text(escort?"盾を持たせると本体への矢を防ぎます":"開始時の位置から範囲内を巡回します",r,173,muted);
      slider(prefix+"radius",escort?"護衛範囲（ブロック）":"警戒範囲（ブロック）",r+3,198,b-6,4,32,escort?8:16);
      title("攻撃対象",r,239,1);
      for(int i=0;i<2;i++){
        boolean player=i==0;
        int a=r+i*(b/2+3),width=b/2-3;
        String key=prefix+(player?"players":"mobs");
        boolean on=player?Patrol.players(u,mode):Patrol.mobs(u,mode);
        round(a,257,width,34,6,mix(card,on?accent:raised,on?.15:.5));
        text(player?"プレイヤー":"敵モブ",a+8,270,ink);
        toggle(key,a+width-36,266,on,()->{put(key,!on);save();});
      }
      box(r,304,b,1,edge);
      var names=Trust.names();
      title("信頼ユーザー   "+names.size()+" 人",r,316,1);
      text("*trust add 名前   /   *trust remove 名前",r,335,muted);
      detailList(r,354,b,Math.max(names.size(),1),24);
      if(names.isEmpty())text("未登録",r,358,muted);
      int i=0;
      for(String name:names){
        int y=354+(int)Math.round((i++-detailShown)*24);
        if(y<330 || y>=clipBottom)continue;
        text(name,r+3,y+5,ink);
        int yy=y;
        round(r+b-55,yy,46,19,4,raised);
        center("解除",r+b-55,yy+5,46,ink);
        hit(r+b-55,yy,46,19,()->Trust.command("remove "+name));
      }
      unclip();return;
    }
    if(mode==Combat.Mode.Target && f==null)drawField(r,151,b);
    else text(fit(mode==Combat.Mode.Counter?"最後に攻撃してきたプレイヤーに反撃":"対戦相手   "+(f!=null?f.target:mc().player==null?"未参加":mc().player.getGameProfile().getName()),b),r,159,ink);
    String[] sections={"戦い方","回復","戦績"};
    for(int j=0;j<3;j++){
      int tab=j,col=(b-8)/3;
      button(sections[j],r+j*(col+4),185,col,combatTab==j,()->{combatTab=tab;detailMode(false);});
    }
    if(combatTab==2){
      text(Combat.totals(u),r,226,ink);
      var prev=Combat.recent.get(u);
      if(f!=null && prev!=null)action(showLast?"現在へ":"直近へ",r+b-65,218,65,false,()->showLast=!showLast);
      var stats=f!=null && (!showLast || prev==null)?f:prev;
      int y=249;
      if(stats==null)text("まだ試合記録がありません",r,y,muted);
      else for(String msg:stats.stats()){text(fit(msg,b),r,y,ink);y+=21;}
      return;
    }
    int[] opts=combatTab==0?new int[]{0,3,4,5}:new int[]{1,6,8,2,7,9};
    detailList(r,220,b,opts.length,40);
    for(int i=(int)detailShown;i<opts.length;i++){
      int y=220+(int)Math.round((i-detailShown)*40);
      if(y>=clipBottom)break;
      int idx=opts[i];
      String k=Combat.key(u,idx);
      if(idx<6){
        round(r,y,b-7,35,5,mix(card,raised,.5));
        text(Combat.options[idx],r+10,y+13,ink);
        boolean enabled=Combat.value(u,idx)>=.5;
        toggle(k,r+b-46,y+10,enabled,()->{put("v."+k,enabled?0:1);save();});
      }else slider(k,Combat.options[idx],r+5,y+3,b-17,Combat.min[idx],Combat.max[idx],Combat.def[idx]);
    }
    unclip();
  }

  void accounts() {
    int x = left + 15, w = lw - 30, r = right + 15, b = rw - 30;
    panel(left, 73, lw, H - 92, "保存したサブ");
    action("本体に戻る", x + w - 93, 81, 93, false, () -> Accounts.back());
    var users = new ArrayList<>(Accounts.saved());
    for (String n : Alt.peers.keySet())
      if (!users.contains(n) && !n.equalsIgnoreCase(Accounts.hostName())) users.add(n);
    if (users.isEmpty()) {
      center("右で名前を保存すると、ここに並びます", left, 177, lw, muted);
    }
    int count = (H - 167) / 44;
    listStart(x, 116, w, count, 44, users.size());
    for (int i = (int) shown; i < Math.min(users.size(), (int) shown + count + 1); i++) {
      String name = users.get(i);
      int y = 116 + (int) Math.round((i - shown) * 44);
      var slot = Accounts.slots.get(name);
      boolean bedrock=Bedrock.saved(name);
      var be=Bedrock.connections.get(name);
      boolean external = !bedrock && slot == null && Alt.linked() && Alt.peers.containsKey(name);
      boolean online = bedrock ? be!=null && be.ready : slot != null ? slot.ready() : external && !Alt.peers.get(name).isBlank();
      boolean ms = "ms".equals(cfg.getProperty("alt." + name));
      round(
          x, y, w - 7, 40, 5, chosen.equals(name) ? mix(card, accent, .18) : mix(card, raised, .4));
      title(name, x + 8, y + 6, 1);
      text(
          (bedrock?"Bedrock  ":ms ? "Microsoft  " : "") + (online ? (bedrock && slot==null?"参加中・同期待ち":"参加中") : slot != null || be!=null ? "接続中" : "未参加"),
          x + 8,
          y + 23,
          online ? accent : muted);
      int u = x + w - 156;
      if(bedrock && be!=null && (slot==null || !slot.ready())){
        if(be.ready)action("チャット",u+19,y+8,66,true,()->{chosen=name;view(2);});
        action(be.ready?"退出":"中止",u+90,y+8,53,false,()->be.stop("退出"));
      }else if (external) {
        action(
            online ? "操作" : "本体と同じサーバーへ",
            u + 5,
            y + 8,
            138,
            true,
            () -> run((online ? "*change " : "*join ") + name));
      } else if (online) {
        action("操作", u, y + 8, 44, false, () -> run("*change " + name));
        action(
            "チャット",
            u + 48,
            y + 8,
            52,
            true,
            () -> {
              chosen = name;
              view(2);
            });
        action("退出", u + 104, y + 8, 39, false, () -> run("*leave " + name));
      } else if (slot == null) {
        action(
            (bedrock?!Bedrock.available(name):ms && !Microsoft.available(name)) ? "再認証" : "参加",
            u + 19,
            y + 8,
            66,
            true,
            () -> {
              if(bedrock && !Bedrock.available(name)){view(3);Microsoft.start(true);return;}
              if(bedrock && Bedrock.address().isBlank()){view(3);note("Bedrock の接続先を保存");return;}
              if (ms && !Microsoft.available(name)) {
                Microsoft.start();
                view(1);
                return;
              }
              run("*join " + name);
              note(fit(Alt.status, w));
            });
        action(
            name.equals(removeName) ? "削除確定" : "削除",
            u + 90,
            y + 8,
            53,
            false,
            () -> {
              if (!removeName.equals(name)) {
                removeName = name;
                note("もう一度押すと削除します");
                return;
              }
              removeName = "";
              cfg.remove("alt." + name);
              if(bedrock)Bedrock.forget(name);else Microsoft.forget(name);
              save();
            });
      }
    }
    unclip();
    text(fit(Alt.status.isBlank() ? "参加すると本体と同じワールドに入ります" : Alt.status, w), x, H - 44, muted);
    panel(right, 73, rw, 179, altView == 2 ? "チャット  /  " + chosen : "サブを追加");
    if (altView == 2) {
      drawField(r, 116, b);
      action("戻る", r, 151, 62, false, () -> view(0));
      action(
          "送信",
          r + 68,
          151,
          b - 68,
          true,
          () -> {
            if (Accounts.chat(chosen + " " + field.getText())) field.setText("");
          });
      text("通常のチャットをサーバーに送信", r, 193, muted);
    } else {
      int tab=(b-8)/3;
      button("オフライン",r,106,tab,altView==0,()->view(0));
      button("Microsoft",r+tab+4,106,tab,altView==1,()->view(1));
      button("Bedrock",r+2*tab+8,106,tab,altView==3,()->view(3));
      if (altView == 0) {
        drawField(r, 139, b);
        action(
            "名前を保存",
            r,
            172,
            b,
            true,
            () -> {
              String n = field.getText().strip();
              if (n.equalsIgnoreCase(Accounts.hostName())) {
                note("本体と別の名前を指定");
                return;
              }
              if (!n.matches("[a-zA-Z0-9_]{1,16}")) {
                note("英数字と _ で 1 ～ 16 文字");
                return;
              }
              if (Accounts.saved().stream().anyMatch(n::equalsIgnoreCase)) {
                note("登録済み");
                return;
              }
              run("*offline " + n);
              field.setText("");
              scroll = Accounts.saved().indexOf(n);
            });
        text("保存後、左の「参加」で接続", r, 212, muted);
      } else {
        String code = Microsoft.code;
        boolean pending = Microsoft.busy;
        text(fit(Microsoft.message, b), r, 144, ink);
        if (!pending) {
          action(altView==3?"Bedrock でログイン":"Microsoft でログイン",r,164,b,true,()->Microsoft.start(altView==3));
          text("認証後に名前を保存。参加は左の一覧から", r, 202, muted);
          text("Windows ではログインを暗号化して保存", r, 220, muted);
        } else {
          if (!code.isEmpty()) {
            action("ブラウザで開く", r, 164, b / 2 - 3, true, Microsoft::browse);
            action(code + "  コピー", r + b / 2 + 3, 164, b / 2 - 3, false, () -> copy(code));
          }
          action("キャンセル", r, 202, b, false, Microsoft::cancel);
        }
      }
    }
    if(altView==3){
      panel(right,262,rw,126,"Bedrock 接続先");
      drawField(r,299,b-56);
      action("保存",r+b-50,299,50,true,()->Bedrock.saveAddress(field.getText().strip()));
      text("26.50  /  RakNet  /  UDP",r,335,ink);
      text("本体の近くで同期後、F8 で操作",r,356,muted);
      return;
    }
    panel(right, 262, rw, 126, "接続オプション");
    text("別ウィンドウの Yuru と連携", r, 299, ink);
    toggle("link", r + b - 29, 296, Alt.linked(), () -> flip("link"));
    text("AuthMe 自動登録・ログイン", r, 326, ink);
    toggle("auth", r + b - 29, 323, flag("auth"), () -> flip("auth"));
    text("専用パスワードは .yuru-client に平文保存", r, 354, color(0x914300, 0xffbe80));
  }

  List<String> ores = List.of();
  String query = null;

  void task(String cmd) {
    if (workers.isEmpty()) {
      note("左から作業するキャラを選択");
      return;
    }
    for (String name : workers) run("*bot " + name + " " + cmd);
    note(workers.size() + " 人に指示を送信");
  }

  boolean pairedOres=flag("baritone.pair"), navigate=workTab==3, selectedOnly, pickingMaterial;
  final Set<String> mineTargets=new LinkedHashSet<>(Arrays.asList(cfg.getProperty("baritone.targets",block).split(",")));
  List<java.io.File> designs=List.of();
  boolean validatedTargets;
  long refreshed;
  void persistTargets() {
    put("baritone.targets",String.join(",",mineTargets));
    put("baritone.block",block);
    query=null;
    save();
  }
  Set<String> expanded() {
    Set<String> result=new LinkedHashSet<>(mineTargets);
    result.remove("");
    if(pairedOres) for(String id:mineTargets) {
      String base=id.startsWith("deepslate_")?id.substring(10):id;
      if(base.endsWith("_ore") && Commands.blocks().contains("deepslate_"+base)) {
        result.add(base);result.add("deepslate_"+base);
      }
    }
    return result;
  }
  void mineSelected() {
    String cmd="mine "+String.join(" ",expanded());
    if(expanded().isEmpty()) note("採掘するブロックを選択");
    else if(cmd.length()>500) note("指定が長すぎます。種類を減らしてください");
    else task(cmd);
  }
  void tab(int id) {
    if(id!=workTab) Worksite.preview=null;
    workTab=id; navigate=id==3; pickingMaterial=selectedOnly=false;
    query=null; scroll=0; shown=0; input();
  }
  void rules(int r,int b) {
    text("全員共通  /  次の経路計算から反映",r,119,muted);
    int rows=(H-165)/31;
    listStart(r,140,b,rows,31,Worksite.labels.length);
    for(int i=(int)shown;i<Math.min(Worksite.labels.length,(int)shown+rows+1);i++) {
      int index=i,y=140+(int)Math.round((i-shown)*31);
      round(r,y,b-6,28,5,mix(card,raised,.46));
      text(Worksite.labels[i],r+7,y+10,ink);
      toggle("rule"+i,r+b-42,y+6,Worksite.value(i),()->Worksite.change(index));
    }
    unclip();
  }
  void position(int r,int b,int y,boolean design) {
    var pos=design?Worksite.origin:Worksite.a;
    text((design?"原点   ":"始点   ")+Worksite.xyz(pos),r,y+8,ink);
    action("照準から指定",r+b-79,y,79,false,()->{
      if(design) Worksite.origin=Worksite.aim(true); else Worksite.a=Worksite.aim(false);
      Worksite.preview=null;
    });
    if(!design) {
      text("終点   "+Worksite.xyz(Worksite.b),r,y+37,ink);
      action("照準から指定",r+b-79,y+29,79,false,()->{Worksite.b=Worksite.aim(false);Worksite.preview=null;});
    }
    int width=(b-10)/6;
    for(int i=0;i<6;i++) {
      int axis=i/2,delta=i%2==0?-1:1;
      action("XYZ".substring(axis,axis+1)+(delta<0?"−":"+"),r+i*(width+2),y+(design?29:58),width,false,()->{
        int x=axis==0?delta:0,dy=axis==1?delta:0,z=axis==2?delta:0;
        if(design && Worksite.origin!=null) Worksite.origin=Worksite.origin.add(x,dy,z);
        if(!design) {
          if(Worksite.a!=null) Worksite.a=Worksite.a.add(x,dy,z);
          if(Worksite.b!=null) Worksite.b=Worksite.b.add(x,dy,z);
        }
        Worksite.preview=null;
      });
    }
  }
  void construction(int r,int b,boolean design) {
    if(design) {
      if(System.nanoTime()>refreshed) { designs=Worksite.files(); refreshed=System.nanoTime()+1500000000L; }
      action("フォルダを開く",r,113,b/2-2,false,()->{
        Worksite.folder().mkdirs();
        net.minecraft.util.Util.getOperatingSystem().open(Worksite.folder());
      });
      action("再読込",r+b/2+2,113,b/2-2,false,()->{refreshed=0;scroll=0;shown=0;});
      int rows=Math.max(2,(H-364)/25);
      listStart(r,143,b,rows,25,designs.size());
      if(designs.isEmpty()) text("schematics に設計図を入れてください",r,151,muted);
      for(int i=(int)shown;i<Math.min(designs.size(),(int)shown+rows+1);i++) {
        var f=designs.get(i);
        button(fit(f.getName(),b-19),r,143+(int)((i-shown)*25),b-6,f.getName().equals(Worksite.file),()->{
          Worksite.load(f);
          if(Worksite.origin==null) Worksite.origin=Worksite.aim(true);
        });
      }
      unclip();
      text(fit(Worksite.status.isEmpty()?Worksite.file:Worksite.status,b),r,H-211,ink);
      position(r,b,H-193,true);
      text("原点から +X・+Y・+Z に設置。空気は無視",r,H-129,muted);
    } else {
      button("範囲を掘る",r,116,b/2-2,!Worksite.fill,()->{Worksite.fill=false;Worksite.preview=null;});
      button("敷き詰める",r+b/2+2,116,b/2-2,Worksite.fill,()->{Worksite.fill=true;Worksite.preview=null;});
      text("両端のブロックを順に狙って指定",r,154,muted);
      position(r,b,175,false);
      if(Worksite.fill) {
        String material=net.minecraft.registry.Registries.BLOCK.get(new net.minecraft.util.Identifier(block)).getName().getString();
        action(fit("材料を選ぶ   /   "+material,b-12),r,266,b,false,()->{pickingMaterial=true;query=null;input();});
      } else text("枠内をすべて掘ります",r,274,muted);
    }
    var plan=Worksite.plan(design,block);
    boolean ready=plan!=null && mc().world!=null && plan.valid();
    text(plan==null?"位置を指定してください":ready?"大きさ   "+plan.size():"高さ・境界・範囲サイズを確認",r,H-103,ink);
    boolean checked=ready && plan.equals(Worksite.preview);
    action(checked?"位置を再確認":"位置をプレビュー",r,H-79,b/2-2,!checked,()->{
      if(!ready){note("位置と大きさを確認してください");return;}
      Worksite.preview=plan;close();
    });
    action(checked?(design?"建築開始":Worksite.fill?"設置開始":"採掘開始"):"確認後に開始",r+b/2+2,H-79,b/2-2,checked,()->{
      if(!checked){note("先にプレビューで位置を確認");return;}
      note(Worksite.start(plan,workers));
    });
    if(checked) hitCancel(r,b);
    else text("確認後にメニューを開き直して開始",r,H-42,muted);
  }
  void hitCancel(int r,int b) {
    action("プレビューを消す",r,H-50,b,false,()->Worksite.preview=null);
  }

  void mining() {
    mineTargets.remove("");
    if(!validatedTargets){mineTargets.retainAll(Commands.blocks());validatedTargets=true;}
    Worksite.init();
    int x = left + 15, w = lw - 30, r = right + 15, b = rw - 30;
    panel(left, 73, lw, H - 92, "作業するキャラ");
    List<String> names = new ArrayList<>();
    if (mc().player != null) names.add(Accounts.hostName());
    for (String name : Alt.peers.keySet())
      if (!names.contains(name)
          && (Accounts.slots.containsKey(name)
              ? Accounts.slots.get(name).ready()
              : Alt.linked() && !Alt.peers.get(name).isBlank())) names.add(name);
    String key = "baritone.workers." + Accounts.hostName();
    if (!key.equals(workerKey)) {
      workerKey = key;
      remembered.clear();
      Collections.addAll(remembered, cfg.getProperty(key, "").split(","));
      remembered.remove("");
    }
    workers.clear();
    workers.addAll(names);
    workers.retainAll(remembered);
    action(
        "サブ全員",
        x + w - 120,
        80,
        68,
        false,
        () -> {
          remembered.addAll(names);
          remembered.remove(Accounts.hostName());
          rememberWorkers();
        });
    action(
        "解除",
        x + w - 46,
        80,
        46,
        false,
        () -> {
          remembered.clear();
          rememberWorkers();
        });
    int available = H - 265, count = Math.max(1, available / 24), pitch = available / count;
    workerLimit = Math.max(0, names.size() - count);
    workerScroll = Math.min(workerLimit, workerScroll);
    workerShown = smooth(Math.min(workerShown, workerLimit), workerScroll);
    int first = (int) Math.round(workerShown);
    text(
        workerLimit > 0
            ? (first + 1) + "-" + (first + count) + " / " + names.size()
            : names.size() + " 人",
        x + 83,
        88,
        muted);
    int width = w - (workerLimit > 0 ? 7 : 0), height = count * pitch;
    clip(x, 114, w, height);
    if (workerLimit > 0) {
      int thumb = Math.max(15, height * count / names.size());
      round(x + w - 4, 114, 3, height, 1, edge);
      round(
          x + w - 4,
          114 + (int) ((height - thumb) * workerShown / workerLimit),
          3,
          thumb,
          1,
          accent);
    }
    for (int i = (int) workerShown;
        i < Math.min(names.size(), (int) workerShown + count + 1);
        i++) {
      String name = names.get(i);
      int y = 114 + (int) Math.round(pitch * (i - workerShown)), mid = y + (pitch - 3) / 2;
      boolean selected = remembered.contains(name);
      round(
          x,
          y,
          width,
          pitch - 3,
          5,
          selected
              ? mix(card, accent, .25)
              : over(x, y, width, pitch - 3) ? raised : mix(card, raised, .4));
      round(x + 8, mid - 6, 12, 12, 3, selected ? accent : muted);
      if (selected) {
        line(x + 10, mid, x + 13, mid + 3, card);
        line(x + 13, mid + 3, x + 18, mid - 3, card);
      } else round(x + 9, mid - 5, 10, 10, 2, card);
      boolean main = name.equalsIgnoreCase(Accounts.hostName());
      text(fit(name + (main ? "  (本体)" : ""), width - 119), x + 27, mid - 4, ink);
      text(
          fit(Jobs.states.getOrDefault(name, main ? Jobs.state() : "待機中"), 80),
          x + width - 85,
          mid - 4,
          muted);
      hit(
          x,
          y,
          width,
          pitch - 3,
          () -> {
            if (!remembered.remove(name)) remembered.add(name);
            rememberWorkers();
          });
    }
    unclip();
    if (names.size() < 2) text("Alt Tool でサブを参加させると追加されます", x, 163, muted);
    int y = H - 147;
    int extra = (w - 10) / 3;
    action(
        "ここに呼ぶ",
        x,
        y + 80,
        extra,
        false,
        () -> {
          if (mc().player != null) {
            var pos = mc().player.getBlockPos();
            task("goto " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
          }
        });
    action("農作業", x + extra + 5, y + 80, extra, false, () -> task("farm"));
    action("探索", x + 2 * extra + 10, y + 80, extra, false, () -> task("explore"));
    if(workTab==1 || workTab==2) {
      text(workers.size()+" 人   /   "+(workTab==1?"範囲作業":"設計図の建築"),x,y,ink);
      text("右で位置を確認してから開始",x,y+28,muted);
    } else {
    text(workers.size()+" 人   /   採掘対象 "+mineTargets.size()+" 種",x,y,ink);
    text("深層鉱石も含む",x+w-111,y,muted);
    toggle("pair",x+w-29,y-3,pairedOres,()->{put("baritone.pair",pairedOres=!pairedOres);save();});
    action("採掘開始",x,y+21,w-170,true,this::mineSelected);
    action("回収",x+w-164,y+21,62,false,()->note(Delivery.begin(workers,expanded())));
    text("分散採掘",x+w-87,y+29,ink);
    toggle("distributedMine",x+w-29,y+25,Mining.enabled(),()->{
      flip("baritone.sharedTargets");Mining.reset();save();
    });
    }
    int d = (w - 10) / 3;
    action("一時停止", x, y + 51, d, false, () -> task("pause"));
    action("再開", x + d + 5, y + 51, d, false, () -> task("resume"));
    action("停止", x + 2 * d + 10, y + 51, d, false, () -> task("stop"));
    round(right,73,rw,H-92,8,card);
    String[] tabs={"採掘","範囲","設計図","移動","ルール"};
    for(int i=0;i<tabs.length;i++) {
      int id=i,cell=(b+3)/5;
      button(tabs[i],r+i*cell,81,cell-3,workTab==id,()->tab(id));
    }
    if(workTab==4){rules(r,b);return;}
    if((workTab==1 && !pickingMaterial)||workTab==2){construction(r,b,workTab==2);return;}
    if (navigate) {
      drawField(r, 116, b);
      action(
          "現在地を入力",
          r,
          148,
          b / 2 - 3,
          false,
          () -> {
            if (mc().player != null) {
              var pos = mc().player.getBlockPos();
              field.setText(pos.getX() + " " + pos.getY() + " " + pos.getZ());
            }
          });
      action(
          "貼り付け",
          r + b / 2 + 3,
          148,
          b / 2 - 3,
          false,
          () -> field.setText(client.keyboard.getClipboard().strip()));
      action(
          "選んだキャラを移動",
          r,
          184,
          b,
          true,
          () -> {
            var coords = field.getText().strip().split("[,、\\s]+");
            if (coords.length != 3) {
              note("X Y Z の順に整数を入力");
              return;
            }
            try {
              int a = Integer.parseInt(coords[0]),
                  h = Integer.parseInt(coords[1]),
                  z = Integer.parseInt(coords[2]);
              task("goto " + a + " " + h + " " + z);
            } catch (NumberFormatException ex) {
              note("座標は整数で入力");
            }
          });
      box(r, 228, b, 1, edge);
      title("本体を追いかける", r, 246, 1.05f);
      text("選んだサブが本体に追従します", r, 268, muted);
      action(
          "追従を開始",
          r,
          292,
          b,
          false,
          () -> {
            if (workers.contains(Accounts.hostName())) {
              note("サブだけを選択");
              return;
            }
            task("follow player " + Accounts.hostName());
          });
      return;
    }
    drawField(r, 113, b);
    if(pickingMaterial) action("範囲に戻る",r,142,b,false,()->tab(1));
    else {
      button(selectedOnly?"すべて表示":"選択中  "+mineTargets.size(),r,142,b/2-2,selectedOnly,()->{selectedOnly=!selectedOnly;query=null;});
      action("選択を解除",r+b/2+2,142,b/2-2,false,()->{mineTargets.clear();persistTargets();});
    }
    String q = field.getText().strip().toLowerCase(Locale.ROOT);
    if (!q.equals(query)) {
      query = q;
      ores =
          Commands.blocks().stream()
              .filter(k -> !selectedOnly || mineTargets.contains(k))
              .filter(
                  k ->
                      k.contains(q)
                          || net.minecraft.registry.Registries.BLOCK
                              .get(new net.minecraft.util.Identifier(k))
                              .getName()
                              .getString()
                              .toLowerCase(Locale.ROOT)
                              .contains(q))
              .sorted(
                  Comparator.comparingInt(
                      k ->
                          k.equals("diamond_ore")
                              ? 0
                              : k.equals("deepslate_diamond_ore")
                                  ? 1
                                  : k.equals("ancient_debris") ? 2 : k.endsWith("_ore") ? 3 : 4))
              .toList();
      shown = scroll = 0;
    }
    int rows = (H - 195) / 31;
    listStart(r, 172, b, rows, 31, ores.size());
    if (ores.isEmpty()) text("一致するブロックがありません", r, 183, muted);
    for (int i = (int) shown; i < Math.min(ores.size(), (int) shown + rows + 1); i++) {
      String k = ores.get(i);
      var a = net.minecraft.registry.Registries.BLOCK.get(new net.minecraft.util.Identifier(k));
      int yy = 172 + (int) Math.round((i - shown) * 31);
      round(
          r,
          yy,
          b - 6,
          28,
          5,
          (pickingMaterial?k.equals(block):mineTargets.contains(k))
              ? mix(card, accent, .3)
              : over(r, yy, b - 6, 28) ? raised : mix(card, raised, .32));
      if (alpha > .4) g.drawItem(new net.minecraft.item.ItemStack(a), r + 6, yy + 6);
      text(fit(a.getName().getString(), b - 56), r + 31, yy + 5, ink);
      text(fit(k, b - 56), r + 31, yy + 16, muted);
      if(!pickingMaterial && mineTargets.contains(k)) text("✓",r+b-21,yy+9,ink);
      hit(r,yy,b-6,28,()->{
            if(pickingMaterial){block=k;Worksite.preview=null;tab(1);}
            else if(!mineTargets.remove(k)) mineTargets.add(k);
            persistTargets();
          });
    }
    unclip();
  }

  List<String> files;
  Map<String, String> preview;
  int previewPage;
  String confirm = "";

  boolean savedPreview;

  @Override
  public void filesDragged(List<java.nio.file.Path> paths) {
    if (page != 7) return;
    if (paths.size() != 1) {
      note("JSON を 1 件ずつドロップ");
      return;
    }
    try {
      var file = paths.get(0);
      preview = Profiles.parse(Profiles.readFile(file));
      savedPreview = false;
      previewPage = 0;
      confirm = "";
      configName = file.getFileName().toString();
      field.setText(configName.substring(0, configName.length() - 5));
      note("内容を確認してから適用");
    } catch (Exception ex) {
      preview = null;
      note("この JSON は読み込めません");
    }
  }

  void preview(String name) {
    try {
      String data = name == null ? client.keyboard.getClipboard() : Profiles.read(name);
      preview = Profiles.parse(data);
      savedPreview = name != null;
      previewPage = 0;
      configName = name == null ? "クリップボード" : name;
      confirm = "";
      if (name != null) field.setText(name);
    } catch (Exception e) {
      preview = null;
      note("この JSON は読み込めません");
    }
  }

  void configs() {
    int x = left + 15, w = lw - 30, r = right + 15, b = rw - 30;
    if (files == null) files = Profiles.names();
    panel(left, 73, lw, H - 92, "保存した設定");
    action(
        "フォルダを開く",
        x + w - 142,
        80,
        94,
        false,
        () -> {
          try {
            java.nio.file.Files.createDirectories(Profiles.dir);
            net.minecraft.util.Util.getOperatingSystem().open(Profiles.dir.toFile());
          } catch (Exception e) {
            note("フォルダを開けません");
          }
        });
    action("更新", x + w - 44, 80, 44, false, () -> files = null);
    drawField(x, 115, w - 95);
    String displayName = field.getText().strip();
    action(
        confirm.equals(displayName) && !displayName.isBlank() ? "上書き確定" : "現在値を保存",
        x + w - 90,
        115,
        90,
        true,
        () -> {
          try {
            String name = field.getText().strip();
            if (Profiles.names().contains(name) && !name.equals(confirm)) {
              confirm = name;
              note("もう一度押すと上書きします");
              return;
            }
            Profiles.write(name, Profiles.json(), name.equals(confirm));
            files = Profiles.names();
            preview(name);
            note("保存しました");
          } catch (Exception e) {
            note(
                e instanceof IllegalArgumentException
                    ? "名前は文字・数字・空白・_・- で 1 ～ 48 文字"
                    : "ファイルを書き込めません");
          }
        });
    if (files.isEmpty()) text("名前を付けて、今の設定を保存", x, 163, muted);
    int rows = (H - 188) / 32;
    listStart(x, 155, w, rows, 32, files.size());
    for (int i = (int) shown; i < Math.min(files.size(), (int) shown + rows + 1); i++) {
      String n = files.get(i);
      int y = 155 + (int) Math.round((i - shown) * 32);
      action(
          fit(n + ".json", w - 29),
          x,
          y,
          w - 8,
          n.equals(configName) && preview != null,
          () -> preview(n));
    }
    unclip();
    panel(right, 73, rw, H - 92, "共有と読み込み");
    action("現在の JSON をコピー", r, 111, b, false, () -> copy(Profiles.json()));
    action("コピーした JSON を確認", r, 141, b, false, () -> preview(null));
    text("Combat 設定にはサブ名が含まれます", r, 176, muted);
    box(r, 198, b, 1, edge);
    if (preview != null) {
      title(fit(configName, b - 12), r, 211, 1);
      var enabled =
          mods.keySet().stream().filter(n -> "true".equals(preview.get("on." + n))).toList();
      text("オンになる設定   " + enabled.size() + " 件", r, 232, ink);
      var visible = new ArrayList<String>();
      String line = "";
      for (var module : enabled) {
        String next = line.isEmpty() ? module : line + ", " + module;
        if (Ui.width(next, 8.6f, false) > b) {
          visible.add(line);
          line = module;
        } else line = next;
      }
      visible.add(line);
      int pages = (visible.size() + 1) / 2;
      if (pages > 1) {
        action(
            "前",
            r + b - 86,
            221,
            27,
            false,
            () -> previewPage = Math.floorMod(previewPage - 1, pages));
        center((previewPage + 1) + "/" + pages, r + b - 58, 229, 30, muted);
        action("次", r + b - 27, 221, 27, false, () -> previewPage = (previewPage + 1) % pages);
      }
      for (int j = 0; j < 2 && previewPage * 2 + j < visible.size(); j++)
        text(visible.get(previewPage * 2 + j), r, 249 + j * 14, muted);
      text("Advanced 専用機能は Standard では停止", r, 281, muted);
      action(
          "この設定を適用",
          r,
          H - 113,
          b,
          true,
          () -> {
            Profiles.apply(preview);
            note("設定を適用しました");
          });
    } else {
      text("左から設定を選ぶか、ここに", r, 221, muted);
      text("JSON ファイルをドロップ", r, 240, ink);
    }
    if (preview != null && savedPreview)
      action(listen == 4 ? "キーを押す" : "キーに登録", r, H - 80, b / 2 - 3, false, () -> listen = 4);
    if (Profiles.undo != null)
      action(
          "元に戻す",
          r + b / 2 + 3,
          H - 80,
          b / 2 - 3,
          false,
          () -> {
            Profiles.apply(Profiles.undo);
            Profiles.undo = null;
            note("元に戻しました");
          });
  }

  void about() {
    int x = left + 15, r = right + 15, w = lw - 30, b = rw - 30;
    int total = lw + rw + 10;
    round(left, 73, total, 91, 8, mix(card, accent, .09));
    logo(x + 3, 90, 56);
    title("Yuru Client", x + 76, 96, 1.72f);
    text("Minecraft Java Edition   /   Fabric", x + 76, 126, muted);
    pill("v0.8.5-beta.3", right + rw - 92, 94, 74);
    action(
        "バージョンをコピー",
        right + rw - 137,
        123,
        120,
        false,
        () -> copy("Yuru Client 0.8.5-beta.3 / Fabric 1.20.4"));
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
    action("Addons  " + Addons.loaded.size(), r + b - 92, 181, 92, false,
        this::openExtensions);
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
    if ((page == 8 || page == 9) && x / scale >= right) {
      detailScroll = Math.max(0, Math.min(detailLimit, detailScroll - (int)Math.signum(dy)));
      return true;
    }
    if (page == 6 && x / scale < right) {
      workerScroll = Math.max(0, Math.min(workerLimit, workerScroll - (int) Math.signum(dy)));
      return true;
    }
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
      if (k == 257 && page == 4 && altView == 2) {
        if (Accounts.chat(chosen + " " + field.getText())) field.setText("");
      } else if (k == 256 || k == 257) field.setFocused(false);
      else field.keyPressed(k, scan, mods);
      return true;
    }
    if (page == 8 && picking && k == 256) { detailMode(false); return true; }
    if (k == menu() || k == 256) {
      close();
      return true;
    }
    return false;
  }
}
