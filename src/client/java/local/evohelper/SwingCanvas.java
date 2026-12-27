package local.evohelper;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public final class SwingCanvas implements UiCanvas {
   public static final int SCALE = 2;
   private static final Font UI_FONT = pickFont();
   private static volatile boolean warmedUp = false;
   private final Graphics2D g;
   private final FontMetrics fm;
   private final List<Shape> clips = new ArrayList();

   public static void warmup() {
      if (!warmedUp) {
         warmedUp = true;

         try {
            BufferedImage img = new BufferedImage(8, 8, 1);
            Graphics2D g2 = img.createGraphics();

            try {
               g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
               g2.setFont(UI_FONT);
               g2.drawString("А✦A", 0, 7);
            } finally {
               g2.dispose();
            }
         } catch (Throwable var6) {
         }
      }
   }

   public SwingCanvas(Graphics2D g) {
      this.g = g;
      this.g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      this.g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      this.g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
      this.g.setFont(UI_FONT);
      this.fm = this.g.getFontMetrics(UI_FONT);
   }

   private static Font pickFont() {
      String[] prefs = new String[]{"Segoe UI", "Inter", "Roboto", "Arial", "SansSerif"};

      for (String name : prefs) {
         Font f = new Font(name, 0, 15);
         if (f.canDisplay('П') && f.canDisplay('✦')) {
            return f;
         }
      }

      return new Font("SansSerif", 0, 15);
   }

   private static Color color(int argb) {
      return new Color(argb, true);
   }

   @Override
   public void fill(int x1, int y1, int x2, int y2, int argb) {
      int lx = Math.min(x1, x2) * 2;
      int ly = Math.min(y1, y2) * 2;
      int rw = Math.abs(x2 - x1) * 2;
      int rh = Math.abs(y2 - y1) * 2;
      if (rw > 0 && rh > 0) {
         this.g.setColor(color(argb));
         this.g.fillRect(lx, ly, rw, rh);
      }
   }

   @Override
   public void rounded(int x, int y, int w, int h, int argb) {
      if (w > 0 && h > 0) {
         this.g.setColor(color(argb));
         int arc = Math.min(Math.min(w, h), h >= 24 ? 10 : 7) * 2;
         this.g.fillRoundRect(x * 2, y * 2, w * 2, h * 2, arc, arc);
      }
   }

   @Override
   public void roundedOutline(int x, int y, int w, int h, int argb) {
      if (w > 1 && h > 1) {
         Stroke old = this.g.getStroke();
         this.g.setStroke(new BasicStroke(1.25F));
         this.g.setColor(color(argb));
         int arc = Math.min(Math.min(w, h), h >= 24 ? 10 : 7) * 2;
         this.g.drawRoundRect(x * 2, y * 2, w * 2 - 1, h * 2 - 1, arc, arc);
         this.g.setStroke(old);
      }
   }

   @Override
   public void fillGradient(int x, int y, int w, int h, int topArgb, int bottomArgb) {
      if (w > 0 && h > 0) {
         Paint old = this.g.getPaint();
         this.g.setPaint(new GradientPaint(x * 2, y * 2, color(topArgb), x * 2, (y + h) * 2, color(bottomArgb)));
         this.g.fillRect(x * 2, y * 2, w * 2, h * 2);
         this.g.setPaint(old);
      }
   }

   @Override
   public void text(String s, int x, int y, int argb) {
      if (s != null && !s.isEmpty()) {
         this.g.setColor(color(argb));
         int baseline = (y + 7) * 2;
         this.g.drawString(s, x * 2, baseline);
      }
   }

   @Override
   public void enableScissor(int x1, int y1, int x2, int y2) {
      this.clips.add(this.g.getClip());
      int lx = x1 * 2;
      int ly = y1 * 2;
      int rw = Math.max(0, (x2 - x1) * 2);
      int rh = Math.max(0, (y2 - y1) * 2);
      this.g.setClip(new Rectangle(lx, ly, rw, rh));
   }

   @Override
   public void disableScissor() {
      if (!this.clips.isEmpty()) {
         this.g.setClip((Shape)this.clips.remove(this.clips.size() - 1));
      } else {
         this.g.setClip(null);
      }
   }

   @Override
   public int width(String s) {
      return s != null && !s.isEmpty() ? (int)Math.ceil(this.fm.stringWidth(s) / 2.0) : 0;
   }

   @Override
   public String plainSubstrByWidth(String s, int maxWidth) {
      if (s != null && !s.isEmpty() && maxWidth > 0) {
         int limitPx = maxWidth * 2;
         if (this.fm.stringWidth(s) <= limitPx) {
            return s;
         }

         int lo = 0;
         int hi = s.length();

         while (lo < hi) {
            int mid = lo + hi + 1 >>> 1;
            if (this.fm.stringWidth(s.substring(0, mid)) <= limitPx) {
               lo = mid;
            } else {
               hi = mid - 1;
            }
         }

         return s.substring(0, lo);
      } else {
         return "";
      }
   }

   @Override
   public String getClipboard() {
      try {
         return Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor) instanceof String s ? s : "";
      } catch (Throwable ignored) {
         return "";
      }
   }

   @Override
   public void setClipboard(String s) {
      try {
         Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s == null ? "" : s), null);
      } catch (Throwable var3) {
      }
   }
}
