package rqsleditor;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Layout {
  private final float k;
  private final float tk;
  private final float normalSize, scriptSize, scriptScriptSize;
  private final int phW, phH, mphW, mphH;
  private final int mathTextFontSize;
  private byte[] kinds;
  private int kindsShift;

  private Layout(float mathSize, float textSize) {
    k = mathSize / 20f;
    tk = textSize / 20f;
    normalSize = 20f * k;
    scriptSize = 14f * k;
    scriptScriptSize = 10f * k;
    phW = px(16);
    phH = px(18);
    mphW = px(28);
    mphH = px(22);
    mathTextFontSize = Math.max(6, px(18));
  }

  private int px(double v) {
    return (int) Math.round(v * k);
  }

  private int tpx(double v) {
    return (int) Math.round(v * tk);
  }

  static final class Result {
    List<MathElement> elements = new ArrayList<>();
    int nextX;
    int nextPos;
  }

  static final class Bounds {
    int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
    int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
    boolean empty = true;

    int width() {
      return empty ? 0 : Math.max(0, maxX - minX);
    }

    int height() {
      return empty ? 0 : Math.max(0, maxY - minY);
    }
  }

  static Bounds boundsOf(List<MathElement> elems) {
    Bounds b = new Bounds();
    for (MathElement e : elems) {
      b.empty = false;
      b.minX = Math.min(b.minX, e.x);
      b.minY = Math.min(b.minY, e.y);
      b.maxX = Math.max(b.maxX, e.x + e.width);
      b.maxY = Math.max(b.maxY, e.y + e.height);
    }
    if (b.empty) {
      b.minX = b.minY = 0;
      b.maxX = b.maxY = 0;
    }
    return b;
  }

  private static void shift(List<MathElement> els, int dx, int dy) {
    for (MathElement e : els) {
      e.x += dx;
      e.y += dy;
    }
  }

  private static final class Block {
    final List<MathElement> els;
    final int nextX;

    Block(List<MathElement> els, int nextX) {
      this.els = els;
      this.nextX = nextX;
    }
  }

  // only blocks that are updated get changed
  private static final Map<String, Block> blocks = new LinkedHashMap<>(256, 0.75f, true);
  private static final int CACHE = 150_000;
  private static int cached;
  private static float cachedMath = -1, cachedText = -1;

  static synchronized void clearCache() {
    blocks.clear();
    cached = 0;
    charWidths.clear();
  }

  private Block block(String content, int absStart) {
    byte[] own = new byte[content.length()];
    for (int q = 0; q < own.length; q++) {
      int g = absStart + q + kindsShift;
      own[q] = kinds != null && g >= 0 && g < kinds.length ? kinds[g] : 0;
    }
    String key = content + '\u0000' + new String(own, java.nio.charset.StandardCharsets.ISO_8859_1);
    Block b = blocks.get(key);
    if (b == null) {
      byte[] saved = kinds;
      int savedShift = kindsShift;
      kinds = own;
      kindsShift = 0;
      List<MathElement> els = new ArrayList<>();
      int nx = layoutHelper(content, 0, 0, 0, "normal", els);
      kinds = saved;
      kindsShift = savedShift;
      b = new Block(els, nx);
      blocks.put(key, b);
      cached += els.size() + 1;
      java.util.Iterator<Block> it = blocks.values().iterator();
      while (cached > CACHE && blocks.size() > 1 && it.hasNext()) {
        Block old = it.next();
        if (old == b) break;
        cached -= old.els.size() + 1;
        it.remove();
      }
    }
    return b;
  }

  static synchronized List<MathElement> layoutDocument(String fullText, byte[] kinds, float mathSize, float textSize,
                                                         int baseX, int startY) {
    if (mathSize != cachedMath || textSize != cachedText) {
      clearCache();
      cachedMath = mathSize;
      cachedText = textSize;
    }
    Layout L = new Layout(mathSize, textSize);
    L.kinds = kinds;
    L.kindsShift = 0;
    return L.layout(fullText, baseX, startY);
  }

  private List<MathElement> layout(String fullText, int baseX, int startY) {
    List<MathElement> elements = new ArrayList<>();
    if (fullText == null || fullText.isEmpty()) return elements;
    final int defaultAscent = tpx(22), defaultDescent = tpx(8);

    int cursor = 0;
    int currentX = baseX;
    int currentY = startY;
    int lineStartIndex;
    int prevLineBottom = startY - defaultAscent - 5;
    int lineAscent = defaultAscent;
    int lineDescent = defaultDescent;

    MathElement lineStartMarker = makeLineStart(cursor, baseX, currentY, lineAscent, lineDescent);
    elements.add(lineStartMarker);
    lineStartIndex = elements.size() - 1;

    while (cursor < fullText.length()) {
      int nextMathStart = fullText.indexOf("\\[", cursor);
      int nextNewline = fullText.indexOf('\n', cursor);

      if (nextNewline != -1 && (nextMathStart == -1 || nextNewline < nextMathStart)) {
        currentX = layoutTextChunk(fullText, cursor, nextNewline, currentX, currentY, elements);
        updateLineStart(lineStartMarker, baseX, currentY, lineAscent, lineDescent);

        MathElement nl = new MathElement(nextNewline, nextNewline + 1, "\n", MathElement.NEWLINE);
        nl.x = currentX;
        nl.y = currentY - lineAscent;
        nl.width = 5;
        nl.height = lineAscent + lineDescent;
        nl.baseline = lineAscent;
        elements.add(nl);

        prevLineBottom = currentY + lineDescent;
        currentY += lineDescent + 8 + defaultAscent;
        currentX = baseX;
        lineAscent = defaultAscent;
        lineDescent = defaultDescent;
        cursor = nextNewline + 1;

        lineStartMarker = makeLineStart(cursor, baseX, currentY, lineAscent, lineDescent);
        elements.add(lineStartMarker);
        lineStartIndex = elements.size() - 1;
        continue;
      }

      if (nextMathStart == -1) {
        currentX = layoutTextChunk(fullText, cursor, fullText.length(), currentX, currentY, elements);
        cursor = fullText.length();
        continue;
      }
      if (nextMathStart > cursor) {
        currentX = layoutTextChunk(fullText, cursor, nextMathStart, currentX, currentY, elements);
      }
      int mathEnd = Spans.blockEnd(fullText, nextMathStart + 2);
      if (mathEnd == -1) {
        currentX = layoutTextChunk(fullText, nextMathStart, fullText.length(), currentX, currentY, elements);
        cursor = fullText.length();
        continue;
      }

      String mathContent = fullText.substring(nextMathStart + 2, mathEnd);
      int emptyInsertPos = preferredEmptyMathInsertPos(mathContent, nextMathStart + 2);
      Block blk = block(mathContent, nextMathStart + 2);
      boolean mathIsEmpty = blk.els.isEmpty();
      List<MathElement> measured = mathIsEmpty
          ? java.util.Collections.singletonList(makeMathPlaceholder(emptyInsertPos, 0, 0)) : blk.els;
      Bounds mb = boundsOf(measured);

      if (!mb.empty) {
        lineAscent = Math.max(lineAscent, -mb.minY + 5);
        lineDescent = Math.max(lineDescent, mb.maxY + 5);
      }
      updateLineStart(lineStartMarker, baseX, currentY, lineAscent, lineDescent);

      int finalBracketTop = currentY + (mb.empty ? -16 : mb.minY - 4);
      int finalBracketHeight = (mb.empty ? 24 : mb.height()) + 8;

      if (finalBracketTop < prevLineBottom + 4) {
        int shiftNeeded = (prevLineBottom + 4) - finalBracketTop;
        currentY += shiftNeeded;
        finalBracketTop += shiftNeeded;
        for (int q = lineStartIndex; q < elements.size(); q++) elements.get(q).y += shiftNeeded;
      }

      MathElement startMarker = new MathElement(nextMathStart, nextMathStart + 2, "\\[", MathElement.MATH_DELIM_LEFT);
      startMarker.x = currentX;
      startMarker.y = finalBracketTop;
      startMarker.width = 10;
      startMarker.height = finalBracketHeight;
      elements.add(startMarker);
      currentX += 10 + 4;

      List<MathElement> placed = new ArrayList<>();
      int contentEndX;
      if (mathIsEmpty) {
        MathElement ph = makeMathPlaceholder(emptyInsertPos, currentX, currentY);
        placed.add(ph);
        contentEndX = currentX + ph.width;
      } else {
        int dpos = nextMathStart + 2;
        for (MathElement e : blk.els) placed.add(e.copyShifted(dpos, currentX, currentY));
        contentEndX = currentX + blk.nextX;
      }
      elements.addAll(placed);
      mb = boundsOf(placed);
      if (!mb.empty) {
        finalBracketTop = mb.minY - 4;
        finalBracketHeight = mb.height() + 8;
        startMarker.y = finalBracketTop;
        startMarker.height = finalBracketHeight;
      }
      currentX = contentEndX + 4;

      MathElement endMarker = new MathElement(mathEnd, mathEnd + 2, "\\]", MathElement.MATH_DELIM_RIGHT);
      endMarker.x = currentX;
      endMarker.y = finalBracketTop;
      endMarker.width = 10;
      endMarker.height = finalBracketHeight;
      elements.add(endMarker);

      MathElement mathGroup = new MathElement(nextMathStart, mathEnd + 2, "<math>", MathElement.MATH_GROUP);
      mathGroup.x = startMarker.x;
      mathGroup.y = finalBracketTop;
      mathGroup.width = (endMarker.x + endMarker.width) - startMarker.x;
      mathGroup.height = finalBracketHeight;
      elements.add(mathGroup);

      currentX += 10 + 5;
      cursor = mathEnd + 2;
    }
    return elements;
  }

  private static final Map<Font, int[]> charWidths = new LinkedHashMap<Font, int[]>(16, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<Font, int[]> e) {
      return size() > 8;
    }
  };

  private static int charWidth(Font f, char c) {
    int[] w = charWidths.computeIfAbsent(f, q -> {
      int[] a = new int[65536];
      Arrays.fill(a, -1);
      return a;
    });
    if (w[c] < 0) w[c] = MathFonts.metrics(f).charWidth(c);
    return w[c];
  }

  private int layoutTextChunk(String full, int from, int to, int x, int y, List<MathElement> elements) {
    Font font = MathFonts.font("SansSerif", Font.PLAIN, tpx(20));
    FontMetrics fm = MathFonts.metrics(font);
    int asc = fm.getAscent();
    int h = fm.getHeight();
    int curX = x;
    for (int i = from; i < to; i++) {
      char c = full.charAt(i);
      String s = String.valueOf(c);
      int w = charWidth(font, c);
      MathElement e = new MathElement(i, i + 1, s, MathElement.TEXT);
      e.displayText = s;
      e.font = font;
      e.kind = kindAt(i);
      e.x = curX;
      e.y = y - asc;
      e.baseline = asc;
      e.width = w;
      e.height = h;
      elements.add(e);
      curX += w;
    }
    return curX;
  }

  private Tok kindAt(int pos) {
    int i = pos + kindsShift;
    return kinds != null && i >= 0 && i < kinds.length ? Tok.of(kinds[i]) : Tok.PLAIN;
  }

  private static MathElement makeLineStart(int pos, int baseX, int baselineY, int ascent, int descent) {
    MathElement ls = new MathElement(pos, pos, "", MathElement.LINE_START);
    ls.x = baseX;
    ls.y = baselineY - ascent;
    ls.width = 1;
    ls.height = ascent + descent;
    ls.baseline = ascent;
    return ls;
  }

  private static void updateLineStart(MathElement ls, int baseX, int baselineY, int ascent, int descent) {
    if (ls == null) return;
    ls.x = baseX;
    ls.y = baselineY - ascent;
    ls.height = ascent + descent;
    ls.baseline = ascent;
  }

  private MathElement makeMathPlaceholder(int pos, int x, int y) {
    MathElement ph = new MathElement(pos, pos, "", MathElement.MATH_PLACEHOLDER);
    ph.width = mphW;
    ph.height = mphH;
    ph.baseline = ph.height / 2;
    ph.x = x;
    ph.y = y - ph.baseline;
    return ph;
  }

  private MathElement makePlaceholder(int pos, int x, int y, String context) {
    float f = sizeOf(context) / normalSize;
    MathElement box = new MathElement(pos, pos, "{}", MathElement.PLACEHOLDER);
    box.width = Math.max(4, Math.round(phW * f));
    box.height = Math.max(5, Math.round(phH * f));
    box.baseline = (int) (box.height * 0.75);
    box.x = x;
    box.y = y - box.baseline;
    return box;
  }

  private static int preferredEmptyMathInsertPos(String content, int absStart) {
    if (content == null) return absStart;
    if (content.trim().isEmpty()) {
      int firstNL = content.indexOf('\n');
      if (firstNL >= 0) return absStart + firstNL + 1;
    }
    return absStart;
  }

  private Result layoutMathTextBlock(String text, int absOffset, int x, int y, boolean withMath) {
    Result result = new Result();
    Font font = MathFonts.font("Serif", Font.PLAIN, mathTextFontSize);
    FontMetrics fm = MathFonts.metrics(font);
    int asc = fm.getAscent();
    int lineH = fm.getHeight() + 4;
    int spaceW = fm.charWidth(' ');
    int tabW = spaceW * 4;
    int curX = x, curY = y, maxX = x;
    int i = 0;
    while (i < text.length()) {
      char ch = text.charAt(i);
      if (withMath && ch == '$') {
        if (i + 1 < text.length() && text.charAt(i + 1) == '$') {
          result.elements.add(textChar(absOffset + i, absOffset + i + 1, "$", font, fm, curX, curY));
          curX += fm.charWidth('$');
          result.elements.add(textChar(absOffset + i + 1, absOffset + i + 2, "$", font, fm, curX, curY));
          curX += fm.charWidth('$');
          i += 2;
          continue;
        }
        int end = i + 1;
        while (end < text.length()) {
          if (text.charAt(end) == '$' && !isEscaped(text, end)) break;
          end++;
        }
        if (end < text.length()) {
          String math = text.substring(i + 1, end);
          int nextX = layoutHelper(math, absOffset + i + 1, curX, curY, "normal", result.elements);
          curX = nextX + 2;
          maxX = Math.max(maxX, curX);
          i = end + 1;
          continue;
        }
      }
      if (ch == '\n') {
        maxX = Math.max(maxX, curX);
        curX = x;
        curY += lineH;
        MathElement ls = new MathElement(absOffset + i + 1, absOffset + i + 1, "", MathElement.LINE_START);
        ls.x = x;
        ls.y = curY - asc;
        ls.width = 1;
        ls.height = lineH;
        ls.baseline = asc;
        result.elements.add(ls);
        i++;
        continue;
      }
      int w;
      String s;
      if (ch == '\t') {
        int offset = (curX - x) % tabW;
        w = tabW - offset;
        s = " ";
      } else {
        w = fm.charWidth(ch);
        s = String.valueOf(ch);
      }
      MathElement e = textChar(absOffset + i, absOffset + i + 1, s, font, fm, curX, curY);
      e.width = w;
      result.elements.add(e);
      curX += w;
      i++;
    }
    maxX = Math.max(maxX, curX);
    result.nextX = maxX;
    result.nextPos = absOffset + text.length();
    return result;
  }

  private MathElement textChar(int start, int end, String s, Font font, FontMetrics fm, int x, int y) {
    MathElement e = new MathElement(start, end, s, MathElement.MATH_TEXT);
    e.displayText = s;
    e.font = font;
    e.kind = kindAt(start);
    e.x = x;
    e.y = y - fm.getAscent();
    e.width = fm.charWidth(s.charAt(0));
    e.height = fm.getHeight();
    e.baseline = fm.getAscent();
    return e;
  }

  private static final class CellText {
    final String text;
    final int start;

    CellText(String text, int start) {
      this.text = text;
      this.start = start;
    }
  }

  private static final class CellLayout {
    List<MathElement> elements = new ArrayList<>();
    int minX, minY, width, height;
  }

  private static final class TabularData {
    final List<List<CellText>> rows = new ArrayList<>();
    final List<Integer> hlineAt = new ArrayList<>();
    final List<Integer> hlinePos = new ArrayList<>();
  }

  private static boolean isWhitespaceOnly(String s, int from, int to) {
    for (int i = from; i < to; i++) {
      if (!Character.isWhitespace(s.charAt(i))) return false;
    }
    return true;
  }

  private static TabularData parseCells(String content, boolean lines) {
    TabularData td = new TabularData();
    List<CellText> currentRow = new ArrayList<>();
    int braceDepth = 0, envDepth = 0, cellStart = 0, boundaryIndex = 0;
    int q = 0;
    while (q < content.length()) {
      char ch = content.charAt(q);
      if (ch == '\\') {
        if (content.startsWith("\\begin{", q)) {
          envDepth++;
          int nameEnd = content.indexOf('}', q + 7);
          q = (nameEnd == -1) ? (q + 1) : (nameEnd + 1);
          continue;
        } else if (content.startsWith("\\end{", q)) {
          envDepth = Math.max(0, envDepth - 1);
          int nameEnd = content.indexOf('}', q + 5);
          q = (nameEnd == -1) ? (q + 1) : (nameEnd + 1);
          continue;
        }
        if (envDepth == 0 && braceDepth == 0) {
          if (lines && content.startsWith("\\hline", q)) {
            td.hlineAt.add(boundaryIndex);
            td.hlinePos.add(q);
            q += "\\hline".length();
            while (q < content.length() && Character.isWhitespace(content.charAt(q))) q++;
            if (isWhitespaceOnly(content, cellStart, q)) cellStart = q;
            continue;
          }
          if (q + 1 < content.length() && content.charAt(q + 1) == '\\') {
            currentRow.add(new CellText(content.substring(cellStart, q), cellStart));
            td.rows.add(currentRow);
            currentRow = new ArrayList<>();
            q += 2;
            cellStart = q;
            boundaryIndex++;
            continue;
          }
        }
      }
      if (ch == '&' && braceDepth == 0 && envDepth == 0) {
        currentRow.add(new CellText(content.substring(cellStart, q), cellStart));
        q++;
        cellStart = q;
        continue;
      }
      if (ch == '{') braceDepth++;
      else if (ch == '}') braceDepth = Math.max(0, braceDepth - 1);
      q++;
    }
    if (cellStart <= content.length()) currentRow.add(new CellText(content.substring(cellStart), cellStart));
    if (!currentRow.isEmpty()) td.rows.add(currentRow);
    return td;
  }

  private static int findEnvironmentEnd(String src, int searchFrom, String envName) {
    String beginTag = "\\begin{" + envName + "}";
    String endTag = "\\end{" + envName + "}";
    int depth = 1, q = searchFrom;
    while (q < src.length()) {
      int nextBegin = src.indexOf(beginTag, q);
      int nextEnd = src.indexOf(endTag, q);
      if (nextEnd == -1) return -1;
      if (nextBegin != -1 && nextBegin < nextEnd) {
        depth++;
        q = nextBegin + beginTag.length();
      } else {
        depth--;
        if (depth == 0) return nextEnd;
        q = nextEnd + endTag.length();
      }
    }
    return -1;
  }

  private Result layoutTabular(String src, int beginStart, int absOffset, int x, int y,
                               String content, int contentStart, int endIndex, String endTag, boolean leftLine) {
    Result result = new Result();
    TabularData data = parseCells(content, true);
    int rows = data.rows.size();
    int cols = 0;
    for (List<CellText> row : data.rows) cols = Math.max(cols, row.size());
    if (rows == 0 || cols == 0) {
      result.nextX = x;
      result.nextPos = Math.min(endIndex + endTag.length(), src.length());
      return result;
    }
    CellLayout[][] cellLayouts = new CellLayout[rows][cols];
    int[] colWidths = new int[cols];
    int[] rowHeights = new int[rows];
    int cellPadX = px(6), cellPadY = px(4);
    for (int r = 0; r < rows; r++) {
      List<CellText> row = data.rows.get(r);
      for (int c = 0; c < cols; c++) {
        CellText ct = (c < row.size()) ? row.get(c) : new CellText("", content.length());
        CellLayout cell = new CellLayout();
        List<MathElement> elems = new ArrayList<>();
        if (ct.text != null && !ct.text.trim().isEmpty()) {
          layoutHelper(ct.text, absOffset + contentStart + ct.start, 0, 0, "tabular_cell", elems);
        }
        cell.elements = elems;
        Bounds b = boundsOf(elems);
        cell.minX = b.minX;
        cell.minY = b.minY;
        cell.width = b.width();
        cell.height = b.height();
        cellLayouts[r][c] = cell;
        colWidths[c] = Math.max(colWidths[c], cell.width + 2 * cellPadX);
        rowHeights[r] = Math.max(rowHeights[r], cell.height + 2 * cellPadY);
      }
    }
    for (int r = 0; r < rows; r++) rowHeights[r] = Math.max(rowHeights[r], px(18) + 2 * cellPadY);
    int tableWidth = 0;
    for (int c = 0; c < cols; c++) tableWidth += colWidths[c];
    int tableHeight = 0;
    for (int r = 0; r < rows; r++) tableHeight += rowHeights[r];
    int[] colX = new int[cols];
    int curX = x;
    for (int c = 0; c < cols; c++) {
      colX[c] = curX;
      curX += colWidths[c];
    }
    int tableLeft = colX[0];
    int tableTop = y - tableHeight / 2;
    int[] rowTop = new int[rows];
    int curY = tableTop;
    for (int r = 0; r < rows; r++) {
      rowTop[r] = curY;
      curY += rowHeights[r];
    }
    int lineThickness = Math.max(1, px(2));
    int[] boundaryY = new int[rows + 1];
    boundaryY[0] = tableTop;
    for (int r = 0; r < rows; r++) boundaryY[r + 1] = rowTop[r] + rowHeights[r];
    for (int idx = 0; idx < data.hlineAt.size(); idx++) {
      int b = data.hlineAt.get(idx);
      if (b < 0 || b > rows) continue;
      int pos = (idx < data.hlinePos.size()) ? data.hlinePos.get(idx) : 0;
      MathElement h = new MathElement(absOffset + contentStart + pos, absOffset + contentStart + pos + 6, "\\hline",
                                      MathElement.HLINE);
      h.x = tableLeft;
      h.y = boundaryY[b];
      h.width = tableWidth;
      h.height = lineThickness;
      h.noStop = true;
      result.elements.add(h);
    }
    if (leftLine) {
      MathElement v = new MathElement(absOffset + beginStart, absOffset + beginStart, "|", MathElement.VLINE);
      v.x = tableLeft;
      v.y = tableTop;
      v.width = lineThickness;
      v.height = tableHeight;
      v.noStop = true;
      result.elements.add(v);
    }
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        CellLayout cell = cellLayouts[r][c];
        if (cell == null || cell.elements.isEmpty()) continue;
        int targetLeft = colX[c] + cellPadX;
        int targetTop = rowTop[r] + (rowHeights[r] - cell.height) / 2;
        shift(cell.elements, targetLeft - cell.minX, targetTop - cell.minY);
        result.elements.addAll(cell.elements);
      }
    }
    Bounds eb = boundsOf(result.elements);
    MathElement envGroup = new MathElement(absOffset + beginStart,
        Math.min(absOffset + endIndex + endTag.length(), absOffset + src.length()), "<env>", MathElement.ENV_GROUP);
    envGroup.x = eb.minX;
    envGroup.y = eb.minY;
    envGroup.width = eb.width();
    envGroup.height = eb.height();
    result.elements.add(envGroup);
    result.nextX = eb.minX + eb.width() + 2;
    result.nextPos = Math.min(endIndex + endTag.length(), src.length());
    return result;
  }

  private static final java.util.Set<String> ENVIRONMENTS = java.util.Set.of("pmatrix", "bmatrix", "cases", "tabular");

  private Result layoutEnvironment(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    int beginStart = i;
    int nameStart = beginStart + "\\begin{".length();
    int nameEnd = src.indexOf('}', nameStart);
    if (nameEnd == -1) return null;
    String envName = src.substring(nameStart, nameEnd);
    if (!ENVIRONMENTS.contains(envName)) return layoutWritten(src, i, nameEnd + 1, absOffset, x, y, context);
    String endTag = "\\end{" + envName + "}";
    boolean isTabular = "tabular".equals(envName);
    boolean leftLine = false;
    int contentStart = nameEnd + 1;
    if (isTabular) {
      int specStart = skipSpaces(src, contentStart);
      if (specStart < src.length() && src.charAt(specStart) == '{') {
        int specEnd = findMatchingBrace(src, specStart);
        if (specEnd != -1) {
          leftLine = src.charAt(specStart + 1) == '|';
          contentStart = specEnd + 1;
        }
      }
    }
    int endIndex = findEnvironmentEnd(src, contentStart, envName);
    if (endIndex == -1) endIndex = src.length();
    String content = src.substring(contentStart, endIndex);
    if (isTabular) {
      return layoutTabular(src, beginStart, absOffset, x, y, content, contentStart, endIndex, endTag,
                           leftLine);
    }
    boolean isCases = "cases".equals(envName);

    List<List<CellText>> cells = parseCells(content, false).rows;
    if (cells.isEmpty()) {
      result.nextX = x;
      result.nextPos = Math.min(endIndex + endTag.length(), src.length());
      return result;
    }
    int rows = cells.size();
    int cols = 0;
    for (List<CellText> row : cells) cols = Math.max(cols, row.size());
    CellLayout[][] cellLayouts = new CellLayout[rows][cols];
    int[] colWidths = new int[cols];
    int[] rowHeights = new int[rows];
    for (int r = 0; r < rows; r++) {
      List<CellText> row = cells.get(r);
      for (int c = 0; c < cols; c++) {
        CellText cellText = (c < row.size()) ? row.get(c) : new CellText("", content.length());
        CellLayout cell = new CellLayout();
        if (!cellText.text.isEmpty()) {
          List<MathElement> elems = new ArrayList<>();
          layoutHelper(cellText.text, absOffset + contentStart + cellText.start, 0, 0, context, elems);
          cell.elements = elems;
          if (!elems.isEmpty()) {
            Bounds b = boundsOf(elems);
            cell.minX = b.minX;
            cell.minY = b.minY;
            cell.width = b.width();
            cell.height = b.height();
          }
        }
        cellLayouts[r][c] = cell;
        colWidths[c] = Math.max(colWidths[c], cell.width);
        rowHeights[r] = Math.max(rowHeights[r], cell.height);
      }
    }
    int colGap = px(10), rowGap = px(8);
    int matrixHeight = 0;
    for (int r = 0; r < rows; r++) matrixHeight += rowHeights[r];
    matrixHeight += rowGap * (rows - 1);

    char leftSymbol = 0, rightSymbol = 0;
    switch (envName) {
      case "pmatrix": leftSymbol = '('; rightSymbol = ')'; break;
      case "bmatrix": leftSymbol = '['; rightSymbol = ']'; break;
      default: break;
    }
    int matrixTop = y - matrixHeight / 2;
    int delimGap = (isCases || leftSymbol != 0) ? 5 : 0;
    int contentStartX = x;
    MathElement leftDelim = null, rightDelim = null;
    int dPad = px(3);
    int dTop = matrixTop - dPad, dH = Math.max(matrixHeight + 2 * dPad, px(20));
    if (dH > matrixHeight + 2 * dPad) dTop = matrixTop + matrixHeight / 2 - dH / 2;
    if (isCases) {
      int leftIdx = absOffset + beginStart;
      leftDelim = new MathElement(leftIdx, leftIdx + 1, "{", context);
      int halfH = matrixHeight / 2 + 4;
      leftDelim.content = String.format("\\left\\{ \\rule[-%dpt]{0pt}{%dpt} \\, \\right.", halfH, 2 * halfH);
      leftDelim.noStop = true;
      renderElement(leftDelim, context);
      leftDelim.x = x;
      contentStartX = x + leftDelim.width + delimGap;
    } else if (leftSymbol != 0) {
      leftDelim = delimShape(leftSymbol, absOffset + beginStart, absOffset + beginStart + 1, x, dTop, dH);
      leftDelim.noStop = true;
      contentStartX = x + leftDelim.width + delimGap;
    }
    int[] colX = new int[cols];
    int curX = contentStartX;
    for (int c = 0; c < cols; c++) {
      colX[c] = curX;
      curX += colWidths[c] + colGap;
    }
    int contentRightX = (cols > 0) ? colX[cols - 1] + colWidths[cols - 1] : contentStartX;
    int currentRowTop = matrixTop;
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        CellLayout cell = cellLayouts[r][c];
        if (cell == null || cell.elements.isEmpty()) continue;
        int targetCellLeft = isCases ? colX[c] : colX[c] + (colWidths[c] - cell.width) / 2;
        int targetCellTop = currentRowTop + (rowHeights[r] - cell.height) / 2;
        shift(cell.elements, targetCellLeft - cell.minX, targetCellTop - cell.minY);
        result.elements.addAll(cell.elements);
      }
      currentRowTop += rowHeights[r] + rowGap;
    }
    if (rightSymbol != 0) {
      rightDelim = delimShape(rightSymbol, absOffset + endIndex, absOffset + endIndex + 1, contentRightX + delimGap,
                              dTop, dH);
      rightDelim.noStop = true;
    }
    if (leftDelim != null) {
      if (isCases && !MathElement.SHAPE.equals(leftDelim.context)) {
        leftDelim.y = matrixTop + (matrixHeight - leftDelim.height) / 2;
      }
      result.elements.add(leftDelim);
    }
    if (rightDelim != null) result.elements.add(rightDelim);
    int nextX = contentRightX + (rightDelim != null ? rightDelim.width + delimGap : 0);
    result.nextX = nextX + 2;
    result.nextPos = Math.min(endIndex + endTag.length(), src.length());
    Bounds eb = boundsOf(result.elements);
    MathElement envGroup = new MathElement(absOffset + beginStart,
        Math.min(absOffset + endIndex + endTag.length(), absOffset + src.length()), "<env>", MathElement.ENV_GROUP);
    envGroup.x = eb.minX;
    envGroup.y = eb.minY;
    envGroup.width = eb.width();
    envGroup.height = eb.height();
    result.elements.add(envGroup);
    return result;
  }

  private int layoutHelper(String src, int absOffset, int x, int y, String context, List<MathElement> elements) {
    int i = 0;
    int currentX = x;
    while (i < src.length()) {
      Result result = layoutNextElement(src, i, absOffset, currentX, y, context);
      if (result != null) {
        elements.addAll(result.elements);
        currentX = result.nextX;
        i = Math.max(result.nextPos, i + 1);
      } else {
        i++;
      }
    }
    return currentX;
  }

  private Result layoutNextElement(String src, int i, int absOffset, int x, int y, String context) {
    if (i >= src.length()) return null;
    Result result = new Result();
    char c = src.charAt(i);

    if (src.startsWith("\\begin{", i)) return layoutEnvironment(src, i, absOffset, x, y, context);
    if (src.startsWith("\\end{", i)) {
      int close = src.indexOf('}', i);
      if (close != -1 && !ENVIRONMENTS.contains(src.substring(i + 5, close)))
        return layoutWritten(src, i, close + 1, absOffset, x, y, context);
    }
    if (src.startsWith("\\frac{", i)) return layoutFraction(src, i, absOffset, x, y, context);
    if (c == '\\') {
      int j = i + 1;
      while (j < src.length() && Character.isLetter(src.charAt(j))) j++;
      String name = src.substring(i + 1, j);
      int look = skipSpaces(src, j);
      boolean brace = look < src.length() && src.charAt(look) == '{';
      if (!name.isEmpty() && !LanguageCommands.has(name)) return layoutWritten(src, i, j, absOffset, x, y, context);
      if (name.equals("binom") && brace) {
        Result r = layoutBinom(src, i, look, absOffset, x, y, context);
        if (r != null) return r;
      }
      if (name.equals("overset") && brace) {
        Result r = layoutOverset(src, i, look, absOffset, x, y, context);
        if (r != null) return r;
      }
      if (name.equals("overparen") && brace) {
        Result r = layoutOverparen(src, i, look, absOffset, x, y, context);
        if (r != null) return r;
      }
      if (name.equals("sqrt") && (brace || (look < src.length() && src.charAt(look) == '['))) {
        Result r = layoutSqrt(src, i, look, absOffset, x, y, context);
        if (r != null) return r;
      }
      if (name.equals("left")) {
        Result r = layoutLeftRight(src, i, j, absOffset, x, y, context);
        if (r != null) return r;
      }
    }
    if (commandAt(src, i, "sum") || commandAt(src, i, "int") || commandAt(src, i, "prod")) {
      return layoutOperator(src, i, absOffset, x, y, context);
    }
    if (c == '\\') return layoutCommand(src, i, absOffset, x, y, context);
    if (Character.isLetter(c)) return layoutVariableWithScripts(src, i, absOffset, x, y, context);
    if (Character.isDigit(c)) return layoutNumber(src, i, absOffset, x, y, context);
    if (Character.isWhitespace(c)) {
      result.nextX = x;
      result.nextPos = i + 1;
      return result;
    }
    if ("=+-*/()[]|.,<>!:".indexOf(c) >= 0) {
      MathElement elem = new MathElement(absOffset + i, absOffset + i + 1, String.valueOf(c), context);
      renderElement(elem, context);
      elem.x = x;
      elem.y = y - elem.baseline;
      result.elements.add(elem);
      int nextPos = i + 1;
      int nextX = x + elem.width + 2;
      int look = skipSpaces(src, nextPos);
      if (look < src.length() && (src.charAt(look) == '_' || src.charAt(look) == '^')) {
        Result sr = layoutScriptsCluster(src, look, absOffset, x + elem.width, y, elem.baseline,
                                         elem.height - elem.baseline);
        result.elements.addAll(sr.elements);
        result.nextX = sr.nextX + 2;
        result.nextPos = sr.nextPos;
        return result;
      }
      result.nextX = nextX;
      result.nextPos = nextPos;
      return result;
    }
    if (c == '{') {
      int end = findMatchingBrace(src, i);
      if (end != -1) {
        String inner = src.substring(i + 1, end);
        if (inner.isEmpty()) {
          Result rr = new Result();
          MathElement box = makePlaceholder(absOffset + i + 1, x, y, context);
          rr.elements.add(box);
          int nextPos = end + 1;
          int nextX = x + box.width + 2;
          int look = skipSpaces(src, nextPos);
          if (look < src.length() && (src.charAt(look) == '_' || src.charAt(look) == '^')) {
            Result sr = layoutScriptsCluster(src, look, absOffset, nextX - 2, y, box.baseline,
                                             box.height - box.baseline);
            rr.elements.addAll(sr.elements);
            rr.nextX = sr.nextX + 2;
            rr.nextPos = sr.nextPos;
            return rr;
          }
          rr.nextX = nextX;
          rr.nextPos = nextPos;
          return rr;
        }
        int before = result.elements.size();
        layoutHelper(inner, absOffset + i + 1, x, y, context, result.elements);
        Bounds gb = boundsOf(result.elements.subList(before, result.elements.size()));
        int maxX = x + gb.width();
        int baseAsc = Math.max(10, gb.height() / 2);
        int baseDes = gb.height() - baseAsc;
        int look = skipSpaces(src, end + 1);
        if (look < src.length() && (src.charAt(look) == '_' || src.charAt(look) == '^')) {
          Result sr = layoutScriptsCluster(src, look, absOffset, maxX, y, baseAsc, baseDes);
          result.elements.addAll(sr.elements);
          result.nextX = sr.nextX + 2;
          result.nextPos = sr.nextPos;
          return result;
        }
        result.nextX = maxX + 2;
        result.nextPos = end + 1;
        return result;
      }
    }
    return null;
  }

  private Result scriptsAfter(String src, int from, int absOffset, int baseRightX, int y, int asc, int desc) {
    int look = skipSpaces(src, from);
    if (look < src.length() && (src.charAt(look) == '_' || src.charAt(look) == '^')) {
      return layoutScriptsCluster(src, look, absOffset, baseRightX, y, asc, desc);
    }
    return null;
  }

  private Result layoutFraction(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    int fracStart = i;
    i += 5;
    i = skipSpaces(src, i);
    if (i >= src.length() || src.charAt(i) != '{') return null;
    int numStart = i + 1;
    int numEnd = findMatchingBrace(src, i);
    if (numEnd == -1) return null;
    i = skipSpaces(src, numEnd + 1);
    if (i >= src.length() || src.charAt(i) != '{') return null;
    int denStart = i + 1;
    int denEnd = findMatchingBrace(src, i);
    if (denEnd == -1) return null;
    List<MathElement> numElements = part(src.substring(numStart, numEnd), absOffset + numStart, context);
    List<MathElement> denElements = part(src.substring(denStart, denEnd), absOffset + denStart, context);
    Bounds nb = boundsOf(numElements);
    Bounds db = boundsOf(denElements);
    int rule = Math.max(1, px(2));
    int gap = px(4);
    int fracWidth = Math.max(nb.width(), db.width());
    int numLeft = x + (fracWidth - nb.width()) / 2;
    int denLeft = x + (fracWidth - db.width()) / 2;
    int numTop = y - gap - rule - nb.height();
    int denTop = y + gap + rule;
    shift(numElements, numLeft - nb.minX, numTop - nb.minY);
    shift(denElements, denLeft - db.minX, denTop - db.minY);
    MathElement fracLine = new MathElement(absOffset + fracStart, absOffset + fracStart, "—", MathElement.RULE);
    fracLine.colorKey = Theme.Key.VISUAL_RULE;
    fracLine.x = x;
    fracLine.y = y - rule / 2;
    fracLine.width = fracWidth;
    fracLine.height = rule;
    fracLine.noStop = true;
    result.elements.addAll(numElements);
    result.elements.add(fracLine);
    result.elements.addAll(denElements);
    MathElement numEnv = new MathElement(absOffset + numStart, absOffset + numEnd, "<num>", MathElement.FRAC_ENVELOPE);
    numEnv.x = numLeft;
    numEnv.y = numTop;
    numEnv.width = nb.width();
    numEnv.height = nb.height();
    MathElement denEnv = new MathElement(absOffset + denStart, absOffset + denEnd, "<den>", MathElement.FRAC_ENVELOPE);
    denEnv.x = denLeft;
    denEnv.y = denTop;
    denEnv.width = db.width();
    denEnv.height = db.height();
    result.elements.add(numEnv);
    result.elements.add(denEnv);
    List<MathElement> fracParts = new ArrayList<>(numElements);
    fracParts.add(fracLine);
    fracParts.addAll(denElements);
    Bounds fb = boundsOf(fracParts);
    MathElement fracGroup = new MathElement(absOffset + fracStart, absOffset + denEnd + 1, "<frac>",
                                            MathElement.FRAC_GROUP);
    fracGroup.x = fb.minX;
    fracGroup.y = fb.minY;
    fracGroup.width = fb.width();
    fracGroup.height = fb.height();
    result.elements.add(fracGroup);
    result.nextX = x + fracWidth + 5;
    result.nextPos = denEnd + 1;
    return result;
  }

  private List<MathElement> part(String content, int absStart, String context) {
    List<MathElement> els = new ArrayList<>();
    if (!content.isEmpty()) layoutHelper(content, absStart, 0, 0, context, els);
    else els.add(makePlaceholder(absStart, 0, 0, context));
    return els;
  }

  private Result layoutBinom(String src, int i, int a, int absOffset, int x, int y, String context) {
    int ae = findMatchingBrace(src, a);
    if (ae == -1) return null;
    int b = skipSpaces(src, ae + 1);
    if (b >= src.length() || src.charAt(b) != '{') return null;
    int be = findMatchingBrace(src, b);
    if (be == -1) return null;
    List<MathElement> top = part(src.substring(a + 1, ae), absOffset + a + 1, context);
    List<MathElement> bottom = part(src.substring(b + 1, be), absOffset + b + 1, context);
    Bounds tb = boundsOf(top), bb = boundsOf(bottom);
    int gap = px(4);
    int w = Math.max(tb.width(), bb.width());
    int h = tb.height() + bb.height() + 2 * gap;
    int dH = h + px(4);
    int dTop = y - dH / 2;
    int pw = delimWidth('(', dH);
    int left = x + pw + px(2);
    shift(top, left + (w - tb.width()) / 2 - tb.minX, (y - gap) - tb.height() - tb.minY);
    shift(bottom, left + (w - bb.width()) / 2 - bb.minX, (y + gap) - bb.minY);
    Result r = new Result();
    MathElement lp = delimShape('(', absOffset + i, absOffset + i, x, dTop, dH);
    MathElement rp = delimShape(')', absOffset + be + 1, absOffset + be + 1, left + w + px(2), dTop, dH);
    lp.noStop = true;
    rp.noStop = true;
    r.elements.add(lp);
    r.elements.addAll(top);
    r.elements.addAll(bottom);
    r.elements.add(rp);
    Bounds all = boundsOf(r.elements);
    MathElement grp = new MathElement(absOffset + i, absOffset + be + 1, "<binom>", MathElement.BINOM_GROUP);
    grp.x = all.minX;
    grp.y = all.minY;
    grp.width = all.width();
    grp.height = all.height();
    r.elements.add(grp);
    int right = rp.x + rp.width;
    Result sr = scriptsAfter(src, be + 1, absOffset, right, y, y - all.minY, all.maxY - y);
    if (sr != null) {
      r.elements.addAll(sr.elements);
      r.nextX = sr.nextX + 2;
      r.nextPos = sr.nextPos;
    } else {
      r.nextX = right + 5;
      r.nextPos = be + 1;
    }
    return r;
  }

  private Result layoutOverset(String src, int i, int a, int absOffset, int x, int y, String context) {
    int ae = findMatchingBrace(src, a);
    if (ae == -1) return null;
    int b = skipSpaces(src, ae + 1);
    if (b >= src.length() || src.charAt(b) != '{') return null;
    int be = findMatchingBrace(src, b);
    if (be == -1) return null;
    boolean inScript = context != null && (context.startsWith("superscript") || context.startsWith("subscript"));
    String topCtx = inScript ? "superscript2" : "superscript";
    List<MathElement> top = part(src.substring(a + 1, ae), absOffset + a + 1, topCtx);
    List<MathElement> base = part(src.substring(b + 1, be), absOffset + b + 1, context);
    Bounds tb = boundsOf(top), bb = boundsOf(base);
    int gap = px(3);
    int w = Math.max(tb.width(), bb.width());
    shift(base, x + (w - bb.width()) / 2 - bb.minX, y);
    int baseTop = bb.minY + y;
    shift(top, x + (w - tb.width()) / 2 - tb.minX, baseTop - gap - tb.maxY);
    Result r = new Result();
    r.elements.addAll(top);
    r.elements.addAll(base);
    Bounds all = boundsOf(r.elements);
    MathElement grp = new MathElement(absOffset + i, absOffset + be + 1, "<overset>", MathElement.OVERSET_GROUP);
    grp.x = all.minX;
    grp.y = all.minY;
    grp.width = all.width();
    grp.height = all.height();
    r.elements.add(grp);
    int right = x + w;
    Result sr = scriptsAfter(src, be + 1, absOffset, right, y, y - all.minY, all.maxY - y);
    if (sr != null) {
      r.elements.addAll(sr.elements);
      r.nextX = sr.nextX + 2;
      r.nextPos = sr.nextPos;
    } else {
      r.nextX = right + 2;
      r.nextPos = be + 1;
    }
    return r;
  }

  private Result layoutOverparen(String src, int i, int look, int absOffset, int x, int y, String context) {
    int end = findMatchingBrace(src, look);
    if (end == -1) return null;
    List<MathElement> inner = part(src.substring(look + 1, end), absOffset + look + 1, context);
    Bounds ib = boundsOf(inner);
    float f = sizeOf(context) / normalSize;
    int pad = Math.max(1, Math.round(2 * k * f));
    int gap = Math.max(1, Math.round(2 * k * f));
    int arcH = Math.max(3, Math.round(5 * k * f));
    shift(inner, x + pad - ib.minX, y);
    int w = Math.max(ib.width(), 1) + 2 * pad;
    MathElement arc = new MathElement(absOffset + i, absOffset + i, "⌒", MathElement.SHAPE);
    arc.shape = "arc";
    arc.kind = Tok.PLACEHOLDER;
    arc.stroke = Math.max(1f, 1.2f * k * f);
    arc.x = x;
    arc.y = y + ib.minY - gap - arcH;
    arc.width = w;
    arc.height = arcH;
    arc.noStop = true;
    Result r = new Result();
    r.elements.add(arc);
    r.elements.addAll(inner);
    Bounds all = boundsOf(r.elements);
    MathElement grp = new MathElement(absOffset + i, absOffset + end + 1, "<overparen>", MathElement.OVERPAREN_GROUP);
    grp.x = all.minX;
    grp.y = all.minY;
    grp.width = all.width();
    grp.height = all.height();
    r.elements.add(grp);
    int right = x + w;
    Result sr = scriptsAfter(src, end + 1, absOffset, right, y, y - all.minY, all.maxY - y);
    if (sr != null) {
      r.elements.addAll(sr.elements);
      r.nextX = sr.nextX + 2;
      r.nextPos = sr.nextPos;
    } else {
      r.nextX = right + 2;
      r.nextPos = end + 1;
    }
    return r;
  }

  private Result layoutSqrt(String src, int i, int look, int absOffset, int x, int y, String context) {
    int q = look;
    String index = null;
    int indexStart = -1;
    if (src.charAt(q) == '[') {
      int e = matchBracket(src, q);
      if (e == -1) return null;
      index = src.substring(q + 1, e);
      indexStart = q + 1;
      q = skipSpaces(src, e + 1);
    }
    if (q >= src.length() || src.charAt(q) != '{') return null;
    int contentStart = q + 1;
    int contentEnd = findMatchingBrace(src, q);
    if (contentEnd == -1) return null;
    List<MathElement> inner = part(src.substring(contentStart, contentEnd), absOffset + contentStart, context);
    Bounds ib = boundsOf(inner);
    List<MathElement> idx = new ArrayList<>();
    if (index != null) {
      String idxCtx = "superscript2";
      if (index.isEmpty()) {
        MathElement m = new MathElement(absOffset + indexStart, absOffset + indexStart, "", MathElement.MARK);
        m.width = px(4);
        m.height = px(10);
        m.baseline = m.height;
        m.y = -m.height;
        idx.add(m);
      } else {
        layoutHelper(index, absOffset + indexStart, 0, 0, idxCtx, idx);
      }
    }
    float f = sizeOf(context) / normalSize;
    int barGap = Math.max(2, Math.round(3 * k * f));
    int barThick = Math.max(1, Math.round(2 * k * f));
    int top = ib.minY - barGap - barThick;
    int bottom = ib.maxY + Math.max(1, Math.round(2 * k * f));
    int h = bottom - top;
    int signW = Math.max(Math.round(10 * k * f), Math.min(Math.round(18 * k * f), (int) (h * 0.45)));
    Bounds xb = boundsOf(idx);
    int lead = idx.isEmpty() ? 0 : Math.max(0, xb.width() - (int) (signW * 0.45));
    int signX = x + lead;
    int contentLeft = signX + signW + Math.max(1, Math.round(2 * k * f));
    shift(inner, contentLeft - ib.minX, y);
    Result result = new Result();
    MathElement radical = new MathElement(absOffset + i, absOffset + i, "√", MathElement.SHAPE);
    radical.shape = "radical";
    radical.kind = Tok.COMMAND;
    radical.stroke = Math.max(1f, 1.2f * k * f);
    radical.x = signX;
    radical.y = y + top;
    radical.width = signW + (contentLeft - signX - signW);
    radical.height = h;
    radical.radicalWidth = signW;
    radical.noStop = true;
    MathElement bar = new MathElement(absOffset + i, absOffset + i, "—", MathElement.RULE);
    bar.colorKey = Theme.Key.VISUAL_RULE;
    bar.x = signX + signW;
    bar.y = y + top;
    bar.width = (contentLeft - signX - signW) + Math.max(ib.width(), 1) + Math.max(1, Math.round(2 * k * f));
    bar.height = barThick;
    bar.noStop = true;
    result.elements.add(radical);
    result.elements.add(bar);
    if (!idx.isEmpty()) {
      int idxRight = signX + (int) (signW * 0.5);
      int idxBottom = y + top + (int) (h * 0.55);
      shift(idx, idxRight - xb.width() - xb.minX, idxBottom - xb.maxY);
      result.elements.addAll(idx);
    }
    result.elements.addAll(inner);
    Bounds sb = boundsOf(result.elements);
    MathElement sqrtGroup = new MathElement(absOffset + i, absOffset + contentEnd + 1, "<sqrt>", MathElement.SQRT_GROUP);
    sqrtGroup.x = sb.minX;
    sqrtGroup.y = sb.minY;
    sqrtGroup.width = sb.width();
    sqrtGroup.height = sb.height();
    result.elements.add(sqrtGroup);
    int right = bar.x + bar.width;
    Result sr = scriptsAfter(src, contentEnd + 1, absOffset, right, y, y - sb.minY, sb.maxY - y);
    if (sr != null) {
      result.elements.addAll(sr.elements);
      result.nextX = sr.nextX + 2;
      result.nextPos = sr.nextPos;
    } else {
      result.nextX = right + 5;
      result.nextPos = contentEnd + 1;
    }
    return result;
  }

  private static int matchBracket(String s, int i) {
    int depth = 0;
    for (int q = i + 1; q < s.length(); q++) {
      char c = s.charAt(q);
      if (c == '\\') {
        q++;
        continue;
      }
      if (c == '{') depth++;
      else if (c == '}') depth--;
      else if (c == ']' && depth == 0) return q;
    }
    return -1;
  }

  private static int[] delimAt(String s, int i) {
    if (i >= s.length() || (s.charAt(i) != '|' && s.charAt(i) != '.')) return null;
    return new int[]{s.charAt(i), i + 1};
  }

  private static int matchRight(String s, int from) {
    int depth = 1, q = from;
    while (q < s.length()) {
      int l = nextWord(s, "\\left", q), r = nextWord(s, "\\right", q);
      if (r == -1) return -1;
      if (l != -1 && l < r) {
        depth++;
        q = l + 5;
      } else {
        depth--;
        if (depth == 0) return r;
        q = r + 6;
      }
    }
    return -1;
  }

  private static int nextWord(String s, String w, int from) {
    int q = s.indexOf(w, from);
    while (q != -1 && q + w.length() < s.length() && Character.isLetter(s.charAt(q + w.length()))) {
      q = s.indexOf(w, q + w.length());
    }
    return q;
  }

  private Result layoutLeftRight(String src, int i, int j, int absOffset, int x, int y, String context) {
    int[] ld = delimAt(src, j);
    if (ld == null) return null;
    int innerStart = ld[1];
    int rpos = matchRight(src, innerStart);
    if (rpos == -1) return null;
    int[] rd = delimAt(src, rpos + 6);
    if (rd == null) return null;
    int rend = rd[1];
    String inner = src.substring(innerStart, rpos);
    List<MathElement> in = new ArrayList<>();
    if (!inner.trim().isEmpty()) layoutHelper(inner, absOffset + innerStart, 0, 0, context, in);
    else {
      MathElement m = new MathElement(absOffset + innerStart, absOffset + innerStart, "", MathElement.MARK);
      float f = sizeOf(context) / normalSize;
      m.width = Math.max(2, Math.round(4 * k * f));
      m.height = Math.round(phH * f);
      m.baseline = (int) (m.height * 0.75);
      m.y = -m.baseline;
      in.add(m);
    }
    Bounds ib = boundsOf(in);
    float f = sizeOf(context) / normalSize;
    int pad = Math.max(1, Math.round(2 * k * f));
    int minH = Math.round(phH * f) + 2 * pad;
    int top = ib.minY - pad, bottom = ib.maxY + pad;
    if (bottom - top < minH) {
      int mid = (top + bottom) / 2;
      top = mid - minH / 2;
      bottom = top + minH;
    }
    int dH = bottom - top;
    Result r = new Result();
    int lw = ld[0] == '.' ? 0 : delimWidth((char) ld[0], dH);
    int rw = rd[0] == '.' ? 0 : delimWidth((char) rd[0], dH);
    int gapIn = Math.max(1, Math.round(2 * k * f));
    MathElement l = ld[0] == '.' ? marker(absOffset + i, absOffset + innerStart, x, y + top, dH)
                                 : delimShape((char) ld[0], absOffset + i, absOffset + innerStart, x, y + top, dH);
    l.width = Math.max(l.width, lw);
    int contentLeft = x + l.width + gapIn;
    shift(in, contentLeft - ib.minX, y);
    int contentRight = contentLeft + ib.width();
    MathElement rr = rd[0] == '.' ? marker(absOffset + rpos, absOffset + rend, contentRight + gapIn, y + top, dH)
                                  : delimShape((char) rd[0], absOffset + rpos, absOffset + rend, contentRight + gapIn,
                                               y + top, dH);
    rr.width = Math.max(rr.width, rw);
    l.outerOnly = true;
    rr.outerOnly = true;
    r.elements.add(l);
    r.elements.addAll(in);
    r.elements.add(rr);
    Bounds all = boundsOf(r.elements);
    MathElement grp = new MathElement(absOffset + i, absOffset + rend, "<lr>", MathElement.LR_GROUP);
    grp.x = all.minX;
    grp.y = all.minY;
    grp.width = all.width();
    grp.height = all.height();
    r.elements.add(grp);
    int right = rr.x + rr.width;
    Result sr = scriptsAfter(src, rend, absOffset, right, y, y - all.minY, all.maxY - y);
    if (sr != null) {
      r.elements.addAll(sr.elements);
      r.nextX = sr.nextX + 2;
      r.nextPos = sr.nextPos;
    } else {
      r.nextX = right + 2;
      r.nextPos = rend;
    }
    return r;
  }

  private MathElement marker(int start, int end, int x, int top, int h) {
    MathElement m = new MathElement(start, end, "", MathElement.MARK);
    m.x = x;
    m.y = top;
    m.width = 1;
    m.height = h;
    m.baseline = h / 2;
    return m;
  }

  private int delimWidth(char d, int h) {
    double e = d == '|' ? 4 : d == '(' || d == ')' ? 6 + 0.06 * h : 6 + 0.02 * h;
    return Math.max(4, (int) Math.round(Math.min(e * k, Math.max(8 * k, 0.5 * h))));
  }

  private MathElement delimShape(char d, int start, int end, int x, int top, int h) {
    MathElement m = new MathElement(start, end, String.valueOf(d), MathElement.SHAPE);
    m.shape = "delim";
    m.delim = d;
    m.kind = Tok.BRACKET;
    m.stroke = Math.max(1f, 1.2f * k);
    m.x = x;
    m.y = top;
    m.width = delimWidth(d, h);
    m.height = h;
    m.baseline = h / 2;
    return m;
  }

  private Result layoutOperator(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    int opStart = i;
    i++;
    while (i < src.length() && Character.isLetter(src.charAt(i))) i++;
    String op = src.substring(opStart, i);
    MathElement opElem = new MathElement(absOffset + opStart, absOffset + i, op, context);
    renderElement(opElem, context);
    opElem.x = x;
    opElem.y = y - opElem.baseline;
    result.elements.add(opElem);
    int nextX = x + opElem.width + 2;
    i = skipSpaces(src, i);
    if (i < src.length() && (src.charAt(i) == '_' || src.charAt(i) == '^')) {
      Result sr = layoutScriptsCluster(src, i, absOffset, nextX, y, opElem.baseline,
                                       opElem.height - opElem.baseline);
      result.elements.addAll(sr.elements);
      nextX = sr.nextX;
      i = sr.nextPos;
    }
    result.nextX = nextX;
    result.nextPos = i;
    return result;
  }

  private static boolean commandAt(String src, int i, String name) {
    int e = i + 1 + name.length();
    return src.startsWith("\\" + name, i) && (e >= src.length() || !Character.isLetter(src.charAt(e)));
  }

  private Result layoutWritten(String src, int i, int j, int absOffset, int x, int y, String context) {
    Result result = new Result();
    MathElement elem = new MathElement(absOffset + i, absOffset + j, src.substring(i, j), context);
    renderAs(elem, "\\mathtt{\\backslash{}" + src.substring(i + 1, j).replace("{", "\\{").replace("}", "\\}") + "}",
             sizeOf(context));
    elem.x = x;
    elem.y = y - elem.baseline;
    result.elements.add(elem);
    int nextX = x + elem.width + 2;
    int k = skipSpaces(src, j);
    if (k < src.length() && (src.charAt(k) == '_' || src.charAt(k) == '^')) {
      Result sr = layoutScriptsCluster(src, k, absOffset, nextX, y, elem.baseline, elem.height - elem.baseline);
      result.elements.addAll(sr.elements);
      nextX = sr.nextX;
      j = sr.nextPos;
    }
    result.nextX = nextX;
    result.nextPos = j;
    return result;
  }

  private Result layoutCommand(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    int cmdStart = i;
    i++;
    if (i < src.length() && !Character.isLetter(src.charAt(i))) {
      int end = Math.min(i + 1, src.length());
      MathElement elem = new MathElement(absOffset + cmdStart, absOffset + end, src.substring(cmdStart, end), context);
      if (src.charAt(i) == '\\') {
        result.nextX = x;
        result.nextPos = end;
        return result;
      }
      renderElement(elem, context);
      elem.x = x;
      elem.y = y - elem.baseline;
      result.elements.add(elem);
      result.nextX = x + elem.width + 2;
      result.nextPos = end;
      return result;
    }
    while (i < src.length() && Character.isLetter(src.charAt(i))) i++;
    String cmd = src.substring(cmdStart, i);
    if ("tabular_cell".equals(context) && "\\hline".equals(cmd)) {
      result.nextX = x;
      result.nextPos = i;
      return result;
    }
    if ("\\text".equals(cmd) || "\\textrm".equals(cmd)) {
      int look = skipSpaces(src, i);
      if (look < src.length() && src.charAt(look) == '{') {
        int endBrace = Spans.argEnd(src, cmd.substring(1), look);
        if (endBrace != -1) {
          String content = src.substring(look + 1, endBrace);
          int baseRightX;
          if (content.isEmpty()) {
            MathElement ph = makeMathPlaceholder(absOffset + look + 1, x, y);
            result.elements.add(ph);
            baseRightX = x + ph.width;
          } else {
            Result tr = layoutMathTextBlock(content, absOffset + look + 1, x, y, "\\textrm".equals(cmd));
            result.elements.addAll(tr.elements);
            baseRightX = tr.nextX;
          }
          int nextPos = endBrace + 1;
          int nextX = baseRightX + 2;
          int look2 = skipSpaces(src, nextPos);
          if (look2 < src.length() && (src.charAt(look2) == '_' || src.charAt(look2) == '^')) {
            Bounds tb = boundsOf(result.elements);
            int baseAsc = Math.max(10, y - tb.minY);
            int baseDes = Math.max(4, tb.maxY - y);
            Result sr = layoutScriptsCluster(src, look2, absOffset, baseRightX, y, baseAsc, baseDes);
            result.elements.addAll(sr.elements);
            nextX = sr.nextX + 2;
            nextPos = sr.nextPos;
          }
          result.nextX = nextX;
          result.nextPos = nextPos;
          return result;
        }
      }
    }
    int look = skipSpaces(src, i);
    if (look < src.length() && src.charAt(look) == '{') {
      int endBrace = findMatchingBrace(src, look);
      if (endBrace != -1) {
        if (endBrace == look + 1) {
          MathElement open = new MathElement(absOffset + cmdStart, absOffset + look + 1, src.substring(cmdStart, look + 1),
                                             MathElement.MARK);
          MathElement box = makePlaceholder(absOffset + look + 1, x, y, context);
          open.x = x;
          open.y = box.y;
          open.height = box.height;
          open.baseline = box.baseline;
          result.elements.add(open);
          result.elements.add(box);
          int nx = x + box.width;
          Result sr = scriptsAfter(src, endBrace + 1, absOffset, nx, y, box.baseline, box.height - box.baseline);
          if (sr != null) {
            result.elements.addAll(sr.elements);
            result.nextX = sr.nextX;
            result.nextPos = sr.nextPos;
          } else {
            result.nextX = nx + 2;
            result.nextPos = endBrace + 1;
          }
          return result;
        }
        i = endBrace + 1;
      }
    }
    MathElement elem = new MathElement(absOffset + cmdStart, absOffset + i, src.substring(cmdStart, i), context);
    renderElement(elem, context);
    elem.x = x;
    elem.y = y - elem.baseline;
    result.elements.add(elem);
    int nextX = x + elem.width + 2;
    i = skipSpaces(src, i);
    if (i < src.length() && (src.charAt(i) == '_' || src.charAt(i) == '^')) {
      Result sr = layoutScriptsCluster(src, i, absOffset, nextX, y, elem.baseline, elem.height - elem.baseline);
      result.elements.addAll(sr.elements);
      nextX = sr.nextX;
      i = sr.nextPos;
    }
    result.nextX = nextX;
    result.nextPos = i;
    return result;
  }

  private Result layoutVariableWithScripts(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    MathElement base = new MathElement(absOffset + i, absOffset + i + 1, String.valueOf(src.charAt(i)), context);
    renderElement(base, context);
    base.x = x;
    base.y = y - base.baseline;
    result.elements.add(base);
    int nextX = x + base.width;
    int nextPos = skipSpaces(src, i + 1);
    if (nextPos < src.length() && (src.charAt(nextPos) == '_' || src.charAt(nextPos) == '^')) {
      Result sr = layoutScriptsCluster(src, nextPos, absOffset, nextX, y, base.baseline, base.height - base.baseline);
      result.elements.addAll(sr.elements);
      nextX = sr.nextX;
      nextPos = sr.nextPos;
    } else {
      nextPos = i + 1;
    }
    result.nextX = nextX + 2;
    result.nextPos = nextPos;
    return result;
  }

  private Result layoutNumber(String src, int i, int absOffset, int x, int y, String context) {
    Result result = new Result();
    int start = i;
    while (i < src.length() && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) i++;
    MathElement elem = new MathElement(absOffset + start, absOffset + i, src.substring(start, i), context);
    renderElement(elem, context);
    elem.x = x;
    elem.y = y - elem.baseline;
    result.elements.add(elem);
    result.nextX = x + elem.width + 2;
    result.nextPos = i;
    int look = skipSpaces(src, i);
    if (look < src.length() && (src.charAt(look) == '_' || src.charAt(look) == '^')) {
      Result sr = layoutScriptsCluster(src, look, absOffset, x + elem.width, y, elem.baseline,
                                       elem.height - elem.baseline);
      result.elements.addAll(sr.elements);
      result.nextX = sr.nextX + 2;
      result.nextPos = sr.nextPos;
    }
    return result;
  }

  private static final class Script {
    boolean sub;
    String content;
    int contentStartAbs;
    boolean braced;
  }

  private Result layoutScriptsCluster(String src, int i, int absOffset, int baseRightX, int baseY, int baseAscent,
                                      int baseDescent) {
    Result result = new Result();
    int pos = i;
    if (pos >= src.length() || (src.charAt(pos) != '_' && src.charAt(pos) != '^')) {
      result.nextPos = pos;
      result.nextX = baseRightX;
      return result;
    }
    List<Script> subs = new ArrayList<>(), sups = new ArrayList<>();
    while (pos < src.length()) {
      pos = skipSpaces(src, pos);
      if (pos >= src.length()) break;
      char t = src.charAt(pos);
      if (t != '_' && t != '^') break;
      boolean isSub = t == '_';
      pos++;
      pos = skipSpaces(src, pos);
      if (pos >= src.length()) break;
      Script tok = new Script();
      if (src.charAt(pos) == '{') {
        int cEnd = findMatchingBrace(src, pos);
        if (cEnd == -1) break;
        tok.content = src.substring(pos + 1, cEnd);
        tok.contentStartAbs = absOffset + pos + 1;
        tok.braced = true;
        pos = cEnd + 1;
      } else if (src.charAt(pos) == '\\' && pos + 1 < src.length() && Character.isLetter(src.charAt(pos + 1))) {
        int e = pos + 1;
        while (e < src.length() && Character.isLetter(src.charAt(e))) e++;
        tok.content = src.substring(pos, e);
        tok.contentStartAbs = absOffset + pos;
        pos = e;
      } else {
        tok.content = String.valueOf(src.charAt(pos));
        tok.contentStartAbs = absOffset + pos;
        pos++;
      }
      tok.sub = isSub;
      (isSub ? subs : sups).add(tok);
    }
    if (subs.size() > 2) subs = subs.subList(0, 2);
    if (sups.size() > 2) sups = sups.subList(0, 2);
    List<MathElement> sub1 = new ArrayList<>(), sub2 = new ArrayList<>(), sup1 = new ArrayList<>(),
        sup2 = new ArrayList<>();
    if (subs.size() >= 1) script(subs.get(0), "subscript", sub1);
    if (subs.size() >= 2) script(subs.get(1), "subscript2", sub2);
    if (sups.size() >= 1) script(sups.get(0), "superscript", sup1);
    if (sups.size() >= 2) script(sups.get(1), "superscript2", sup2);
    Bounds bSub1 = boundsOf(sub1), bSub2 = boundsOf(sub2), bSup1 = boundsOf(sup1), bSup2 = boundsOf(sup2);
    int hGap = 1, scriptGap = 2;
    int supRaise = Math.max(6, (int) (baseAscent * 0.6));
    int subLower = Math.max(4, (int) (baseDescent * 0.6));
    int maxRight = baseRightX;
    if (!bSup1.empty) {
      int top = baseY - supRaise - bSup1.height();
      int left = baseRightX + hGap;
      shift(sup1, left - bSup1.minX, top - bSup1.minY);
      result.elements.addAll(sup1);
      maxRight = Math.max(maxRight, left + bSup1.width());
      if (!bSup2.empty) {
        int top2 = top - scriptGap - bSup2.height();
        shift(sup2, left - bSup2.minX, top2 - bSup2.minY);
        result.elements.addAll(sup2);
        maxRight = Math.max(maxRight, left + bSup2.width());
      }
    }
    if (!bSub1.empty) {
      int top = baseY + subLower;
      int left = baseRightX + hGap;
      shift(sub1, left - bSub1.minX, top - bSub1.minY);
      result.elements.addAll(sub1);
      maxRight = Math.max(maxRight, left + bSub1.width());
      if (!bSub2.empty) {
        int top2 = top + bSub1.height() - (bSub1.height() / 6) + scriptGap;
        shift(sub2, left - bSub2.minX, top2 - bSub2.minY);
        result.elements.addAll(sub2);
        maxRight = Math.max(maxRight, left + bSub2.width());
      }
    }
    result.nextX = maxRight;
    result.nextPos = pos;
    int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
    for (MathElement e : result.elements) {
      minX = Math.min(minX, e.x);
      minY = Math.min(minY, e.y);
      maxX = Math.max(maxX, e.x + e.width);
      maxY = Math.max(maxY, e.y + e.height);
    }
    if (minX == Integer.MAX_VALUE) {
      minY = baseY - baseAscent;
      maxY = baseY + baseDescent;
    }
    MathElement cluster = new MathElement(absOffset + i, absOffset + pos, "<scripts>", MathElement.SCRIPTS_CLUSTER);
    cluster.x = baseRightX;
    cluster.y = Math.min(minY, baseY - baseAscent);
    cluster.width = Math.max(result.nextX - baseRightX, 1);
    cluster.height = Math.max(maxY - cluster.y, 1);
    result.elements.add(cluster);
    MathElement exit = new MathElement(absOffset + pos, absOffset + pos, "", MathElement.SCRIPT_EXIT);
    exit.x = maxRight;
    exit.y = baseY - baseAscent;
    exit.width = 1;
    exit.height = baseAscent + baseDescent;
    exit.baseline = baseAscent;
    result.elements.add(exit);
    return result;
  }

  private void script(Script s, String context, List<MathElement> out) {
    if (s.braced && s.content.isEmpty()) {
      out.add(makePlaceholder(s.contentStartAbs, 0, 0, context));
    } else {
      layoutHelper(s.content, s.contentStartAbs, 0, 0, context, out);
    }
  }

  private float sizeOf(String context) {
    if (context != null && (context.startsWith("superscript") || context.startsWith("subscript"))) {
      return context.endsWith("2") ? scriptScriptSize : scriptSize;
    }
    return normalSize;
  }

  private Color colorOf(MathElement e) {
    if (e.colorKey != null) return Theme.get(e.colorKey);
    Tok t = e.kind != null ? e.kind : kindAt(e.startPos);
    return Theme.tok(t, Theme.Key.VISUAL_FG);
  }

  private void renderElement(MathElement elem, String context) {
    float size = sizeOf(context);
    String drawn = elem.content;
    if (elem.content.startsWith("\\tiny{") && elem.content.endsWith("}")) {
      int s = elem.content.indexOf('{');
      drawn = elem.content.substring(s + 1, elem.content.length() - 1);
      size = 12f * k;
    }
    renderAs(elem, drawn, size);
  }

  private void renderAs(MathElement elem, String src, float size) {
    if (elem.kind == null) elem.kind = kindAt(elem.startPos);
    Color color = colorOf(elem);
    Tex.Piece p = Tex.piece(src, size, color);
    elem.icon = p.icon;
    elem.width = p.width;
    elem.height = p.height;
    elem.baseline = Math.max(0, p.height - p.depth);
  }

  private static int skipSpaces(String s, int i) {
    while (i < s.length() && s.charAt(i) == ' ') i++;
    return i;
  }

  private static boolean isEscaped(String s, int pos) {
    int backslashes = 0;
    for (int q = pos - 1; q >= 0 && s.charAt(q) == '\\'; q--) backslashes++;
    return (backslashes % 2) == 1;
  }

  static int findMatchingBrace(String s, int i) {
    if (i >= s.length() || s.charAt(i) != '{') return -1;
    int depth = 0;
    for (int q = i; q < s.length(); q++) {
      char c = s.charAt(q);
      if (c == '\\' && q + 1 < s.length()) {
        q++;
        continue;
      }
      if (c == '{') depth++;
      else if (c == '}') {
        depth--;
        if (depth == 0) return q;
      }
    }
    return -1;
  }
}
