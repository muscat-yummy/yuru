package yuru;

import static yuru.Y.*;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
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
    if(current.isEmpty()) epoch=ticks;
    var viewer=Accounts.root.player.getPos();
    for(var s:all){
      if(s==Accounts.active || s.control!=null || s.player.isSpectator() || !s.player.isAlive()
          || Delivery.jobs.containsKey(s)) continue;
      if(Accounts.scope(s,()->s.bot.getPathingBehavior().isPathing() || s.bot.getMineProcess().isActive()
          || Jobs.paused || s.bot.getPathingControlManager().mostRecentInControl().filter(x->x.isActive()).isPresent())) continue;
      var origin=s.player.getPos();
      var dir=viewer.subtract(origin);
      float yaw=dir.horizontalLength()<.1?s.player.getYaw():(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
      Controls.start(s,"Dance",c->step(s,c,yaw,origin));
    }
    long n=all.stream().filter(Dance::dancing).count();
    say(n==0?"待機中のサブがいません":"ダンス中  "+n+" 人   /   *dance stop");
  }
  static int epoch;
  static boolean safe(Accounts.Slot s,Vec3d pos){
    for(double x:new double[]{-.28,.28}) for(double z:new double[]{-.28,.28}){
      BlockPos tile=BlockPos.ofFloored(pos.add(x,0,z));
      if(!Patrol.stand(s,tile)) return false;
    }
    return true;
  }
  static void step(Accounts.Slot s,Control c,float yaw,Vec3d origin){
    var team=Combat.subs().stream().filter(Dance::dancing).toList();
    int i=team.indexOf(s), n=team.size();
    if(i<0) return;
    int t=Math.floorMod(ticks-epoch,160);
    int sign=(i%2==0?1:-1);
    int delay=n<3?0:Math.min(18,i*20/n);
    int wave=Math.floorMod(t-delay,160);
    double phase=t*Math.PI/20, side=0, depth=0, turn=0, pitch=0;
    boolean jump=false, crouch=false;
    if(t<40){
      // Step-touch with a body dip on the second half of each beat.
      side=sign*1.28*Math.sin(phase);
      depth=n>=3?.45*Math.sin(2*phase+2*Math.PI*i/n):0;
      turn=-sign*36*Math.sin(phase);
      crouch=t%20>=9 && t%20<14;
      pitch=crouch?21:-8;
    } else if(t<80){
      double a=(t-40)*Math.PI/20;
      if(n==1){side=1.12*Math.sin(a);depth=.85*(1-Math.cos(a));}
      else if(n==2){side=sign*.6*(1-Math.cos(a));depth=sign*.95*Math.sin(a);}
      else {
        double angle=i*2*Math.PI/n;
        double spread=Math.sin(a/2)*(n>=5?1.65:1.15);
        side=spread*Math.cos(angle);depth=spread*Math.sin(angle);
      }
      turn=sign*9*(t-40);pitch=-22*Math.sin(a);
      jump=t==49 || t==69;
    } else if(t<120){
      int beat=wave-80;
      if(beat>=0 && beat<21){
        double arc=Math.sin(beat*Math.PI/21);
        depth=arc*(n==2?sign:1)*1.1;
        turn=sign*arc*72;
        pitch=-35*arc;
        crouch=beat<4; jump=beat==4;
      } else {crouch=true;pitch=20;}
    } else {
      double a=(t-120)*Math.PI/20;
      side=sign*Math.sin(2*a)*.95;
      depth=.64*Math.sin(a);
      turn=sign*(t-120)*18;
      pitch=16*Math.cos(2*a);
      jump=t==120 || t==140;
      crouch=t>=153;
    }
    double rad=Math.toRadians(yaw);
    Vec3d goal=origin.add(side*Math.cos(rad)-depth*Math.sin(rad),0,
        side*Math.sin(rad)+depth*Math.cos(rad));
    var b=s.player;
    c.look((float)(yaw+turn),(float)pitch);
    Vec3d diff=goal.subtract(b.getPos());
    double dist=diff.horizontalLength();
    if(b.getPos().distanceTo(origin)>5 || Math.abs(b.getY()-origin.y)>1.6){
      Controls.clear(s);return;
    }
    float forward=0,left=0;
    if(dist>.09){
      var step=new Vec3d(diff.x,0,diff.z).normalize();
      var feet=new Vec3d(b.getX(),origin.y,b.getZ());
      if(safe(s,feet.add(step.multiply(.4))) && safe(s,feet.add(step.multiply(jump?1.35:.87)))){
        double facing=Math.toRadians(b.getYaw());
        double speed=Math.min(1,dist*2.4);
        forward=(float)((step.z*Math.cos(facing)-step.x*Math.sin(facing))*speed);
        left=(float)((step.x*Math.cos(facing)+step.z*Math.sin(facing))*speed);
      } else {jump=false;crouch=true;}
    }
    c.move(forward,left,jump && b.isOnGround(),crouch,false);
    if(t==10 || t==30 || t==120 || wave==84) b.swingHand(t==30?Hand.OFF_HAND:Hand.MAIN_HAND);
  }
}
