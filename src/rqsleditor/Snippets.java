package rqsleditor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Snippets {
  private Snippets() {}

  static final class Expansion {
    final int from, to, cursor;
    final String text;

    Expansion(int from, int to, String text, int cursor) {
      this.from = from;
      this.to = to;
      this.text = text;
      this.cursor = cursor;
    }
  }

  private static boolean isMatrixEnv(String cmd) {
    return "pmatrix".equals(cmd) || "bmatrix".equals(cmd);
  }

  private static String matrixBody(int rows, int cols) {
    rows = Math.max(1, Math.min(rows, 30));
    cols = Math.max(1, Math.min(cols, 30));
    StringBuilder sb = new StringBuilder();
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        sb.append("{}");
        if (c < cols - 1) sb.append(" & ");
      }
      if (r < rows - 1) sb.append(" \\\\ ");
    }
    return sb.toString();
  }

  private static String casesBody(int rows) {
    rows = Math.max(1, Math.min(rows, 30));
    StringBuilder sb = new StringBuilder();
    for (int r = 0; r < rows; r++) {
      sb.append(r < rows - 1 ? "{} & \\operatorname{if} {}" : "{} & \\operatorname{otherwise}");
      if (r < rows - 1) sb.append(" \\\\ ");
    }
    return sb.toString();
  }

  static String tabular(int rows) {
    return "\\begin{tabular}{|l}" + matrixBody(rows, 1) + "\\end{tabular}";
  }

  private static final Pattern SIZE = Pattern.compile("^(\\d+)[xX](\\d+)$");

  // special command expansion
  static Expansion at(String src, int cursor) {
    int end = cursor;
    if (end <= 0 || end > src.length()) return null;
    int trailing = -1;
    char last = src.charAt(end - 1);
    if (last == ')' || last == ']' || last == '}') {
      trailing = end - 1;
      end = trailing;
    }
    int i = end - 1;
    while (i >= 0 && Character.isLetterOrDigit(src.charAt(i))) i--;
    if (i < 0 || src.charAt(i) != '\\') return null;
    String token = src.substring(i + 1, end);
    if (token.isEmpty()) return null;
    int j = 0;
    while (j < token.length() && Character.isLetter(token.charAt(j))) j++;
    if (j == 0) return null;
    String cmd = token.substring(0, j), suffix = token.substring(j);
    String snippet = null;
    if ("frac".equals(cmd) && suffix.isEmpty()) {
      snippet = "\\frac{}{}";
    } else if ("sqrt".equals(cmd) && suffix.isEmpty()) {
      snippet = "\\sqrt{}";
    } else if ("binom".equals(cmd) && suffix.isEmpty()) {
      snippet = "\\binom{}{}";
    } else if ("overparen".equals(cmd) && suffix.isEmpty()) {
      snippet = "\\overparen{{} \\colon {}}";
    } else if (isMatrixEnv(cmd)) {
      if (suffix.isEmpty()) {
        snippet = "\\begin{" + cmd + "}" + matrixBody(2, 2) + "\\end{" + cmd + "}";
      } else {
        Matcher m = SIZE.matcher(suffix);
        if (m.matches()) {
          int rows = Integer.parseInt(m.group(1));
          int cols = Integer.parseInt(m.group(2));
          snippet = "\\begin{" + cmd + "}" + matrixBody(rows, cols) + "\\end{" + cmd + "}";
        }
      }
    } else if ("tabular".equals(cmd) || "table".equals(cmd)) {
      int rows = 2;
      if (!suffix.isEmpty()) {
        if (!suffix.matches("\\d+")) return null;
        rows = Integer.parseInt(suffix);
      }
      snippet = tabular(rows);
    } else if ("cases".equals(cmd)) {
      if (suffix.isEmpty()) snippet = "\\begin{cases}" + casesBody(2) + "\\end{cases}";
      else if (suffix.matches("\\d+")) snippet = "\\begin{cases}" + casesBody(Integer.parseInt(suffix)) + "\\end{cases}";
    }
    if (snippet == null) return null;
    int to = trailing >= 0 ? trailing + 1 : end;
    int firstBox = snippet.indexOf("{}");
    return new Expansion(i, to, snippet, i + (firstBox >= 0 ? firstBox + 1 : snippet.length()));
  }
}
