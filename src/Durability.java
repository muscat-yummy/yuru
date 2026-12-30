package yuru;

final class Durability {
  static boolean low(int max,int damage) {
    return max>0 && 4L*(max-damage)<=max;
  }
}
