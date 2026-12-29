package yuru;

import java.util.*;
import yuru.VeinBook.Point;

public final class VeinCheck {
  public static void main(String[] args) {
    var book=new VeinBook<String>();
    var a=new Point(0,-53,1);
    var b=new Point(1,-52,2);
    var c=new Point(2,-52,2);
    var d=new Point(14,-50,1);
    var e=new Point(24,-51,2);
    var all=List.of(a,b,c,d,e);
    assert book.allocate("host","world",all,0).equals(Set.of(a,b,c));
    assert book.allocate("one","world",all,0).equals(Set.of(d));
    assert book.allocate("two","world",all,0).equals(Set.of(e));
    assert book.allocate("three","world",all,0).isEmpty();
    assert book.allocate("four","nether",all,0).contains(a);
    assert book.allocate("host","world",List.of(d,c,b),1).equals(Set.of(b,c));
    book.release("one");
    assert book.allocate("two","world",all,1).equals(Set.of(e));
    assert book.allocate("three","world",all,1).equals(Set.of(d));
    book.sweep(2,k -> !k.equals("host"));
    assert book.allocate("one","world",all,2).contains(a);
    book.sweep(65,k -> true);
    assert book.allocate("five","world",all,65).contains(a);
    book.clear();
    var seam=new ArrayList<Point>();
    for (int x=0;x<64;x++) seam.add(new Point(x,55,0));
    var left=book.allocate("left","world",seam,66);
    var right=book.allocate("right","world",seam,66);
    assert !left.isEmpty() && !right.isEmpty() && Collections.disjoint(left,right);
  }
}
