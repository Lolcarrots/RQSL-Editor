package rqsleditor;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

final class Theme {

  enum Group { WINDOW, SOURCE, VISUAL, OUTPUT, SEARCH, SYNTAX }

  enum Key {
    PANEL_BG(Group.WINDOW, "Panels and dialogs", 0xEEEEEE, 0x2B2D30),
    PANEL_FG(Group.WINDOW, "Panel text", 0x1E1E1E, 0xDFE1E5),
    CONTROL_BG(Group.WINDOW, "Buttons, fields and menus", 0xFAFAFA, 0x3C3F41),
    CONTROL_FG(Group.WINDOW, "Button and field text", 0x1E1E1E, 0xDFE1E5),
    ACCENT(Group.WINDOW, "Accent (selected items, focus)", 0x3D7BD9, 0x4A88E5),
    STATUS_FG(Group.WINDOW, "Status bar text", 0x555555, 0x9DA0A8),
    SOURCE_BG(Group.SOURCE, "Background", 0xFFFFFF, 0x1E1F22),
    SOURCE_FG(Group.SOURCE, "Plain text", 0x1E1E1E, 0xBCBEC4),
    SOURCE_CURRENT_LINE(Group.SOURCE, "Current line", 0xF3F6FB, 0x26282E),
    SOURCE_SELECTION(Group.SOURCE, "Selection", 0xB5D2FF, 0x214283),
    SOURCE_CARET(Group.SOURCE, "Caret", 0x000000, 0xCED0D6),
    LINE_NUMBER_BG(Group.SOURCE, "Line number gutter", 0xF5F5F5, 0x1E1F22),
    LINE_NUMBER_FG(Group.SOURCE, "Line numbers", 0x9A9A9A, 0x4B5059),
    BRACKET_MATCH(Group.SOURCE, "Matching bracket", 0xC9E7C9, 0x3B514D),
    VISUAL_ANCHOR(Group.SOURCE, "Where the visual cursor is", 0xFFE3BF, 0x52442C),
    SOURCE_ZERO_WIDTH(Group.SOURCE, "Characters that show nothing (U+200B and the like)", 0xE53935, 0xFF6B68),
    VISUAL_BG(Group.VISUAL, "Background", 0xFFFFFF, 0x1E1F22),
    VISUAL_FG(Group.VISUAL, "Plain math", 0x111111, 0xD5D7DC),
    VISUAL_CARET(Group.VISUAL, "Cursor", 0xFF0000, 0xFF6B6B),
    VISUAL_NAV(Group.VISUAL, "Where the arrow keys go", 0x5B7DB8, 0x8FB0E8),
    VISUAL_PLACEHOLDER(Group.VISUAL, "Empty spots ({})", 0x78A0FF, 0x6C8EEF),
    VISUAL_MATH_BRACKET(Group.VISUAL, "Math block brackets", 0x3C78DC, 0x5C8FE6),
    VISUAL_RULE(Group.VISUAL, "Fraction bars, root bars and table lines", 0x000000, 0xA9ABB2),
    OUTPUT_BG(Group.OUTPUT, "Background", 0xF7F7F7, 0x191A1C),
    OUTPUT_FG(Group.OUTPUT, "Program output", 0x1E1E1E, 0xBCBEC4),
    OUTPUT_ERROR(Group.OUTPUT, "Errors", 0xC62828, 0xFF6B68),
    OUTPUT_INFO(Group.OUTPUT, "Editor messages", 0x2E6FBF, 0x6FA8FF),
    SEARCH_MATCH(Group.SEARCH, "Matches", 0xFFF2A8, 0x5C4B1E),
    SEARCH_CURRENT(Group.SEARCH, "Current match", 0xFFB74D, 0x8A5A12),
    TOK_HEADER(Group.SYNTAX, "Section headers (int:, list:, output:)", 0x0B57D0, 0x6AA6FF),
    TOK_COMMENT(Group.SYNTAX, "Comments (# ...)", 0x8A8A8A, 0x7A7E85),
    TOK_DATA(Group.SYNTAX, "File reads and writes (read.csv, write.json)", 0x8E24AA, 0xC77DFF),
    TOK_STRING(Group.SYNTAX, "Texts (\\text{hello}, \"xy.csv\")", 0x2E7D32, 0x6AAB73),
    TOK_ROLE(Group.SYNTAX, "Roles (\\textsf{Int})", 0x00838F, 0x2AACB8),
    TOK_NAME(Group.SYNTAX, "Words in a text style (\\textit{xy.csv})", 0x1F3A93, 0x8CB4FF),
    TOK_PLACEHOLDER(Group.SYNTAX, "Placeholders (\\small{idx})", 0xD84315, 0xFF9E64),
    TOK_BUILTIN(Group.SYNTAX, "Built-ins and reserved names (\\operatorname{scan}, \\sin, \\mathbb{N}, \\mathrm{d})", 0x6A1B9A, 0xB388FF),
    TOK_COMMAND(Group.SYNTAX, "Commands (\\frac, \\sum, \\sqrt)", 0x8A2BE2, 0xCF8EF4),
    TOK_OPERATOR(Group.SYNTAX, "Operators and relations (=, \\in, \\land)", 0xFF4500, 0xFF7AB2),
    TOK_NUMBER(Group.SYNTAX, "Numbers", 0x008080, 0x2AACB8),
    TOK_VARIABLE(Group.SYNTAX, "Names of no known type (a function's parameter, a sum's i, \\alpha)", 0x006400, 0xA5D6A7),
    TOK_BRACKET(Group.SYNTAX, "Brackets", 0x808080, 0x9DA0A8),
    TOK_STRUCTURE(Group.SYNTAX, "Structure (\\begin, &, \\\\, \\left)", 0x5D4037, 0xD7A86E),
    TOK_MATH_DELIM(Group.SYNTAX, "Math delimiters (\\[ \\], and a template's $)", 0x1565C0, 0x5C8FE6),
    TOK_UNKNOWN(Group.SYNTAX, "Commands that are not part of the language (\\implies, \\lvert), drawn as written", 0xC62828, 0xFF6B68),
    TOK_T_INT(Group.SYNTAX, "Names defined as int", 0x1565C0, 0x7AB0FF),
    TOK_T_FLOAT(Group.SYNTAX, "Names defined as f64 (float, or no type header)", 0x558B2F, 0xC5E1A5),
    TOK_T_LIST(Group.SYNTAX, "Names defined as list", 0xAD1457, 0xF48FB1),
    TOK_T_STRING(Group.SYNTAX, "Names defined as string", 0x795548, 0xD7B899),
    TOK_T_BOOL(Group.SYNTAX, "Names defined as bool", 0x8D6E00, 0xE6C35C),
    TOK_T_GRAPH(Group.SYNTAX, "Names defined as graph", 0x4527A0, 0xB39DDB),
    TOK_T_DIST(Group.SYNTAX, "Names defined as dist", 0x00695C, 0x80CBC4),
    TOK_T_FUNCTION(Group.SYNTAX, "Names defined as function", 0x37474F, 0xB0BEC5),
    TOK_T_OTHER(Group.SYNTAX, "Names defined as template", 0x5D4037, 0xBCAAA4);

