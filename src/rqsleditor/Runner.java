package rqsleditor;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

final class Runner {
  private final OutputPane out;
  private volatile Process process;
  private volatile boolean stopped;
  private Thread worker;
  private Consumer<Boolean> busyListener = b -> { };

  Runner(OutputPane out) {
    this.out = out;
  }

  void setBusyListener(Consumer<Boolean> l) {
    busyListener = l;
  }

  boolean busy() {
    return worker != null && worker.isAlive();
  }

  static Path runtimeFolder() {
    String s = Settings.get("runtime.folder", "").trim();
    if (!s.isEmpty()) return Paths.get(s);
    String env = System.getenv("RQSL_RUNTIME");
    if (env != null && !env.isBlank()) return Paths.get(env);
    Path here = editorFolder();
    if (here != null) {
      for (Path p = here; p != null; p = p.getParent()) {
        Path r = p.resolve("runtime");
        if (Files.isRegularFile(r.resolve("bin").resolve(exe("rqsl")))) return r;
      }
    }
    return null;
  }

  static Path editorFolder() {
    try {
      Path p = Paths.get(Runner.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      return Files.isRegularFile(p) ? p.getParent() : p;
    } catch (Exception e) {
      return null;
    }
  }

  static String exe(String name) {
    return isWindows() ? name + ".exe" : name;
  }

  static boolean isWindows() {
    return System.getProperty("os.name", "").toLowerCase().contains("win");
  }

  static Path executableOf(Path program) {
    String n = program.getFileName().toString();
    if (n.endsWith(".rqsl")) n = n.substring(0, n.length() - 5);
    return program.resolveSibling(exe(n));
  }

  private static void environment(ProcessBuilder pb, int threads) {
    Map<String, String> env = pb.environment();
    String extra = Settings.get("path.extra", "").trim();
    if (!extra.isEmpty()) {
      String path = env.getOrDefault("PATH", "");
      env.put("PATH", extra + File.pathSeparator + path);
    }
    if (threads > 0) env.put("THREADS", Integer.toString(threads));
  }

  void compile(Path program, int threads, boolean run) {
    if (busy()) {
      out.append("Still busy: Stop it first.\n", OutputPane.Kind.ERR);
      return;
    }
    Path rt = runtimeFolder();
    if (rt == null) {
      out.append("The runtime folder is not set (Settings → More settings → Runtime folder): the folder "
                 + "with bin/rqsl in it.\n", OutputPane.Kind.ERR);
      return;
    }
    Path rqsl = rt.resolve("bin").resolve(exe("rqsl"));
    if (!Files.isRegularFile(rqsl)) {
      out.append("There is no compiler at " + rqsl + " (build it in the runtime folder: "
                 + "bash build.sh).\n", OutputPane.Kind.ERR);
      return;
    }
    Path exe = executableOf(program);
    start(() -> {
      out.offer("Compiling " + program.getFileName() + " (thread budget " + threads + ")…\n", OutputPane.Kind.INFO);
      long t0 = System.nanoTime();
      List<String> cmd = new ArrayList<>();
      cmd.add(rqsl.toString());
      cmd.add(program.getFileName().toString());
      cmd.add("-o");
      cmd.add(exe.getFileName().toString());
      int code = runProcess(cmd, program.getParent(), threads, true);
      if (stopped) return;
      double s = (System.nanoTime() - t0) / 1e9;
      if (code != 0) {
        out.offer(String.format("Not compiled (exit %d, %.1f s).%n", code, s), OutputPane.Kind.ERR);
        return;
      }
      CompiledWith.remember(exe, threads);
      out.offer(String.format("Compiled: %s (%.1f s).%n", exe.getFileName(), s), OutputPane.Kind.INFO);
      if (run) execute(program, exe);
    });
  }

  void run(Path program, int threads) {
    if (busy()) {
      out.append("Still busy: Stop it first.\n", OutputPane.Kind.ERR);
      return;
    }
    Path exe = executableOf(program);
    if (!Files.isRegularFile(exe)) {
      out.append("Not compiled yet: there is no " + exe.getFileName() + " beside the program "
                 + "(Compile, or Compile & Run).\n", OutputPane.Kind.ERR);
      return;
    }
    try {
      if (Files.getLastModifiedTime(program).compareTo(Files.getLastModifiedTime(exe)) > 0) {
        out.append("Note: the program changed after it was compiled; this runs the compiled one.\n",
                   OutputPane.Kind.INFO);
      }
    } catch (IOException ignored) {
    }
    Integer was = CompiledWith.threads(exe);
    if (was != null && was != threads) {
      out.append("Note: it was compiled at a thread budget of " + was + " (the budget is set when it is "
                 + "compiled); this runs it at " + was + ".\n", OutputPane.Kind.INFO);
    }
    start(() -> execute(program, exe));
  }

  private void execute(Path program, Path exe) {
    out.offer("Running " + exe.getFileName() + "…\n", OutputPane.Kind.INFO);
    long t0 = System.nanoTime();
    List<String> cmd = new ArrayList<>();
    cmd.add(exe.toAbsolutePath().toString());
    int code = runProcess(cmd, program.getParent(), 0, false);
    if (stopped) return;
    double s = (System.nanoTime() - t0) / 1e9;
    out.offer(String.format("Finished (exit %d, %.2f s).%n", code, s),
              code == 0 ? OutputPane.Kind.INFO : OutputPane.Kind.ERR);
  }

  private void start(Runnable work) {
    stopped = false;
    busyListener.accept(true);
    worker = new Thread(() -> {
      try {
        work.run();
      } finally {
        process = null;
        SwingUtilities.invokeLater(() -> busyListener.accept(false));
      }
    }, "rqsl-runner");
    worker.setDaemon(true);
    worker.start();
  }

  private int runProcess(List<String> cmd, Path dir, int threads, boolean compiling) {
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.directory(dir.toFile());
    environment(pb, threads);
    pb.redirectInput(ProcessBuilder.Redirect.PIPE);
    Process p;
    try {
      p = pb.start();
    } catch (IOException e) {
      out.offer("Could not start " + cmd.get(0) + ": " + e.getMessage() + "\n", OutputPane.Kind.ERR);
      return -1;
    }
    process = p;
    try {
      p.getOutputStream().close();
    } catch (IOException ignored) {
    }
    Thread o = pump(p.getInputStream(), compiling ? OutputPane.Kind.ERR : OutputPane.Kind.OUT);
    Thread e = pump(p.getErrorStream(), OutputPane.Kind.ERR);
    int code;
    try {
      code = p.waitFor();
      o.join();
      e.join();
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      kill(p);
      code = -1;
    }
    if (stopped) out.offer("Stopped.\n", OutputPane.Kind.ERR);
    return code;
  }

  private Thread pump(InputStream in, OutputPane.Kind kind) {
    Thread t = new Thread(() -> {
      char[] buf = new char[8192];
      try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
        int n;
        while ((n = r.read(buf)) > 0) {
          if (!out.offer(new String(buf, 0, n), kind)) break;
        }
      } catch (IOException ignored) {
      }
    }, "rqsl-output");
    t.setDaemon(true);
    t.start();
    return t;
  }

  void stop() {
    Process p = process;
    if (p == null) return;
    stopped = true;
    kill(p);
  }

  // stops process tree
  private static void kill(Process p) {
    p.descendants().forEach(ProcessHandle::destroyForcibly);
    p.destroyForcibly();
  }

  void dispose() {
    stop();
  }

  static final class CompiledWith {
    private CompiledWith() {}

    static void remember(Path exe, int threads) {
      Settings.setInt("compiled." + key(exe), threads);
    }

    static Integer threads(Path exe) {
      int v = Settings.getInt("compiled." + key(exe), -1);
      return v < 0 ? null : v;
    }

    private static String key(Path exe) {
      return Integer.toHexString(exe.toAbsolutePath().normalize().toString().hashCode());
    }
  }
}
