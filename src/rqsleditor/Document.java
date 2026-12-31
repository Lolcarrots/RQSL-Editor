package rqsleditor;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

final class Document {
  final PlainDocument doc = new PlainDocument();
  final History history;
  final Search search = new Search();

  private String text = "";
  private boolean textStale;
  private byte[] kinds = new byte[64];
  private boolean kindsStale = true;
  private final List<Runnable> listeners = new ArrayList<>();
  private boolean notifyPending;
  private boolean loading;
  private int changeCount;

  Document(int undoLimit) {
    history = new History(undoLimit);
    doc.putProperty(PlainDocument.tabSizeAttribute, 4);
    doc.addUndoableEditListener(e -> {
      if (!loading) history.undoableEditHappened(e);
    });
    doc.addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        changed();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        changed();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
      }
    });
  }

  private void changed() {
    textStale = true;
    kindsStale = true;
    changeCount++;
    if (!notifyPending) {
      notifyPending = true;
      SwingUtilities.invokeLater(() -> {
        notifyPending = false;
        for (Runnable r : listeners) r.run();
      });
    }
  }

  int changeCount() {
    return changeCount;
  }

  void addListener(Runnable r) {
    listeners.add(r);
  }

  String text() {
    if (textStale) {
      try {
        text = doc.getText(0, doc.getLength());
      } catch (BadLocationException e) {
        text = "";
      }
      textStale = false;
    }
    return text;
  }

  int length() {
    return doc.getLength();
  }

  // source and visual area both use Lexer character updates
  byte[] kinds() {
    if (kindsStale) {
      kinds = Lexer.lex(text(), kinds.length > 4 * (text().length() + 64) ? null : kinds);
      kindsStale = false;
    }
    return kinds;
  }

  void load(String t) {
    loading = true;
    try {
      doc.replace(0, doc.getLength(), t, null);
    } catch (BadLocationException ignored) {
    } finally {
      loading = false;
    }
    history.clear();
  }

  void replace(int from, int to, String s) {
    int len = doc.getLength();
    from = Math.max(0, Math.min(from, len));
    to = Math.max(from, Math.min(to, len));
    if (from == to && (s == null || s.isEmpty())) return;
    history.begin();
    try {
      doc.replace(from, to - from, s, null);
    } catch (BadLocationException ignored) {
    } finally {
      history.end();
    }
  }

  boolean inMath(int pos) {
    String t = text();
    pos = Math.min(pos, t.length());
    if (pos < 2) return false;
    return Spans.blockAt(t, pos) != null;
  }

  int applyMacro(Macros.Macro m, int from, int to) {
    Macros.Typed ty = Macros.expand(m);
    String sel = text().substring(Math.max(0, from), Math.min(to, text().length()));
    String t = ty.text.substring(0, ty.cursor) + sel + ty.text.substring(ty.cursor);
    replace(from, to, t);
    int at = from + ty.cursor + sel.length();
    if (!sel.isEmpty()) {
      int g = Macros.firstEmptyGroup(t.substring(ty.cursor + sel.length()));
      if (g >= 0) at = from + ty.cursor + sel.length() + g + 1;
    }
    return at;
  }

  int nextEmptyGroup(int pos) {
    String t = text();
    int g = emptyGroupFrom(t, Math.max(0, pos));
    if (g < 0) g = emptyGroupFrom(t, 0);
    return g < 0 ? -1 : g + 1;
  }

  int previousEmptyGroup(int pos) {
    String t = text();
    int g = pos >= 2 ? emptyGroupAtOrBefore(t, pos - 2) : -1;
    if (g < 0) g = emptyGroupAtOrBefore(t, t.length());
    return g < 0 ? -1 : g + 1;
  }

  int nextEmptyGroupInBlock(int pos) {
    if (!inMath(pos)) return -1;
    String t = text();
    int[] b = Spans.blockAt(t, pos);
    int close = b == null ? -1 : b[1];
    int g = emptyGroupFrom(t, pos);
    return g >= 0 && (close < 0 || g < close) ? g + 1 : -1;
  }

  private static int emptyGroupFrom(String t, int from) {
    int k = t.indexOf("{}", from);
    while (k >= 0 && Macros.escapedAt(t, k)) k = t.indexOf("{}", k + 1);
    return k;
  }

  private static int emptyGroupAtOrBefore(String t, int at) {
    int k = t.lastIndexOf("{}", at);
    while (k >= 0 && Macros.escapedAt(t, k)) k = k == 0 ? -1 : t.lastIndexOf("{}", k - 1);
    return k;
  }
}
