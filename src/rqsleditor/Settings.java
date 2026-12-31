package rqsleditor;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class Settings {
  private static final Properties p = new Properties();
  private static Path dir;

  private Settings() {}

  static Path dir() {
    if (dir == null) {
      String xdg = System.getenv("XDG_CONFIG_HOME");
      Path base = (xdg != null && !xdg.isBlank()) ? Paths.get(xdg)
                                                  : Paths.get(System.getProperty("user.home"), ".config");
      dir = base.resolve("rqsl-editor");
    }
    return dir;
  }

  static Path file(String name) {
    return dir().resolve(name);
  }

  static void load() {
    Path f = file("settings.properties");
    if (Files.isRegularFile(f)) {
      try (InputStream in = Files.newInputStream(f)) {
        p.load(in);
      } catch (IOException ignored) {
      }
    }
    Theme.load(p);
  }

  static void save() {
    Theme.save(p);
    storeAtomically(p, file("settings.properties"), "RQSL Editor settings");
  }

  static void storeAtomically(Properties props, Path f, String comment) {
    try {
      Files.createDirectories(f.getParent());
      Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
      try (OutputStream out = Files.newOutputStream(tmp)) {
        props.store(out, comment);
      }
      Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException ignored) {
    }
  }

  static String get(String key, String def) {
    return p.getProperty(key, def);
  }

  static void set(String key, String value) {
    if (value == null) p.remove(key);
    else p.setProperty(key, value);
  }

  static int getInt(String key, int def) {
    try {
      return Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
    } catch (NumberFormatException e) {
      return def;
    }
  }

  static void setInt(String key, int v) {
    p.setProperty(key, Integer.toString(v));
  }

  static boolean getBool(String key, boolean def) {
    String v = p.getProperty(key);
    return v == null ? def : Boolean.parseBoolean(v.trim());
  }

  static void setBool(String key, boolean v) {
    p.setProperty(key, Boolean.toString(v));
  }

  static List<String> recentFiles() {
    List<String> out = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      String v = p.getProperty("recent." + i);
      if (v != null && !v.isBlank()) out.add(v);
    }
    return out;
  }

  static void addRecent(Path f) {
    String s = f.toAbsolutePath().normalize().toString();
    List<String> r = recentFiles();
    r.remove(s);
    r.add(0, s);
    for (int i = 0; i < 10; i++) {
      if (i < r.size()) p.setProperty("recent." + i, r.get(i));
      else p.remove("recent." + i);
    }
  }
}
