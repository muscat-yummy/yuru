package yuru;

import static yuru.Y.*;
import net.minecraft.util.Hand;
import yuru.api.YuruAddon.Control;

final class Dance {
  static boolean dancing(Accounts.Slot s){
    return s.control!=null && s.control.source.equals("Dance");
  }
  static void command(String arg){
    if(!dark){say("Advanced で使用できます");return;}
    var all=Combat.subs();
    var current=all.stream().filter(Dance::dancing).toList();
    if(arg.equalsIgnoreCase("stop") || arg.isBlank() && !current.isEmpty()){
      current.forEach(Controls::clear);
      say("ダンス終了  "+current.size()+" 人"); return;
    }
    if(!arg.isBlank() && !arg.equalsIgnoreCase("start")){say("*dance / *dance stop");return;}
    int start=ticks;
    for(var s:all){
      if(s==Accounts.active || s.control!=null || s.player.isSpectator() || !s.player.isAlive()
          || Delivery.jobs.containsKey(s)) continue;
      if(Accounts.scope(s,()->s.bot.getPathingBehavior().isPathing() || s.bot.getMineProcess().isActive()
          || Jobs.paused || s.bot.getPathingControlManager().mostRecentInControl().filter(x->x.isActive()).isPresent())) continue;
      float yaw=s.player.getYaw();
      Controls.start(s,"Dance",c->step(s,c,yaw,start));
    }
    long n=all.stream().filter(Dance::dancing).count();
    say(n==0?"待機中のサブがいません":"ダンス中  "+n+" 人   /   *dance stop");
  }
  static void step(Accounts.Slot s,Control c,float yaw,int start){
    var team=Combat.subs().stream().filter(Dance::dancing).toList();
    int i=team.indexOf(s), n=team.size();
    if(i<0) return;
    int t=Math.floorMod(ticks-start,80);
    int offset=n<3?0:n<=4?i*5:i*32/n;
    int beat=Math.floorMod(t-offset,80);
    int sign=i%2==0?1:-1;
    double swing=Math.sin(beat*Math.PI/10);
    float turn=(float)(n==1?(t<40?t*9:45*swing):
        n==2?sign*68*swing:n<=4?sign*40*swing:
        t<40?60*swing:sign*9*(t-40));
    boolean jump=beat==0 || (n==2?beat==40:t==60);
    boolean squat=!jump && (beat%20>=11 && beat%20<17);
    c.look(yaw+turn,(float)(swing*28));
    c.move(0,0,jump,squat,false);
    if(beat%10==0) s.player.swingHand((beat/10+i)%2==0?Hand.MAIN_HAND:Hand.OFF_HAND);
  }
}
