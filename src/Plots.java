package yuru;

final class Plots {
  // Prefix weights of whole vertical columns. Each slice owns at least one live column.
  static int[] divide(int[] weights, int workers) {
    int live=0,total=0;
    for(int weight:weights) if(weight>0){ live++;total+=weight; }
    int count=Math.min(live,workers);
    if(count==0) return new int[0];
    int[] cuts=new int[count+1];
    cuts[count]=weights.length;
    int split=1,seen=0,sum=0;
    for(int i=0;i<weights.length && split<count;i++) {
      if(weights[i]==0) continue;
      seen++;
      sum+=weights[i];
      if((long)sum*count >= (long)total*split || live-seen==count-split)
        cuts[split++]=i+1;
    }
    return cuts;
  }

  // Walk neighboring columns in alternating directions to keep slices contiguous.
  static int index(int x,int z,int w,int d) {
    int row=w>=d?x:z, col=w>=d?z:x, width=Math.min(w,d);
    return row*width+((row&1)==0?col:width-1-col);
  }
}
