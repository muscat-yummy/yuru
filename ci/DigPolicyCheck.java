package yuru;

public class DigPolicyCheck {
  interface Controller {}
  static class Automatic implements Controller {
    boolean attack() { return update(); }
    boolean update() { return interactionManager(); }
  }
  static boolean interactionManager() { return DigPolicy.fromController(Controller.class); }
  public static void main(String[] args) {
    assert !interactionManager();
    assert new Automatic().attack();
    assert new Automatic().update();
    assert !interactionManager();
    assert DigPolicy.passage(null);
    assert DigPolicy.passage("true");
    assert !DigPolicy.passage("false");
  }
}