    final Group group;
    final String label;
    final Color light;
    final Color dark;

    Key(Group group, String label, int light, int dark) {
      this.group = group;
      this.label = label;
      this.light = new Color(light);
      this.dark = new Color(dark);
    }
  }

  enum Preset {
    LIGHT("light", "Light", false),
    DARK("dark", "Dark", true),
    LIGHT_2("paper", "Light 2", false),
    GRAYSCALE("paper-gray", "Grayscale", false),
    DARK_2("vivid", "Dark 2", true);

    final String id;
    final String label;
    final boolean isDark;

    Preset(String id, String label, boolean isDark) {
      this.id = id;
      this.label = label;
      this.isDark = isDark;
    }

    static Preset of(String id) {
      for (Preset p : values()) if (p.id.equals(id)) return p;
      return LIGHT;
    }

    Color color(Key k) {
      switch (this) {
        case DARK: return k.dark;
        case LIGHT_2: return light2(k, false);
        case GRAYSCALE: return light2(k, true);
        case DARK_2: return dark2(k);
        default: return k.light;
      }
    }
  }

  private static final int OI_BLUE = 0x0072B2, OI_VERMILLION = 0xC84E00, OI_GREEN = 0x00805C,
      OI_PURPLE = 0x9E4A8A, OI_ORANGE = 0xA86800;
  private static final int G0 = 0x000000, G1 = 0x505050, G2 = 0x6E6E6E, G3 = 0x8C8C8C;

