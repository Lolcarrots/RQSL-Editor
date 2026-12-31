package rqsleditor;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javax.swing.KeyStroke;

final class Macros {
  static final class Macro {
    String name;
    KeyStroke key;
    String snippet;
    int cursor = -1;

    Macro(String name, KeyStroke key, String snippet) {
      this.name = name;
      this.key = key;
      this.snippet = snippet;
    }

    Macro(String name, KeyStroke key, String snippet, int cursor) {
      this(name, key, snippet);
      this.cursor = cursor;
    }

    Macro copy() {
      return new Macro(name, key, snippet, cursor);
    }
  }

  private static final List<Macro> macros = new ArrayList<>();

  private Macros() {}

  static List<Macro> all() {
    return macros;
  }

  static void set(List<Macro> ms) {
    macros.clear();
    for (Macro m : ms) macros.add(m.copy());
  }

  static Macro find(KeyStroke ks) {
    if (ks == null) return null;
    for (Macro m : macros) {
      if (m.key != null && m.key.equals(ks)) return m;
    }
    return null;
  }

  static KeyStroke strokeOf(KeyEvent e) {
    int code = e.getKeyCode();
    if (code == KeyEvent.VK_UNDEFINED || code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_CONTROL
        || code == KeyEvent.VK_ALT || code == KeyEvent.VK_META || code == KeyEvent.VK_ALT_GRAPH) {
      return null;
    }
    int mods = e.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK | InputEvent.CTRL_DOWN_MASK
                                     | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK
                                     | InputEvent.ALT_GRAPH_DOWN_MASK);
    return KeyStroke.getKeyStroke(code, mods);
  }

  static String describe(KeyStroke ks) {
    if (ks == null) return "";
    StringBuilder b = new StringBuilder();
    int m = ks.getModifiers();
    if ((m & InputEvent.CTRL_DOWN_MASK) != 0) b.append("Ctrl+");
    if ((m & InputEvent.META_DOWN_MASK) != 0) b.append("Meta+");
    if ((m & InputEvent.ALT_DOWN_MASK) != 0) b.append("Alt+");
    if ((m & InputEvent.ALT_GRAPH_DOWN_MASK) != 0) b.append("AltGr+");
    if ((m & InputEvent.SHIFT_DOWN_MASK) != 0) b.append("Shift+");
    b.append(KeyEvent.getKeyText(ks.getKeyCode()));
    return b.toString();
  }

  static boolean takesTyping(KeyStroke ks) {
    if (ks == null) return false;
    int m = ks.getModifiers();
    if ((m & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0) return false;
    int c = ks.getKeyCode();
    return !(c >= KeyEvent.VK_F1 && c <= KeyEvent.VK_F12) && !(c >= KeyEvent.VK_F13 && c <= KeyEvent.VK_F24)
           && c != KeyEvent.VK_ESCAPE && c != KeyEvent.VK_INSERT && c != KeyEvent.VK_PAUSE
           && c != KeyEvent.VK_PRINTSCREEN && c != KeyEvent.VK_SCROLL_LOCK;
  }

  static final class Typed {
    final String text;
    final int cursor;

    Typed(String text, int cursor) {
      this.text = text;
      this.cursor = cursor;
    }
  }

  static Typed expand(Macro m) {
    return new Typed(m.snippet, cursorOf(m.snippet, m.cursor));
  }

  static int cursorOf(String snippet, int set) {
    if (set >= 0 && set <= snippet.length()) return set;
    int g = firstEmptyGroup(snippet);
    return g >= 0 ? g + 1 : snippet.length();
  }

  static int firstEmptyGroup(String t) {
    int k = t.indexOf("{}");
    while (k > 0 && escapedAt(t, k)) k = t.indexOf("{}", k + 1);
    return k;
  }

  static boolean escapedAt(CharSequence t, int i) {
    int n = 0;
    for (int q = i - 1; q >= 0 && t.charAt(q) == '\\'; q--) n++;
    return n % 2 == 1;
  }

  static String oneLine(String snippet) {
    return snippet.replace("\r", "").replace("\n", "⏎");
  }

  static List<Macro> defaults() {
    List<Macro> d = new ArrayList<>();
    d.add(new Macro("Math block", ks("ctrl M"), "\\[\n\n\\]", 3));
    d.add(new Macro("Fraction", ks("ctrl SLASH"), "\\frac{}{}"));
    d.add(new Macro("Superscript", ks("ctrl shift 6"), "^{}"));
    d.add(new Macro("Subscript", ks("ctrl shift MINUS"), "_{}"));
    d.add(new Macro("Square root", ks("ctrl R"), "\\sqrt{}"));
    d.add(new Macro("Root with index", ks("ctrl shift R"), "\\sqrt[]{}", 6));
    d.add(new Macro("Binomial", ks("ctrl B"), "\\binom{}{}"));
    d.add(new Macro("Absolute value", ks("ctrl shift BACK_SLASH"), "\\left|{}\\right|"));
    d.add(new Macro("Parentheses", ks("ctrl shift 9"), "({})"));
    d.add(new Macro("Set braces", ks("ctrl shift OPEN_BRACKET"), "\\lbrace  \\rbrace", 8));
    d.add(new Macro("Name", ks("ctrl shift N"), "\\mathrm{}"));
    d.add(new Macro("Role", ks("ctrl shift T"), "\\textsf{}"));
    d.add(new Macro("Text", ks("ctrl T"), "\\text{}"));
    d.add(new Macro("Placeholder", ks("ctrl shift P"), "\\small{}"));
    d.add(new Macro("Built-in", ks("ctrl shift O"), "\\operatorname{}({})"));
    d.add(new Macro("Sum", ks("ctrl alt S"), "\\sum_{}^{}({})"));
    d.add(new Macro("Cases (2 rows)", ks("ctrl alt C"), "\\begin{cases} {} & \\operatorname{if} {} \\\\ {} & \\operatorname{otherwise} \\end{cases}"));
    d.add(new Macro("Matrix (2×2)", ks("ctrl alt M"), "\\begin{pmatrix} {} & {} \\\\ {} & {} \\end{pmatrix}"));
    d.add(new Macro("Table", ks("ctrl alt B"), "\\begin{tabular}{|l} {} \\\\ {} \\end{tabular}"));
    d.add(new Macro("Element of", ks("ctrl alt E"), "\\in "));
    d.add(new Macro("Not equal", ks("ctrl alt N"), "\\neq "));
    d.add(new Macro("Less or equal", ks("ctrl alt COMMA"), "\\leq "));
    d.add(new Macro("Greater or equal", ks("ctrl alt PERIOD"), "\\geq "));
    d.add(new Macro("And", ks("ctrl alt A"), "\\land "));
    d.add(new Macro("Or", ks("ctrl alt O"), "\\lor "));
    return d;
  }

  static KeyStroke ks(String s) {
    return s == null || s.isBlank() ? null : KeyStroke.getKeyStroke(s);
  }

  static String keyText(KeyStroke k) {
    if (k == null) return "";
    String s = k.toString();
    return s.replace("pressed ", "").trim();
  }

  private static final java.util.Map<String, String[]> OLD_DEFAULTS = java.util.Map.of(
      "Parentheses", new String[] {"\\left({}\\right)", "ctrl shift 9"},
      "Sum", new String[] {"\\sum_{}^{}", "ctrl alt S"},
      "Cases (2 rows)", new String[] {"\\begin{cases} {} & {} \\\\ {} & {} \\end{cases}", "ctrl alt C"},
      "Table (2×2)", new String[] {"\\begin{tabular}{cc} {} & {} \\\\ {} & {} \\end{tabular}", "ctrl alt T"},
      "Table", new String[] {"\\begin{tabular}{|l} {} \\\\ {} \\end{tabular}", "ctrl alt T"});

  private static final java.util.Map<String, String> OLD_FORMS = java.util.Map.of(
      "\\[\n{}\n\\]", "\\[\n\n\\]\u00003",
      "\\[\n$0\n\\]", "\\[\n\n\\]\u00003",
      "\\sqrt[{}]{}", "\\sqrt[]{}\u00006",
      "\\sqrt[$0]{}", "\\sqrt[]{}\u00006",
      "\\lbrace {} \\rbrace", "\\lbrace  \\rbrace\u00008",
      "\\lbrace $0 \\rbrace", "\\lbrace  \\rbrace\u00008");

  static Path file() {
    return Settings.file("macros.properties");
  }

  static void load() {
    macros.clear();
    Path f = file();
    if (!Files.isRegularFile(f)) {
      macros.addAll(defaults());
      return;
    }
    Properties p = new Properties();
    try (InputStream in = Files.newInputStream(f)) {
      p.load(in);
    } catch (IOException e) {
      macros.addAll(defaults());
      return;
    }
    int n = 0;
    try {
      n = Integer.parseInt(p.getProperty("count", "0").trim());
    } catch (NumberFormatException ignored) {
      n = 0;
    }
    for (int i = 0; i < n; i++) {
      String name = p.getProperty("macro." + i + ".name");
      String snip = p.getProperty("macro." + i + ".snippet");
      if (name == null || snip == null) continue;
      int cursor = -1;
      try {
        cursor = Integer.parseInt(p.getProperty("macro." + i + ".cursor", "-1").trim());
      } catch (NumberFormatException ignored) {
        cursor = -1;
      }
      for (Macro d : defaults()) {
        if (d.cursor >= 0 && OLD_FORMS.getOrDefault(snip, "").equals(d.snippet + "\u0000" + d.cursor)) {
          snip = d.snippet;
          cursor = d.cursor;
        }
      }
      KeyStroke key = ks(p.getProperty("macro." + i + ".keys", ""));
      String[] old = OLD_DEFAULTS.get(name);
      if (old != null && (snip.equals(old[0]) || name.startsWith("Table"))) {
        String newName = name.equals("Table (2×2)") ? "Table" : name;
        for (Macro d : defaults()) {
          if (!d.name.equals(newName)) continue;
          if (snip.equals(old[0])) {
            snip = d.snippet;
            cursor = d.cursor;
          }
          if (key != null && key.equals(ks(old[1]))) key = d.key;
          name = newName;
        }
      }
      macros.add(new Macro(name, key, snip, cursor));
    }
  }

  static void save() {
    Properties p = new Properties();
    p.setProperty("count", Integer.toString(macros.size()));
    for (int i = 0; i < macros.size(); i++) {
      Macro m = macros.get(i);
      p.setProperty("macro." + i + ".name", m.name);
      p.setProperty("macro." + i + ".keys", keyText(m.key));
      p.setProperty("macro." + i + ".snippet", m.snippet);
      if (m.cursor >= 0) p.setProperty("macro." + i + ".cursor", Integer.toString(m.cursor));
    }
    Settings.storeAtomically(p, file(), "RQSL Editor macros: a snippet is typed as written ({} is an empty group); "
                                        + ".cursor is where the cursor goes in it");
  }
}
