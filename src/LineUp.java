package yuru;

import java.util.*;
import net.minecraft.util.math.*;
import static yuru.Y.*;
import yuru.api.YuruAddon.Control;

final class LineUp {
  static final int SPACING=2;
  static long number(String name){
    int end=name.length(), i=end;
    while(i>0 && name.charAt(i-1)>='0' && name.charAt(i-1)<='9') i--;
    // Minecraft names contain at most 16 characters.
    return i==end ? Long.MAX_VALUE : Long.parseLong(name.substring(i));
  }
  static boolean running(Accounts.Slot s){return s.control!=null && s.control.source.equals("Line");}
  static boolean idle(Accounts.Slot s){
    return s!=Accounts.active && s.control==null && !s.player.isSpectator() && s.player.isAlive()
      && !Delivery.jobs.containsKey(s) && !Accounts.scope(s,()->s.bot.getPathingBehavior().isPathing()
      || s.bot.getPathingBehavior().getInProgress().isPresent() || s.bot.getMineProcess().isActive()
      || Jobs.paused || s.bot.getPathingControlManager().mostRecentInControl().filter(x->x.isActive()).isPresent());
  }
  static boolean ground(Accounts.Slot s,BlockPos p){
    if(!s.world.isChunkLoaded(p) || !s.world.getWorldBorder().contains(p) || !Patrol.stand(s,p)) return false;
    for(int j=-1;j<=1;j++){
      var state=s.world.getBlockState(p.up(j));
      if(!state.getFluidState().isEmpty() || state.isOf(net.minecraft.block.Blocks.CAMPFIRE)
          || state.isOf(net.minecraft.block.Blocks.SOUL_CAMPFIRE)
          || state.isOf(net.minecraft.block.Blocks.SWEET_BERRY_BUSH)
          || state.isOf(net.minecraft.block.Blocks.POWDER_SNOW))return false;
    }
    return true;
  }
  static Map<BlockPos,BlockPos> paths(Accounts.Slot s){
    var seen=new HashMap<BlockPos,BlockPos>();
    var open=new ArrayDeque<BlockPos>();
    var start=s.player.getBlockPos().toImmutable();
    seen.put(start,start);open.add(start);
    while(!open.isEmpty() && seen.size()<2400){
      var p=open.remove();
      for(var d:Direction.Type.HORIZONTAL){
        var q=p.offset(d);
        if(seen.containsKey(q)) continue;
        if(!ground(s,q)){
          if(Patrol.free(s,p.up(2)) && ground(s,q.up())) q=q.up();
          else if(Patrol.free(s,q.up()) && ground(s,q.down())) q=q.down();
          else continue;
        }
        if(seen.putIfAbsent(q,p)==null)open.add(q);
      }
    }
    return seen;
  }
  static void command(String arg){
    if(!dark){say("Advanced で使用できます");return;}
    var all=Combat.subs();
    if(arg.equalsIgnoreCase("stop")){all.stream().filter(LineUp::running).forEach(Controls::clear);say("整列を停止");return;}
    if(!arg.isBlank()){say("*line / *line stop");return;}
    var host=Accounts.root;
    if(host==null || !host.ready())return;
    var front=host.player.getHorizontalFacing();
    var side=front.rotateYClockwise();
    var team=all.stream().filter(s->s.world.getRegistryKey()==host.world.getRegistryKey() && idle(s))
        .sorted(Comparator.comparingLong((Accounts.Slot s)->number(s.user))
            .thenComparing(s->s.user,String.CASE_INSENSITIVE_ORDER)).toList();
    if(team.isEmpty()){say("待機中のサブがいません");return;}
    var routes=team.stream().map(LineUp::paths).toList();
    int n=team.size();
    for(int ring=0;ring<=14;ring++)for(int depth=0;depth<=ring;depth++)
      for(int offset:new int[]{ring-depth,depth-ring})for(int dy:new int[]{0,1,-1,2,-2}){
        var start=host.player.getBlockPos().offset(front,5+depth).offset(side,offset-SPACING*(n-1)/2).up(dy);
        boolean ok=true;
        for(int i=0;i<n;i++){
          var p=start.offset(side,SPACING*i);
          if(!routes.get(i).containsKey(p) || !ground(team.get(i),p)){ok=false;break;}
          for(var other:host.world.getPlayers()){
            if(team.stream().anyMatch(a->a.player.getUuid().equals(other.getUuid()))) continue;
            if(other.getPos().squaredDistanceTo(Vec3d.ofBottomCenter(p))<12.25){ok=false;break;}
          }
          if(!ok)break;
        }
        if(!ok)continue;
        for(int i=0;i<n;i++){
          var member=team.get(i);
          var line=new LineUp();
          var route=routes.get(i);
          var p=start.offset(side,SPACING*i);
          while(true){
            line.steps.addFirst(p);
            var prev=route.get(p);
            if(prev.equals(p)) break;
            p=prev;
          }
          if(line.steps.size()>1)line.steps.removeFirst();
          // A second *line can swap two players already standing on the row.
          // Route opposite directions along separate strips when the ground allows.
          var from=member.player.getBlockPos();
          var target=start.offset(side,SPACING*i);
          int dx=target.getX()-from.getX(),dz=target.getZ()-from.getZ();
          int across=dx*side.getOffsetX()+dz*side.getOffsetZ();
          if(n>1 && across!=0 && Math.abs(across)==Math.abs(dx)+Math.abs(dz)
              && from.getY()==target.getY()){
            int sign=Integer.signum(across);
            var lane=new ArrayDeque<BlockPos>();
            for(int j=0;j<=Math.abs(across);j++){
              var q=from.offset(front,sign).offset(side,j*sign);
              if(!ground(member,q)){lane.clear();break;}
              lane.addLast(q);
            }
            if(!lane.isEmpty()){
              line.steps.clear();
              line.steps.addAll(lane);
              line.steps.addLast(target);
            }
          }
          Controls.start(member,"Line",c->line.walk(member,c,host));
        }
        say(n+" 人で整列  /  "+SPACING+" ブロック間隔");return;
      }
    say("安全に並べる場所がありません");
  }
  final Deque<BlockPos> steps=new ArrayDeque<>();
  int elapsed;
  void walk(Accounts.Slot s,Control c,Accounts.Slot host){
    var b=s.player;
    var p=steps.getFirst();
    if(!host.ready() || !ground(s,p) || ++elapsed>65){
      Controls.clear(s);say(s.user+"  整列を中止");return;
    }
    var d=Vec3d.ofBottomCenter(p).subtract(b.getPos());
    double dist=d.horizontalLength();
    if(dist<(steps.size()==1?.14:.32) && Math.abs(d.y)<.25){
      elapsed=0;steps.removeFirst();
      if(steps.isEmpty()){
        c.lookAt(host.player.getX(),host.player.getEyeY(),host.player.getZ());
        Controls.clear(s);
      }
      return;
    }
    c.look((float)Math.toDegrees(Math.atan2(-d.x,d.z)),0);
    c.move((float)Math.min(.84,dist*2),0,d.y>.45 && b.isOnGround(),false,false);
  }
}
