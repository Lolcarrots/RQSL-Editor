package rqsleditor;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import javax.swing.JComponent;
import javax.swing.JTextArea;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.Element;
import javax.swing.text.PlainView;
import javax.swing.text.Segment;
import javax.swing.text.Utilities;
import javax.swing.text.View;

final class SourceArea extends JTextArea {
  private byte[] kinds = new byte[0];
  private int kindsLength;
  private final Segment seg = new Segment();
  int anchorStart = -1, anchorEnd = -1;
  Search search;

  SourceArea() {
    setLineWrap(false);
    setTabSize(4);
    setOpaque(false);
    setCaret(new DefaultCaret());
    ((DefaultCaret) getCaret()).setUpdatePolicy(DefaultCaret.UPDATE_WHEN_ON_EDT);
    getCaret().setBlinkRate(530);
    javax.swing.ToolTipManager.sharedInstance().registerComponent(this);
    applyTheme();
  }

  private static final int[] ZERO_WIDTH = {
    0xAD, 0xAD, 0x34F, 0x34F, 0x61C, 0x61C, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x180B, 0x180F,
    0x200B, 0x200F, 0x202A, 0x202E, 0x2060, 0x206F, 0x3164, 0x3164, 0xFE00, 0xFE0F, 0xFEFF, 0xFEFF,
    0xFFA0, 0xFFA0, 0xFFF0, 0xFFF8, 0x1BCA0, 0x1BCA3, 0x1D173, 0x1D17A, 0xE0000, 0xE0FFF
  };

  static boolean zeroWidth(int cp) {
    for (int k = 0; k < ZERO_WIDTH.length; k += 2) {
      if (cp >= ZERO_WIDTH[k] && cp <= ZERO_WIDTH[k + 1]) return true;
    }
    return false;
  }

  @Override
  public String getToolTipText(java.awt.event.MouseEvent e) {
    javax.swing.text.Document d = getDocument();
    int pos = viewToModel2D(e.getPoint());
    try {
      for (int p : new int[]{pos - 1, pos, pos - 2}) {
        if (p < 0 || p >= d.getLength()) continue;
        String t = d.getText(p, Math.min(2, d.getLength() - p));
        int cp = t.codePointAt(0);
        if (!zeroWidth(cp)) continue;
        Rectangle2D r = modelToView2D(p);
        if (r != null && Math.abs(e.getX() - r.getX()) <= 4 && e.getY() >= r.getY() && e.getY() < r.getMaxY()) {
          return String.format("U+%04X, a character that shows nothing", cp);
        }
      }
    } catch (BadLocationException ignored) {
    }
    return null;
  }

  private int roomRight() {
    Font f = getFont();
    return f == null ? 0 : getFontMetrics(f).charWidth('m') * 4;
  }

  @Override
  public java.awt.Insets getInsets() {
    java.awt.Insets i = super.getInsets();
    return new java.awt.Insets(i.top, i.left, i.bottom, i.right + roomRight());
  }

  @Override
  public java.awt.Insets getInsets(java.awt.Insets into) {
    java.awt.Insets i = super.getInsets(into);
    i.right += roomRight();
    return i;
  }

  @Override
  public void scrollRectToVisible(Rectangle r) {
    super.scrollRectToVisible(new Rectangle(r.x, r.y, r.width + roomRight(), r.height));
  }

  void applyTheme() {
    setCaretColor(Theme.get(Theme.Key.SOURCE_CARET));
    setSelectionColor(Theme.get(Theme.Key.SOURCE_SELECTION));
    setSelectedTextColor(null);
    setForeground(Theme.get(Theme.Key.SOURCE_FG));
    setBackground(Theme.get(Theme.Key.SOURCE_BG));
    repaint();
  }

  void setKinds(byte[] k, int length) {
    kinds = k;
    kindsLength = length;
    repaint();
  }

  @Override
  public void updateUI() {
    setUI(new UI());
  }

  private final class UI extends BasicTextAreaUI {
    @Override
    public View create(Element elem) {
      return new HighlightedView(elem);
    }

