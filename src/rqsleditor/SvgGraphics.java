package rqsleditor;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.AttributedCharacterIterator;
import java.util.Base64;
import java.util.Map;

final class SvgGraphics extends Graphics2D {

  private static final class Sink {
    final StringBuilder out = new StringBuilder();
  }

  private final Sink sink;
  private AffineTransform transform = new AffineTransform();
  private Color color = Color.BLACK;
  private Paint paint = Color.BLACK;
  private Color background = Color.WHITE;
  private Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
  private Stroke stroke = new BasicStroke(1f);
  private Composite composite = AlphaComposite.SrcOver;
  private RenderingHints hints = new RenderingHints(null);
  private Area clip;

  private static final BufferedImage SCRATCH = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

  SvgGraphics() {
    sink = new Sink();
  }

  private SvgGraphics(SvgGraphics o) {
    sink = o.sink;
    transform = new AffineTransform(o.transform);
    color = o.color;
    paint = o.paint;
    background = o.background;
    font = o.font;
    stroke = o.stroke;
    composite = o.composite;
    hints = (RenderingHints) o.hints.clone();
    clip = o.clip == null ? null : new Area(o.clip);
  }

  String document(int width, int height) {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
           + "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" version=\"1.1\""
           + " width=\"" + width + "\" height=\"" + height + "\" viewBox=\"0 0 " + width + " " + height + "\">\n"
           + sink.out + "</svg>\n";
  }

  private static String num(double v) {
    if (Math.abs(v) < 0.0005) return "0";
    String s = String.format(java.util.Locale.ROOT, "%.3f", v);
    int e = s.length();
    while (s.charAt(e - 1) == '0') e--;
    if (s.charAt(e - 1) == '.') e--;
    return s.substring(0, e);
  }

  private static String hex(Color c) {
    return String.format("#%06X", c.getRGB() & 0xFFFFFF);
  }

  private double opacity(Color c) {
    double a = c.getAlpha() / 255.0;
    if (composite instanceof AlphaComposite) a *= ((AlphaComposite) composite).getAlpha();
    return a;
  }

  private Color paintColor() {
    return paint instanceof Color ? (Color) paint : color;
  }

  private void emitFill(Shape userShape) {
    Color c = paintColor();
    double a = opacity(c);
    if (a <= 0) return;
    Shape s = transform.createTransformedShape(userShape);
    if (clip != null) {
      Area ar = new Area(s);
      ar.intersect(clip);
      if (ar.isEmpty()) return;
      s = ar;
    }
    StringBuilder d = new StringBuilder();
    PathIterator it = s.getPathIterator(null);
    double[] p = new double[6];
    while (!it.isDone()) {
      switch (it.currentSegment(p)) {
        case PathIterator.SEG_MOVETO: d.append('M').append(num(p[0])).append(' ').append(num(p[1])); break;
        case PathIterator.SEG_LINETO: d.append('L').append(num(p[0])).append(' ').append(num(p[1])); break;
        case PathIterator.SEG_QUADTO:
          d.append('Q').append(num(p[0])).append(' ').append(num(p[1])).append(' ')
           .append(num(p[2])).append(' ').append(num(p[3]));
          break;
        case PathIterator.SEG_CUBICTO:
          d.append('C').append(num(p[0])).append(' ').append(num(p[1])).append(' ')
           .append(num(p[2])).append(' ').append(num(p[3])).append(' ')
           .append(num(p[4])).append(' ').append(num(p[5]));
          break;
        default: d.append('Z');
      }
      it.next();
    }
    if (d.length() == 0) return;
    StringBuilder o = sink.out;
    o.append("<path d=\"").append(d).append("\" fill=\"").append(hex(c)).append('"');
    if (it.getWindingRule() == PathIterator.WIND_EVEN_ODD) o.append(" fill-rule=\"evenodd\"");
    if (a < 1) o.append(" fill-opacity=\"").append(num(a)).append('"');
    o.append("/>\n");
  }

