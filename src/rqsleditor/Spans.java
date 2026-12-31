package rqsleditor;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class Spans {
  private Spans() {}

  static final Set<String> WRAPPERS = new HashSet<>(Arrays.asList(
      "mathbf", "mathrm", "mathsf", "mathnormal", "mathtt", "mathcal", "mathbb", "mathfrak", "mathit",
      "mathscr", "mathds", "boldsymbol"));

  static int argEnd(CharSequence s, String cmd, int open) {
    int n = s.length();
    if (open >= n || s.charAt(open) != '{') return -1;
    switch (cmd) {
      case "text":
        for (int q = open + 1; q < n; q++) if (s.charAt(q) == '}') return q;
        return -1;
      case "textrm": {
        boolean math = false;
        int depth = 0;
        for (int q = open + 1; q < n; q++) {
          char c = s.charAt(q);
          if (!math) {
            if (c == '}') return q;
            if (c == '$') math = true;
          } else if (c == '\\' && q + 1 < n && s.charAt(q + 1) == '$') {
            q++;
          } else if (c == '{') {
            depth++;
          } else if (c == '}') {
            if (depth > 0) depth--;
          } else if (c == '$' && depth == 0) {
            math = false;
          }
        }
        return -1;
      }
      case "textit": case "texttt": case "textsf": {
        int depth = 0;
        for (int q = open; q < n; q++) {
          char c = s.charAt(q);
          if (c == '{') depth++;
          else if (c == '}' && --depth == 0) return q;
        }
        return -1;
      }
      default: {
        int depth = 0;
        for (int q = open; q < n; q++) {
          char c = s.charAt(q);
          if (c == '\\') {
            q++;
            continue;
          }
          if (c == '{') depth++;
          else if (c == '}' && --depth == 0) return q;
        }
        return -1;
      }
    }
  }

  static boolean sealed(String cmd) {
    return cmd.equals("text") || cmd.equals("textrm") || cmd.equals("textit") || cmd.equals("texttt")
           || cmd.equals("textsf") || WRAPPERS.contains(cmd);
  }

  static int blockEnd(CharSequence s, int from) {
    int n = s.length();
    int i = from;
    while (i < n) {
      char c = s.charAt(i);
      if (c != '\\' || i + 1 >= n) {
        i++;
        continue;
      }
      char c1 = s.charAt(i + 1);
      if (c1 == ']') return i;
      if (!Character.isLetter(c1)) {
        i += 2;
        continue;
      }
      int j = i + 1;
      while (j < n && Character.isLetter(s.charAt(j))) j++;
      String name = s.subSequence(i + 1, j).toString();
      if (j < n && s.charAt(j) == '{' && sealed(name)) {
        int e = argEnd(s, name, j);
        if (e < 0) return -1;
        i = e + 1;
        continue;
      }
      i = j;
    }
    return -1;
  }

  static int[] blockAt(CharSequence s, int pos) {
    int n = s.length();
    int i = 0;
    while (i < n) {
      int open = indexOf(s, "\\[", i);
      if (open < 0 || open + 2 > pos) return null;
      int close = blockEnd(s, open + 2);
      int end = close < 0 ? n : close;
      if (pos <= end) return new int[] {open, end};
      i = end + 2;
    }
    return null;
  }

  static int indexOf(CharSequence s, String what, int from) {
    int n = s.length(), m = what.length();
    outer:
    for (int i = Math.max(0, from); i + m <= n; i++) {
      for (int k = 0; k < m; k++) if (s.charAt(i + k) != what.charAt(k)) continue outer;
      return i;
    }
    return -1;
  }
}
