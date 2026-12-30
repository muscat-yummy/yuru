package yuru;

public class DurabilityCheck {
  public static void main(String[] args) {
    for(int max:new int[]{32,59,131,250,1561,2031}) {
      int boundary=max-max/4;
      assert Durability.low(max,boundary);
      assert !Durability.low(max,boundary-1);
      assert Durability.low(max,max-1);
    }
    assert !Durability.low(0,0);
  }
}
