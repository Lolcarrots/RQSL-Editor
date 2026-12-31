package rqsleditor;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

final class MathFonts {
  private MathFonts() {}

  private static final Map<String, Font> fonts = new LinkedHashMap<String, Font>(64, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Font> e) {
      return size() > 400;
    }
  };
  private static final Map<Font, FontMetrics> metrics = new LinkedHashMap<Font, FontMetrics>(64, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<Font, FontMetrics> e) {
      return size() > 400;
    }
  };
  private static Graphics2D measurer;

  static synchronized void clearCache() {
    fonts.clear();
    metrics.clear();
    measurer = null;
  }

  static Font font(String family, int style, float size) {
    String key = family + '|' + style + '|' + Math.round(size * 4);
    Font f = fonts.get(key);
    if (f == null) {
      f = new Font(family, style, 1).deriveFont(size);
      fonts.put(key, f);
    }
    return f;
  }

  static synchronized FontMetrics metrics(Font f) {
    FontMetrics fm = metrics.get(f);
    if (fm == null) {
      if (measurer == null) {
        measurer = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        hints(measurer);
      }
      fm = measurer.getFontMetrics(f);
      metrics.put(f, fm);
    }
    return fm;
  }

  static void hints(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
  }

  static int width(Font f, String s) {
    return (int) Math.ceil(metrics(f).getStringBounds(s, measurer).getWidth());
  }
}
