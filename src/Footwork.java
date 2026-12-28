package yuru;

final class Footwork {
    int side=1, turnAt, reset, evade, chase, lastHurt=-100, lastHit=-100;
    double closing, distance=Double.NaN;
    record Move(int forward,int lateral,boolean sprint){}
    Move plan(int t,double d,float charge,boolean hurt,boolean hit,boolean swing,boolean escape) {
        if(Double.isFinite(distance)) closing=.55*closing+.45*Math.max(-.6,Math.min(.6,distance-d));
        distance=d;
        if(hurt){
            evade=escape?t+(t-lastHurt<18?7:4):t;
            lastHurt=t;
            side=-side;
            turnAt=t+8;
        }
        if(hit){
            chase=t+13;
            lastHit=t;
        }
        if(t>=turnAt){
            side=-side;
            turnAt=t+7+Math.floorMod(t+lastHit,6);
        }
        if(swing) reset=t+2;
        double predicted=d-2*closing;
        boolean pressure=t<chase && lastHit>lastHurt;
        double ideal=pressure?2.72:charge>.78?2.84:3.25;
        int f=predicted>ideal+.09?1:predicted<ideal-.13?-1:0;
        if(d>3.8) f=1;
        if(t<evade && d<3.35 && charge<.87) f=-1;
        if(t<reset) f=d<2.35?-1:0;
        int s=d>4.5 || (f>0 && (closing<-.08 || d>3.55))?0:side;
        return new Move(f,s,f>0 && t>=reset);
    }
}
