package yuru;

final class Durability {
  static int spare(java.util.function.IntPredicate usable) {
    for(int i=0;i<36;i++) if(usable.test(i)) return i;
    return usable.test(40)?40:-1; // Offhand, excluding armour.
  }
  static boolean low(int max,int damage) {
    return max>0 && 4L*(max-damage)<=max;
  }
}
