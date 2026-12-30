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
    assert Durability.spare(i->i==6 || i==23)==6;
    assert Durability.spare(i->i==31)==31;
    assert Durability.spare(i->i==40)==40;
    assert Durability.spare(i->i>=36 && i<=39)==-1;
    int[] remaining={25,18,26,0};
    assert Durability.spare(i->i<4 && !Durability.low(100,100-remaining[i]))==2;
    remaining[2]=25;
    assert Durability.spare(i->i<4 && !Durability.low(100,100-remaining[i]))==-1;
  }
}
