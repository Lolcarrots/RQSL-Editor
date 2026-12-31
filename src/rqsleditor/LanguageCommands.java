package rqsleditor;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class LanguageCommands {
  private LanguageCommands() {}

  static final Set<String> LANGUAGE = new HashSet<>(Arrays.asList(
      "Alpha", "Beta", "Chi", "Delta", "Epsilon", "Eta", "Finv", "Gamma", "Iota", "Kappa", "Lambda",
      "Mapsto", "Mu", "Nu", "Omega", "Omicron", "Phi", "Pi", "Pr", "Psi", "Rho", "Rsh", "Sigma", "Tau",
      "Theta", "Upsilon", "Xi", "Zeta", "alpha", "arccos", "arcsin", "arctan", "backslash",
      "begin", "beta", "bigcap", "bigcup", "bigodot", "bigoplus", "bigotimes", "bigsqcap", "biguplus",
      "bigvee", "bigwedge", "binom", "blacktriangleleft", "bmod", "bold", "bot", "boxdot", "boxed", "bullet",
      "cap", "cdot", "chi", "circ", "colon", "colonequals", "cos", "cosh", "cot", "csc", "cup", "delta",
      "det", "dim", "div", "emptyset", "end", "epsilon", "eta", "exp", "forall", "frac", "gamma", "ge",
      "geq", "gt", "hline", "iiint", "iint", "in", "infty", "int", "iota", "kappa", "ker", "l", "lVert",
      "lambda", "land", "langle", "lbrace", "lceil", "le", "leadsto", "left", "leftharpoonup",
      "leftrightarrow", "leq", "lfloor", "lg", "lim", "llbracket", "llparenthesis", "ln", "lnot", "log",
      "looparrowleft", "lor", "lt", "mapsto", "mathbb", "mathbf", "mathcal", "mathds", "mathfrak", "mathit",
      "mathnormal", "mathrm", "mathscr", "mathsf", "mathtt", "max", "merge", "mid", "min", "mu", "nabla",
      "ne", "neg", "neq", "ni", "notin", "nrightarrow", "nu", "odot", "oint", "omega", "omicron",
      "operatorname", "oplus", "otimes", "overbrack", "overparen", "overset", "phi", "pi", "prec", "prime",
      "prod", "psi", "qquad", "quad", "rVert", "rangle", "rbrace", "rceil", "rfloor", "rho", "right",
      "rightarrow", "rightarrowtriangle", "rrbracket", "rrparenthesis", "sec", "setminus", "sigma", "sim",
      "sin", "sinh", "small", "sqcap", "sqrt", "subset", "subseteq", "sum", "supset", "supseteq", "tan",
      "tanh", "tau", "text", "textcircled", "textit", "textrm", "textsf", "texttt", "theta", "times", "to",
      "top", "triangleright", "underbrace", "underbrack", "underparen", "uplus", "upsilon", "varepsilon",
      "varnothing", "varphi", "varpi", "varrho", "varsigma", "vartheta", "vee", "wedge", "xi", "xrightarrow",
      "zeta"));

  static boolean has(String name) {
    return LANGUAGE.contains(name);
  }

}