  private FontRenderContext frc() {
    boolean aa = hints.get(RenderingHints.KEY_TEXT_ANTIALIASING) == RenderingHints.VALUE_TEXT_ANTIALIAS_ON
                 || hints.get(RenderingHints.KEY_ANTIALIASING) == RenderingHints.VALUE_ANTIALIAS_ON;
    boolean fm = hints.get(RenderingHints.KEY_FRACTIONALMETRICS) == RenderingHints.VALUE_FRACTIONALMETRICS_ON;
    return new FontRenderContext(new AffineTransform(), aa, fm);
  }

  private void emitImage(Image img, AffineTransform at) {
    BufferedImage bi;
    int w = img.getWidth(null), h = img.getHeight(null);
    if (w <= 0 || h <= 0) return;
    if (img instanceof BufferedImage) {
      bi = (BufferedImage) img;
    } else {
      bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = bi.createGraphics();
      g.drawImage(img, 0, 0, null);
      g.dispose();
    }
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try {
      javax.imageio.ImageIO.write(bi, "png", bytes);
    } catch (IOException e) {
      return;
    }
    AffineTransform t = new AffineTransform(transform);
    if (at != null) t.concatenate(at);
    double[] m = new double[6];
    t.getMatrix(m);
    StringBuilder o = sink.out;
    o.append("<image transform=\"matrix(");
    for (int i = 0; i < 6; i++) o.append(i > 0 ? " " : "").append(num(m[i]));
    o.append(")\" width=\"").append(w).append("\" height=\"").append(h).append('"');
    double a = composite instanceof AlphaComposite ? ((AlphaComposite) composite).getAlpha() : 1;
    if (a < 1) o.append(" opacity=\"").append(num(a)).append('"');
    o.append(" xlink:href=\"data:image/png;base64,")
     .append(Base64.getEncoder().encodeToString(bytes.toByteArray())).append("\"/>\n");
  }

  @Override
  public void draw(Shape s) {
    emitFill(stroke.createStrokedShape(s));
  }

  @Override
  public void fill(Shape s) {
    emitFill(s);
  }

  @Override
  public void drawString(String str, int x, int y) {
    drawString(str, (float) x, (float) y);
  }

  @Override
  public void drawString(String str, float x, float y) {
    if (str == null || str.isEmpty()) return;
    emitFill(new TextLayout(str, font, frc()).getOutline(AffineTransform.getTranslateInstance(x, y)));
  }

  @Override
  public void drawString(AttributedCharacterIterator it, int x, int y) {
    drawString(it, (float) x, (float) y);
  }

  @Override
  public void drawString(AttributedCharacterIterator it, float x, float y) {
    if (it.getEndIndex() <= it.getBeginIndex()) return;
    emitFill(new TextLayout(it, frc()).getOutline(AffineTransform.getTranslateInstance(x, y)));
  }

  @Override
  public void drawChars(char[] data, int offset, int length, int x, int y) {
    drawString(new String(data, offset, length), x, y);
  }

  @Override
  public void drawGlyphVector(GlyphVector g, float x, float y) {
    emitFill(g.getOutline(x, y));
  }

