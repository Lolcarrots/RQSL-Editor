package rqsleditor;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.List;

final class Painter {
  private Painter() {}

  private static final Stroke DASH = new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f,
                                                     new float[]{4f, 4f}, 0f);

  static Color colorOf(MathElement e) {
    if (e.colorKey != null) return Theme.get(e.colorKey);
    if (e.kind != null) return Theme.tok(e.kind, Theme.Key.VISUAL_FG);
    return Theme.get(Theme.Key.VISUAL_FG);
  }

  private static final int INK = 200;

  static void paint(Graphics2D g2, List<MathElement> elements, Rectangle clip, Component c) {
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Stroke old = g2.getStroke();
    for (MathElement elem : elements) {
      if (clip != null && (elem.x > clip.x + clip.width + INK || elem.x + elem.width < clip.x - INK
                           || elem.y > clip.y + clip.height + INK || elem.y + elem.height < clip.y - INK)) {
        continue;
      }
      switch (elem.context) {
        case MathElement.HLINE:
        case MathElement.VLINE:
          g2.setColor(Theme.get(Theme.Key.VISUAL_RULE));
          g2.fillRect(elem.x, elem.y, elem.width, elem.height);
          continue;
        case MathElement.NEWLINE:
        case MathElement.LINE_START:
        case MathElement.SCRIPT_EXIT:
        case MathElement.MARK:
          continue;
        case MathElement.MATH_PLACEHOLDER: {
          Color p = Theme.get(Theme.Key.VISUAL_PLACEHOLDER);
          g2.setColor(Theme.withAlpha(p, 35));
          g2.fillRoundRect(elem.x + 1, elem.y + 1, elem.width - 2, elem.height - 2, 8, 8);
          g2.setColor(Theme.withAlpha(p, 140));
          g2.setStroke(DASH);
          g2.drawRoundRect(elem.x, elem.y, elem.width, elem.height, 8, 8);
          g2.setStroke(old);
          continue;
        }
        case MathElement.PLACEHOLDER: {
          Color p = Theme.get(Theme.Key.VISUAL_PLACEHOLDER);
          g2.setStroke(new BasicStroke(1f));
          g2.setColor(Theme.withAlpha(p, 180));
          g2.drawRoundRect(elem.x, elem.y, elem.width, elem.height, 6, 6);
          g2.setColor(Theme.withAlpha(p, 40));
          g2.fillRoundRect(elem.x, elem.y, elem.width, elem.height, 6, 6);
          g2.setStroke(old);
          continue;
        }
        case MathElement.TEXT:
        case MathElement.MATH_TEXT:
          g2.setColor(colorOf(elem));
          g2.setFont(elem.font);
          g2.drawString(elem.displayText, elem.x, elem.y + elem.baseline);
          continue;
        case MathElement.MATH_DELIM_LEFT: {
          g2.setColor(Theme.get(Theme.Key.VISUAL_MATH_BRACKET));
          g2.setStroke(new BasicStroke(2f));
          int h = elem.height, w = elem.width;
          g2.drawLine(elem.x + w - 2, elem.y, elem.x + 2, elem.y);
          g2.drawLine(elem.x + 2, elem.y, elem.x + 2, elem.y + h);
          g2.drawLine(elem.x + 2, elem.y + h, elem.x + w - 2, elem.y + h);
          g2.setStroke(old);
          continue;
        }
        case MathElement.MATH_DELIM_RIGHT: {
          g2.setColor(Theme.get(Theme.Key.VISUAL_MATH_BRACKET));
          g2.setStroke(new BasicStroke(2f));
          int h = elem.height, w = elem.width;
          g2.drawLine(elem.x + 2, elem.y, elem.x + w - 2, elem.y);
          g2.drawLine(elem.x + w - 2, elem.y, elem.x + w - 2, elem.y + h);
          g2.drawLine(elem.x + w - 2, elem.y + h, elem.x + 2, elem.y + h);
          g2.setStroke(old);
          continue;
        }
        case MathElement.RULE:
          g2.setColor(colorOf(elem));
          g2.fillRect(elem.x, elem.y, elem.width, Math.max(1, elem.height));
          continue;
        case MathElement.SHAPE:
          g2.setColor(colorOf(elem));
          if ("radical".equals(elem.shape)) radical(g2, elem);
          else if ("arc".equals(elem.shape)) arc(g2, elem);
          else delim(g2, elem.delim, elem.x, elem.y, elem.width, elem.height, elem.stroke > 0 ? elem.stroke : 1.2f);
          g2.setStroke(old);
          continue;
        default:
          if (elem.isStructure() || MathElement.FRAC_ENVELOPE.equals(elem.context)) continue;
          if (elem.icon != null) elem.icon.paintIcon(c, g2, elem.x, elem.y);
      }
    }
    g2.setStroke(old);
  }

  private static void radical(Graphics2D g, MathElement e) {
    float x = e.x, y = e.y, h = e.height, rw = e.radicalWidth;
    float sw = e.stroke > 0 ? e.stroke : 1.2f;
    GeneralPath p = new GeneralPath();
    p.moveTo(x, y + h * 0.62f);
    p.lineTo(x + rw * 0.22f, y + h * 0.52f);
    p.lineTo(x + rw * 0.5f, y + h - sw * 0.5f);
    p.lineTo(x + rw, y + sw * 0.5f);
    g.setStroke(new BasicStroke(sw, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f));
    g.draw(p);
    g.setStroke(new BasicStroke(sw * 1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
    g.draw(new Line2D.Float(x + rw * 0.22f, y + h * 0.52f, x + rw * 0.48f, y + h - sw));
  }

  private static void arc(Graphics2D g, MathElement e) {
    float sw = e.stroke > 0 ? e.stroke : 1.2f;
    float x0 = e.x + sw, x1 = e.x + e.width - sw, yb = e.y + e.height - sw * 0.5f, yt = e.y + sw * 0.5f;
    GeneralPath p = new GeneralPath();
    p.moveTo(x0, yb);
    p.curveTo(x0 + (x1 - x0) * 0.15f, yt, x0 + (x1 - x0) * 0.85f, yt, x1, yb);
    g.setStroke(stroke(sw));
    g.draw(p);
  }

  private static BasicStroke stroke(float w) {
    return new BasicStroke(Math.max(1f, w), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
  }

  static void delim(Graphics2D g, char d, float x, float y, float w, float h, float sw) {
    AffineTransform saved = g.getTransform();
    if (d == ')' || d == ']') {
      g.translate(x + w, 0);
      g.scale(-1, 1);
      g.translate(-x, 0);
    }
    float pad = Math.max(1f, w * 0.12f);
    float l = x + pad, r = x + w - pad;
    Path2D.Float p = new Path2D.Float();
    if (d == '|') {
      float m = x + w / 2;
      g.setStroke(new BasicStroke(sw, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
      g.draw(new Line2D.Float(m, y, m, y + h));
    } else if (d == '(' || d == ')') {
      float t = Math.max(sw * 1.6f, Math.min(w * 0.28f, 1.2f + h * 0.03f));
      p.moveTo(r, y);
      p.curveTo(l - (r - l) * 0.15f, y + h * 0.22f, l - (r - l) * 0.15f, y + h * 0.78f, r, y + h);
      p.curveTo(l + t - (r - l) * 0.15f, y + h * 0.78f, l + t - (r - l) * 0.15f, y + h * 0.22f, r, y);
      p.closePath();
      g.fill(p);
      g.setStroke(stroke(sw * 0.6f));
      g.draw(p);
    } else {
      p.moveTo(r, y + sw / 2);
      p.lineTo(l + sw, y + sw / 2);
      p.lineTo(l + sw, y + h - sw / 2);
      p.lineTo(r, y + h - sw / 2);
      g.setStroke(new BasicStroke(sw * 1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
      g.draw(p);
    }
    g.setTransform(saved);
  }
}
