package yuru;

final class DigPolicy {
  private static final StackWalker caller=StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

  // Both the vanilla client and Baritone call the same interaction manager.
  // Only Baritone's controller should be subject to the automatic mining rules.
  static boolean fromController(Class<?> type) {
    return caller.walk(frames -> frames.limit(16).anyMatch(f->type.isAssignableFrom(f.getDeclaringClass())));
  }

  static boolean passage(String saved) {
    return saved==null || Boolean.parseBoolean(saved);
  }
}
