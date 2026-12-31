package rqsleditor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

final class MacroDialog extends JDialog {
  private final List<Macros.Macro> list = new ArrayList<>();
  private final Map<KeyStroke, String> reserved;
  private final Model model = new Model();
  private final JTable table = new JTable(model);
  private final JTextField name = new JTextField(20);
  private final JTextField keys = new JTextField(16);
  private final JTextArea snippet = new JTextArea(4, 40) {
    @Override
    protected void paintComponent(java.awt.Graphics g) {
      super.paintComponent(g);
      Macros.Macro m = selected();
      if (m == null || m.cursor < 0 || m.cursor > getDocument().getLength()) return;
      try {
        java.awt.geom.Rectangle2D r = modelToView2D(m.cursor);
        if (r == null) return;
        java.awt.Graphics2D g2 = (java.awt.Graphics2D) g;
        g2.setColor(Theme.get(Theme.Key.ACCENT));
        int x = (int) r.getX(), y = (int) r.getY(), h = (int) r.getHeight();
        g2.fillRect(x - 1, y, 2, h);
        g2.fillPolygon(new int[]{x - 4, x + 4, x}, new int[]{y + h + 4, y + h + 4, y + h - 1}, 3);
      } catch (javax.swing.text.BadLocationException ignored) {
      }
    }
  };
  private final JLabel preview = new JLabel(" ");
  private final JLabel warning = new JLabel(" ");
  private boolean filling;

