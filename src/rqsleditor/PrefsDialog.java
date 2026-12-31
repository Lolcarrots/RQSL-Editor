package rqsleditor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;

final class PrefsDialog extends JDialog {
  private boolean accepted;

  private final JTextField runtime = new JTextField(32);
  private final JLabel runtimeNote = new JLabel(" ");
  private final JTextField extraPath = new JTextField(32);
  private final JSpinner sourceSize = new JSpinner(new SpinnerNumberModel(14, 8, 40, 1));
  private final JSpinner mathSize = new JSpinner(new SpinnerNumberModel(20, 10, 60, 1));
  private final JSpinner textSize = new JSpinner(new SpinnerNumberModel(20, 8, 60, 1));
  private final JSpinner outputSize = new JSpinner(new SpinnerNumberModel(13, 8, 40, 1));
  private final JComboBox<String> sourceFamily;
  private final JTextField jlatexmath = new JTextField(32);
  private final javax.swing.JCheckBox arrows = new javax.swing.JCheckBox("Show where the arrow keys go");
  private final javax.swing.JCheckBox sourceCommands =
      new javax.swing.JCheckBox("Write out commands as typed (\\cases3, \\pmatrix2x3, \\frac), as the visual area does");
  private final JSpinner undo = new JSpinner(new SpinnerNumberModel(1000, 10, 100000, 100));

