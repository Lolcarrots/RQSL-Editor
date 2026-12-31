package rqsleditor;

import java.awt.Font;
import javax.swing.Icon;

final class MathElement {
  static final String TEXT = "text";
  static final String MATH_TEXT = "math_text";
  static final String NEWLINE = "newline";
  static final String LINE_START = "line_start";
  static final String MATH_DELIM_LEFT = "math_delim_left";
  static final String MATH_DELIM_RIGHT = "math_delim_right";
  static final String PLACEHOLDER = "placeholder";
  static final String MATH_PLACEHOLDER = "math_placeholder";
  static final String SCRIPT_EXIT = "script_exit";
  static final String MARK = "mark";
  static final String RULE = "rule";
  static final String SHAPE = "shape";
  static final String HLINE = "tabular_hline";
  static final String VLINE = "tabular_vline";
  static final String SCRIPTS_CLUSTER = "scripts_cluster";
  static final String FRAC_GROUP = "frac_group";
  static final String FRAC_ENVELOPE = "frac_envelope";
  static final String SQRT_GROUP = "sqrt_group";
  static final String ENV_GROUP = "env_group";
  static final String MATH_GROUP = "math_group";
  static final String LR_GROUP = "lr_group";
  static final String BINOM_GROUP = "binom_group";
  static final String OVERSET_GROUP = "overset_group";
  static final String OVERPAREN_GROUP = "overparen_group";

  int startPos;
  int endPos;
  String content;
  String context;

  int x, y, width, height, baseline;

  Icon icon;
  String displayText;
  Font font;
  Tok kind;
  Theme.Key colorKey;

  String shape;
  char delim;
  float stroke;
  int radicalWidth;
  boolean noStop;
  boolean outerOnly;

  MathElement(int startPos, int endPos, String content, String context) {
    this.startPos = startPos;
    this.endPos = endPos;
    this.content = content;
    this.context = context;
  }

  MathElement copyShifted(int dpos, int dx, int dy) {
    MathElement e = new MathElement(startPos + dpos, endPos + dpos, content, context);
    e.x = x + dx;
    e.y = y + dy;
    e.width = width;
    e.height = height;
    e.baseline = baseline;
    e.icon = icon;
    e.displayText = displayText;
    e.font = font;
    e.kind = kind;
    e.colorKey = colorKey;
    e.shape = shape;
    e.delim = delim;
    e.stroke = stroke;
    e.radicalWidth = radicalWidth;
    e.noStop = noStop;
    e.outerOnly = outerOnly;
    return e;
  }

  boolean isStructure() {
    switch (context) {
      case SCRIPTS_CLUSTER: case FRAC_GROUP: case SQRT_GROUP: case ENV_GROUP: case MATH_GROUP:
      case LR_GROUP: case BINOM_GROUP: case OVERSET_GROUP: case OVERPAREN_GROUP:
        return true;
      default:
        return false;
    }
  }

  boolean inScript() {
    return context.startsWith("superscript") || context.startsWith("subscript");
  }
}