    @Override
    protected void paintBackground(Graphics g) {
    }
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0;
    Rectangle clip = g.getClipBounds();
    if (clip == null) clip = new Rectangle(0, 0, getWidth(), getHeight());
    g.setColor(Theme.get(Theme.Key.SOURCE_BG));
    g.fillRect(clip.x, clip.y, clip.width, clip.height);
    try {
      int caret = getCaretPosition();
      Rectangle2D r = modelToView2D(caret);
      if (r != null && getSelectionStart() == getSelectionEnd()) {
        g.setColor(Theme.get(Theme.Key.SOURCE_CURRENT_LINE));
        g.fillRect(clip.x, (int) r.getY(), clip.width, (int) r.getHeight());
      }
      int first = viewToModel2D(new java.awt.Point(0, clip.y));
      int last = viewToModel2D(new java.awt.Point(getWidth(), clip.y + clip.height));
      int lastLine = getLineOfOffset(Math.max(0, last));
      last = getLineEndOffset(lastLine);
      if (search != null && search.count() > 0) {
        Color m = Theme.get(Theme.Key.SEARCH_MATCH), cur = Theme.get(Theme.Key.SEARCH_CURRENT);
        int k = search.firstEndingAfter(first);
        for (; k < search.count() && search.start(k) <= last; k++) {
          g.setColor(k == search.current() ? cur : m);
          fillRange(g, search.start(k), search.end(k));
        }
      }
      if (anchorStart >= 0 && anchorEnd >= anchorStart) {
        g.setColor(Theme.get(Theme.Key.VISUAL_ANCHOR));
        int a1 = anchorEnd == anchorStart ? Math.min(getDocument().getLength(), anchorStart + 1) : anchorEnd;
        if (a1 > anchorStart) fillRange(g, anchorStart, a1);
      }
      int[] br = matchingBracket(caret);
      if (br != null) {
        g.setColor(Theme.get(Theme.Key.BRACKET_MATCH));
        fillRange(g, br[0], br[0] + 1);
        fillRange(g, br[1], br[1] + 1);
      }
    } catch (BadLocationException ignored) {
    }
    super.paintComponent(g0);
    try {
      int first = getLineStartOffset(getLineOfOffset(viewToModel2D(new java.awt.Point(0, clip.y))));
      int last = getLineEndOffset(getLineOfOffset(viewToModel2D(new java.awt.Point(getWidth(), clip.y + clip.height))));
      String t = getDocument().getText(first, last - first);
      g.setColor(Theme.get(Theme.Key.SOURCE_ZERO_WIDTH));
      for (int k = 0; k < t.length(); k += Character.charCount(t.codePointAt(k))) {
        if (!zeroWidth(t.codePointAt(k))) continue;
        Rectangle2D r = modelToView2D(first + k);
        if (r == null) continue;
        int x = (int) Math.round(r.getX()), y = (int) r.getY(), h = (int) r.getHeight();
        g.fillRect(x - 1, y + 1, 2, h - 2);
        g.fillRect(x - 3, y + 1, 6, 2);
        g.fillRect(x - 3, y + h - 3, 6, 2);
      }
    } catch (BadLocationException ignored) {
    }
  }

  private void fillRange(Graphics2D g, int from, int to) throws BadLocationException {
    int len = getDocument().getLength();
    from = Math.max(0, Math.min(from, len));
    to = Math.max(from, Math.min(to, len));
    if (to == from) return;
    int line = getLineOfOffset(from), lastLine = getLineOfOffset(to);
    for (int l = line; l <= lastLine; l++) {
      int a = Math.max(from, getLineStartOffset(l));
      int b = Math.min(to, getLineEndOffset(l));
      if (b <= a) continue;
      Rectangle2D ra = modelToView2D(a), rb = modelToView2D(b);
      if (ra == null || rb == null) continue;
      double w = rb.getX() - ra.getX();
      if (l < lastLine && b == getLineEndOffset(l)) w = Math.max(w, 6);
      g.fill(new Rectangle2D.Double(ra.getX(), ra.getY(), Math.max(w, 2), ra.getHeight()));
    }
  }