  private static Color light2(Key k, boolean gray) {
    int c;
    switch (k) {
      case SOURCE_BG: case VISUAL_BG: case LINE_NUMBER_BG: case SOURCE_CURRENT_LINE: case OUTPUT_BG:
        c = 0xFFFFFF; break;
      case SOURCE_FG: case VISUAL_FG: case SOURCE_CARET: case OUTPUT_FG: case VISUAL_RULE:
        c = 0x000000; break;
      case LINE_NUMBER_FG: c = 0xA0A0A0; break;
      case SOURCE_SELECTION: c = 0xD6D6D6; break;
      case BRACKET_MATCH: case VISUAL_ANCHOR: c = 0xEDEDED; break;
      case VISUAL_PLACEHOLDER: c = 0xB0B0B0; break;
      case VISUAL_MATH_BRACKET: c = gray ? G2 : OI_BLUE; break;
      case TOK_HEADER: case TOK_ROLE: case TOK_T_INT: case TOK_T_FLOAT:
        c = gray ? G0 : OI_BLUE; break;
      case TOK_OPERATOR: case TOK_UNKNOWN:
        c = gray ? G1 : OI_VERMILLION; break;
      case TOK_STRING: case TOK_NAME: case TOK_T_STRING:
        c = gray ? G2 : OI_GREEN; break;
      case TOK_BUILTIN: case TOK_DATA: case TOK_T_FUNCTION:
        c = gray ? G1 : OI_PURPLE; break;
      case TOK_PLACEHOLDER:
        c = gray ? G2 : OI_ORANGE; break;
      case TOK_COMMENT: c = gray ? G3 : 0x767676; break;
      case TOK_BRACKET: case TOK_STRUCTURE: case TOK_MATH_DELIM:
        c = gray ? G3 : 0x5A5A5A; break;
      case TOK_COMMAND: case TOK_NUMBER: case TOK_VARIABLE:
      case TOK_T_LIST: case TOK_T_GRAPH: case TOK_T_DIST: case TOK_T_BOOL: case TOK_T_OTHER:
        c = 0x000000; break;
      default:
        return k.light;
    }
    return new Color(c);
  }

  private static final int V_BG = 0x2B2D35, V_FG = 0xC9D1F2, V_CYAN = 0x99DDFF, V_MINT = 0x66DDBB,
      V_YELLOW = 0xEEDD88, V_PINK = 0xFFB3C4, V_ORANGE = 0xFFB061, V_PEAR = 0xC8D84A, V_RED = 0xFF6B6B,
      V_GRAY = 0xB4BCD6, V_DIM = 0xA6AFC2;

