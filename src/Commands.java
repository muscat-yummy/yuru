package yuru;

import static yuru.Y.*;

import java.util.*;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.registry.Registries;

public final class Commands {
  static final String normal =
      "toggle on off active config preset bind unbind mark coords mode money help";
  static final String advanced = " offline join leave change chat alts bot pvp trust dance line";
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
      case "trust" -> {
        if(!dark) break;
        int next=input.indexOf(' ',start);
        if(next<0) choices.addAll(List.of("add ","remove ","list"));
        else {
          String op=input.substring(start,next);
          start=next+1;
          if(op.equalsIgnoreCase("remove")) choices.addAll(Trust.names());
          if(op.equalsIgnoreCase("add") && mc().getNetworkHandler()!=null)
            for(var p:mc().getNetworkHandler().getPlayerList())
              if(!Trust.friendly(p.getProfile().getName())) choices.add(p.getProfile().getName());
        }
      }
      case "line" -> { if(dark) choices.add("stop"); }
      case "dance" -> { if(dark) choices.addAll(List.of("start","stop")); }
      case "pvp" -> {
        if (!dark) break;
        int next=input.indexOf(' ',start);
        if (next<0) {
          choices.addAll(List.of("duel ","guard ","bodyguard ","alsok ","stop ","stats ","status "));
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
            if(cmd.equals("chat") || cmd.equals("leave"))
              for(var be:Bedrock.connections.values())if(be.ready || cmd.equals("leave"))choices.add(be.user+suffix);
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

  public static Suggestions suggestions(String text,int cursor) {
    String input=text.substring(0,cursor);
    var matches=complete(input);
    int start=Math.max(input.lastIndexOf(' '),input.lastIndexOf(','))+1;
    while(start>0) {
      String prefix=input.substring(0,start);
      if(matches.stream().allMatch(x->x.startsWith(prefix))) break;
      start=input.lastIndexOf(' ',start-2)+1;
    }
    var builder=new SuggestionsBuilder(input,start);
    for(String match:matches) builder.suggest(match.substring(start));
    return builder.build();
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