  @Override
  public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) {
    emitImage(img, xform);
    return true;
  }

  @Override
  public void drawImage(BufferedImage img, BufferedImageOp op, int x, int y) {
    BufferedImage b = op == null ? img : op.filter(img, null);
    emitImage(b, AffineTransform.getTranslateInstance(x, y));
  }

  @Override
  public void drawRenderedImage(RenderedImage img, AffineTransform xform) {
    if (img instanceof BufferedImage) emitImage((BufferedImage) img, xform);
  }

  @Override
  public void drawRenderableImage(RenderableImage img, AffineTransform xform) {
    drawRenderedImage(img.createDefaultRendering(), xform);
  }

  @Override
  public boolean hit(Rectangle rect, Shape s, boolean onStroke) {
    Shape t = transform.createTransformedShape(onStroke ? stroke.createStrokedShape(s) : s);
    return t.intersects(rect);
  }

  @Override
  public GraphicsConfiguration getDeviceConfiguration() {
    Graphics2D g = SCRATCH.createGraphics();
    try {
      return g.getDeviceConfiguration();
    } finally {
      g.dispose();
    }
  }

  @Override
  public void setComposite(Composite comp) {
    composite = comp;
  }

  @Override
  public void setPaint(Paint p) {
    if (p == null) return;
    paint = p;
    if (p instanceof Color) color = (Color) p;
  }

  @Override
  public void setStroke(Stroke s) {
    stroke = s;
  }

  @Override
  public void setRenderingHint(RenderingHints.Key key, Object value) {
    hints.put(key, value);
  }

  @Override
  public Object getRenderingHint(RenderingHints.Key key) {
    return hints.get(key);
  }

  @Override
  public void setRenderingHints(Map<?, ?> h) {
    hints = new RenderingHints(null);
    if (h != null) hints.putAll(h);
  }

  @Override
  public void addRenderingHints(Map<?, ?> h) {
    if (h != null) hints.putAll(h);
  }

  @Override
  public RenderingHints getRenderingHints() {
    return (RenderingHints) hints.clone();
  }

  @Override
  public void translate(int x, int y) {
    transform.translate(x, y);
  }

  @Override
  public void translate(double tx, double ty) {
    transform.translate(tx, ty);
  }

  @Override
  public void rotate(double theta) {
    transform.rotate(theta);
  }

  @Override
  public void rotate(double theta, double x, double y) {
    transform.rotate(theta, x, y);
  }

  @Override
  public void scale(double sx, double sy) {
    transform.scale(sx, sy);
  }

  @Override
  public void shear(double shx, double shy) {
    transform.shear(shx, shy);
  }

  @Override
  public void transform(AffineTransform tx) {
    transform.concatenate(tx);
  }

  @Override
  public void setTransform(AffineTransform tx) {
    transform = new AffineTransform(tx);
  }

  @Override
  public AffineTransform getTransform() {
    return new AffineTransform(transform);
  }

  @Override
  public Paint getPaint() {
    return paint;
  }

  @Override
  public Composite getComposite() {
    return composite;
  }

  @Override
  public void setBackground(Color c) {
    background = c;
  }

  @Override
  public Color getBackground() {
    return background;
  }

  @Override
  public Stroke getStroke() {
    return stroke;
  }

  @Override
  public void clip(Shape s) {
    if (s == null) {
      clip = null;
      return;
    }
    Area a = new Area(transform.createTransformedShape(s));
    if (clip == null) clip = a;
    else clip.intersect(a);
  }

  @Override
  public FontRenderContext getFontRenderContext() {
    return frc();
  }

  @Override
  public Graphics create() {
    return new SvgGraphics(this);
  }

  @Override
  public Color getColor() {
    return color;
  }

  @Override
  public void setColor(Color c) {
    if (c == null) return;
    color = c;
    paint = c;
  }

  @Override
  public void setPaintMode() {
    composite = AlphaComposite.SrcOver;
  }

  @Override
  public void setXORMode(Color c) {
  }

  @Override
  public Font getFont() {
    return font;
  }

  @Override
  public void setFont(Font f) {
    if (f != null) font = f;
  }

  @Override
  public FontMetrics getFontMetrics(Font f) {
    Graphics2D g = SCRATCH.createGraphics();
    try {
      g.setRenderingHints(hints);
      return g.getFontMetrics(f);
    } finally {
      g.dispose();
    }
  }

  @Override
  public Rectangle getClipBounds() {
    Shape s = getClip();
    return s == null ? null : s.getBounds();
  }

  @Override
  public void clipRect(int x, int y, int width, int height) {
    clip(new Rectangle(x, y, width, height));
  }

  @Override
  public void setClip(int x, int y, int width, int height) {
    setClip(new Rectangle(x, y, width, height));
  }

  @Override
  public Shape getClip() {
    if (clip == null) return null;
    try {
      return transform.createInverse().createTransformedShape(clip);
    } catch (NoninvertibleTransformException e) {
      return null;
    }
  }

  @Override
  public void setClip(Shape s) {
    clip = s == null ? null : new Area(transform.createTransformedShape(s));
  }

  @Override
  public void copyArea(int x, int y, int width, int height, int dx, int dy) {
  }

  @Override
  public void drawLine(int x1, int y1, int x2, int y2) {
    draw(new Line2D.Float(x1, y1, x2, y2));
  }

  @Override
  public void fillRect(int x, int y, int width, int height) {
    fill(new Rectangle(x, y, width, height));
  }

  @Override
  public void clearRect(int x, int y, int width, int height) {
    Paint p = paint;
    Color c = color;
    setColor(background);
    fillRect(x, y, width, height);
    paint = p;
    color = c;
  }

  @Override
  public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    draw(new RoundRectangle2D.Float(x, y, width, height, arcWidth, arcHeight));
  }

  @Override
  public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    fill(new RoundRectangle2D.Float(x, y, width, height, arcWidth, arcHeight));
  }

  @Override
  public void drawOval(int x, int y, int width, int height) {
    draw(new Ellipse2D.Float(x, y, width, height));
  }

  @Override
  public void fillOval(int x, int y, int width, int height) {
    fill(new Ellipse2D.Float(x, y, width, height));
  }

  @Override
  public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
    draw(new Arc2D.Float(x, y, width, height, startAngle, arcAngle, Arc2D.OPEN));
  }

  @Override
  public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
    fill(new Arc2D.Float(x, y, width, height, startAngle, arcAngle, Arc2D.PIE));
  }

  @Override
  public void drawPolyline(int[] xs, int[] ys, int n) {
    if (n < 2) return;
    Path2D.Float p = new Path2D.Float();
    p.moveTo(xs[0], ys[0]);
    for (int i = 1; i < n; i++) p.lineTo(xs[i], ys[i]);
    draw(p);
  }

  @Override
  public void drawPolygon(int[] xs, int[] ys, int n) {
    draw(new Polygon(xs, ys, n));
  }

  @Override
  public void fillPolygon(int[] xs, int[] ys, int n) {
    fill(new Polygon(xs, ys, n));
  }

  @Override
  public boolean drawImage(Image img, int x, int y, ImageObserver observer) {
    emitImage(img, AffineTransform.getTranslateInstance(x, y));
    return true;
  }

  @Override
  public boolean drawImage(Image img, int x, int y, int width, int height, ImageObserver observer) {
    int w = img.getWidth(null), h = img.getHeight(null);
    if (w <= 0 || h <= 0) return true;
    AffineTransform at = AffineTransform.getTranslateInstance(x, y);
    at.scale(width / (double) w, height / (double) h);
    emitImage(img, at);
    return true;
  }

  @Override
  public boolean drawImage(Image img, int x, int y, Color bg, ImageObserver observer) {
    return drawImage(img, x, y, img.getWidth(null), img.getHeight(null), bg, observer);
  }

  @Override
  public boolean drawImage(Image img, int x, int y, int width, int height, Color bg, ImageObserver observer) {
    if (bg != null) {
      Paint p = paint;
      Color c = color;
      setColor(bg);
      fill(new Rectangle2D.Float(x, y, width, height));
      paint = p;
      color = c;
    }
    return drawImage(img, x, y, width, height, observer);
  }

  @Override
  public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
                           ImageObserver observer) {
    int sw = sx2 - sx1, sh = sy2 - sy1;
    if (sw == 0 || sh == 0) return true;
    BufferedImage part = new BufferedImage(Math.abs(sw), Math.abs(sh), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = part.createGraphics();
    g.drawImage(img, 0, 0, Math.abs(sw), Math.abs(sh), sx1, sy1, sx2, sy2, null);
    g.dispose();
    return drawImage(part, Math.min(dx1, dx2), Math.min(dy1, dy2), Math.abs(dx2 - dx1), Math.abs(dy2 - dy1), observer);
  }

  @Override
  public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
                           Color bg, ImageObserver observer) {
    if (bg != null) {
      Paint p = paint;
      Color c = color;
      setColor(bg);
      fill(new Rectangle2D.Float(Math.min(dx1, dx2), Math.min(dy1, dy2), Math.abs(dx2 - dx1), Math.abs(dy2 - dy1)));
      paint = p;
      color = c;
    }
    return drawImage(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, observer);
  }

  @Override
  public void dispose() {
  }
}
