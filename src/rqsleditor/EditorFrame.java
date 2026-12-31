package rqsleditor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

final class EditorFrame extends JFrame implements FindBar.Host {
  private final Document document;
  private final SourceArea source = new SourceArea();
  private final SourceArea.LineNumbers lineNumbers = new SourceArea.LineNumbers(source);
  private final VisualView visual;
  private final OutputPane output = new OutputPane();
  private final Runner runner = new Runner(output);
  private final FindBar findBar;
  private final JLabel status = new JLabel(" ");
  private final JLabel memory = new JLabel(" ");
  private final JSpinner threads = new JSpinner(new SpinnerNumberModel(1, 1, 1024, 1));
  private final JSplitPane areas, main;
  private final Timer statusTimer;
  private final Map<KeyStroke, String> reserved = new HashMap<>();
  private final JMenu recentMenu = new JMenu("Open recent");
  private Path file;
  private int savedAt;
  private boolean sourceSuppressTyped;
  private final Action compileRun, compile, run, stop;

  EditorFrame() {
    super("RQSL Editor");
    setIconImages(icons());
    document = new Document(Settings.getInt("undo.limit", 1000));
    visual = new VisualView(document);
    findBar = new FindBar(document, this);
    source.setDocument(document.doc);
    source.search = document.search;

    compileRun = action("Compile & Run", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), e -> build(true));
    compile = action("Compile", KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0), e -> build(false));
    run = action("Run", KeyStroke.getKeyStroke(KeyEvent.VK_F7, 0), e -> runOnly());
    stop = action("Stop", KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK), e -> runner.stop());
    stop.setEnabled(false);
    runner.setBusyListener(b -> {
      stop.setEnabled(b);
      compileRun.setEnabled(!b);
      compile.setEnabled(!b);
      run.setEnabled(!b);
    });

    JScrollPane sourceScroll = new JScrollPane(source);
    sourceScroll.setRowHeaderView(lineNumbers);
    sourceScroll.setBorder(BorderFactory.createEmptyBorder());
    JScrollPane visualScroll = new JScrollPane(visual);
    visualScroll.setBorder(BorderFactory.createEmptyBorder());
    visualScroll.getVerticalScrollBar().setUnitIncrement(18);
    visualScroll.getHorizontalScrollBar().setUnitIncrement(18);
    JScrollPane outputScroll = new JScrollPane(output);
    outputScroll.setBorder(BorderFactory.createEmptyBorder());

    areas = new JSplitPane(JSplitPane.VERTICAL_SPLIT, titled("Source", sourceScroll), titled("Visual", visualScroll));
    areas.setResizeWeight(SOURCE_SHARE);
    areas.setContinuousLayout(true);
    main = new JSplitPane(JSplitPane.VERTICAL_SPLIT, areas, titled("Output", outputScroll));
    main.setResizeWeight(AREAS_SHARE);
    main.setContinuousLayout(true);

    JToolBar bar = new JToolBar();
    bar.setFloatable(false);
    bar.add(button(compileRun, "Compile, then run (F5)"));
    bar.add(button(compile, "Compile to an executable beside the program (F6)"));
    bar.add(button(run, "Run the executable compiled last (F7)"));
    bar.add(button(stop, "Stop what is running (Shift+F5)"));
    bar.addSeparator();
    JButton refresh = new JButton("Refresh");
    refresh.setFocusable(false);
    refresh.setToolTipText("Make the visual area again from nothing, as when the editor starts (Ctrl+F5)");
    refresh.addActionListener(e -> visual.refresh());
    bar.add(refresh);
    bar.addSeparator();
    JLabel tl = new JLabel("Threads ");
    tl.setToolTipText("The thread budget the program is compiled with (THREADS)");
    bar.add(tl);
    threads.setValue(Math.max(1, Settings.getInt("threads", 1)));
    threads.setMaximumSize(new Dimension(80, 30));
    threads.setPreferredSize(new Dimension(70, 26));
    threads.setToolTipText("The thread budget the program is compiled with (THREADS); 1 by default");
    threads.addChangeListener(e -> Settings.setInt("threads", (Integer) threads.getValue()));
    bar.add(threads);
    bar.addSeparator();
    bar.add(javax.swing.Box.createHorizontalGlue());

    JPanel top = new JPanel(new BorderLayout());
    top.add(bar, BorderLayout.NORTH);
    top.add(findBar, BorderLayout.SOUTH);
    findBar.setVisible(false);

    JPanel statusBar = new JPanel(new BorderLayout());
    statusBar.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
    statusBar.add(status, BorderLayout.WEST);
    statusBar.add(memory, BorderLayout.EAST);

    JPanel content = new JPanel(new BorderLayout());
    content.add(top, BorderLayout.NORTH);
    content.add(main, BorderLayout.CENTER);
    content.add(statusBar, BorderLayout.SOUTH);
    setContentPane(content);
    setJMenuBar(menus());

    document.addListener(() -> {
      source.setKinds(document.kinds(), document.length());
      lineNumbers.update();
      updateTitle();
      updateStatus();
    });
    source.addCaretListener(e -> {
      lineNumbers.repaint();
      if (source.isFocusOwner()) {
        source.anchorStart = source.anchorEnd = -1;
        visual.follow(e.getDot(), Math.min(e.getDot(), e.getMark()), Math.max(e.getDot(), e.getMark()));
      }
      updateStatus();
    });
    source.addFocusListener(new java.awt.event.FocusAdapter() {
      @Override
      public void focusGained(java.awt.event.FocusEvent e) {
        source.anchorStart = source.anchorEnd = -1;
        source.repaint();
      }
    });
    visual.setListener((pos, s0, s1, a0, a1) -> {
      if (source.isFocusOwner()) return;
      int len = document.length();
      if (s0 != s1) {
        source.setCaretPosition(Math.min(s1 == pos ? s0 : s1, len));
        source.moveCaretPosition(Math.min(pos, len));
      } else {
        source.setCaretPosition(Math.min(pos, len));
      }
      source.anchorStart = a0;
      source.anchorEnd = a1;
      source.repaint();
      updateStatus();
    });
    source.addKeyListener(new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        sourceSuppressTyped = false;
        Macros.Macro m = Macros.find(Macros.strokeOf(e));
        if (m != null) {
          int at = document.applyMacro(m, source.getSelectionStart(), source.getSelectionEnd());
          source.setCaretPosition(Math.min(at, document.length()));
          e.consume();
          sourceSuppressTyped = true;
          return;
        }
        int key = e.getKeyCode();
        if ((key == KeyEvent.VK_TAB || key == KeyEvent.VK_ENTER || key == KeyEvent.VK_SPACE)
            && e.getModifiersEx() == 0 && source.getSelectionStart() == source.getSelectionEnd()
            && Settings.getBool("source.commands", false)) {
          Snippets.Expansion x = Snippets.at(document.text(), source.getCaretPosition());
          if (x != null) {
            document.replace(x.from, x.to, x.text);
            source.setCaretPosition(Math.min(x.cursor, document.length()));
            e.consume();
            sourceSuppressTyped = true;
            return;
          }
        }
        if (e.getKeyCode() == KeyEvent.VK_TAB && e.getModifiersEx() == 0
            && source.getSelectionStart() == source.getSelectionEnd()) {
          int s = document.nextEmptyGroupInBlock(source.getCaretPosition());
          if (s >= 0) {
            source.setCaretPosition(Math.min(s, document.length()));
            e.consume();
          }
        }
      }

      @Override
      public void keyTyped(KeyEvent e) {
        if (sourceSuppressTyped) {
          sourceSuppressTyped = false;
          e.consume();
        }
      }
    });

    Theme.addListener(this::applyTheme);
    applyMoreSettings();
    statusTimer = new Timer(2000, e -> updateMemory());
    statusTimer.start();
    setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    addWindowListener(new WindowAdapter() {
      @Override
      public void windowClosing(WindowEvent e) {
        exit();
      }

      @Override
      public void windowOpened(WindowEvent e) {
        main.setDividerLocation(share("window.split.output.share", AREAS_SHARE));
        main.validate();
        areas.setDividerLocation(share("window.split.areas.share", SOURCE_SHARE));
      }
    });
    Rectangle b = savedBounds();
    setBounds(b);
    newFile();
    SwingUtilities.invokeLater(() -> visual.requestFocusInWindow());
  }

  static final double SOURCE_SHARE = 0.4, AREAS_SHARE = 0.78;

  private static double share(String key, double def) {
    int perMille = Settings.getInt(key, -1);
    return perMille >= 50 && perMille <= 950 ? perMille / 1000.0 : def;
  }

  private static void saveShare(String key, JSplitPane p) {
    int whole = p.getHeight() - p.getDividerSize();
    if (whole > 0) Settings.setInt(key, (int) Math.round(1000.0 * p.getDividerLocation() / whole));
  }

  private static JComponent titled(String title, JComponent c) {
    JPanel p = new JPanel(new BorderLayout());
    JLabel l = new JLabel(" " + title);
    l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() - 1f));
    l.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
    p.add(l, BorderLayout.NORTH);
    p.add(c, BorderLayout.CENTER);
    return p;
  }

  private static JButton button(Action a, String tip) {
    JButton b = new JButton(a);
    b.setToolTipText(tip);
    b.setFocusable(false);
    return b;
  }

  private interface Act {
    void run(ActionEvent e);
  }

  private Action action(String name, KeyStroke key, Act body) {
    Action a = new AbstractAction(name) {
      @Override
      public void actionPerformed(ActionEvent e) {
        body.run(e);
      }
    };
    if (key != null) {
      a.putValue(Action.ACCELERATOR_KEY, key);
      reserved.put(key, name);
    }
    return a;
  }

  private JMenuItem item(String name, KeyStroke key, Act body) {
    return new JMenuItem(action(name, key, body));
  }

  private static KeyStroke ctrl(int code) {
    return KeyStroke.getKeyStroke(code, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
  }

  private static KeyStroke ctrlShift(int code) {
    return KeyStroke.getKeyStroke(code, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()
                                        | InputEvent.SHIFT_DOWN_MASK);
  }

  private JMenuBar menus() {
    JMenuBar mb = new JMenuBar();
    JMenu f = new JMenu("File");
    f.add(item("New", ctrl(KeyEvent.VK_N), e -> {
      if (confirmDiscard()) newFile();
    }));
    f.add(item("Open…", ctrl(KeyEvent.VK_O), e -> open(null)));
    f.add(recentMenu);
    f.addSeparator();
    f.add(item("Save", ctrl(KeyEvent.VK_S), e -> save()));
    f.add(item("Save as…", ctrlShift(KeyEvent.VK_S), e -> saveAs()));
    f.addSeparator();
    f.add(item("Save visual area as SVG…", null, e -> savePicture(true)));
    f.add(item("Save visual area as PNG…", null, e -> savePicture(false)));
    f.addSeparator();
    f.add(item("Exit", ctrl(KeyEvent.VK_Q), e -> exit()));
    mb.add(f);
    refreshRecent();

    JMenu ed = new JMenu("Edit");
    ed.add(item("Undo", ctrl(KeyEvent.VK_Z), e -> document.history.undo()));
    ed.add(item("Redo", ctrl(KeyEvent.VK_Y), e -> document.history.redo()));
    reserved.put(ctrlShift(KeyEvent.VK_Z), "Redo");
    getRootPane().registerKeyboardAction(e -> document.history.redo(), ctrlShift(KeyEvent.VK_Z),
                                         JComponent.WHEN_IN_FOCUSED_WINDOW);
    ed.addSeparator();
    ed.add(item("Cut", ctrl(KeyEvent.VK_X), e -> {
      if (visual.isFocusOwner()) visual.cut();
      else source.cut();
    }));
    ed.add(item("Copy", ctrl(KeyEvent.VK_C), e -> {
      if (visual.isFocusOwner()) visual.copy();
      else if (output.isFocusOwner()) output.copy();
      else source.copy();
    }));
    ed.add(item("Paste", ctrl(KeyEvent.VK_V), e -> {
      if (visual.isFocusOwner()) visual.paste();
      else source.paste();
    }));
    ed.add(item("Select all", ctrl(KeyEvent.VK_A), e -> {
      if (visual.isFocusOwner()) visual.selectAll();
      else if (output.isFocusOwner()) output.selectAll();
      else source.selectAll();
    }));
    ed.addSeparator();
    ed.add(item("Find and replace…", ctrl(KeyEvent.VK_F), e -> openFind(true)));
    ed.add(item("Find…", ctrl(KeyEvent.VK_H), e -> openFind(false)));
    ed.add(item("Find next", KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0), e -> {
      if (!findBar.isVisible()) openFind(false);
      else findBar.step(true);
    }));
    ed.add(item("Find previous", KeyStroke.getKeyStroke(KeyEvent.VK_F3, InputEvent.SHIFT_DOWN_MASK), e -> {
      if (!findBar.isVisible()) openFind(false);
      else findBar.step(false);
    }));
    mb.add(ed);

    JMenu r = new JMenu("Run");
    r.add(new JMenuItem(compileRun));
    r.add(new JMenuItem(compile));
    r.add(new JMenuItem(run));
    r.add(new JMenuItem(stop));
    r.addSeparator();
    r.add(item("Clear output", ctrl(KeyEvent.VK_L), e -> output.clear()));
    mb.add(r);

    JMenu v = new JMenu("View");
    v.add(item("Source area", ctrl(KeyEvent.VK_1), e -> source.requestFocusInWindow()));
    v.add(item("Visual area", ctrl(KeyEvent.VK_2), e -> visual.requestFocusInWindow()));
    v.addSeparator();
    v.add(item("Refresh visual area", KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.CTRL_DOWN_MASK),
               e -> visual.refresh()));
    mb.add(v);

    JMenu s = new JMenu("Settings");
    s.add(item("Macros…", null, e -> {
      new MacroDialog(this, reserved).setVisible(true);
      visual.repaint();
    }));
    s.add(item("Colors…", null, e -> new ColorsDialog(this).setVisible(true)));
    JMenu presets = new JMenu("Color preset");
    for (Theme.Preset p : Theme.Preset.values()) {
      presets.add(item(p.label, null, e -> {
        Theme.preset(p);
        Theme.changed();
        Settings.save();
      }));
    }
    s.add(presets);
    s.addSeparator();
    s.add(item("More settings…", null, e -> {
      PrefsDialog d = new PrefsDialog(this);
      d.setVisible(true);
      if (d.accepted()) applyMoreSettings();
    }));
    mb.add(s);

    JMenu h = new JMenu("Help");
    h.add(item("Keys and macros", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), e -> help()));
    h.add(item("About", null, e -> JOptionPane.showMessageDialog(this,
        "RQSL Editor\n\nThe program as written above, drawn below; compiled and run with the runtime's "
        + "compiler (rqsl).\nSettings: " + Settings.dir(), "About", JOptionPane.INFORMATION_MESSAGE)));
    mb.add(h);
    return mb;
  }

  private void refreshRecent() {
    recentMenu.removeAll();
    for (String p : Settings.recentFiles()) {
      JMenuItem it = new JMenuItem(p);
      it.addActionListener(e -> open(Paths.get(p)));
      recentMenu.add(it);
    }
    recentMenu.setEnabled(recentMenu.getItemCount() > 0);
  }

  private void help() {
    StringBuilder b = new StringBuilder("<html><body style='width:520px'>");
    b.append("<h3>Macros</h3><table>");
    for (Macros.Macro m : Macros.all()) {
      b.append("<tr><td>").append(esc(Macros.describe(m.key))).append("</td><td>").append(esc(m.name))
       .append("</td><td><tt>").append(esc(Macros.oneLine(m.snippet))).append("</tt></td></tr>");
    }
    b.append("</table><p>Settings → Macros… changes them. A snippet is typed as written; each {} in it "
             + "is an empty group (a box to type in). The cursor goes where the macro's cursor place is "
             + "set (in the Macros dialog), else into the first {}.</p>");
    b.append("<h3>The visual area</h3><p>Arrow keys move over what is drawn (Shift selects); Tab writes out "
             + "a command just typed (<tt>\\frac</tt>, <tt>\\sqrt</tt>, <tt>\\pmatrix2x3</tt> (rows x columns), <tt>\\tabular3</tt> (rows), <tt>\\cases3</tt>; "
             + "also Enter or Space; in the source area too when More settings turns it on), else goes to the next empty {} (after the last, the first again; "
             + "Shift+Tab: the one before). Typing ^ or _ in math makes a script; "
             + "Backspace on a group's edge steps into it, or removes the whole command when it is empty. "
             + "Ctrl+F5 (View → Refresh visual area, or Refresh on the toolbar) makes the visual area again "
             + "from nothing, as when the editor starts.</p>");
    b.append("<h3>Running</h3><p>F5 compiles and runs, F6 compiles, F7 runs the last compiled program, "
             + "Shift+F5 stops. The program is compiled beside its file and runs in its folder, so a file "
             + "named without a folder (read.csv(\"t.csv\")) is the one beside the program. The thread "
             + "budget is set when compiling.</p></body></html>");
    JOptionPane.showMessageDialog(this, b.toString(), "Keys and macros", JOptionPane.PLAIN_MESSAGE);
  }

  private static String esc(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private void applyMoreSettings() {
    Font sf = new Font(Settings.get("font.source.family", "Monospaced"), Font.PLAIN,
                       Settings.getInt("font.source.size", 14));
    source.setFont(sf);
    lineNumbers.update();
    lineNumbers.revalidate();
    output.setTextFont(new Font(Settings.get("font.source.family", "Monospaced"), Font.PLAIN,
                                Settings.getInt("font.output.size", 13)));
    Tex.clearCache();
    Layout.clearCache();
    visual.showArrowTargets = Settings.getBool("visual.arrows", true);
    visual.setSizes(Settings.getInt("font.math.size", 20), Settings.getInt("font.text.size", 20));
    visual.relayout();
    document.history.setLimit(Settings.getInt("undo.limit", 1000));
  }

  private void applyTheme() {
    SwingUtilities.updateComponentTreeUI(this);
    source.applyTheme();
    output.applyTheme();
    lineNumbers.repaint();
    visual.repaint();
    applyMoreSettings();
  }

  private void newFile() {
    file = null;
    document.load("");
    savedAt = document.changeCount();
    visual.setCursor(0, false);
    updateTitle();
  }

  private boolean dirty() {
    return document.changeCount() != savedAt;
  }

  private void updateTitle() {
    String name = file == null ? "Untitled" : file.getFileName().toString();
    setTitle((dirty() ? "• " : "") + name + (file != null ? " — " + file.getParent() : "") + " — RQSL Editor");
  }

  private boolean confirmDiscard() {
    if (!dirty()) return true;
    int r = JOptionPane.showConfirmDialog(this, "Save the changes to "
                                          + (file == null ? "this program" : file.getFileName()) + "?",
                                          "Unsaved changes", JOptionPane.YES_NO_CANCEL_OPTION);
    if (r == JOptionPane.CANCEL_OPTION || r == JOptionPane.CLOSED_OPTION) return false;
    return r != JOptionPane.YES_OPTION || save();
  }

  void open(Path p) {
    if (!confirmDiscard()) return;
    if (p == null) {
      JFileChooser fc = chooser();
      if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
      p = fc.getSelectedFile().toPath();
    }
    try {
      // UTF-8 only
      String t = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(p))).toString();
      if (t.startsWith("\uFEFF")) t = t.substring(1);
      t = t.replace("\r\n", "\n").replace('\r', '\n');
      file = p.toAbsolutePath().normalize();
      document.load(t);
      document.search.clear();
      savedAt = document.changeCount();
      source.setCaretPosition(0);
      visual.setCursor(0, false);
      Settings.addRecent(file);
      Settings.set("dir.last", file.getParent().toString());
      Settings.save();
      refreshRecent();
      updateTitle();
      output.append("Opened " + file + "\n", OutputPane.Kind.INFO);
    } catch (java.nio.charset.CharacterCodingException e) {
      output.append("Could not open " + p + ": it is not UTF-8 text\n", OutputPane.Kind.ERR);
    } catch (IOException | RuntimeException e) {
      output.append("Could not open " + p + ": " + e.getMessage() + "\n", OutputPane.Kind.ERR);
    }
  }

  private JFileChooser chooser() {
    String last = Settings.get("dir.last", System.getProperty("user.home"));
    JFileChooser fc = new JFileChooser(last);
    fc.setFileFilter(new FileNameExtensionFilter("RQSL programs (*.rqsl)", "rqsl"));
    return fc;
  }

  boolean save() {
    if (file == null) return saveAs();
    return write(file);
  }

  private boolean saveAs() {
    JFileChooser fc = chooser();
    if (file != null) fc.setSelectedFile(file.toFile());
    if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
    Path p = fc.getSelectedFile().toPath();
    if (!p.getFileName().toString().endsWith(".rqsl")) p = p.resolveSibling(p.getFileName() + ".rqsl");
    if (Files.exists(p) && !p.toAbsolutePath().normalize().equals(file)) {
      int r = JOptionPane.showConfirmDialog(this, p.getFileName() + " is there already. Replace it?",
                                            "Save as", JOptionPane.YES_NO_OPTION);
      if (r != JOptionPane.YES_OPTION) return false;
    }
    if (!write(p)) return false;
    file = p.toAbsolutePath().normalize();
    Settings.addRecent(file);
    Settings.set("dir.last", file.getParent().toString());
    Settings.save();
    refreshRecent();
    updateTitle();
    return true;
  }

  static java.util.List<java.awt.Image> icons() {
    java.util.List<java.awt.Image> list = new java.util.ArrayList<>();
    for (int size : new int[] {16, 24, 32, 48, 64, 128, 256}) {
      java.net.URL u = EditorFrame.class.getResource("icons/rqsl-" + size + ".png");
      if (u == null) continue;
      try {
        list.add(javax.imageio.ImageIO.read(u));
      } catch (IOException e) {
      }
    }
    return list;
  }

  private void savePicture(boolean svg) {
    if (!visual.hasPicture()) {
      JOptionPane.showMessageDialog(this, "The visual area is empty: there is nothing to save.",
                                    "Save visual area", JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    int scale = 1;
    if (!svg) {
      Object[] scales = {"1×", "2×", "3×", "4×"};
      Object pick = JOptionPane.showInputDialog(this, "Pixels per point of the visual area:", "Save visual area as PNG",
                                                JOptionPane.QUESTION_MESSAGE, null, scales, scales[1]);
      if (pick == null) return;
      scale = java.util.Arrays.asList(scales).indexOf(pick) + 1;
    }
    String ext = svg ? "svg" : "png";
    String last = Settings.get("dir.picture", Settings.get("dir.last", System.getProperty("user.home")));
    JFileChooser fc = new JFileChooser(last);
    fc.setFileFilter(new FileNameExtensionFilter(svg ? "SVG pictures (*.svg)" : "PNG pictures (*.png)", ext));
    String base = file != null ? file.getFileName().toString().replaceFirst("\\.rqsl$", "") : "program";
    fc.setSelectedFile(new java.io.File(last, base + "." + ext));
    if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
    Path p = fc.getSelectedFile().toPath();
    if (!p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith("." + ext)) {
      p = p.resolveSibling(p.getFileName() + "." + ext);
    }
    if (Files.exists(p)) {
      int r = JOptionPane.showConfirmDialog(this, p.getFileName() + " is there already. Replace it?",
                                            "Save visual area", JOptionPane.YES_NO_OPTION);
      if (r != JOptionPane.YES_OPTION) return;
    }
    try {
      writePicture(visual, p, svg, scale);
      Settings.set("dir.picture", p.toAbsolutePath().getParent().toString());
      Settings.save();
      output.append("Saved the visual area as " + p + "\n", OutputPane.Kind.INFO);
    } catch (IOException | RuntimeException ex) {
      JOptionPane.showMessageDialog(this, "Could not save " + p.getFileName() + ": " + ex.getMessage(),
                                    "Save visual area", JOptionPane.ERROR_MESSAGE);
    }
  }

  static void writePicture(VisualView view, Path p, boolean svg, int scale) throws IOException {
    java.awt.Dimension d = view.pictureSize();
    if (svg) {
      SvgGraphics g = new SvgGraphics();
      view.paintPicture(g);
      Files.write(p, g.document(d.width, d.height).getBytes(StandardCharsets.UTF_8));
    } else {
      java.awt.image.BufferedImage img =
          new java.awt.image.BufferedImage(d.width * scale, d.height * scale, java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g = img.createGraphics();
      try {
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                           java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.scale(scale, scale);
        view.paintPicture(g);
      } finally {
        g.dispose();
      }
      if (!javax.imageio.ImageIO.write(img, "png", p.toFile())) throw new IOException("no PNG writer");
    }
  }

  private boolean write(Path p) {
    try {
      Path tmp = p.resolveSibling("." + p.getFileName() + ".saving");
      Files.write(tmp, document.text().getBytes(StandardCharsets.UTF_8));
      try {
        Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
        Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
      }
      savedAt = document.changeCount();
      updateTitle();
      return true;
    } catch (IOException e) {
      output.append("Could not save " + p + ": " + e.getMessage() + "\n", OutputPane.Kind.ERR);
      return false;
    }
  }

  private void build(boolean thenRun) {
    if (file == null || dirty()) {
      if (!save()) return;
    }
    runner.compile(file, (Integer) threads.getValue(), thenRun);
  }

  private void runOnly() {
    if (file == null) {
      output.append("Save and compile the program first.\n", OutputPane.Kind.ERR);
      return;
    }
    runner.run(file, (Integer) threads.getValue());
  }

  private void openFind(boolean replace) {
    String sel = visual.isFocusOwner() ? visual.selectedText() : source.getSelectedText();
    findBar.setVisible(true);
    revalidate();
    findBar.open(replace, sel);
  }

  @Override
  public void closeFind() {
    findBar.closed();
    findBar.setVisible(false);
    revalidate();
    source.repaint();
    visual.repaint();
    visual.requestFocusInWindow();
  }

  @Override
  public int caret() {
    return visual.cursor();
  }

  @Override
  public void showMatch(int start, int end) {
    if (start >= 0) {
      int len = document.length();
      source.setCaretPosition(Math.min(start, len));
      source.moveCaretPosition(Math.min(end, len));
      visual.setCursor(Math.min(start, len), false);
      try {
        Rectangle r = source.modelToView2D(Math.min(start, len)).getBounds();
        source.scrollRectToVisible(new Rectangle(r.x - 40, r.y - 20, 80, r.height + 40));
      } catch (javax.swing.text.BadLocationException | NullPointerException ignored) {
      }
    }
    source.repaint();
    visual.repaint();
  }

  private void updateStatus() {
    int pos = visual.isFocusOwner() ? visual.cursor() : source.getCaretPosition();
    try {
      int line = source.getLineOfOffset(Math.min(pos, document.length()));
      int col = pos - source.getLineStartOffset(line);
      status.setText("Line " + (line + 1) + ", column " + (col + 1) + "   " + document.length() + " characters");
    } catch (javax.swing.text.BadLocationException e) {
      status.setText(" ");
    }
  }

  private void updateMemory() {
    Runtime r = Runtime.getRuntime();
    long used = (r.totalMemory() - r.freeMemory()) >> 20;
    memory.setText("Memory " + used + " MB");
  }

  private Rectangle savedBounds() {
    Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
    int w = Settings.getInt("window.w", Math.min(1300, scr.width - 80));
    int h = Settings.getInt("window.h", Math.min(920, scr.height - 80));
    int x = Settings.getInt("window.x", (scr.width - w) / 2);
    int y = Settings.getInt("window.y", (scr.height - h) / 2);
    if (x < 0 || y < 0 || x + 100 > scr.width || y + 100 > scr.height) {
      x = (scr.width - w) / 2;
      y = (scr.height - h) / 2;
    }
    return new Rectangle(x, y, w, h);
  }

  void exit() {
    if (!confirmDiscard()) return;
    if (runner.busy()) runner.stop();
    if ((getExtendedState() & MAXIMIZED_BOTH) == 0) {
      Settings.setInt("window.x", getX());
      Settings.setInt("window.y", getY());
      Settings.setInt("window.w", getWidth());
      Settings.setInt("window.h", getHeight());
    }
    saveShare("window.split.areas.share", areas);
    saveShare("window.split.output.share", main);
    Settings.save();
    statusTimer.stop();
    visual.dispose();
    output.dispose();
    runner.dispose();
    dispose();
    System.exit(0);
  }
}
