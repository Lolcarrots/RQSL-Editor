package rqsleditor;

enum Tok {
  PLAIN,
  HEADER,
  COMMENT,
  DATA,
  STRING,
  ROLE,
  NAME,
  PLACEHOLDER,
  BUILTIN,
  COMMAND,
  OPERATOR,
  NUMBER,
  VARIABLE,
  BRACKET,
  STRUCTURE,
  MATH_DELIM,
  UNKNOWN,
  NAME_INT, NAME_FLOAT, NAME_LIST, NAME_STRING, NAME_BOOL, NAME_GRAPH, NAME_DIST, NAME_FUNCTION, NAME_OTHER;

  static final Tok[] ALL = values();

  static Tok of(byte b) {
    return (b >= 0 && b < ALL.length) ? ALL[b] : PLAIN;
  }

  byte code() {
    return (byte) ordinal();
  }

  Theme.Key colorKey() {
    switch (this) {
      case HEADER: return Theme.Key.TOK_HEADER;
      case COMMENT: return Theme.Key.TOK_COMMENT;
      case DATA: return Theme.Key.TOK_DATA;
      case STRING: return Theme.Key.TOK_STRING;
      case ROLE: return Theme.Key.TOK_ROLE;
      case NAME: return Theme.Key.TOK_NAME;
      case PLACEHOLDER: return Theme.Key.TOK_PLACEHOLDER;
      case BUILTIN: return Theme.Key.TOK_BUILTIN;
      case COMMAND: return Theme.Key.TOK_COMMAND;
      case OPERATOR: return Theme.Key.TOK_OPERATOR;
      case NUMBER: return Theme.Key.TOK_NUMBER;
      case VARIABLE: return Theme.Key.TOK_VARIABLE;
      case BRACKET: return Theme.Key.TOK_BRACKET;
      case STRUCTURE: return Theme.Key.TOK_STRUCTURE;
      case MATH_DELIM: return Theme.Key.TOK_MATH_DELIM;
      case UNKNOWN: return Theme.Key.TOK_UNKNOWN;
      case NAME_INT: return Theme.Key.TOK_T_INT;
      case NAME_FLOAT: return Theme.Key.TOK_T_FLOAT;
      case NAME_LIST: return Theme.Key.TOK_T_LIST;
      case NAME_STRING: return Theme.Key.TOK_T_STRING;
      case NAME_BOOL: return Theme.Key.TOK_T_BOOL;
      case NAME_GRAPH: return Theme.Key.TOK_T_GRAPH;
      case NAME_DIST: return Theme.Key.TOK_T_DIST;
      case NAME_FUNCTION: return Theme.Key.TOK_T_FUNCTION;
      case NAME_OTHER: return Theme.Key.TOK_T_OTHER;
      default: return null;
    }
  }
}
