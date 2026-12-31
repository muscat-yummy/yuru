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
    var host=Accounts.root;
    if(host==null || !host.ready()) return;
    var team=new Dance();
    for(var member:all){
      if(member.world.getRegistryKey()!=host.world.getRegistryKey()) continue;
      if(!dancing(member) && !LineUp.idle(member))continue;
      team.origins.put(member,member.player.getPos());
      team.order.add(member);
    }
    if(team.order.isEmpty()){say("待機中のサブがいません");return;}
    team.arrange(host.player.getPos());
    for(var member:team.order){
      if(dancing(member))Controls.clear(member);
      Controls.start(member,"Dance",c->team.step(member,c));
    }
    long n=team.order.stream().filter(Dance::dancing).count();
    say("ダンス中  "+n+" 人   /   *dance stop");
  }

  final int epoch=ticks;
  final java.util.Map<Accounts.Slot,Vec3d> origins=new java.util.IdentityHashMap<>();
  final java.util.List<Accounts.Slot> order=new java.util.ArrayList<>();
  float yaw;
  double cos,sin,scale=1;
  boolean jumps=true;

  void arrange(Vec3d viewer){
    Vec3d center=Vec3d.ZERO;
    for(var p:origins.values())center=center.add(p);
    center=center.multiply(1d/order.size());
    var dir=viewer.subtract(center);
    yaw=dir.horizontalLength()<.1?order.get(0).player.getYaw():(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
    // Align the whole stage with an existing row even when viewed from one end.
    Vec3d axis=Vec3d.ZERO;
    for(var a:origins.values())for(var b:origins.values()){
      var d=a.subtract(b);
      if(d.horizontalLength()>axis.horizontalLength())axis=d;
    }
    if(axis.horizontalLength()>1){
      double angle=Math.toDegrees(Math.atan2(axis.z,axis.x));
      if(Math.cos(Math.toRadians(angle-yaw))<0)angle+=180;
      yaw=(float)angle;
    }
    cos=Math.cos(Math.toRadians(yaw));sin=Math.sin(Math.toRadians(yaw));
    order.sort(java.util.Comparator.comparingDouble(a->origins.get(a).x*cos+origins.get(a).z*sin));
    // Reduce travel for everyone if one dancer is beside an edge.
    for(var member:order){
      var origin=origins.get(member);
      for(int dx=-5;dx<=5;dx++)for(int dz=-5;dz<=5;dz++){
        double distance=Math.hypot(dx,dz)*.4;
        if(distance>2)continue;
        var tile=BlockPos.ofFloored(origin.add(dx*.4,0,dz*.4));
        if(!Patrol.stand(member,tile))scale=Math.min(scale,Math.max(0,(distance-.85)/1.6));
        if(!Patrol.free(member,tile.up(2)) || !Patrol.free(member,tile.up(3)))jumps=false;
      }
    }
  }
  static boolean safe(Accounts.Slot s,Vec3d pos){
    for(double x:new double[]{-.28,.28}) for(double z:new double[]{-.28,.28}){
      BlockPos tile=BlockPos.ofFloored(pos.add(x,0,z));
      if(!Patrol.stand(s,tile)) return false;
    }
    return true;
  }
  void step(Accounts.Slot s,Control c){
    int i=order.indexOf(s),n=order.size();
    Vec3d origin=origins.get(s);
    int t=Math.floorMod(ticks-epoch,160);
    double lane=n==1?0:(2d*i-n+1)/(n-1);
    int delay=n<3?0:(int)Math.round(12*Math.abs(lane));
    double side=0,depth=0,turn=0,pitch=0;
    boolean jump=false,crouch=false;
    if(t<40){
      double a=t*Math.PI/20;
      side=1.08*Math.sin(a);
      depth=.36*Math.sin(2*a);
      turn=-34*Math.sin(a);
      crouch=t%20>=9 && t%20<13;
      pitch=crouch?21:-8;
    }else if(t<80){
      double a=(t-40)*Math.PI/20;
      double spread=(1-Math.cos(a))*.5;
      if(n==1){side=1.05*Math.sin(a);depth=1.42*spread;}
      else {
        side=lane*spread*(n>=5?1.36:1.06);
        depth=(n==2?.7:1.25-1.65*Math.abs(lane))*spread;
      }
      turn=(t-40)*9;pitch=-22*Math.sin(a);
      jump=t==57;
    }else if(t<120){
      int beat=t-80-delay;
      double arc=Math.sin(Math.PI*MathHelper.clamp(beat/24d,0,1));
      depth=.78*arc;
      turn=lane*arc*58;
      pitch=-32*arc;
      crouch=beat>=0 && beat<5;
      jump=beat==5;
    }else{
      double a=(t-120)*Math.PI/16;
      if(t<152){
        side=.8*Math.sin(a);
        depth=.42*(1-Math.cos(a));
        turn=(t-120)*22.5;
        pitch=16*Math.sin(2*a);
      }
      jump=t==126;
      crouch=t>=154 && t<158;
    }
    Vec3d goal=origin.add(scale*(side*cos-depth*sin),0,scale*(side*sin+depth*cos));
    var b=s.player;
    c.look((float)(yaw+turn),(float)pitch);
    // Brake before changing direction, especially while airborne.
    Vec3d diff=goal.subtract(b.getPos()).subtract(b.getVelocity().multiply(b.isOnGround()?1.2:3.5));
    double dist=diff.horizontalLength();
    jump&=jumps;
    if(b.getPos().distanceTo(origin)>5 || Math.abs(b.getY()-origin.y)>1.6){
      Controls.clear(s);return;
    }
    float forward=0,left=0;
    if(dist>.09){
      var step=new Vec3d(diff.x,0,diff.z).normalize();
      var feet=new Vec3d(b.getX(),origin.y,b.getZ());
      if(safe(s,feet.add(step.multiply(.4))) && safe(s,feet.add(step.multiply(jump?1.35:.65)))){
        double facing=Math.toRadians(b.getYaw());
        double speed=Math.min(1,dist*2.4);
        forward=(float)((step.z*Math.cos(facing)-step.x*Math.sin(facing))*speed);
        left=(float)((step.x*Math.cos(facing)+step.z*Math.sin(facing))*speed);
      } else {jump=false;crouch=true;}
    }
    c.move(forward,left,jump && b.isOnGround(),crouch,false);
    if(t==10 || t==30 || t==120 || t==85+delay) b.swingHand(t==30?Hand.OFF_HAND:Hand.MAIN_HAND);
  }
}