  private static Color dark2(Key k) {
    int c;
    switch (k) {
      case PANEL_BG: c = 0x232429; break;
      case PANEL_FG: case CONTROL_FG: c = 0xDBDEE8; break;
      case CONTROL_BG: c = 0x383A43; break;
      case ACCENT: c = V_CYAN; break;
      case STATUS_FG: c = V_DIM; break;
      case SOURCE_BG: case VISUAL_BG: case LINE_NUMBER_BG: c = V_BG; break;
      case SOURCE_FG: case VISUAL_FG: c = V_FG; break;
      case SOURCE_CURRENT_LINE: c = 0x31333C; break;
      case SOURCE_SELECTION: c = 0x3E4A6B; break;
      case SOURCE_CARET: case VISUAL_CARET: c = V_CYAN; break;
      case LINE_NUMBER_FG: c = 0x7A8091; break;
      case BRACKET_MATCH: c = 0x35574E; break;
      case VISUAL_ANCHOR: c = 0x5A5030; break;
      case VISUAL_NAV: c = V_CYAN; break;
      case VISUAL_PLACEHOLDER: c = V_DIM; break;
      case VISUAL_MATH_BRACKET: c = V_CYAN; break;
      case VISUAL_RULE: c = V_GRAY; break;
      case OUTPUT_BG: c = 0x26282F; break;
      case OUTPUT_FG: c = 0xD5D9E3; break;
      case OUTPUT_ERROR: c = V_RED; break;
      case OUTPUT_INFO: c = V_CYAN; break;
      case SEARCH_MATCH: c = 0x5E5326; break;
      case SEARCH_CURRENT: c = 0x8A6A10; break;
      case TOK_HEADER: case TOK_ROLE: case TOK_T_INT: case TOK_T_FLOAT: case TOK_MATH_DELIM:
        c = V_CYAN; break;
      case TOK_OPERATOR: c = V_YELLOW; break;
      case TOK_STRING: case TOK_NAME: case TOK_T_STRING: case TOK_NUMBER: c = V_MINT; break;
      case TOK_BUILTIN: case TOK_DATA: case TOK_T_FUNCTION: case TOK_COMMAND: c = V_PINK; break;
      case TOK_PLACEHOLDER: c = V_ORANGE; break;
      case TOK_UNKNOWN: c = V_RED; break;
      case TOK_COMMENT: c = V_DIM; break;
      case TOK_BRACKET: case TOK_STRUCTURE: c = V_GRAY; break;
      case TOK_T_LIST: case TOK_T_GRAPH: case TOK_T_DIST: case TOK_T_BOOL: case TOK_T_OTHER: c = V_PEAR; break;
      case TOK_VARIABLE: c = V_FG; break;
      default:
        return k.dark;
    }
    return new Color(c);
  }

  private static final Map<Key, Color> colors = new EnumMap<>(Key.class);
  private static final List<Runnable> listeners = new ArrayList<>();
  private static Preset base = Preset.LIGHT;

  static {
    preset(Preset.LIGHT);
  }

  private Theme() {}

  static Color get(Key k) {
    Color c = colors.get(k);
    return c != null ? c : k.light;
  }

  static Color tok(Tok t, Key plain) {
    Key k = t.colorKey();
    return get(k != null ? k : plain);
  }

  static Color withAlpha(Color c, int alpha) {
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
  }

  static void set(Key k, Color c) {
    colors.put(k, c);
  }

  static boolean isDark() {
    return base.isDark;
  }

  static Preset base() {
    return base;
  }

  static void preset(Preset p) {
    base = p;
    for (Key k : Key.values()) colors.put(k, p.color(k));
  }

  static void preset(boolean darkPreset) {
    preset(darkPreset ? Preset.DARK : Preset.LIGHT);
  }

  static Map<Key, Color> snapshot() {
    Map<Key, Color> m = new EnumMap<>(Key.class);
    m.putAll(colors);
    return m;
  }

  static void restore(Map<Key, Color> m, Preset b) {
    colors.clear();
    colors.putAll(m);
    base = b;
  }

  static void addListener(Runnable r) {
    listeners.add(r);
  }

  static void changed() {
    applyToControls();
    for (Runnable r : new ArrayList<>(listeners)) r.run();
  }

