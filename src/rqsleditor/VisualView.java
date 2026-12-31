package rqsleditor;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

final class VisualView extends JComponent implements Scrollable {
  interface Listener {
    void cursorMoved(int pos, int selFrom, int selTo, int anchorStart, int anchorEnd);
  }

  private final Document document;
  private Listener listener;
  private List<MathElement> elements = new ArrayList<>();
  private float mathSize = 20f, textSize = 20f;

  private int cursorPos;
  private int selAnchor = -1;
  private Integer desiredCaretX;
  private boolean layoutPending;
  private boolean cursorVisible = true;
  private boolean suppressTyped;
  private final Timer cursorBlinkTimer;
  private static final int VBUF = 2;

  private static final class CaretStop {
    final int pos, x, y, h;
    boolean sideOnly;

    CaretStop(int pos, int x, int y, int h) {
      this.pos = pos;
      this.x = x;
      this.y = y;
      this.h = h;
    }
  }

  private List<CaretStop> caretStops = new ArrayList<>();

  VisualView(Document document) {
    this.document = document;
    setFocusable(true);
    setFocusTraversalKeysEnabled(false);
    setOpaque(true);
    cursorBlinkTimer = new Timer(530, e -> {
      cursorVisible = !cursorVisible;
      repaint();
    });
    document.addListener(this::relayoutLater);
    addKeyListener(new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        pressed(e);
      }

      @Override
      public void keyTyped(KeyEvent e) {
        typed(e);
      }
    });
    MouseAdapter mouse = new MouseAdapter() {
      @Override
      public void mousePressed(MouseEvent e) {
        requestFocusInWindow();
        CaretStop s = nearest(e.getPoint());
        if (s == null) return;
        if (e.isShiftDown()) {
          if (selAnchor < 0) selAnchor = cursorPos;
        } else {
          selAnchor = s.pos;
        }
        cursorPos = s.pos;
        desiredCaretX = s.x;
        changed();
      }

      @Override
      public void mouseDragged(MouseEvent e) {
        CaretStop s = nearest(e.getPoint());
        if (s == null) return;
        if (selAnchor < 0) selAnchor = cursorPos;
        cursorPos = s.pos;
        desiredCaretX = s.x;
        changed();
        scrollRectToVisible(new Rectangle(e.getX() - 10, e.getY() - 10, 20, 20));
      }

      @Override
      public void mouseReleased(MouseEvent e) {
        if (selAnchor == cursorPos) selAnchor = -1;
      }
    };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
    addFocusListener(new FocusAdapter() {
      @Override
      public void focusGained(FocusEvent e) {
        cursorVisible = true;
        cursorBlinkTimer.start();
        announce();
        repaint();
      }

      @Override
      public void focusLost(FocusEvent e) {
        cursorBlinkTimer.stop();
        cursorVisible = true;
        repaint();
      }
    });
  }

  void setListener(Listener l) {
    listener = l;
  }

  void setSizes(float math, float text) {
    if (math != mathSize || text != textSize) {
      mathSize = math;
      textSize = text;
      relayout();
    }
  }

  void dispose() {
    cursorBlinkTimer.stop();
  }

  int cursor() {
    return cursorPos;
  }

  private void relayoutLater() {
    if (!layoutPending) {
      layoutPending = true;
      SwingUtilities.invokeLater(() -> {
        layoutPending = false;
        relayout();
      });
    }
  }

  void refresh() {
    Layout.clearCache();
    Tex.clearCache();
    MathFonts.clearCache();
    relayout();
    revalidate();
    repaint();
  }

  void relayout() {
    String t = document.text();
    elements = Layout.layoutDocument(t, document.kinds(), mathSize, textSize, 15, 40);
    int maxY = 100, maxX = 100;
    for (MathElement e : elements) {
      maxY = Math.max(maxY, e.y + e.height);
      maxX = Math.max(maxX, e.x + e.width);
    }
    Dimension d = new Dimension(maxX + 50, maxY + 50);
    if (!d.equals(getPreferredSize())) {
      setPreferredSize(d);
      revalidate();
    }
    cursorPos = Math.max(0, Math.min(cursorPos, t.length()));
    if (selAnchor > t.length()) selAnchor = -1;
    rebuildCaretStops();
    repaint();
  }

  private static boolean isStructureElem(MathElement e) {
    return e.isStructure();
  }

  private static boolean hidden(MathElement e) {
    return e.isStructure() || e.noStop || MathElement.FRAC_ENVELOPE.equals(e.context);
  }

  private void rebuildCaretStops() {
    List<CaretStop> stops = new ArrayList<>();
    for (MathElement e : elements) {
      switch (e.context) {
        case MathElement.NEWLINE:
        case MathElement.LINE_START:
        case MathElement.SCRIPT_EXIT:
          stops.add(new CaretStop(e.startPos, e.x, e.y, e.height));
          continue;
        case MathElement.MATH_PLACEHOLDER:
          stops.add(new CaretStop(e.startPos, e.x + e.width / 2, e.y, e.height));
          continue;
        case MathElement.FRAC_GROUP:
        case MathElement.SQRT_GROUP:
        case MathElement.BINOM_GROUP:
        case MathElement.OVERSET_GROUP:
        case MathElement.OVERPAREN_GROUP:
        case MathElement.LR_GROUP:
        case MathElement.ENV_GROUP:
          CaretStop before = new CaretStop(e.startPos, e.x, e.y, e.height);
          CaretStop after = new CaretStop(e.endPos, e.x + e.width, e.y, e.height);
          before.sideOnly = true;
          after.sideOnly = true;
          stops.add(before);
          stops.add(after);
          continue;
        default:
          if (hidden(e)) continue;
          if (e.outerOnly) continue;
          stops.add(new CaretStop(e.startPos, e.x, e.y, e.height));
          stops.add(new CaretStop(e.endPos, e.x + e.width, e.y, e.height));
      }
    }
    Map<String, CaretStop> uniq = new LinkedHashMap<>();
    for (CaretStop c : stops) uniq.putIfAbsent(c.pos + "@" + c.x + "#" + c.y + (c.sideOnly ? "s" : ""), c);
    caretStops = new ArrayList<>(uniq.values());
    caretStops.sort(Comparator.comparingInt((CaretStop c) -> c.y).thenComparingInt(c -> c.x)
                              .thenComparingInt(c -> c.pos));
  }

  private MathElement chooseByX(MathElement current, MathElement candidate) {
    if (candidate == null) return current;
    if (current == null) return candidate;
    if (desiredCaretX == null) return current;
    return Math.abs(candidate.x - desiredCaretX) < Math.abs(current.x - desiredCaretX) ? candidate : current;
  }

  private MathElement findElementForPos(int pos) {
    MathElement bestStart = null, bestLineStart = null, bestInside = null, bestPrev = null, groupEnd = null;
    for (MathElement e : elements) {
      if (isStructureElem(e)) {
        if (e.endPos == pos && !MathElement.SCRIPTS_CLUSTER.equals(e.context)
            && !MathElement.MATH_GROUP.equals(e.context)) {
          groupEnd = e;
        }
        continue;
      }
      if (hidden(e)) continue;
      if (pos == e.startPos) {
        if (MathElement.LINE_START.equals(e.context)) bestLineStart = chooseByX(bestLineStart, e);
        else bestStart = chooseByX(bestStart, e);
      }
      if (pos > e.startPos && pos < e.endPos) {
        bestInside = e;
        break;
      }
      if (pos >= e.endPos) bestPrev = e;
    }
    if (bestStart != null) return bestStart;
    if (bestInside != null) return bestInside;
    if (bestLineStart != null) return bestLineStart;
    if (groupEnd != null) return groupEnd;
    return bestPrev;
  }

  private static int caretXForElement(MathElement elem, int pos) {
    if (elem == null) return 15;
    if (MathElement.LINE_START.equals(elem.context)) return elem.x;
    if (elem.isStructure()) return elem.x + elem.width;
    if (pos == elem.startPos) return elem.x;
    if (pos <= elem.endPos) return elem.x + elem.width;
    return elem.x + elem.width + 2;
  }

  private CaretStop currentCaret() {
    int curX = 15, curY = 40, curH = 20;
    MathElement bestElem = findElementForPos(cursorPos);
    if (bestElem != null) {
      curX = caretXForElement(bestElem, cursorPos);
      curY = bestElem.y;
      curH = bestElem.height;
    }
    return new CaretStop(cursorPos, curX, curY, curH);
  }

  private static int midY(CaretStop c) {
    return c.y + c.h / 2;
  }

  private CaretStop pickDirection(CaretStop cur, int dx, int dy, int maxOrtho) {
    CaretStop best = null;
    double bestScore = Double.MAX_VALUE;
    int curMidY = midY(cur);
    for (CaretStop target : caretStops) {
      if (target == cur || dy != 0 && target.sideOnly) continue;
      boolean validDir = false;
      if (dx > 0) validDir = target.x > cur.x;
      if (dx < 0) validDir = target.x < cur.x;
      if (dy > 0) validDir = midY(target) > curMidY;
      if (dy < 0) validDir = midY(target) < curMidY;
      if (!validDir) continue;
      if (dx > 0 && target.pos <= cur.pos) continue;
      if (dx < 0 && target.pos >= cur.pos) continue;
      double primaryDist, orthoDist;
      if (dx != 0) {
        primaryDist = Math.abs(target.x - cur.x);
        orthoDist = Math.abs(midY(target) - curMidY);
        if (maxOrtho >= 0 && orthoDist > maxOrtho) continue;
      } else {
        int refX = desiredCaretX != null ? desiredCaretX : cur.x;
        primaryDist = Math.abs(midY(target) - curMidY);
        orthoDist = Math.abs(target.x - refX);
      }
      double score = primaryDist + orthoDist * 4.0;
      if (score < bestScore) {
        bestScore = score;
        best = target;
      }
    }
    return best;
  }

  private MathElement currentStructureEnvelope() {
    MathElement best = null;
    int bestSpan = Integer.MAX_VALUE;
    for (MathElement e : elements) {
      if (!isStructureElem(e)) continue;
      if (cursorPos >= e.startPos && cursorPos <= e.endPos) {
        int span = Math.max(1, e.endPos - e.startPos);
        if (best == null || span < bestSpan) {
          best = e;
          bestSpan = span;
        }
      }
    }
    return best;
  }

  private void moveByGeometry(int dx, int dy, boolean select) {
    if (!select && hasSelection() && dy == 0) {
      cursorPos = dx < 0 ? selFrom() : selTo();
      selAnchor = -1;
      desiredCaretX = null;
      changed();
      return;
    }
    if (select && selAnchor < 0) selAnchor = cursorPos;
    if (!select) selAnchor = -1;
    int[] t = arrowTarget(dx, dy);
    if (t != null) {
      int fromX = currentCaret().x;
      cursorPos = t[0];
      if (dy != 0) {
        if (desiredCaretX == null) desiredCaretX = fromX;
      } else {
        desiredCaretX = t[1] == Integer.MIN_VALUE ? null : Integer.valueOf(t[1]);
      }
    }
    changed();
  }

  private int[] arrowTarget(int dx, int dy) {
    CaretStop cur = currentCaret();
    MathElement hereElem = findElementForPos(cursorPos);
    boolean inScript = hereElem != null && hereElem.inScript();
    int maxOrtho = dx != 0 ? (inScript ? -1 : cur.h + VBUF) : -1;
    CaretStop target = pickDirection(cur, dx, dy, maxOrtho);
    if (target != null) return new int[]{target.pos, target.x};
    if (dx > 0 && inScript) {
      MathElement env = currentStructureEnvelope();
      if (env != null && MathElement.SCRIPTS_CLUSTER.equals(env.context)) return new int[]{env.endPos, Integer.MIN_VALUE};
    }
    if (dx != 0) {
      int newPos = cursorPos + (dx > 0 ? 1 : -1);
      if (newPos >= 0 && newPos <= document.length()) return new int[]{newPos, Integer.MIN_VALUE};
    }
    return null;
  }

  boolean showArrowTargets = true;
  private CaretStop[] arrowMarks = new CaretStop[4];
  private String arrowMarksFor = "";

  private CaretStop[] arrowMarks() {
    String key = cursorPos + "/" + desiredCaretX + "/" + System.identityHashCode(elements);
    if (key.equals(arrowMarksFor)) return arrowMarks;
    arrowMarksFor = key;
    int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    CaretStop here = currentCaret();
    Integer savedX = desiredCaretX;
    int savedPos = cursorPos;
    try {
      for (int d = 0; d < 4; d++) {
        int[] t = arrowTarget(dirs[d][0], dirs[d][1]);
        CaretStop m = null;
        if (t != null) {
          Integer aim;
          if (dirs[d][1] != 0) aim = savedX != null ? savedX : Integer.valueOf(here.x);
          else aim = t[1] == Integer.MIN_VALUE ? null : Integer.valueOf(t[1]);
          desiredCaretX = aim;
          cursorPos = t[0];
          m = currentCaret();
          cursorPos = savedPos;
          desiredCaretX = savedX;
          if (m.x == here.x && m.y == here.y) m = null;
        }
        arrowMarks[d] = m;
      }
    } finally {
      cursorPos = savedPos;
      desiredCaretX = savedX;
    }
    return arrowMarks;
  }

  private void paintArrowMarks(Graphics2D g) {
    if (!showArrowTargets) return;
    CaretStop[] ms = arrowMarks();
    Color c = Theme.get(Theme.Key.VISUAL_NAV);
    java.awt.Stroke old = g.getStroke();
    g.setStroke(new java.awt.BasicStroke(1.2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
    for (int d = 0; d < 4; d++) {
      CaretStop m = ms[d];
      if (m == null) continue;
      int x = m.x, y = m.y, h = Math.max(6, m.h);
      g.setColor(Theme.withAlpha(c, 60));
      g.drawLine(x, y + 1, x, y + h - 1);
      g.setColor(Theme.withAlpha(c, 150));
      int a = Math.max(3, Math.min(4, h / 5));
      int my = y + h / 2;
      java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
      switch (d) {
        case 0:
          p.moveTo(x - 2, my - a);
          p.lineTo(x - 2 - a, my);
          p.lineTo(x - 2, my + a);
          break;
        case 1:
          p.moveTo(x + 2, my - a);
          p.lineTo(x + 2 + a, my);
          p.lineTo(x + 2, my + a);
          break;
        case 2:
          p.moveTo(x - a, y - 2);
          p.lineTo(x, y - 2 - a);
          p.lineTo(x + a, y - 2);
          break;
        default:
          p.moveTo(x - a, y + h + 2);
          p.lineTo(x, y + h + 2 + a);
          p.lineTo(x + a, y + h + 2);
      }
      g.draw(p);
    }
    g.setStroke(old);
  }

  private CaretStop nearest(Point p) {
    CaretStop best = null;
    double minD = Double.MAX_VALUE;
    for (CaretStop c : caretStops) {
      double d = Math.pow(p.x - c.x, 2) + Math.pow(p.y - c.y, 2);
      if (d < minD) {
        minD = d;
        best = c;
      }
    }
    return best;
  }

  void setCursor(int pos, boolean keepSelection) {
    cursorPos = Math.max(0, Math.min(pos, document.length()));
    if (!keepSelection) selAnchor = -1;
    desiredCaretX = null;
    changed();
  }

  void follow(int pos, int selFrom, int selTo) {
    cursorPos = Math.max(0, Math.min(pos, document.length()));
    selAnchor = selFrom != selTo ? (pos == selTo ? selFrom : selTo) : -1;
    desiredCaretX = null;
    repaint();
    scrollToCursor();
  }

  private void changed() {
    cursorVisible = true;
    if (isFocusOwner()) cursorBlinkTimer.restart();
    repaint();
    scrollToCursor();
    announce();
  }

  private void announce() {
    if (listener == null) return;
    MathElement a = findElementForPos(cursorPos);
    int a0 = cursorPos, a1 = cursorPos;
    if (a != null && !a.isStructure()) {
      a0 = a.startPos;
      a1 = a.endPos;
    }
    listener.cursorMoved(cursorPos, selFrom(), selTo(), a0, a1);
  }

  private void scrollToCursor() {
    if (!(getParent() instanceof JViewport)) return;
    CaretStop c = currentCaret();
    scrollRectToVisible(new Rectangle(c.x - 30, c.y - 20, 60, c.h + 40));
  }

  private void lineEdge(boolean end, boolean select) {
    if (select && selAnchor < 0) selAnchor = cursorPos;
    if (!select) selAnchor = -1;
    int target = end ? document.length() : 0;
    for (MathElement e : elements) {
      if (!end && MathElement.LINE_START.equals(e.context) && e.startPos <= cursorPos) target = e.startPos;
      if (end && MathElement.NEWLINE.equals(e.context) && e.startPos >= cursorPos) {
        target = e.startPos;
        break;
      }
    }
    cursorPos = target;
    desiredCaretX = null;
    changed();
  }

  private int selFrom() {
    return selAnchor < 0 ? cursorPos : Math.min(selAnchor, cursorPos);
  }

  private int selTo() {
    return selAnchor < 0 ? cursorPos : Math.max(selAnchor, cursorPos);
  }

  private boolean hasSelection() {
    return selAnchor >= 0 && selAnchor != cursorPos;
  }

  private void edit(int from, int to, String s, int at) {
    document.replace(from, to, s);
    selAnchor = -1;
    relayout();
    cursorPos = Math.max(0, Math.min(at, document.length()));
    desiredCaretX = null;
    changed();
  }

  void insert(String s) {
    int from = selFrom(), to = selTo();
    edit(from, to, s, from + s.length());
  }

  void runMacro(Macros.Macro m) {
    int at = document.applyMacro(m, selFrom(), selTo());
    selAnchor = -1;
    relayout();
    cursorPos = Math.min(at, document.length());
    desiredCaretX = null;
    changed();
  }

  void selectAll() {
    selAnchor = 0;
    cursorPos = document.length();
    changed();
  }

  String selectedText() {
    return hasSelection() ? document.text().substring(selFrom(), selTo()) : "";
  }

  void copy() {
    String s = selectedText();
    if (s.isEmpty()) return;
    try {
      Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s), null);
    } catch (IllegalStateException ignored) {
    }
  }

  void cut() {
    if (!hasSelection()) return;
    copy();
    edit(selFrom(), selTo(), "", selFrom());
  }

  void paste() {
    try {
      Object o = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
      if (o instanceof String) insert(((String) o).replace("\r\n", "\n").replace('\r', '\n'));
    } catch (Exception ignored) {
    }
  }

  private void backspace(boolean forward) {
    if (hasSelection()) {
      edit(selFrom(), selTo(), "", selFrom());
      return;
    }
    String t = document.text();
    int p = cursorPos;
    if (!forward && p == 0) return;
    if (forward && p >= t.length()) return;
    char c = forward ? t.charAt(p) : t.charAt(p - 1);
    if (!forward && p >= 2 && t.startsWith("\\[", p - 2) && isBlockStart(t, p - 2)
        || forward && t.startsWith("\\]", p) && isBlockEnd(t, p)) {
      int open = forward ? t.lastIndexOf("\\[", p) : p - 2;
      int close = forward ? p : Spans.blockEnd(t, p);
      if (open >= 0 && close >= 0 && t.substring(open + 2, close).trim().isEmpty()) {
        edit(open, close + 2, "", open);
      } else {
        setCursor(forward ? p + 2 : p - 2, false);
      }
      return;
    }
    if (!forward && p >= 2 && t.startsWith("\\]", p - 2) && isBlockEnd(t, p - 2)
        || forward && t.startsWith("\\[", p) && isBlockStart(t, p)) {
      int close = forward ? Spans.blockEnd(t, p + 2) : p - 2;
      int open = forward ? p : t.lastIndexOf("\\[", p - 2);
      if (open >= 0 && close >= 0 && t.substring(open + 2, close).trim().isEmpty()) {
        edit(open, close + 2, "", open);
      } else {
        setCursor(forward ? p + 2 : p - 2, false);
      }
      return;
    }
    if ((c == '{' || c == '}') && !escaped(t, forward ? p : p - 1)) {
      int brace = forward ? p : p - 1;
      int[] cmd = commandAround(t, brace);
      if (cmd != null && allEmpty(t, cmd[0], cmd[1])) {
        edit(cmd[0], cmd[1], "", cmd[0]);
        return;
      }
      if (cmd == null) {
        int open = c == '{' ? brace : matchOpen(t, brace);
        int close = c == '{' ? Lexer.matchBrace(t, brace) : brace;
        if (open >= 0 && close == open + 1) {
          edit(open, close + 1, "", open);
          return;
        }
      }
      if (forward) setCursor(c == '{' ? p + 1 : (cmd != null && cmd[1] == p + 1 ? cmd[1] : p + 1), false);
      else setCursor(c == '}' ? p - 1 : (cmd != null ? cmd[0] : p - 1), false);
      return;
    }
    MathElement e = forward ? elementStartingAt(p) : elementEndingAt(p);
    if (e != null && e.endPos - e.startPos > 1 && e.startPos < t.length() && t.charAt(e.startPos) == '\\') {
      MathElement partner = lrPartner(e);
      if (partner != null) {
        int a0 = Math.min(e.startPos, partner.startPos), a1 = Math.min(e.endPos, partner.endPos);
        int b0 = Math.max(e.startPos, partner.startPos), b1 = Math.max(e.endPos, partner.endPos);
        String inner = t.substring(a1, b0);
        edit(a0, b1, inner, a0 + (forward ? 0 : (e.startPos == a0 ? 0 : inner.length())));
        return;
      }
      if (e.content != null && (e.content.startsWith("\\begin") || e.content.startsWith("\\end"))) {
        setCursor(forward ? e.endPos : e.startPos, false);
        return;
      }
      edit(e.startPos, e.endPos, "", e.startPos);
      return;
    }
    if (forward) edit(p, p + 1, "", p);
    else edit(p - 1, p, "", p - 1);
  }

  private static boolean escaped(String t, int i) {
    int n = 0;
    for (int q = i - 1; q >= 0 && t.charAt(q) == '\\'; q--) n++;
    return n % 2 == 1;
  }

  private static boolean drawnPiece(MathElement e) {
    return !e.isStructure() && !MathElement.FRAC_ENVELOPE.equals(e.context) && e.endPos > e.startPos
           && (e.icon != null || "delim".equals(e.shape));
  }

  private MathElement elementEndingAt(int p) {
    MathElement found = null;
    for (MathElement e : elements) if (e.endPos == p && drawnPiece(e)) found = e;
    return found;
  }

  private MathElement elementStartingAt(int p) {
    for (MathElement e : elements) if (e.startPos == p && drawnPiece(e)) return e;
    return null;
  }

  private MathElement lrPartner(MathElement d) {
    if (!"delim".equals(d.shape) && !MathElement.MARK.equals(d.context)) return null;
    for (MathElement g : elements) {
      if (!MathElement.LR_GROUP.equals(g.context)) continue;
      if (g.startPos != d.startPos && g.endPos != d.endPos) continue;
      for (MathElement o : elements) {
        if (o == d || !"delim".equals(o.shape) && !MathElement.MARK.equals(o.context)) continue;
        if (o.startPos >= g.startPos && o.endPos <= g.endPos
            && (g.startPos == d.startPos ? o.endPos == g.endPos : o.startPos == g.startPos)) {
          return o;
        }
      }
    }
    return null;
  }

  static int[] commandAround(String t, int i) {
    int open, close;
    if (t.charAt(i) == '{') {
      open = i;
      close = Lexer.matchBrace(t, i);
    } else {
      close = i;
      open = matchOpen(t, i);
    }
    if (open < 0 || close < 0) return null;
    int start = open;
    while (true) {
      int q = start - 1;
      while (q >= 0 && t.charAt(q) == ' ') q--;
      if (q < 0) break;
      char c = t.charAt(q);
      if (c == '}' && !escaped(t, q)) {
        int o = matchOpen(t, q);
        if (o < 0) break;
        start = o;
        continue;
      }
      if (c == ']') {
        int o = t.lastIndexOf('[', q);
        if (o < 0) break;
        start = o;
        continue;
      }
      break;
    }
    int q = start - 1;
    if (q >= 0 && (t.charAt(q) == '^' || t.charAt(q) == '_')) {
      start = q;
    } else {
      int e = q;
      while (q >= 0 && Character.isLetter(t.charAt(q))) q--;
      if (q < 0 || t.charAt(q) != '\\' || q == e) return null;
      String name = t.substring(q + 1, e + 1);
      if (name.equals("begin") || name.equals("end")) return null;
      start = q;
    }
    int end = close + 1;
    while (true) {
      int q2 = end;
      while (q2 < t.length() && t.charAt(q2) == ' ') q2++;
      if (q2 < t.length() && t.charAt(q2) == '{') {
        int c2 = Lexer.matchBrace(t, q2);
        if (c2 < 0) break;
        end = c2 + 1;
        continue;
      }
      break;
    }
    return new int[]{start, end};
  }

  private static int matchOpen(String t, int close) {
    int depth = 0;
    for (int q = close; q >= 0; q--) {
      char c = t.charAt(q);
      if ((c == '{' || c == '}') && escaped(t, q)) continue;
      if (c == '}') depth++;
      else if (c == '{') {
        depth--;
        if (depth == 0) return q;
      }
    }
    return -1;
  }

  private static boolean allEmpty(String t, int from, int to) {
    int q = from;
    while (q < to && t.charAt(q) != '{' && t.charAt(q) != '[') q++;
    for (; q < to; q++) {
      char c = t.charAt(q);
      if (c != '{' && c != '}' && c != '[' && c != ']' && !Character.isWhitespace(c)) return false;
    }
    return true;
  }

  private boolean tryExpandSnippetAtCursor() {
    if (hasSelection()) return false;
    Snippets.Expansion x = Snippets.at(document.text(), cursorPos);
    if (x == null) return false;
    edit(x.from, x.to, x.text, x.cursor);
    return true;
  }

  private void tab(boolean back) {
    if (!back && tryExpandSnippetAtCursor()) return;
    int g = back ? document.previousEmptyGroup(cursorPos) : document.nextEmptyGroup(cursorPos);
    if (g >= 0) setCursor(g, false);
  }

  private void pressed(KeyEvent e) {
    suppressTyped = false;
    Macros.Macro m = Macros.find(Macros.strokeOf(e));
    if (m != null) {
      runMacro(m);
      e.consume();
      suppressTyped = true;
      return;
    }
    boolean ctrl = (e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0;
    boolean shift = e.isShiftDown();
    switch (e.getKeyCode()) {
      case KeyEvent.VK_LEFT: moveByGeometry(-1, 0, shift); break;
      case KeyEvent.VK_RIGHT: moveByGeometry(1, 0, shift); break;
      case KeyEvent.VK_UP: moveByGeometry(0, -1, shift); break;
      case KeyEvent.VK_DOWN: moveByGeometry(0, 1, shift); break;
      case KeyEvent.VK_ENTER:
        if (!tryExpandSnippetAtCursor()) insert("\n");
        break;
      case KeyEvent.VK_HOME:
        if (ctrl) {
          if (shift && selAnchor < 0) selAnchor = cursorPos;
          if (!shift) selAnchor = -1;
          cursorPos = 0;
          desiredCaretX = null;
          changed();
        } else {
          lineEdge(false, shift);
        }
        break;
      case KeyEvent.VK_END:
        if (ctrl) {
          if (shift && selAnchor < 0) selAnchor = cursorPos;
          if (!shift) selAnchor = -1;
          cursorPos = document.length();
          desiredCaretX = null;
          changed();
        } else {
          lineEdge(true, shift);
        }
        break;
      case KeyEvent.VK_BACK_SPACE: if (!ctrl) backspace(false); else return; break;
      case KeyEvent.VK_DELETE: if (!ctrl) backspace(true); else return; break;
      case KeyEvent.VK_TAB: tab(shift); break;
      case KeyEvent.VK_ESCAPE:
        if (selAnchor >= 0) {
          selAnchor = -1;
          changed();
        }
        return;
      case KeyEvent.VK_C: if (ctrl && !shift) copy(); else return; break;
      case KeyEvent.VK_X: if (ctrl && !shift) cut(); else return; break;
      case KeyEvent.VK_V: if (ctrl && !shift) paste(); else return; break;
      case KeyEvent.VK_A: if (ctrl && !shift) selectAll(); else return; break;
      default: return;
    }
    e.consume();
  }

  private void typed(KeyEvent e) {
    if (suppressTyped) {
      suppressTyped = false;
      e.consume();
      return;
    }
    char c = e.getKeyChar();
    if (c == KeyEvent.CHAR_UNDEFINED || Character.isISOControl(c)) return;
    if ((e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0
        && (e.getModifiersEx() & InputEvent.ALT_GRAPH_DOWN_MASK) == 0) {
      return;
    }
    e.consume();
    String t = document.text();
    if (!hasSelection() && (c == '}' || c == ')' || c == ']') && cursorPos < t.length() && t.charAt(cursorPos) == c) {
      cursorPos++;
      changed();
      return;
    }
    if ((c == '^' || c == '_') && !hasSelection() && document.inMath(cursorPos)) {
      edit(cursorPos, cursorPos, c + "{}", cursorPos + 2);
      return;
    }
    if (c == ' ' && tryExpandSnippetAtCursor()) return;
    insert(String.valueOf(c));
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      Rectangle clip = g2.getClipBounds();
      if (clip == null) clip = new Rectangle(0, 0, getWidth(), getHeight());
      g2.setColor(Theme.get(Theme.Key.VISUAL_BG));
      g2.fillRect(clip.x, clip.y, clip.width, clip.height);
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      if (document.length() == 0) {
        if (cursorVisible && isFocusOwner()) {
          g2.setColor(Theme.get(Theme.Key.VISUAL_CARET));
          g2.fillRect(15, 40, 3, 20);
        }
        g2.setColor(Theme.mix(Theme.get(Theme.Key.VISUAL_BG), Theme.get(Theme.Key.VISUAL_FG), 0.3));
        g2.setFont(new Font("SansSerif", Font.ITALIC, 14));
        Macros.Macro first = Macros.all().isEmpty() ? null : Macros.all().get(0);
        String hint = first != null && first.key != null ? " " + Macros.describe(first.key) + " for Math." : "";
        g2.drawString("Type code/text here." + hint, 25, 55);
        return;
      }
      paintMarks(g2, clip);
      Painter.paint(g2, elements, clip, this);
      if (isFocusOwner()) paintArrowMarks(g2);
      if (cursorVisible && isFocusOwner()) {
        CaretStop cur = currentCaret();
        g2.setColor(Theme.get(Theme.Key.VISUAL_CARET));
        g2.fillRect(cur.x - 1, cur.y, 2, cur.h);
      }
    } finally {
      g2.dispose();
    }
  }

  Dimension pictureSize() {
    return getPreferredSize();
  }

  boolean hasPicture() {
    return document.length() > 0;
  }

  void paintPicture(Graphics2D g) {
    Dimension d = pictureSize();
    g.setColor(Theme.get(Theme.Key.VISUAL_BG));
    g.fillRect(0, 0, d.width, d.height);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Painter.paint(g, elements, null, this);
  }

  private static boolean isBlockStart(String t, int at) {
    int[] b = Spans.blockAt(t, at + 2);
    return b != null && b[0] == at;
  }

  private static boolean isBlockEnd(String t, int at) {
    int[] b = Spans.blockAt(t, at);
    return b != null && b[1] == at;
  }

  private void paintMarks(Graphics2D g, Rectangle clip) {
    Search search = document.search;
    boolean sel = hasSelection();
    boolean searching = search.count() > 0;
    if (!sel && !searching) return;
    int s0 = selFrom(), s1 = selTo();
    Color selC = Theme.get(Theme.Key.SOURCE_SELECTION);
    Color matchC = Theme.get(Theme.Key.SEARCH_MATCH), curC = Theme.get(Theme.Key.SEARCH_CURRENT);
    for (MathElement e : elements) {
      if (e.isStructure() || MathElement.FRAC_ENVELOPE.equals(e.context) || MathElement.NEWLINE.equals(e.context)
          || MathElement.LINE_START.equals(e.context) || MathElement.SCRIPT_EXIT.equals(e.context)
          || MathElement.MATH_DELIM_LEFT.equals(e.context) || MathElement.MATH_DELIM_RIGHT.equals(e.context)) {
        continue;
      }
      if (e.x > clip.x + clip.width || e.x + e.width < clip.x || e.y > clip.y + clip.height || e.y + e.height < clip.y) {
        continue;
      }
      boolean empty = e.endPos <= e.startPos;
      Color c = null;
      if (searching && !empty) {
        int q = search.matchMeeting(e.startPos, e.endPos);
        if (q >= 0) c = q == search.current() ? curC : matchC;
      }
      if (sel && e.startPos >= s0 && e.endPos <= s1 && (!empty || e.startPos > s0 && e.startPos < s1)) c = selC;
      if (c == null) continue;
      g.setColor(c);
      g.fillRect(e.x, e.y, Math.max(e.width, 2), Math.max(e.height, 2));
    }
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
    return Math.max(8, (int) (mathSize * 1.2f));
  }

  @Override
  public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
    return orientation == SwingConstants.VERTICAL ? Math.max(20, visible.height - 40) : Math.max(20, visible.width - 40);
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return getParent() instanceof JViewport && getParent().getWidth() > getPreferredSize().width;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
  }
}
