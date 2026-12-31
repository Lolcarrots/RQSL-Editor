package rqsleditor;

import java.awt.Font;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.swing.JTextPane;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyleContext;

final class OutputPane extends JTextPane {
  static final int LIMIT = 2_000_000;
  enum Kind { OUT, ERR, INFO }

  private static final class Chunk {
    final String text;
    final Kind kind;

    Chunk(String text, Kind kind) {
      this.text = text;
      this.kind = kind;
    }
  }

  // outputs come through bounded queue
  private final BlockingQueue<Chunk> queue = new ArrayBlockingQueue<>(512);
  private final DefaultStyledDocument doc = new DefaultStyledDocument();
  private final Style out, err, info;
  private final SimpleAttributeSet outA = new SimpleAttributeSet(), errA = new SimpleAttributeSet(),
      infoA = new SimpleAttributeSet();
  private final Timer timer;
  private final StringBuilder pending = new StringBuilder();

  OutputPane() {
    setDocument(doc);
    setEditable(false);
    StyleContext sc = StyleContext.getDefaultStyleContext();
    Style base = sc.getStyle(StyleContext.DEFAULT_STYLE);
    out = doc.addStyle("out", base);
    err = doc.addStyle("err", base);
    info = doc.addStyle("info", base);
    StyleConstants.setItalic(info, true);
    outA.setResolveParent(out);
    errA.setResolveParent(err);
    infoA.setResolveParent(info);
    applyTheme();
    timer = new Timer(60, e -> drain());
    timer.start();
  }

  void applyTheme() {
    StyleConstants.setForeground(out, Theme.get(Theme.Key.OUTPUT_FG));
    StyleConstants.setForeground(err, Theme.get(Theme.Key.OUTPUT_ERROR));
    StyleConstants.setForeground(info, Theme.get(Theme.Key.OUTPUT_INFO));
    setBackground(Theme.get(Theme.Key.OUTPUT_BG));
    setCaretColor(Theme.get(Theme.Key.OUTPUT_FG));
    setSelectionColor(Theme.get(Theme.Key.SOURCE_SELECTION));
    repaint();
  }

  void setTextFont(Font f) {
    setFont(f);
    StyleConstants.setFontFamily(out, f.getFamily());
    StyleConstants.setFontSize(out, f.getSize());
    StyleConstants.setFontFamily(err, f.getFamily());
    StyleConstants.setFontSize(err, f.getSize());
    StyleConstants.setFontFamily(info, f.getFamily());
    StyleConstants.setFontSize(info, f.getSize());
  }

  boolean offer(String text, Kind kind) {
    try {
      while (!queue.offer(new Chunk(text, kind), 200, TimeUnit.MILLISECONDS)) {
        if (Thread.currentThread().isInterrupted()) return false;
      }
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  void append(String text, Kind kind) {
    drain();
    insert(text, kind);
    trim();
    scrollToEnd();
  }

  void clear() {
    queue.clear();
    try {
      doc.remove(0, doc.getLength());
    } catch (BadLocationException ignored) {
    }
  }

  private void drain() {
    if (queue.isEmpty()) return;
    Kind kind = null;
    int taken = 0;
    Chunk c;
    while (taken < 400 && (c = queue.poll()) != null) {
      taken++;
      if (kind != null && c.kind != kind) {
        insert(pending.toString(), kind);
        pending.setLength(0);
      }
      kind = c.kind;
      pending.append(c.text);
    }
    if (kind != null && pending.length() > 0) insert(pending.toString(), kind);
    pending.setLength(0);
    if (pending.capacity() > 1 << 20) pending.trimToSize();
    trim();
    scrollToEnd();
  }

  private void insert(String s, Kind kind) {
    if (s.isEmpty()) return;
    if (s.length() > LIMIT) s = s.substring(s.length() - LIMIT);
    try {
      doc.insertString(doc.getLength(), s, kind == Kind.ERR ? errA : kind == Kind.INFO ? infoA : outA);
    } catch (BadLocationException ignored) {
    }
  }

  private void trim() {
    int len = doc.getLength();
    if (len <= LIMIT) return;
    int cut = len - LIMIT * 3 / 4;
    try {
      String head = doc.getText(cut, Math.min(4000, len - cut));
      int nl = head.indexOf('\n');
      if (nl >= 0) cut += nl + 1;
      doc.remove(0, cut);
      doc.insertString(0, "[earlier output dropped: the pane keeps the last "
                          + (LIMIT / 1000) + " thousand characters]\n", infoA);
    } catch (BadLocationException ignored) {
    }
  }

  private void scrollToEnd() {
    setCaretPosition(doc.getLength());
  }

  void dispose() {
    timer.stop();
    queue.clear();
  }
}