  static void load(Properties p) {
    preset(Preset.of(p.getProperty("theme.base", "light")));
    if (!"2".equals(p.getProperty("theme.version"))) return;
    for (Key k : Key.values()) {
      String v = p.getProperty("color." + k.name());
      if (v == null) continue;
      try {
        colors.put(k, new Color(Integer.parseInt(v.replace("#", ""), 16)));
      } catch (NumberFormatException ignored) {
      }
    }
  }

  static void save(Properties p) {
    p.setProperty("theme.base", base.id);
    p.setProperty("theme.version", "2");
    for (Key k : Key.values()) {
      Color c = get(k);
      Color preset = base.color(k);
      if (c.equals(preset)) p.remove("color." + k.name());
      else p.setProperty("color." + k.name(), String.format("#%06X", c.getRGB() & 0xFFFFFF));
    }
  }

  private static final class Metal extends javax.swing.plaf.metal.DefaultMetalTheme {
    private static ColorUIResource r(Color c) {
      return new ColorUIResource(c);
    }

    private static Color pbg() {
      return get(Key.PANEL_BG);
    }

    private static Color pfg() {
      return get(Key.PANEL_FG);
    }

    @Override
    public String getName() {
      return "RQSL Editor";
    }

    @Override
    protected ColorUIResource getPrimary1() {
      return r(mix(get(Key.ACCENT), pfg(), 0.3));
    }

    @Override
    protected ColorUIResource getPrimary2() {
      return r(get(Key.ACCENT));
    }

    @Override
    protected ColorUIResource getPrimary3() {
      return r(mix(get(Key.ACCENT), pbg(), 0.55));
    }

    @Override
    protected ColorUIResource getSecondary1() {
      return r(mix(pbg(), pfg(), 0.35));
    }

    @Override
    protected ColorUIResource getSecondary2() {
      return r(mix(pbg(), pfg(), 0.18));
    }

    @Override
    protected ColorUIResource getSecondary3() {
      return r(pbg());
    }

    @Override
    protected ColorUIResource getWhite() {
      return r(isDark() ? mix(pbg(), pfg(), 0.08) : mix(pbg(), Color.WHITE, 0.6));
    }

    @Override
    protected ColorUIResource getBlack() {
      return r(pfg());
    }

    @Override
    public ColorUIResource getWindowBackground() {
      return r(get(Key.CONTROL_BG));
    }

    @Override
    public ColorUIResource getControlTextColor() {
      return r(pfg());
    }

    @Override
    public ColorUIResource getSystemTextColor() {
      return r(pfg());
    }

    @Override
    public ColorUIResource getUserTextColor() {
      return r(get(Key.CONTROL_FG));
    }

    @Override
    public ColorUIResource getMenuBackground() {
      return r(get(Key.CONTROL_BG));
    }

    @Override
    public ColorUIResource getMenuForeground() {
      return r(get(Key.CONTROL_FG));
    }

    @Override
    public ColorUIResource getMenuSelectedBackground() {
      return r(get(Key.ACCENT));
    }

    @Override
    public ColorUIResource getMenuSelectedForeground() {
      return r(luminance(get(Key.ACCENT)) > 0.55 ? Color.BLACK : Color.WHITE);
    }

    @Override
    public ColorUIResource getInactiveControlTextColor() {
      return r(mix(pfg(), pbg(), 0.5));
    }

    @Override
    public ColorUIResource getInactiveSystemTextColor() {
      return r(mix(pfg(), pbg(), 0.5));
    }
  }

