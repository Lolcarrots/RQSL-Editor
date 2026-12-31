package rqsleditor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class FindBar extends JPanel {
  interface Host {
    void showMatch(int start, int end);

    int caret();

    void closeFind();
  }

  private final Document document;
  private final Host host;
  private final JTextField find = new JTextField(22);
  private final JTextField replace = new JTextField(18);
  private final JCheckBox matchCase = new JCheckBox("Match case");
  private final JCheckBox word = new JCheckBox("Whole word");
  private final JCheckBox regex = new JCheckBox("Regex");
  private final JLabel status = new JLabel(" ");
  private final JPanel replaceRow;
  private final Timer refresh;

  FindBar(Document document, Host host) {
    super(new BorderLayout());
    this.document = document;
    this.host = host;
    setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
    refresh = new Timer(150, e -> research(false));
    refresh.setRepeats(false);

    JButton prev = new JButton("◀");
    prev.setToolTipText("Previous (Shift+Enter, Shift+F3)");
    prev.addActionListener(e -> step(false));
    JButton next = new JButton("▶");
    next.setToolTipText("Next (Enter, F3)");
    next.addActionListener(e -> step(true));
    JButton close = new JButton("✕");
    close.setToolTipText("Close (Esc)");
    close.addActionListener(e -> host.closeFind());
    JButton one = new JButton("Replace");
    one.addActionListener(e -> replaceOne());
    JButton all = new JButton("Replace all");
    all.addActionListener(e -> replaceAll());
    for (JButton b : new JButton[]{prev, next, close}) b.setMargin(new java.awt.Insets(1, 6, 1, 6));

    JPanel findRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
    findRow.add(new JLabel("Find"));
    findRow.add(find);
    findRow.add(prev);
    findRow.add(next);
    findRow.add(matchCase);
    findRow.add(word);
    findRow.add(regex);
    findRow.add(status);
    replaceRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
    replaceRow.add(new JLabel("Replace"));
    replaceRow.add(replace);
    replaceRow.add(one);
    replaceRow.add(all);
    JPanel rows = new JPanel(new BorderLayout());
    rows.add(findRow, BorderLayout.NORTH);
    rows.add(replaceRow, BorderLayout.SOUTH);
    JPanel closeP = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 1));
    closeP.add(close);
    add(rows, BorderLayout.CENTER);
    add(closeP, BorderLayout.EAST);

    find.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        research(true);
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        research(true);
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        research(true);
      }
    });
    for (JCheckBox b : new JCheckBox[]{matchCase, word, regex}) {
      b.setFocusable(false);
      b.addActionListener(e -> research(true));
    }
    KeyAdapter keys = new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_ENTER) {
          if (e.getSource() == replace && !e.isShiftDown()) replaceOne();
          else step(!e.isShiftDown());
          e.consume();
        } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
          host.closeFind();
          e.consume();
        }
      }
    };
    find.addKeyListener(keys);
    replace.addKeyListener(keys);
    document.addListener(() -> {
      if (isShowing()) refresh.restart();
    });
  }

  void open(boolean withReplace, String selected) {
    replaceRow.setVisible(withReplace);
    if (selected != null && !selected.isEmpty() && selected.indexOf('\n') < 0) {
      find.setText(regex.isSelected() ? Pattern.quote(selected) : selected);
    }
    find.requestFocusInWindow();
    find.selectAll();
    research(true);
  }

  void closed() {
    refresh.stop();
    document.search.clear();
  }

  private void research(boolean jump) {
    Search s = document.search;
    Pattern p = s.compile(find.getText(), matchCase.isSelected(), word.isSelected(), regex.isSelected());
    s.find(p, document.text());
    if (jump && s.count() > 0) {
      s.setCurrent(s.nextFrom(Math.max(0, host.caret() - Math.max(0, find.getText().length()))));
      host.showMatch(s.start(s.current()), s.end(s.current()));
    }
    status();
    host.showMatch(-1, -1);
  }

  private void status() {
    Search s = document.search;
    if (s.error != null) {
      status.setForeground(Theme.get(Theme.Key.OUTPUT_ERROR));
      status.setText("Not a regular expression: " + s.error);
      return;
    }
    status.setForeground(javax.swing.UIManager.getColor("Label.foreground"));
    if (find.getText().isEmpty()) status.setText(" ");
    else if (s.count() == 0) status.setText("No matches");
    else status.setText((s.current() + 1) + " of " + s.count() + (s.truncated ? "+" : ""));
  }

  void step(boolean forward) {
    Search s = document.search;
    if (s.count() == 0) {
      research(true);
      if (s.count() == 0) return;
    }
    int caret = host.caret();
    int k;
    if (forward) {
      k = s.current() >= 0 && s.start(s.current()) <= caret && caret <= s.end(s.current())
          ? (s.current() + 1) % s.count() : s.nextFrom(caret);
    } else {
      k = s.current() >= 0 && s.start(s.current()) <= caret && caret <= s.end(s.current())
          ? (s.current() - 1 + s.count()) % s.count() : s.previousFrom(caret);
    }
    s.setCurrent(k);
    host.showMatch(s.start(k), s.end(k));
    status();
  }

  private String replacement(int k) {
    Search s = document.search;
    String rep = replace.getText();
    if (!regex.isSelected()) return rep;
    Matcher m = s.pattern().matcher(document.text());
    if (!m.find(s.start(k))) return rep;
    StringBuilder b = new StringBuilder();
    try {
      m.appendReplacement(b, rep);
    } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
      status.setForeground(Theme.get(Theme.Key.OUTPUT_ERROR));
      status.setText("Replacement: " + e.getMessage());
      return null;
    }
    return b.substring(m.start());
  }

  private void replaceOne() {
    Search s = document.search;
    int k = s.current();
    if (k < 0 || s.count() == 0) {
      step(true);
      return;
    }
    String r = replacement(k);
    if (r == null) return;
    int start = s.start(k);
    document.replace(start, s.end(k), r);
    research(false);
    int n = s.nextFrom(start + r.length());
    if (n >= 0) {
      s.setCurrent(n);
      host.showMatch(s.start(n), s.end(n));
    }
    status();
  }

  private void replaceAll() {
    Search s = document.search;
    if (s.count() == 0) return;
    String text = document.text();
    int first = s.start(0), last = s.end(s.count() - 1);
    int n = s.count();
    String middle;
    if (regex.isSelected()) {
      Matcher m = s.pattern().matcher(text);
      StringBuilder b = new StringBuilder(text.length() + 16);
      int done = 0;
      try {
        while (done < n && m.find()) {
          m.appendReplacement(b, replace.getText());
          done++;
        }
      } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
        status.setForeground(Theme.get(Theme.Key.OUTPUT_ERROR));
        status.setText("Replacement: " + e.getMessage());
        return;
      }
      m.appendTail(b);
      middle = b.substring(first, b.length() - (text.length() - last));
    } else {
      StringBuilder b = new StringBuilder();
      int at = first;
      for (int k = 0; k < n; k++) {
        b.append(text, at, s.start(k)).append(replace.getText());
        at = s.end(k);
      }
      middle = b.toString();
    }
    document.replace(first, last, middle);
    research(false);
    status.setForeground(javax.swing.UIManager.getColor("Label.foreground"));
    status.setText("Replaced " + n);
  }
}