  int[] matchingBracket(int caret) {
    String t;
    javax.swing.text.Document d = getDocument();
    int len = d.getLength();
    if (len == 0) return null;
    try {
      for (int at : new int[]{caret - 1, caret}) {
        if (at < 0 || at >= len) continue;
        char c = d.getText(at, 1).charAt(0);
        int dir = "([{".indexOf(c) >= 0 ? 1 : ")]}".indexOf(c) >= 0 ? -1 : 0;
        if (dir == 0) continue;
        if (at > 0 && d.getText(at - 1, 1).charAt(0) == '\\' && c != '}' && c != '{') {
          if (c == '[' || c == ']') continue;
        }
        char open = dir > 0 ? c : (c == ')' ? '(' : c == ']' ? '[' : '{');
        char close = dir > 0 ? (c == '(' ? ')' : c == '[' ? ']' : '}') : c;
        int lo = Math.max(0, at - 20000), hi = Math.min(len, at + 20000);
        t = d.getText(lo, hi - lo);
        int depth = 0;
        for (int k = at - lo; k >= 0 && k < t.length(); k += dir) {
          char ch = t.charAt(k);
          if (k > 0 && t.charAt(k - 1) == '\\' && (ch == '[' || ch == ']')) continue;
          if (ch == open) depth += dir;
          else if (ch == close) depth -= dir;
          if (depth == 0) return new int[]{at, k + lo};
        }
        return null;
      }
    } catch (BadLocationException ignored) {
      return null;
    }
    return null;
  }

  private final class HighlightedView extends PlainView {
    HighlightedView(Element e) {
      super(e);
    }

    @Override
    protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
      return drawRuns(g, x, y, p0, p1);
    }

    @Override
    protected float drawSelectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
      return drawRuns(g, x, y, p0, p1);
    }

    private float drawRuns(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
      javax.swing.text.Document doc = getDocument();
      Color plain = Theme.get(Theme.Key.SOURCE_FG);
      int i = p0;
      while (i < p1) {
        byte k = i < kindsLength && i < kinds.length ? kinds[i] : 0;
        int j = i + 1;
        while (j < p1 && (j < kindsLength && j < kinds.length ? kinds[j] : 0) == k) j++;
        doc.getText(i, j - i, seg);
        g.setColor(k == 0 ? plain : Theme.tok(Tok.of(k), Theme.Key.SOURCE_FG));
        x = Utilities.drawTabbedText(seg, x, y, g, this, i);
        i = j;
      }
      return x;
    }
  }

  static final class LineNumbers extends JComponent {
    private final SourceArea area;
    private int digits = 0;

    LineNumbers(SourceArea area) {
      this.area = area;
      setOpaque(true);
    }

    void update() {
      int d = Math.max(2, String.valueOf(area.getLineCount()).length());
      if (d != digits) {
        digits = d;
        revalidate();
      }
      repaint();
    }

    @Override
    public Dimension getPreferredSize() {
      Font f = area.getFont().deriveFont(area.getFont().getSize2D() * 0.9f);
      FontMetrics fm = getFontMetrics(f);
      int d = Math.max(2, digits);
      return new Dimension(fm.charWidth('0') * d + 16, area.getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0;
      Rectangle clip = g.getClipBounds();
      g.setColor(Theme.get(Theme.Key.LINE_NUMBER_BG));
      g.fillRect(clip.x, clip.y, clip.width, clip.height);
      Font f = area.getFont().deriveFont(area.getFont().getSize2D() * 0.9f);
      g.setFont(f);
      MathFonts.hints(g);
      FontMetrics fm = g.getFontMetrics();
      int lineH = area.getFontMetrics(area.getFont()).getHeight();
      int top = area.getInsets().top;
      int first = Math.max(0, (clip.y - top) / lineH);
      int last = Math.min(area.getLineCount() - 1, (clip.y + clip.height - top) / lineH + 1);
      int caretLine = -1;
      try {
        caretLine = area.getLineOfOffset(area.getCaretPosition());
      } catch (BadLocationException ignored) {
        caretLine = -1;
      }
      int ascent = area.getFontMetrics(area.getFont()).getAscent();
      for (int l = first; l <= last; l++) {
        String n = Integer.toString(l + 1);
        g.setColor(l == caretLine ? Theme.get(Theme.Key.SOURCE_FG) : Theme.get(Theme.Key.LINE_NUMBER_FG));
        int y = top + l * lineH + ascent;
        g.drawString(n, getWidth() - 8 - fm.stringWidth(n), y);
      }
      g.setColor(Theme.mix(Theme.get(Theme.Key.LINE_NUMBER_BG), Theme.get(Theme.Key.LINE_NUMBER_FG), 0.3));
      g.drawLine(getWidth() - 1, clip.y, getWidth() - 1, clip.y + clip.height);
    }
  }
}
