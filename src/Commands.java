package yuru;

import static yuru.Y.*;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.Registries;

public final class Commands {
  static final String normal =
      "toggle on off active config preset bind unbind mark coords mode money help";
  static final String advanced = " offline join leave change chat alts bot pvp";
  static String last = "";
  static java.lang.ref.WeakReference<Object> previous = new java.lang.ref.WeakReference<>(null);
  static int index;
  static List<String> list = List.of();
  static List<String> blocks;

  static List<String> blocks() {
    if (blocks == null)
      blocks =
          Registries.BLOCK.getIds().stream()
              .filter(
                  i ->
                      i.getNamespace().equals("minecraft")
                          && Registries.BLOCK.get(i).asItem() != net.minecraft.item.Items.AIR)
              .map(i -> i.getPath())
              .sorted()
              .toList();
    return blocks;
  }

  static List<String> complete(String input) {
    int separator = input.lastIndexOf(';');
    if (separator > 0
        && !input.startsWith("*chat ")
        && input.substring(separator + 1).stripLeading().startsWith("*")) {
      int offset = input.indexOf('*', separator + 1);
      return complete(input.substring(offset)).stream()
          .map(x -> input.substring(0, offset) + x)
          .toList();
    }
    int start = input.indexOf(' ') + 1;
    String cmd = start == 0 ? "" : input.substring(1, start - 1).toLowerCase(Locale.ROOT);
    List<String> choices = new ArrayList<>();
    switch (cmd) {
      case "" -> {
        for (String a : (normal + (dark ? advanced : "")).split(" ")) choices.add("*" + a + " ");
      }
      case "on", "off", "toggle" -> {
        start = Math.max(start, input.lastIndexOf(',') + 1);
        while (start < input.length() && input.charAt(start) == ' ') start++;
        for (var m : mods.values()) if (dark || !m.advanced()) choices.add(m.name());
      }
      case "pvp" -> {
        if (!dark) break;
        int next=input.indexOf(' ',start);
        if (next<0) {
          choices.addAll(List.of("duel ","guard ","stop ","stats ","status "));
          if (mc().world!=null)
            for (var p:mc().world.getPlayers()) choices.add(p.getGameProfile().getName()+" ");
          for (var s:Combat.subs())
            for (var p:s.world.getPlayers()) choices.add(p.getGameProfile().getName()+" ");
        } else {
          if (input.substring(start,next).equalsIgnoreCase("stop")) choices.add("all");
          start=next+1;
          for (var s:Combat.subs()) choices.add(s.user);
        }
      }
      case "config" -> {
        if (input.startsWith("*config load ")) {
          start = input.indexOf(' ', start) + 1;
          choices.addAll(Profiles.names());
        } else choices.addAll(List.of("save ", "load ", "list", "undo"));
      }
      case "preset" -> {
        if (input.startsWith("*preset load ") || input.startsWith("*preset delete ")) {
          start = input.indexOf(' ', start) + 1;
          for (String k : cfg.stringPropertyNames())
            if (k.startsWith("preset.")) choices.add(k.substring(7));
        } else choices.addAll(List.of("save ", "load ", "delete ", "list"));
      }
      case "mark" -> choices.add("clear");
      case "unbind" -> {
        for (String k : cfg.stringPropertyNames())
          if (k.startsWith("key.")) choices.add(k.substring(4));
      }
      case "bot", "change", "chat", "join", "leave" -> {
        if (!dark) break;
        int next = input.indexOf(' ', start);
        if (next < 0) {
          String suffix = cmd.equals("chat") || cmd.equals("bot") ? " " : "";
          if (cmd.equals("bot")) choices.add("all ");
          if (cmd.equals("join")) choices.addAll(Accounts.saved());
          else {
            for (String n : Alt.peers.keySet())
              if (!n.equalsIgnoreCase(Accounts.hostName()) || cmd.equals("change"))
                choices.add(n + suffix);
            if (cmd.equals("bot")) choices.add(Accounts.hostName() + suffix);
          }
        } else if (cmd.equals("bot")) {
          start = next + 1;
          if (input.startsWith("mine ", start)) {
            start = input.lastIndexOf(' ') + 1;
            choices.addAll(blocks());
          } else
            choices.addAll(
                List.of(
                    "mine ",
                    "pause",
                    "resume",
                    "stop",
                    "status",
                    "goto ",
                    "follow players",
                    "explore",
                    "farm",
                    "come"));
        }
      }
    }
    String prefix = input.substring(0, start),
        query = input.substring(start).toLowerCase(Locale.ROOT);
    return choices.stream()
        .distinct()
        .filter(x -> x.toLowerCase(Locale.ROOT).contains(query))
        .sorted(Comparator.comparing(x -> !x.toLowerCase(Locale.ROOT).startsWith(query)))
        .limit(80)
        .map(x -> prefix + x)
        .filter(x -> !x.equals(input))
        .toList();
  }

  public static boolean suggest(
      net.minecraft.client.gui.screen.ChatScreen screen, DrawContext g, int key, boolean shift) {
    for (var child : screen.children())
      if (child instanceof net.minecraft.client.gui.widget.TextFieldWidget field) {
        String in = field.getText();
        if (!in.startsWith("*") || field.getCursor() != in.length()) return false;
        if (previous.get() != field || !last.equals(in)) {
          previous = new java.lang.ref.WeakReference<>(field);
          last = in;
          list = complete(in);
          index = 0;
        }
        if (list.isEmpty()) return false;
        if (key == 258 && !shift) {
          field.setText(list.get(index));
          return true;
        }
        if (key == 265 || key == 264 || key == 258) {
          index = Math.floorMod(index + (key == 265 || shift ? -1 : 1), list.size());
          return true;
        }
        if (g != null) {
          int first = index / 5 * 5;
          for (int i = first; i < Math.min(first + 5, list.size()); i++) {
            int y = screen.height - 29 - (Math.min(first + 5, list.size()) - 1 - i) * 12;
            String label = list.get(i) + (i == index ? "   [Tab]" : "");
            g.fill(
                3,
                y - 2,
                Math.min(screen.width - 3, 12 + mc().textRenderer.getWidth(label)),
                y + 10,
                i == index ? 0xf036506e : 0xdf121921);
            g.drawTextWithShadow(mc().textRenderer, label, 6, y, i == index ? 0xbde2ff : 0xffffff);
          }
        }
      }
    return false;
  }

  static String active() {
    return String.join(",", mods.keySet().stream().filter(Y::on).toList());
  }

  static void preset(String arg) {
    String[] a = arg.split(" ", 2);
    if (arg.equals("list")) {
      say(
          String.join(
              "  ",
              cfg.stringPropertyNames().stream()
                  .filter(k -> k.startsWith("preset."))
                  .map(k -> k.substring(7))
                  .sorted()
                  .toList()));
      return;
    }
    if (a.length != 2 || a[1].isBlank()) {
      say("*preset save 名前 / load 名前 / list");
      return;
    }
    String key = "preset." + a[1];
    switch (a[0]) {
      case "save" -> put(key, active());
      case "delete" -> cfg.remove(key);
      case "load" -> {
        if (!cfg.containsKey(key)) {
          say("未保存");
          return;
        }
        var names = Arrays.asList(cfg.getProperty(key).split(","));
        for (var m : mods.values())
          if (dark || !m.advanced()) put("on." + m.name(), names.contains(m.name()));
      }
      default -> {
        say("*preset save / load / delete / list");
        return;
      }
    }
    say(arg);
  }
}