  MacroDialog(Window owner, Map<KeyStroke, String> reserved) {
    super(owner, "Macros", ModalityType.APPLICATION_MODAL);
    this.reserved = reserved;
    for (Macros.Macro m : Macros.all()) list.add(m.copy());

    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.getColumnModel().getColumn(0).setPreferredWidth(150);
    table.getColumnModel().getColumn(1).setPreferredWidth(130);
    table.getColumnModel().getColumn(2).setPreferredWidth(300);
    table.setRowHeight(table.getFontMetrics(table.getFont()).getHeight() + 6);
    table.getSelectionModel().addListSelectionListener(e -> {
      if (!e.getValueIsAdjusting()) fill();
    });

    keys.setEditable(false);
    keys.setToolTipText("Click here and press the key or the combination");
    keys.setFocusTraversalKeysEnabled(false);
    keys.addKeyListener(new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        KeyStroke ks = Macros.strokeOf(e);
        e.consume();
        if (ks == null) return;
        Macros.Macro m = selected();
        if (m == null) return;
        m.key = ks;
        keys.setText(Macros.describe(ks));
        changed();
      }

      @Override
      public void keyTyped(KeyEvent e) {
        e.consume();
      }
    });
    JButton clearKeys = new JButton("No key");
    clearKeys.addActionListener(e -> {
      Macros.Macro m = selected();
      if (m == null) return;
      m.key = null;
      keys.setText("");
      changed();
    });
    snippet.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
    DocumentListener dl = new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        edited();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        edited();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        edited();
      }
    };
    name.getDocument().addDocumentListener(dl);
    snippet.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        Macros.Macro m = selected();
        if (!filling && m != null && m.cursor >= 0 && e.getOffset() < m.cursor) m.cursor += e.getLength();
        edited();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        Macros.Macro m = selected();
        if (!filling && m != null && m.cursor >= 0 && e.getOffset() < m.cursor) {
          m.cursor = Math.max(e.getOffset(), m.cursor - e.getLength());
        }
        edited();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        edited();
      }
    });
    JButton cursorHere = new JButton("Cursor here");
    cursorHere.setToolTipText("The cursor goes where it is now in the snippet (marked under the text)");
    cursorHere.addActionListener(e -> {
      Macros.Macro m = selected();
      if (m == null) return;
      m.cursor = snippet.getCaretPosition();
      snippet.repaint();
      changed();
    });
    JButton cursorAuto = new JButton("Cursor in the first {}");
    cursorAuto.setToolTipText("No place set: the cursor goes into the first {} (or after the snippet)");
    cursorAuto.addActionListener(e -> {
      Macros.Macro m = selected();
      if (m == null) return;
      m.cursor = -1;
      snippet.repaint();
      changed();
    });
    preview.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
    warning.setForeground(Theme.get(Theme.Key.OUTPUT_ERROR));

    JPanel form = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.insets = new Insets(3, 6, 3, 6);
    c.anchor = GridBagConstraints.WEST;
    c.gridx = 0;
    c.gridy = 0;
    form.add(new JLabel("Name"), c);
    c.gridx = 1;
    c.fill = GridBagConstraints.HORIZONTAL;
    form.add(name, c);
    c.gridx = 0;
    c.gridy = 1;
    c.fill = GridBagConstraints.NONE;
    form.add(new JLabel("Key"), c);
    JPanel kp = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    kp.add(keys);
    kp.add(javax.swing.Box.createHorizontalStrut(6));
    kp.add(clearKeys);
    c.gridx = 1;
    form.add(kp, c);
    c.gridx = 0;
    c.gridy = 2;
    c.anchor = GridBagConstraints.NORTHWEST;
    form.add(new JLabel("Snippet"), c);
    c.gridx = 1;
    c.fill = GridBagConstraints.BOTH;
    c.weightx = 1;
    c.weighty = 1;
    form.add(new JScrollPane(snippet), c);
    c.gridy = 3;
    c.weighty = 0;
    c.fill = GridBagConstraints.HORIZONTAL;
    JPanel cp = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    cp.add(cursorHere);
    cp.add(javax.swing.Box.createHorizontalStrut(6));
    cp.add(cursorAuto);
    form.add(cp, c);
    c.gridy = 4;
    form.add(preview, c);
    c.gridy = 5;
    form.add(warning, c);
    c.gridy = 6;
    JLabel help = new JLabel("<html>A snippet is typed as written. Each <b>{}</b> is an empty group, shown "
                             + "as a box to type in: the cursor goes into the first, and Tab goes to the next "
                             + "(Shift+Tab: the one before). For the cursor to go elsewhere, put the "
                             + "cursor there in the snippet and press <b>Cursor here</b>: the place is marked "
                             + "under the text and kept with the macro, apart from its text, so nothing "
                             + "written in a snippet means anything but itself. Text selected when the macro "
                             + "runs goes where the cursor would.</html>");
    help.setFont(help.getFont().deriveFont(Font.PLAIN));
    form.add(help, c);
    form.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

    JButton add = new JButton("Add");
    add.addActionListener(e -> {
      list.add(new Macros.Macro("New macro", null, "{}"));
      model.fireTableDataChanged();
      table.setRowSelectionInterval(list.size() - 1, list.size() - 1);
      name.requestFocusInWindow();
      name.selectAll();
    });
    JButton remove = new JButton("Remove");
    remove.addActionListener(e -> {
      int r = table.getSelectedRow();
      if (r < 0) return;
      list.remove(r);
      model.fireTableDataChanged();
      if (!list.isEmpty()) {
        int n = Math.min(r, list.size() - 1);
        table.setRowSelectionInterval(n, n);
      } else {
        fill();
      }
    });
    JButton up = new JButton("Up");
    up.addActionListener(e -> move(-1));
    JButton down = new JButton("Down");
    down.addActionListener(e -> move(1));
    JButton defaults = new JButton("Restore defaults");
    defaults.addActionListener(e -> {
      list.clear();
      list.addAll(Macros.defaults());
      model.fireTableDataChanged();
      if (!list.isEmpty()) table.setRowSelectionInterval(0, 0);
    });
    JButton ok = new JButton("OK");
    ok.addActionListener(e -> {
      Macros.set(list);
      Macros.save();
      dispose();
    });
    JButton cancel = new JButton("Cancel");
    cancel.addActionListener(e -> dispose());

    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT));
    left.add(add);
    left.add(remove);
    left.add(up);
    left.add(down);
    left.add(defaults);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    right.add(ok);
    right.add(cancel);
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.add(left, BorderLayout.WEST);
    buttons.add(right, BorderLayout.EAST);

    JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), form);
    split.setResizeWeight(0.6);
    getContentPane().add(split, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                                         JComponent.WHEN_IN_FOCUSED_WINDOW);
    setPreferredSize(new Dimension(760, 640));
    pack();
    split.setDividerLocation(0.55);
    setLocationRelativeTo(owner);
    if (!list.isEmpty()) table.setRowSelectionInterval(0, 0);
    else fill();
  }

  private Macros.Macro selected() {
    int r = table.getSelectedRow();
    return r >= 0 && r < list.size() ? list.get(r) : null;
  }

  private void move(int d) {
    int r = table.getSelectedRow();
    int n = r + d;
    if (r < 0 || n < 0 || n >= list.size()) return;
    Macros.Macro m = list.remove(r);
    list.add(n, m);
    model.fireTableDataChanged();
    table.setRowSelectionInterval(n, n);
  }

  private void fill() {
    filling = true;
    try {
      Macros.Macro m = selected();
      boolean on = m != null;
      name.setEnabled(on);
      keys.setEnabled(on);
      snippet.setEnabled(on);
      name.setText(on ? m.name : "");
      keys.setText(on ? Macros.describe(m.key) : "");
      snippet.setText(on ? m.snippet : "");
      snippet.setCaretPosition(0);
    } finally {
      filling = false;
    }
    changed();
  }

  private void edited() {
    if (filling) return;
    Macros.Macro m = selected();
    if (m == null) return;
    m.name = name.getText();
    m.snippet = snippet.getText();
    int r = table.getSelectedRow();
    model.fireTableRowsUpdated(r, r);
    changed();
  }

  private void changed() {
    Macros.Macro m = selected();
    if (m == null) {
      preview.setText(" ");
      warning.setText(" ");
      return;
    }
    Macros.Typed ty = Macros.expand(m);
    String b = ty.text.substring(0, ty.cursor) + "▮" + ty.text.substring(ty.cursor);
    preview.setText("Types: " + Macros.oneLine(b) + "   (▮ the cursor)");
    List<String> w = new ArrayList<>();
    if (m.key != null) {
      for (Macros.Macro o : list) {
        if (o != m && m.key.equals(o.key)) w.add("the macro \"" + o.name + "\" has the same key");
      }
      String r = reserved.get(m.key);
      if (r != null) w.add("the key is the editor's for " + r + " (the macro takes it over)");
      if (Macros.takesTyping(m.key)) w.add("the key types a character: the macro takes its place when typing");
    }
    warning.setText(w.isEmpty() ? " " : "Note: " + String.join("; ", w) + ".");
    table.repaint();
  }

  private final class Model extends AbstractTableModel {
    @Override
    public int getRowCount() {
      return list.size();
    }

    @Override
    public int getColumnCount() {
      return 3;
    }

    @Override
    public String getColumnName(int c) {
      return c == 0 ? "Name" : c == 1 ? "Key" : "Snippet";
    }

    @Override
    public Object getValueAt(int r, int c) {
      Macros.Macro m = list.get(r);
      if (c == 0) return m.name;
      if (c == 1) {
        if (m.key == null) return "";
        boolean clash = false;
        for (Macros.Macro o : list) clash |= o != m && m.key.equals(o.key);
        return Macros.describe(m.key) + (clash ? "  (twice!)" : "");
      }
      return Macros.oneLine(m.snippet);
    }
  }
}
