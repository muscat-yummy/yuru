package yuru;

public final class CombatCheck {
  public static void main(String[] args) {
    Footwork a = new Footwork(), b = new Footwork();
    assert a.plan(1, 5, 1, false, false, false, true).sprint();
    assert a.plan(2, 2, 1, false, false, true, true).forward() == -1;
    assert !a.plan(3, 3, .1f, false, false, false, true).sprint();
    assert b.reset == 0 && b.evade == 0;
    assert b.plan(10, 3, .4f, true, false, false, true).forward() == -1;
    b.plan(15, 3, .4f, true, false, false, true);
    assert b.evade == 22;
    b.plan(16, 3, .4f, true, false, false, false);
    assert b.evade == 16;
    assert a.lastHurt == -100;
  }
}
