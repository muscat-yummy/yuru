package yuru;

import static yuru.Y.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.*;

final class Preview {
  static void edge(DrawContext d,Vec3d a,Vec3d b,int color) {
    var p=Scene.project(a,false); var q=Scene.project(b,false);
    if(p==null && q==null) return;
    if(p==null || q==null) {
      var front=p==null?b:a; var back=p==null?a:b;
      for(int i=0;i<12;i++) {
        var mid=front.lerp(back,.5);
        if(Scene.project(mid,false)==null) back=mid; else front=mid;
      }
      if(p==null) p=Scene.project(front,false); else q=Scene.project(front,false);
    }
    if(p==null || q==null) return;
    int x=q.x()-p.x(), y=q.y()-p.y();
    var m=d.getMatrices();
    m.push(); m.translate(p.x(),p.y(),0);
    m.multiply(RotationAxis.POSITIVE_Z.rotation((float)Math.atan2(y,x)));
    d.fill(0,0,(int)Math.ceil(Math.hypot(x,y)),1,color);
    m.pop();
  }
  static void draw(DrawContext d) {
    DigTargets.draw(d);
    var p=Worksite.preview;
    if(p==null || Worksite.world!=mc().world || !dark) return;
    var v=Vec3d.of(p.min());
    int color=p.shape()!=null?0xffbbaaff:p.material().isAir()?0xffff896f:0xff68ebbb;
    for(int i=0;i<8;i++) {
      var corner=v.add((i&1)*p.w(),((i>>1)&1)*p.h(),((i>>2)&1)*p.d());
      if((i&1)==0) edge(d,corner,corner.add(p.w(),0,0),color);
      if((i&2)==0) edge(d,corner,corner.add(0,p.h(),0),color);
      if((i&4)==0) edge(d,corner,corner.add(0,0,p.d()),color);
    }
    if(p.shape()!=null) {
      int stride=Math.max(1,(int)Math.ceil(Math.sqrt(p.w()*p.d()/400.0)));
      for(int x=0;x<p.w();x+=stride) for(int z=0;z<p.d();z+=stride)
        for(int y=p.h()-1;y>=0;y--) if(!p.shape().getDirect(x,y,z).isAir()) {
          var top=v.add(x,y+1,z);
          edge(d,top,top.add(1,0,0),0xbbbeafff);
          edge(d,top,top.add(0,0,1),0xbbbeafff);
          break;
        }
    }
    if(mc().currentScreen==null) {
      Ui.init();
      String msg="プレビュー   "+Worksite.xyz(p.min())+"   /   "+p.size()+"   メニューで確定";
      int width=Ui.width(msg,9,false), x=(d.getScaledWindowWidth()-width)/2;
      d.fill(x-6,9,x+width+6,28,0xd51b202a);
      Ui.draw(d,msg,x,14,color,9,false);
    }
  }
}
