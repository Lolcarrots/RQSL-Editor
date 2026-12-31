package rqsleditor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

final class ColorsDialog extends JDialog {
  private final Map<Theme.Key, Color> before;
  private final Theme.Preset beforeBase;
  private final Map<Theme.Key, JButton> swatches = new EnumMap<>(Theme.Key.class);
  private final Map<Theme.Key, JTextField> hexes = new EnumMap<>(Theme.Key.class);

  ColorsDialog(Window owner) {
    super(owner, "Colors", ModalityType.APPLICATION_MODAL);
    before = Theme.snapshot();
    beforeBase = Theme.base();
    setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    addWindowListener(new java.awt.event.WindowAdapter() {
      @Override
      public void windowClosing(java.awt.event.WindowEvent e) {
        cancel();
      }
    });

    JPanel rows = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.insets = new Insets(2, 8, 2, 8);
    c.anchor = GridBagConstraints.WEST;
    int y = 0;
    Theme.Group last = null;
    for (Theme.Key k : Theme.Key.values()) {
      if (k.group != last) {
        last = k.group;
        JLabel h = new JLabel(title(k.group));
        h.setFont(h.getFont().deriveFont(java.awt.Font.BOLD, h.getFont().getSize2D() + 1f));
        h.setBorder(BorderFactory.createEmptyBorder(y == 0 ? 2 : 12, 0, 4, 0));
        c.gridx = 0;
        c.gridy = y++;
        c.gridwidth = 3;
        rows.add(h, c);
        c.gridwidth = 1;
      }
      JButton sw = new JButton(new Swatch(k));
      sw.setPreferredSize(new Dimension(44, 22));
      sw.setToolTipText("Choose…");
      sw.addActionListener(e -> choose(k));
      JTextField hex = new JTextField(hex(Theme.get(k)), 7);
      hex.addActionListener(e -> fromHex(k, hex));
      hex.addFocusListener(new java.awt.event.FocusAdapter() {
        @Override
        public void focusLost(java.awt.event.FocusEvent e) {
          fromHex(k, hex);
        }
      });
      swatches.put(k, sw);
      hexes.put(k, hex);
      c.gridy = y++;
      c.gridx = 0;
      rows.add(sw, c);
      c.gridx = 1;
      rows.add(hex, c);
      c.gridx = 2;
      c.weightx = 1;
      rows.add(new JLabel(k.label), c);
      c.weightx = 0;
    }
    JScrollPane scroll = new JScrollPane(rows);
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    scroll.setPreferredSize(new Dimension(720, 580));
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);

    javax.swing.JComboBox<Theme.Preset> presets = new javax.swing.JComboBox<>(Theme.Preset.values());
    presets.setRenderer(new javax.swing.DefaultListCellRenderer() {
      @Override
      public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> l, Object v, int i,
                                                             boolean sel, boolean foc) {
        return super.getListCellRendererComponent(l, ((Theme.Preset) v).label, i, sel, foc);
      }
    });
    presets.setSelectedItem(Theme.base());
    JButton apply = new JButton("Use preset");
    apply.addActionListener(e -> preset((Theme.Preset) presets.getSelectedItem()));
    JButton ok = new JButton("OK");
    ok.addActionListener(e -> {
      Settings.save();
      dispose();
    });
    JButton cancel = new JButton("Cancel");
    cancel.addActionListener(e -> cancel());
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT));
    left.add(presets);
    left.add(apply);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    right.add(ok);
    right.add(cancel);
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.add(left, BorderLayout.WEST);
    buttons.add(right, BorderLayout.EAST);
    JLabel note = new JLabel("  The syntax colors are used in both areas: the source, and the drawn program.");
    note.setBorder(BorderFactory.createEmptyBorder(6, 4, 2, 4));
    getContentPane().add(note, BorderLayout.NORTH);
    getContentPane().add(scroll, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    getRootPane().setDefaultButton(ok);
    getRootPane().registerKeyboardAction(e -> cancel(), KeyStroke.getKeyStroke("ESCAPE"),
                                         JComponent.WHEN_IN_FOCUSED_WINDOW);
    pack();
    setLocationRelativeTo(owner);
  }

  private static String title(Theme.Group g) {
    switch (g) {
      case WINDOW: return "Window";
      case SOURCE: return "Source area";
      case VISUAL: return "Visual area";
      case OUTPUT: return "Output";
      case SEARCH: return "Search";
      default: return "Syntax (both areas)";
    }
  }

  static String hex(Color c) {
    return String.format("#%06X", c.getRGB() & 0xFFFFFF);
  }

  private void choose(Theme.Key k) {
    Color c = JColorChooser.showDialog(this, k.label, Theme.get(k));
    if (c != null) set(k, c);
  }

  private void fromHex(Theme.Key k, JTextField f) {
    String t = f.getText().trim().replace("#", "");
    try {
      if (t.length() != 6) throw new NumberFormatException();
      Color c = new Color(Integer.parseInt(t, 16));
      if (!c.equals(Theme.get(k))) set(k, c);
      f.setForeground(javax.swing.UIManager.getColor("TextField.foreground"));
    } catch (NumberFormatException e) {
      f.setForeground(Theme.get(Theme.Key.OUTPUT_ERROR));
    }
  }

  private void set(Theme.Key k, Color c) {
    Theme.set(k, c);
    refresh();
  }

  private void preset(Theme.Preset p) {
    Theme.preset(p);
    refresh();
  }

  private void refresh() {
    Theme.changed();
    SwingUtilities.updateComponentTreeUI(this);
    for (Theme.Key k : Theme.Key.values()) {
      hexes.get(k).setText(hex(Theme.get(k)));
      swatches.get(k).repaint();
    }
  }

  private void cancel() {
    Theme.restore(before, beforeBase);
    Theme.changed();
    dispose();
  }

  private static final class Swatch implements Icon {
    private final Theme.Key key;

    Swatch(Theme.Key key) {
      this.key = key;
    }

    @Override
    public void paintIcon(java.awt.Component c, Graphics g, int x, int y) {
      g.setColor(Theme.get(key));
      g.fillRect(x, y, getIconWidth(), getIconHeight());
      g.setColor(Color.GRAY);
      g.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
    }

    @Override
    public int getIconWidth() {
      return 28;
    }

    @Override
    public int getIconHeight() {
      return 14;
    }
  }
}
