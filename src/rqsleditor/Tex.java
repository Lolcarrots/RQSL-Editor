package rqsleditor;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.Icon;

final class Tex {
  private Tex() {}

  private static Constructor<?> newFormula;
  private static Method setColor, createIcon, iconDepth;
  private static int styleDisplay;
  private static String problem;
  private static String where = "";

  static synchronized void init() {
    problem = null;
    List<Path> jars = new ArrayList<>();
    String pref = Settings.get("jlatexmath.jar", "").trim();
    if (!pref.isEmpty()) jars.add(Paths.get(pref));
    String env = System.getenv("JLATEXMATH_JAR");
    if (env != null && !env.isBlank()) jars.add(Paths.get(env));
    Path here = Runner.editorFolder();
    if (here != null) {
      for (Path dir : new Path[]{here.resolve("lib"), here, here.getParent() == null ? null : here.getParent().resolve("lib")}) {
        if (dir == null || !Files.isDirectory(dir)) continue;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "jlatexmath*.jar")) {
          for (Path p : ds) jars.add(p);
        } catch (Exception ignored) {
        }
      }
    }
    Path m2 = Paths.get(System.getProperty("user.home"), ".m2", "repository", "org", "scilab", "forge", "jlatexmath");
    if (Files.isDirectory(m2)) {
      List<Path> found = new ArrayList<>();
      try (java.util.stream.Stream<Path> st = Files.walk(m2, 2)) {
        st.filter(q -> q.getFileName().toString().matches("jlatexmath-[0-9.]+\\.jar")).forEach(found::add);
      } catch (Exception ignored) {
      }
      found.sort((x, y) -> y.getFileName().toString().compareTo(x.getFileName().toString()));
      jars.addAll(found);
    }
    if (load(Tex.class.getClassLoader(), "the class path")) return;
    for (Path j : jars) {
      if (!Files.isRegularFile(j)) continue;
      try {
        URLClassLoader cl = new URLClassLoader(new URL[]{j.toUri().toURL()}, Tex.class.getClassLoader());
        if (load(cl, j.toString())) return;
      } catch (Exception e) {
        problem = j + ": " + e;
      }
    }
    if (newFormula == null && problem == null) {
      problem = "The math drawing library, jlatexmath, was not found: put jlatexmath-*.jar in the editor's lib "
                + "folder, or choose the jar";
    }
  }

  private static boolean load(ClassLoader cl, String from) {
    try {
      Class<?> f = Class.forName("org.scilab.forge.jlatexmath.TeXFormula", true, cl);
      Class<?> k = Class.forName("org.scilab.forge.jlatexmath.TeXConstants", true, cl);
      Class<?> ic = Class.forName("org.scilab.forge.jlatexmath.TeXIcon", true, cl);
      newFormula = f.getConstructor(String.class);
      setColor = f.getMethod("setColor", Color.class);
      createIcon = f.getMethod("createTeXIcon", int.class, float.class);
      iconDepth = ic.getMethod("getIconDepth");
      styleDisplay = k.getField("STYLE_DISPLAY").getInt(null);
      problem = null;
      where = from;
      return true;
    } catch (ClassNotFoundException e) {
      return false;
    } catch (Exception e) {
      problem = from + ": " + e;
      newFormula = null;
      return false;
    }
  }

  static boolean available() {
    return newFormula != null;
  }

  static String problem() {
    return problem;
  }

  static String where() {
    return where;
  }

  static final class Piece {
    final Icon icon;
    final int width, height, depth;

    Piece(Icon icon, int width, int height, int depth) {
      this.icon = icon;
      this.width = width;
      this.height = height;
      this.depth = depth;
    }
  }

  private static final Map<String, Piece> cache = new LinkedHashMap<String, Piece>(512, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Piece> e) {
      return size() > 4000;
    }
  };
  private static final Piece FAILED = new Piece(null, 0, 0, 0);

  static synchronized void clearCache() {
    cache.clear();
  }

  static synchronized Piece piece(String src, float size, Color color) {
    Piece p = draw(src, size, color);
    if (p == null) p = draw(written(src), size, color);
    return p != null ? p : FAILED;
  }

  private static Piece draw(String src, float size, Color color) {
    String key = src + '\u0000' + size + '\u0000' + color.getRGB();
    Piece p = cache.get(key);
    if (p == null) {
      try {
        Object formula = newFormula.newInstance(drawn(src));
        setColor.invoke(formula, color);
        Icon icon = (Icon) createIcon.invoke(formula, styleDisplay, size);
        int depth = ((Number) iconDepth.invoke(icon)).intValue();
        p = new Piece(icon, icon.getIconWidth(), icon.getIconHeight(), depth);
      } catch (Exception | LinkageError e) {
        p = FAILED;
      }
      cache.put(key, p);
    }
    return p == FAILED ? null : p;
  }

  private static final Pattern STYLED = Pattern.compile("\\\\(math[a-z]+|text[a-z]*)\\{");
  private static final Pattern CAPITAL = Pattern.compile("\\\\([A-Z][a-z]+)(?![A-Za-z])");

  private static String drawn(String src) {
    StringBuilder b = new StringBuilder();
    Deque<Boolean> styled = new ArrayDeque<>();
    int i = 0;
    while (i < src.length()) {
      Matcher s = STYLED.matcher(src).region(i, src.length());
      Matcher c = CAPITAL.matcher(src).region(i, src.length());
      if (s.lookingAt()) {
        styled.push(true);
        b.append(s.group());
        i = s.end();
      } else if (c.lookingAt() && Lexer.LATIN_CAPITALS.containsKey(c.group(1))) {
        String letter = Lexer.LATIN_CAPITALS.get(c.group(1));
        b.append(styled.contains(true) ? "{" + letter + "}" : "\\mathrm{" + letter + "}");
        i = c.end();
      } else {
        char ch = src.charAt(i++);
        b.append(ch);
        if (ch == '\\' && i < src.length()) b.append(src.charAt(i++));
        else if (ch == '{') styled.push(false);
        else if (ch == '}' && !styled.isEmpty()) styled.pop();
      }
    }
    return b.toString();
  }

  private static String written(String src) {
    StringBuilder b = new StringBuilder("\\mathtt{");
    for (char c : src.toCharArray()) {
      if (c == '\\') b.append("\\backslash{}");
      else if ("{}#$%&_".indexOf(c) >= 0) b.append('\\').append(c);
      else if (c == '^') b.append("\\wedge{}");
      else if (c == '~') b.append("\\sim{}");
      else if (c == ' ') b.append("\\ ");
      else b.append(c);
    }
    return b.append('}').toString();
  }
}
