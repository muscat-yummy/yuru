package yuru;

// Tick-based so pausing a job never consumes its timeout.
final class DigWatch {
  int idle, best=-1;
  void reset() { idle=0; best=-1; }
  boolean stalled(int progress, float delta) {
    if(progress>best) { best=progress; idle=0; }
    // Vanilla reports ten crack stages. Allow slow tools time to reach the next one.
    int limit=Math.max(40,Math.min(600,(int)Math.ceil(.2/Math.max(delta,.0001f))));
    return ++idle>limit;
  }

  static boolean reachable(double hitDistanceSquared,double controller,double setting) {
    double r=Math.min(controller,setting);
    return r>0 && hitDistanceSquared<=r*r;
  }
}
