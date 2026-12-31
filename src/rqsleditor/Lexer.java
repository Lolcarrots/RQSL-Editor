package rqsleditor;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class Lexer {
  private Lexer() {}

  static final Set<String> TEXT_CMDS = set("text", "textrm");
  static final Set<String> ROLE_CMDS = set("textsf");
  static final Set<String> MATH_NAME_CMDS = set("mathrm", "mathtt", "mathbf", "mathsf", "mathit", "mathcal", "mathscr", "mathfrak", "mathbb",
      "mathds");
  static final Set<String> GREEK = set("alpha", "beta", "gamma", "delta", "epsilon", "varepsilon", "zeta", "eta", "theta", "vartheta",
      "iota", "kappa", "lambda", "mu", "nu", "xi", "omicron", "pi", "varpi", "rho", "varrho", "sigma", "varsigma",
      "tau", "upsilon", "phi", "varphi", "chi", "psi", "omega", "Gamma", "Delta", "Theta", "Lambda",
      "Xi", "Pi", "Sigma", "Upsilon", "Phi", "Psi", "Omega", "Alpha", "Beta", "Epsilon", "Zeta", "Eta", "Iota",
      "Kappa", "Mu", "Nu", "Omicron", "Rho", "Tau", "Chi");
  static final Map<String, String> LATIN_CAPITALS = Map.ofEntries(Map.entry("Alpha", "A"), Map.entry("Beta", "B"),
      Map.entry("Epsilon", "E"), Map.entry("Zeta", "Z"), Map.entry("Eta", "H"), Map.entry("Iota", "I"),
      Map.entry("Kappa", "K"), Map.entry("Mu", "M"), Map.entry("Nu", "N"), Map.entry("Omicron", "O"),
      Map.entry("Rho", "P"), Map.entry("Tau", "T"), Map.entry("Chi", "X"));
  static boolean reservedName(CharSequence s, String cmd, int g, int ge) {
    if (cmd.equals("mathbb")) return true;
    if (ge < 0) return false;
    String arg = s.subSequence(g + 1, ge).toString().trim();
    return cmd.equals("mathsf") && arg.equals("T") || cmd.equals("mathrm") && arg.equals("d");
  }

  static final Set<String> NAME_CMDS = set("textit", "texttt");
  static final Set<String> PLACEHOLDER_CMDS = set("small", "underparen", "overparen", "underbrack", "overbrack", "underbrace", "boxed");
  static final Set<String> BUILTIN_CMDS = set("operatorname", "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan", "sinh",
      "cosh", "tanh", "log", "ln", "lg", "exp", "max", "min", "lim", "det", "dim", "ker", "Pr", "bmod");
  static final Set<String> STRUCTURE_CMDS = set("begin", "end", "hline", "left", "right");
  static final Set<String> OPERATOR_CMDS = set("in", "notin", "ni", "subset", "subseteq", "supset", "supseteq", "cup", "cap", "setminus", "land",
      "lor", "wedge", "vee", "lnot", "neg", "oplus", "otimes", "odot", "merge", "leq", "le", "geq", "ge", "neq", "ne",
      "lt", "gt", "sim", "to", "mapsto", "Mapsto", "rightarrow", "leftrightarrow", "cdot",
      "times", "div", "colonequals", "triangleright", "prec", "mid", "Rsh",
      "xrightarrow", "nabla", "forall", "sqcap", "uplus");

  private static Set<String> set(String... s) {
    return new HashSet<>(Arrays.asList(s));
  }

  static byte[] lex(CharSequence s, byte[] reuse) {
    int n = s.length();
    byte[] k = (reuse != null && reuse.length >= n) ? reuse : new byte[Math.max(16, n + n / 4)];
    Arrays.fill(k, 0, n, Tok.PLAIN.code());
    int i = 0;
    boolean lineStart = true;
    while (i < n) {
      char c = s.charAt(i);
      if (lineStart) {
        int j = i;
        while (j < n && (s.charAt(j) == ' ' || s.charAt(j) == '\t')) j++;
        int eol = j;
        while (eol < n && s.charAt(eol) != '\n') eol++;
        if (j < n && s.charAt(j) == '#') {
          fill(k, j, eol, Tok.COMMENT);
          i = eol;
          continue;
        }
        if (isHeader(s, j, eol)) {
          fill(k, j, eol, Tok.HEADER);
          i = eol;
          continue;
        }
        lineStart = false;
        continue;
      }
      if (c == '\n') {
        lineStart = true;
        i++;
        continue;
      }
      if (c == '\\' && i + 1 < n && s.charAt(i + 1) == '[') {
        fill(k, i, i + 2, Tok.MATH_DELIM);
        i = lexMath(s, i + 2, k);
        continue;
      }
      i = lexTextChar(s, i, k);
    }
    markTypedNames(s, k);
    return k;
  }

  static Tok typeOfHeader(String h) {
    switch (h) {
      case "int": case "integer": return Tok.NAME_INT;
      case "f64": case "float": case "flt": return Tok.NAME_FLOAT;
      case "list": return Tok.NAME_LIST;
      case "string": return Tok.NAME_STRING;
      case "bool": return Tok.NAME_BOOL;
      case "dist": case "distribution": return Tok.NAME_DIST;
      case "template": return Tok.NAME_OTHER;
      case "graph": return Tok.NAME_GRAPH;
      default:
        if (h.startsWith("function(")) return Tok.NAME_FUNCTION;
        return null;
    }
  }

  private static void markTypedNames(CharSequence s, byte[] k) {
    int n = s.length();
    java.util.Map<String, Tok> defs = new java.util.HashMap<>();
    Tok pending = null;
    boolean inSection = false;
    int i = 0;
    boolean lineStart = true;
    while (i < n) {
      if (lineStart) {
        int j = i;
        while (j < n && (s.charAt(j) == ' ' || s.charAt(j) == '\t')) j++;
        int eol = j;
        while (eol < n && s.charAt(eol) != '\n') eol++;
        if (j < eol && k[j] == Tok.HEADER.code()) {
          String h = s.subSequence(j, eol).toString().trim();
          h = h.substring(0, h.length() - 1).trim();
          Tok t = typeOfHeader(h);
          pending = t;
          inSection = t == null;
          i = eol;
          continue;
        }
        lineStart = false;
      }
      char c = s.charAt(i);
      if (c == '\n') {
        lineStart = true;
        i++;
        continue;
      }
      if (c == '\\' && i + 1 < n && s.charAt(i + 1) == '[' && k[i] == Tok.MATH_DELIM.code()) {
        int end = Spans.blockEnd(s, i + 2);
        int stop = end < 0 ? n : end;
        Tok t = pending != null ? pending : (inSection ? null : Tok.NAME_FLOAT);
        if (t != null) {
          String key = definedName(s, k, i + 2, stop);
          if (key != null) defs.putIfAbsent(key, t);
        }
        if (pending != null) {
          pending = null;
          inSection = false;
        }
        i = end < 0 ? n : end + 2;
        continue;
      }
      i++;
    }
    if (defs.isEmpty()) return;
    i = 0;
    while (i < n) {
      if (k[i] != Tok.VARIABLE.code()) {
        i++;
        continue;
      }
      int[] end = new int[1];
      String key = nameAt(s, i, n, end);
      if (key == null) {
        i++;
        continue;
      }
      Tok t = defs.get(key);
      if (t != null) fill(k, i, end[0], t);
      i = Math.max(end[0], i + 1);
    }
  }

  private static int indexOf(CharSequence s, String w, int from) {
    int n = s.length(), m = w.length();
    outer:
    for (int i = Math.max(0, from); i + m <= n; i++) {
      for (int j = 0; j < m; j++) if (s.charAt(i + j) != w.charAt(j)) continue outer;
      return i;
    }
    return -1;
  }

  private static String definedName(CharSequence s, byte[] k, int from, int to) {
    int i = from;
    while (i < to && Character.isWhitespace(s.charAt(i))) i++;
    if (i >= to || k[i] != Tok.VARIABLE.code()) return null;
    int[] end = new int[1];
    String key = nameAt(s, i, to, end);
    if (key == null) return null;
    int depth = 0;
    for (int j = end[0]; j < to; j++) {
      char c = s.charAt(j);
      if (c == '{') depth++;
      else if (c == '}') depth--;
      else if (c == '=' && depth == 0) return key;
      else if (c == '\\' && j + 1 < to && s.charAt(j + 1) == '\\') return null;
    }
    return null;
  }

  private static String nameAt(CharSequence s, int i, int limit, int[] end) {
    char c = s.charAt(i);
    if (Character.isLetter(c)) {
      end[0] = i + 1;
      return String.valueOf(c);
    }
    if (c != '\\' || i + 1 >= limit || !Character.isLetter(s.charAt(i + 1))) return null;
    int j = i + 1;
    while (j < limit && Character.isLetter(s.charAt(j))) j++;
    String cmd = s.subSequence(i + 1, j).toString();
    if (MATH_NAME_CMDS.contains(cmd)) {
      int g = skipSpaces(s, j);
      if (g >= limit || s.charAt(g) != '{') return null;
      int e = matchBrace(s, g);
      if (e < 0 || e >= limit) return null;
      end[0] = e + 1;
      StringBuilder b = new StringBuilder("\\").append(cmd).append('{');
      for (int q = g + 1; q < e; q++) if (!Character.isWhitespace(s.charAt(q))) b.append(s.charAt(q));
      return b.append('}').toString();
    }
    end[0] = j;
    return "\\" + cmd;
  }

  static boolean isHeader(CharSequence s, int from, int eol) {
    int end = eol;
    while (end > from && (s.charAt(end - 1) == ' ' || s.charAt(end - 1) == '\t' || s.charAt(end - 1) == '\r')) end--;
    if (end - from < 2 || s.charAt(end - 1) != ':') return false;
    if (!Character.isLetter(s.charAt(from))) return false;
    for (int i = from; i < end - 1; i++) {
      char c = s.charAt(i);
      if (!(Character.isLetterOrDigit(c) || c == '.' || c == '(' || c == ')' || c == ',' || c == ' ' || c == '_')) {
        return false;
      }
    }
    return true;
  }

  private static int lexTextChar(CharSequence s, int i, byte[] k) {
    int n = s.length();
    char c = s.charAt(i);
    if (c == '"') {
      int j = i + 1;
      while (j < n && s.charAt(j) != '"' && s.charAt(j) != '\n') j++;
      int end = (j < n && s.charAt(j) == '"') ? j + 1 : j;
      fill(k, i, end, Tok.STRING);
      return end;
    }
    if (c == '\\') return lexCommand(s, i, k, true);
    if (Character.isLetter(c)) {
      int j = i;
      while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.' || s.charAt(j) == '_')) j++;
      String w = s.subSequence(i, j).toString();
      if (w.startsWith("read.") || w.startsWith("write.")) fill(k, i, j, Tok.DATA);
      return j;
    }
    if (Character.isDigit(c)) {
      int j = i;
      while (j < n && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
      fill(k, i, j, Tok.NUMBER);
      return j;
    }
    if (c == '-' && i + 1 < n && s.charAt(i + 1) == '>') {
      fill(k, i, i + 2, Tok.OPERATOR);
      return i + 2;
    }
    if ("()[]{}".indexOf(c) >= 0) k[i] = Tok.BRACKET.code();
    return i + 1;
  }

  private static int lexMath(CharSequence s, int from, byte[] k) {
    int n = s.length();
    int i = from;
    while (i < n) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < n && s.charAt(i + 1) == ']') {
        fill(k, i, i + 2, Tok.MATH_DELIM);
        return i + 2;
      }
      i = lexMathChar(s, i, n, k, Tok.VARIABLE);
    }
    return i;
  }

  private static int lexMathChar(CharSequence s, int i, int limit, byte[] k, Tok letters) {
    char c = s.charAt(i);
    if (c == '\\') return lexCommand(s, i, k, false);
    if (Character.isLetter(c)) {
      k[i] = letters.code();
      return i + 1;
    }
    if (Character.isDigit(c)) {
      int j = i;
      while (j < limit && (Character.isDigit(s.charAt(j)) || (s.charAt(j) == '.' && j + 1 < limit
                                                                && Character.isDigit(s.charAt(j + 1))))) j++;
      fill(k, i, j, letters == Tok.VARIABLE ? Tok.NUMBER : letters);
      return j;
    }
    if ("(){}[]".indexOf(c) >= 0) {
      k[i] = Tok.BRACKET.code();
      return i + 1;
    }
    if (c == '&') {
      k[i] = Tok.STRUCTURE.code();
      return i + 1;
    }
    if ("+-*/=<>!|,:;.'^_".indexOf(c) >= 0) {
      k[i] = Tok.OPERATOR.code();
      return i + 1;
    }
    return i + 1;
  }

  private static int topLevelColon(CharSequence s, int from, int to) {
    int depth = 0;
    for (int m = from; m < to; m++) {
      char c = s.charAt(m);
      if (c == '\\' && m + 1 < to && (s.charAt(m + 1) == '{' || s.charAt(m + 1) == '}')) m++;
      else if (c == '{') depth++;
      else if (c == '}') depth--;
      else if (depth == 0 && c == ':') return m;
      else if (depth == 0 && c == '\\' && m + 6 <= to && "\\colon".contentEquals(s.subSequence(m, m + 6))
               && (m + 6 == to || !Character.isLetter(s.charAt(m + 6)))) return m;
    }
    return to;
  }

  private static int lexCommand(CharSequence s, int i, byte[] k, boolean textMode) {
    int n = s.length();
    if (i + 1 >= n) {
      k[i] = Tok.COMMAND.code();
      return i + 1;
    }
    char c1 = s.charAt(i + 1);
    if (!Character.isLetter(c1)) {
      Tok t;
      if (c1 == '\\') t = Tok.STRUCTURE;
      else if (c1 == ',' || c1 == ';' || c1 == ':' || c1 == '!' || c1 == ' ') t = Tok.PLAIN;
      else t = Tok.COMMAND;
      fill(k, i, i + 2, t);
      return i + 2;
    }
    int j = i + 1;
    while (j < n && Character.isLetter(s.charAt(j))) j++;
    String name = s.subSequence(i + 1, j).toString();
    int g = skipSpaces(s, j);
    boolean group = g < n && s.charAt(g) == '{';
    int ge = group ? (Spans.sealed(name) ? Spans.argEnd(s, name, g) : matchBrace(s, g)) : -1;
    if (!textMode && !LanguageCommands.has(name)) {
      fill(k, i, j, Tok.UNKNOWN);
      return j;
    }
    if (name.equals("textrm") && ge > 0) {
      fill(k, i, g + 1, Tok.STRING);
      k[ge] = Tok.STRING.code();
      lexTemplate(s, g + 1, ge, k);
      return ge + 1;
    }
    if (TEXT_CMDS.contains(name) || ROLE_CMDS.contains(name) || NAME_CMDS.contains(name)
        || MATH_NAME_CMDS.contains(name) || name.equals("operatorname")) {
      Tok t = TEXT_CMDS.contains(name) ? Tok.STRING : ROLE_CMDS.contains(name) ? Tok.ROLE
              : NAME_CMDS.contains(name) ? Tok.NAME
              : MATH_NAME_CMDS.contains(name) ? (textMode ? Tok.NAME
                                                 : reservedName(s, name, g, ge) ? Tok.BUILTIN : Tok.VARIABLE)
              : Tok.BUILTIN;
      if (ge > 0) {
        fill(k, i, ge + 1, t);
        return ge + 1;
      }
      fill(k, i, j, t);
      return j;
    }
    if (name.equals("overparen") && ge > 0) {
      fill(k, i, j, Tok.PLACEHOLDER);
      k[g] = Tok.PLACEHOLDER.code();
      k[ge] = Tok.PLACEHOLDER.code();
      int colon = topLevelColon(s, g + 1, ge);
      int m = g + 1;
      while (m < colon) m = lexMathChar(s, m, colon, k, Tok.VARIABLE);
      if (colon < ge) {
        m = s.charAt(colon) == ':' ? lexMathChar(s, colon, colon + 1, k, Tok.VARIABLE) : lexCommand(s, colon, k, false);
        while (m < ge) m = lexMathChar(s, m, ge, k, Tok.PLACEHOLDER);
      }
      return ge + 1;
    }
    if (PLACEHOLDER_CMDS.contains(name)) {
      fill(k, i, j, Tok.PLACEHOLDER);
      if (ge > 0) {
        k[g] = Tok.PLACEHOLDER.code();
        k[ge] = Tok.PLACEHOLDER.code();
        int m = g + 1;
        while (m < ge) m = lexMathChar(s, m, ge, k, Tok.PLACEHOLDER);
        return ge + 1;
      }
      return j;
    }
    if (name.equals("begin") || name.equals("end")) {
      if (ge > 0) {
        fill(k, i, ge + 1, Tok.STRUCTURE);
        return ge + 1;
      }
      fill(k, i, j, Tok.STRUCTURE);
      return j;
    }
    Tok t = BUILTIN_CMDS.contains(name) ? Tok.BUILTIN
            : STRUCTURE_CMDS.contains(name) ? Tok.STRUCTURE
            : OPERATOR_CMDS.contains(name) ? Tok.OPERATOR
            : (textMode ? Tok.NAME : GREEK.contains(name) ? Tok.VARIABLE : Tok.COMMAND);
    fill(k, i, j, t);
    return j;
  }

  private static void lexTemplate(CharSequence s, int from, int to, byte[] k) {
    int i = from;
    while (i < to) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < to) {
        fill(k, i, i + 2, Tok.STRING);
        i += 2;
        continue;
      }
      if (c == '$' && i + 1 < to && s.charAt(i + 1) == '$') {
        fill(k, i, i + 2, Tok.STRING);
        i += 2;
        continue;
      }
      if (c == '$') {
        int end = i + 1;
        while (end < to && !(s.charAt(end) == '$' && s.charAt(end - 1) != '\\')) end++;
        if (end < to) {
          k[i] = Tok.MATH_DELIM.code();
          int m = i + 1;
          while (m < end) m = Math.max(m + 1, lexMathChar(s, m, end, k, Tok.VARIABLE));
          k[end] = Tok.MATH_DELIM.code();
          i = Math.max(end + 1, Math.min(m, to));
          continue;
        }
      }
      k[i] = Tok.STRING.code();
      i++;
    }
  }

  static int skipSpaces(CharSequence s, int i) {
    while (i < s.length() && s.charAt(i) == ' ') i++;
    return i;
  }

  static int matchBrace(CharSequence s, int i) {
    int depth = 0;
    for (int j = i; j < s.length(); j++) {
      char c = s.charAt(j);
      if (c == '\\') {
        j++;
        continue;
      }
      if (c == '{') depth++;
      else if (c == '}') {
        depth--;
        if (depth == 0) return j;
      }
    }
    return -1;
  }

  private static void fill(byte[] k, int from, int to, Tok t) {
    byte b = t.code();
    for (int i = from; i < to; i++) k[i] = b;
  }
}
