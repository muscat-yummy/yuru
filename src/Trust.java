package yuru;

import static yuru.Y.*;
import java.util.*;

final class Trust {
  static final String KEY="guard.trusted";
  static Set<String> names() {
    Set<String> result=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    for(String n:cfg.getProperty(KEY,"").split(",")) if(!n.isBlank()) result.add(n);
    return result;
  }
  static boolean friendly(String name) {
    return name.equalsIgnoreCase(Accounts.hostName()) || Accounts.slots.containsKey(name) || names().contains(name)
        || Bedrock.connections.values().stream().anyMatch(be->name.equalsIgnoreCase(be.sim.mirrorName));
  }
  static void command(String arg) {
    String[] a=arg.strip().split("\\s+");
    Set<String> users=names();
    if(a.length==1 && a[0].equalsIgnoreCase("list")) {
      say(users.isEmpty()?"信頼ユーザーは未登録":"信頼ユーザー  "+String.join(", ",users));return;
    }
    if(a.length!=2 || !a[1].matches("[A-Za-z0-9_]{1,16}") ||
        !(a[0].equalsIgnoreCase("add") || a[0].equalsIgnoreCase("remove"))) {
      say("*trust add 名前 / *trust remove 名前 / *trust list");return;
    }
    boolean add=a[0].equalsIgnoreCase("add");
    if(!(add?users.add(a[1]):users.remove(a[1]))) {say(add?"登録済み":"未登録");return;}
    put(KEY,String.join(",",users)); save();
    say(a[1]+(add?" を信頼ユーザーに追加":" の信頼設定を解除"));
  }
}