  static void applyToControls() {
    try {
      javax.swing.plaf.metal.MetalLookAndFeel.setCurrentTheme(new Metal());
      UIManager.setLookAndFeel(new javax.swing.plaf.metal.MetalLookAndFeel());
    } catch (Exception ignored) {
    }
    for (String k : new String[]{"TextArea", "TextField", "FormattedTextField", "TextPane", "EditorPane"}) {
      ((javax.swing.InputMap) UIManager.get(k + ".focusInputMap")).remove(javax.swing.KeyStroke.getKeyStroke("ctrl H"));
    }
    Color pbg = get(Key.PANEL_BG), pfg = get(Key.PANEL_FG);
    Color cbg = get(Key.CONTROL_BG), cfg = get(Key.CONTROL_FG);
    Color acc = get(Key.ACCENT);
    Color accFg = luminance(acc) > 0.55 ? Color.BLACK : Color.WHITE;
    Color edge = mix(pbg, pfg, isDark() ? 0.22 : 0.25);
    javax.swing.border.Border line = new javax.swing.plaf.BorderUIResource.LineBorderUIResource(edge);
    javax.swing.border.Border none = new javax.swing.plaf.BorderUIResource.EmptyBorderUIResource(0, 0, 0, 0);
    UIManager.put("Button.border", new javax.swing.plaf.BorderUIResource.CompoundBorderUIResource(
        javax.swing.BorderFactory.createLineBorder(edge), javax.swing.BorderFactory.createEmptyBorder(3, 9, 3, 9)));
    UIManager.put("ToggleButton.border", UIManager.get("Button.border"));
    for (String k : new String[]{"TextField.border", "FormattedTextField.border", "PasswordField.border",
                                 "Spinner.border", "ComboBox.border", "PopupMenu.border", "ToolTip.border",
                                 "TitledBorder.border", "Table.scrollPaneBorder"}) {
      UIManager.put(k, line);
    }
    for (String k : new String[]{"ScrollPane.border", "ToolBar.border", "SplitPane.border", "SplitPaneDivider.border",
                                 "Menu.border", "MenuItem.border", "CheckBoxMenuItem.border",
                                 "RadioButtonMenuItem.border", "Spinner.arrowButtonBorder", "TextArea.border",
                                 "TextPane.border", "EditorPane.border"}) {
      UIManager.put(k, none);
    }
    UIManager.put("MenuBar.border", new javax.swing.plaf.BorderUIResource(
        javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, edge)));
    UIManager.put("Separator.foreground", new ColorUIResource(edge));
    UIManager.put("Separator.highlight", new ColorUIResource(pbg));
    UIManager.put("Separator.shadow", new ColorUIResource(edge));
    UIManager.put("ToolBar.separatorColor", new ColorUIResource(edge));
    UIManager.put("SplitPane.dividerSize", 6);
    UIManager.put("SplitPane.shadow", new ColorUIResource(pbg));
    UIManager.put("SplitPane.highlight", new ColorUIResource(pbg));
    UIManager.put("SplitPane.darkShadow", new ColorUIResource(pbg));
    UIManager.put("Button.gradient", null);
    UIManager.put("ToggleButton.gradient", null);
    UIManager.put("CheckBox.gradient", null);
    UIManager.put("RadioButton.gradient", null);
    UIManager.put("ScrollBar.gradient", null);
    UIManager.put("Slider.gradient", null);
    UIManager.put("MenuBarUI", "javax.swing.plaf.basic.BasicMenuBarUI");
    UIManager.put("MenuBar.background", new ColorUIResource(cbg));
    UIManager.put("Button.darkShadow", new ColorUIResource(edge));
    UIManager.put("Button.shadow", new ColorUIResource(edge));
    UIManager.put("Button.highlight", new ColorUIResource(cbg));
    UIManager.put("Button.light", new ColorUIResource(cbg));
    UIManager.put("ScrollBar.width", 12);
    UIManager.put("ScrollBar.highlight", new ColorUIResource(pbg));
    UIManager.put("ScrollBar.shadow", new ColorUIResource(pbg));
    UIManager.put("ScrollBar.darkShadow", new ColorUIResource(pbg));
    String[] panels = {"Panel", "OptionPane", "ScrollPane", "Viewport", "SplitPane", "ToolBar",
                       "TabbedPane", "Label", "CheckBox", "RadioButton", "ColorChooser", "Separator",
                       "ToolTip", "TitledBorder", "Slider"};
    for (String s : panels) {
      UIManager.put(s + ".background", new ColorUIResource(pbg));
      UIManager.put(s + ".foreground", new ColorUIResource(pfg));
    }
    UIManager.put("TitledBorder.titleColor", new ColorUIResource(pfg));
    UIManager.put("OptionPane.messageForeground", new ColorUIResource(pfg));
    String[] controls = {"Button", "ToggleButton", "TextField", "FormattedTextField", "PasswordField",
                         "TextArea", "TextPane", "EditorPane", "Spinner", "ComboBox", "List", "Table",
                         "TableHeader", "MenuBar", "Menu", "MenuItem", "CheckBoxMenuItem",
                         "RadioButtonMenuItem", "PopupMenu", "Tree"};
    for (String s : controls) {
      UIManager.put(s + ".background", new ColorUIResource(cbg));
      UIManager.put(s + ".foreground", new ColorUIResource(cfg));
      UIManager.put(s + ".selectionBackground", new ColorUIResource(acc));
      UIManager.put(s + ".selectionForeground", new ColorUIResource(accFg));
      UIManager.put(s + ".caretForeground", new ColorUIResource(cfg));
      UIManager.put(s + ".inactiveForeground", new ColorUIResource(mix(cfg, cbg, 0.5)));
    }
    UIManager.put("MenuItem.acceleratorForeground", new ColorUIResource(mix(cfg, cbg, 0.35)));
    UIManager.put("Menu.acceleratorForeground", new ColorUIResource(mix(cfg, cbg, 0.35)));
    UIManager.put("Table.gridColor", new ColorUIResource(mix(cfg, cbg, 0.75)));
    UIManager.put("control", new ColorUIResource(pbg));
    UIManager.put("controlText", new ColorUIResource(pfg));
    UIManager.put("text", new ColorUIResource(cbg));
    UIManager.put("textText", new ColorUIResource(cfg));
    UIManager.put("window", new ColorUIResource(pbg));
    UIManager.put("info", new ColorUIResource(cbg));
    UIManager.put("infoText", new ColorUIResource(cfg));
    UIManager.put("Button.select", new ColorUIResource(mix(acc, cbg, 0.6)));
    UIManager.put("Button.focus", new ColorUIResource(acc));
    UIManager.put("ToggleButton.select", new ColorUIResource(mix(acc, cbg, 0.5)));
    UIManager.put("SplitPane.dividerFocusColor", new ColorUIResource(acc));
    UIManager.put("ScrollBar.background", new ColorUIResource(pbg));
    UIManager.put("ScrollBar.track", new ColorUIResource(pbg));
    UIManager.put("ScrollBar.thumb", new ColorUIResource(mix(cfg, pbg, 0.7)));
    UIManager.put("ScrollBar.thumbHighlight", new ColorUIResource(mix(cfg, pbg, 0.7)));
    UIManager.put("ScrollBar.thumbShadow", new ColorUIResource(mix(cfg, pbg, 0.7)));
    UIManager.put("ScrollBar.thumbDarkShadow", new ColorUIResource(mix(cfg, pbg, 0.7)));
    UIManager.put("controlHighlight", new ColorUIResource(mix(pfg, pbg, 0.8)));
    UIManager.put("controlLtHighlight", new ColorUIResource(mix(pfg, pbg, 0.9)));
    UIManager.put("controlShadow", new ColorUIResource(mix(pfg, pbg, 0.65)));
    UIManager.put("controlDkShadow", new ColorUIResource(mix(pfg, pbg, 0.5)));
  }

  static Color mix(Color a, Color b, double t) {
    double u = 1 - t;
    return new Color((int) Math.round(a.getRed() * u + b.getRed() * t),
                     (int) Math.round(a.getGreen() * u + b.getGreen() * t),
                     (int) Math.round(a.getBlue() * u + b.getBlue() * t));
  }

  static double luminance(Color c) {
    return (0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue()) / 255.0;
  }
}