  PrefsDialog(Window owner) {
    super(owner, "More settings", ModalityType.APPLICATION_MODAL);
    String[] fams = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
    String[] withLogical = new String[fams.length + 5];
    String[] logical = {"Serif", "SansSerif", "Monospaced", "Dialog", "DialogInput"};
    System.arraycopy(logical, 0, withLogical, 0, 5);
    System.arraycopy(fams, 0, withLogical, 5, fams.length);
    sourceFamily = new JComboBox<>(withLogical);

    runtime.setText(Settings.get("runtime.folder", ""));
    extraPath.setText(Settings.get("path.extra", ""));
    sourceSize.setValue(Settings.getInt("font.source.size", 14));
    mathSize.setValue(Settings.getInt("font.math.size", 20));
    textSize.setValue(Settings.getInt("font.text.size", 20));
    outputSize.setValue(Settings.getInt("font.output.size", 13));
    sourceFamily.setSelectedItem(Settings.get("font.source.family", "Monospaced"));
    undo.setValue(Settings.getInt("undo.limit", 1000));
    jlatexmath.setText(Settings.get("jlatexmath.jar", ""));
    arrows.setSelected(Settings.getBool("visual.arrows", true));
    sourceCommands.setSelected(Settings.getBool("source.commands", false));
    runtime.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      @Override
      public void insertUpdate(javax.swing.event.DocumentEvent e) {
        checkRuntime();
      }

      @Override
      public void removeUpdate(javax.swing.event.DocumentEvent e) {
        checkRuntime();
      }

      @Override
      public void changedUpdate(javax.swing.event.DocumentEvent e) {
        checkRuntime();
      }
    });
    checkRuntime();

    JButton browse = new JButton("Browse…");
    browse.addActionListener(e -> {
      JFileChooser fc = new JFileChooser(runtime.getText().isBlank() ? null : runtime.getText());
      fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
      fc.setDialogTitle("The runtime folder (with bin/rqsl in it)");
      if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
        runtime.setText(fc.getSelectedFile().getAbsolutePath());
      }
    });

    JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    GridBagConstraints c = new GridBagConstraints();
    c.insets = new Insets(3, 4, 3, 4);
    c.anchor = GridBagConstraints.WEST;
    int y = 0;
    y = section(p, c, y, "Compiling and running");
    JPanel rp = new JPanel(new BorderLayout(6, 0));
    rp.add(runtime, BorderLayout.CENTER);
    rp.add(browse, BorderLayout.EAST);
    y = row(p, c, y, "Runtime folder", rp);
    y = row(p, c, y, "", runtimeNote);
    y = row(p, c, y, "Also look for programs in", extraPath);
    y = row(p, c, y, "", new JLabel("<html><body style='width:420px'><small>Folders put before PATH when compiling (where nim, gcc "
                                    + "and swipl are, if a launcher's PATH lacks them), separated by "
                                    + java.io.File.pathSeparator + "</small></html>"));
    y = section(p, c, y, "Source area");
    y = row(p, c, y, "Font", sourceFamily);
    y = row(p, c, y, "Size", sourceSize);
    y = row(p, c, y, "", sourceCommands);
    y = row(p, c, y, "", new JLabel("<html><body style='width:420px'><small>Tab, Enter or Space right after one "
                                    + "writes it out.</small></html>"));
    y = section(p, c, y, "Visual area");
    y = row(p, c, y, "Math size", mathSize);
    y = row(p, c, y, "Text size", textSize);
    y = row(p, c, y, "", arrows);
    y = row(p, c, y, "Math drawing library (jlatexmath jar)", jlatexmath);
    y = row(p, c, y, "", new JLabel("<html><body style='width:420px'><small>" + "In use, from " + Tex.where() + ". Empty: the lib folder beside the editor, or the "
                                    + "class path. A change takes effect when the editor starts.</small></html>"));
    y = section(p, c, y, "Other");
    y = row(p, c, y, "Output size", outputSize);
    y = row(p, c, y, "Undo steps kept", undo);

    JButton ok = new JButton("OK");
    ok.addActionListener(e -> {
      store();
      accepted = true;
      dispose();
    });
    JButton cancel = new JButton("Cancel");
    cancel.addActionListener(e -> dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    buttons.add(ok);
    buttons.add(cancel);
    getContentPane().add(p, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    getRootPane().setDefaultButton(ok);
    getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                                         JComponent.WHEN_IN_FOCUSED_WINDOW);
    pack();
    setLocationRelativeTo(owner);
  }

  private static int section(JPanel p, GridBagConstraints c, int y, String title) {
    JLabel l = new JLabel(title);
    l.setFont(l.getFont().deriveFont(java.awt.Font.BOLD));
    l.setBorder(BorderFactory.createEmptyBorder(y == 0 ? 0 : 10, 0, 2, 0));
    c.gridx = 0;
    c.gridy = y;
    c.gridwidth = 2;
    p.add(l, c);
    c.gridwidth = 1;
    return y + 1;
  }

  private static int row(JPanel p, GridBagConstraints c, int y, String label, JComponent comp) {
    c.gridx = 0;
    c.gridy = y;
    c.fill = GridBagConstraints.NONE;
    c.weightx = 0;
    p.add(new JLabel(label), c);
    c.gridx = 1;
    c.fill = GridBagConstraints.HORIZONTAL;
    c.weightx = 1;
    p.add(comp, c);
    c.fill = GridBagConstraints.NONE;
    c.weightx = 0;
    return y + 1;
  }

  private void checkRuntime() {
    String t = runtime.getText().trim();
    Path found;
    String how;
    if (t.isEmpty()) {
      Settings.set("runtime.folder", null);
      String saved = runtime.getText();
      found = Runner.runtimeFolder();
      how = found == null ? "Not found: set it to the folder with bin/rqsl in it."
                          : "Found by itself: " + found;
      Settings.set("runtime.folder", saved.isEmpty() ? null : saved);
    } else {
      found = Paths.get(t);
      how = Files.isRegularFile(found.resolve("bin").resolve(Runner.exe("rqsl")))
            ? "The compiler is there." : "There is no bin/rqsl in that folder.";
    }
    runtimeNote.setText("<html><small>" + how + "</small></html>");
  }

  private void store() {
    Settings.set("runtime.folder", runtime.getText().trim().isEmpty() ? null : runtime.getText().trim());
    Settings.set("path.extra", extraPath.getText().trim().isEmpty() ? null : extraPath.getText().trim());
    Settings.setInt("font.source.size", (Integer) sourceSize.getValue());
    Settings.setInt("font.math.size", (Integer) mathSize.getValue());
    Settings.setInt("font.text.size", (Integer) textSize.getValue());
    Settings.setInt("font.output.size", (Integer) outputSize.getValue());
    Settings.set("font.source.family", (String) sourceFamily.getSelectedItem());
    Settings.setInt("undo.limit", (Integer) undo.getValue());
    Settings.setBool("visual.arrows", arrows.isSelected());
    Settings.setBool("source.commands", sourceCommands.isSelected());
    Settings.set("jlatexmath.jar", jlatexmath.getText().trim().isEmpty() ? null : jlatexmath.getText().trim());
    Settings.save();
  }

  boolean accepted() {
    return accepted;
  }
}
