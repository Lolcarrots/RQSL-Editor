package rqsleditor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

public final class Main {
  private Main() {}

  static final String APP_NAME = "RQSL Editor";

  public static void main(String[] args) {
    if (System.getProperty("awt.useSystemAAFontSettings") == null) {
      System.setProperty("awt.useSystemAAFontSettings", "on");
    }
    System.setProperty("apple.awt.application.name", APP_NAME);
    nameForX11();
    SwingUtilities.invokeLater(() -> {
      Settings.load();
      Macros.load();
      Tex.init();
      Theme.applyToControls();
      while (!Tex.available()) {
        System.err.println(Tex.problem() + ".");
        Object[] choices = {"Choose the jar…", "Quit"};
        int k = JOptionPane.showOptionDialog(null, Tex.problem() + ".", APP_NAME, JOptionPane.DEFAULT_OPTION,
                                             JOptionPane.ERROR_MESSAGE, null, choices, choices[0]);
        if (k != 0) System.exit(1);
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("jlatexmath jar", "jar"));
        if (fc.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) continue;
        Settings.set("jlatexmath.jar", fc.getSelectedFile().getAbsolutePath());
        Settings.save();
        Tex.init();
      }
      EditorFrame f = new EditorFrame();
      f.setVisible(true);
      if (args.length > 0) {
        Path p = Paths.get(args[0]);
        if (Files.isRegularFile(p)) f.open(p);
      }
    });
  }

  private static void nameForX11() {
    try {
      java.awt.Toolkit tk = java.awt.Toolkit.getDefaultToolkit();
      if (!tk.getClass().getName().equals("sun.awt.X11.XToolkit")) return;
      java.lang.reflect.Field f = tk.getClass().getDeclaredField("awtAppClassName");
      f.setAccessible(true);
      f.set(null, APP_NAME);
    } catch (Exception | LinkageError e) {
    }
  }
}
