package yuru;

public final class DigCheck {
  public static void main(String[] args) {
    assert DigWatch.reachable(4.5*4.5,4.5,6);
    assert !DigWatch.reachable(4.51*4.51,4.5,6);
    assert !DigWatch.reachable(16,5,3.5);
    var w=new DigWatch();
    for(int i=0;i<40;i++) assert !w.stalled(-1,1);
    assert w.stalled(-1,1);
    w.reset();
    for(int i=0;i<1000;i++) assert !w.stalled(i/100,.001f);
    w.reset();
    for(int i=0;i<40;i++) assert !w.stalled(i%10,.1f);
    for(int i=0;i<20;i++) if(w.stalled(i%10,.1f)) return;
    throw new AssertionError("Repeated resets did not trigger a new target");
  }
}
