package yuru;

public class CrewCheck {
  public static void main(String[] args) {
    var jobs=new Crew<Integer>();
    Object[] team=new Object[6];
    // All available blocks are in two columns (three blocks each).
    for(int i=0;i<team.length;i++) {
      team[i]=new Object();
      int pos=0;
      while(pos<6 && !jobs.take(pos,team[i],1)) pos++;
      assert pos==i;
    }
    assert !jobs.take(2,team[0],2);
    assert !jobs.available(0,team[3],2);
    jobs.release(team[2]);
    assert jobs.take(2,team[0],3);
    assert jobs.available(0,team[1],3);
    assert jobs.take(1,team[1],39);
    assert !jobs.available(1,team[3],43);
    assert jobs.take(4,team[3],43);
  }
}
