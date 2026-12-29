package yuru;

public class PlotsCheck {
  public static void main(String[] args) {
    for(int w=1;w<=10;w++) for(int d=1;d<=10;d++) {
      boolean[] seen=new boolean[w*d];
      for(int x=0;x<w;x++) for(int z=0;z<d;z++) {
        int i=Plots.index(x,z,w,d);
        assert !seen[i];
        seen[i]=true;
      }
    }
    for(int mask=0;mask<1024;mask++) for(int workers=1;workers<=10;workers++) {
      int[] weights=new int[10];
      for(int i=0;i<10;i++) if((mask&(1<<i))!=0) weights[i]=i==2?512:1;
      int[] cuts=Plots.divide(weights,workers);
      if(mask==0){assert cuts.length==0;continue;}
      assert cuts.length==Math.min(Integer.bitCount(mask),workers)+1;
      assert cuts[0]==0 && cuts[cuts.length-1]==10;
      for(int i=1;i<cuts.length;i++) {
        int work=0;
        for(int j=cuts[i-1];j<cuts[i];j++) work+=weights[j];
        assert work>0;
      }
    }
  }
}
