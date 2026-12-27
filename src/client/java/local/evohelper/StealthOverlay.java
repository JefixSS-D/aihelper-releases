package local.evohelper;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.ConcurrentModificationException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.minecraft.client.Minecraft;

public final class StealthOverlay {
   public static final String WINDOW_TITLE = "AIHelper-StealthOverlay-v1";
   private static final int MIN_LOGICAL_W = 450;
   private static final int MIN_LOGICAL_H = 290;
   private static final int MAX_LOGICAL_W = 1280;
   private static final int MAX_LOGICAL_H = 820;
   private static final int MIN_WIN_W = 450;
   private static final int MIN_WIN_H = 290;
   private static final int RESIZE_MARGIN = 7;
   private static final int CORNER_GRIP = 14;
   private static final int EDGE_N = 1;
   private static final int EDGE_S = 2;
   private static final int EDGE_W = 4;
   private static final int EDGE_E = 8;
   private static final Object VIEW_LOCK = new Object();
   private static volatile boolean open = false;
   private static volatile boolean wdaVerified = false;
   private static volatile boolean suppressCursorRemoved = false;
   private static volatile long lastOpenMs = 0L;
   private static volatile BufferedImage latestFrame = null;
   private static volatile boolean viewReady = false;
   private static volatile int mouseX = -100;
   private static volatile int mouseY = -100;
   private static volatile boolean dirty = true;
   private static volatile long activeUntilMs = 0L;
   private static volatile long lastRenderMs = 0L;
   private static volatile double baseScale = 1.5;
   private static volatile int logicalW = 470;
   private static volatile int logicalH = 290;
   private static volatile int winW = 470;
   private static volatile int winH = 290;
   private static int renderedLogW = 0;
   private static int renderedLogH = 0;
   private static boolean metricsInitialized = false;
   private static BufferedImage frontBuffer = null;
   private static BufferedImage backBuffer = null;
   private static EvoMenuView view = null;
   private static final ConcurrentLinkedQueue<Runnable> inputQueue = new ConcurrentLinkedQueue();
   private static volatile ScheduledExecutorService renderExec = null;
   private static JDialog dialog;
   private static JPanel canvasPanel;
   private static Point dragOffset;
   private static boolean draggingWindow = false;
   private static int resizeEdge = 0;
   private static Point resizeStartScreen;
   private static Rectangle resizeStartBounds;
   private static boolean pageUpDown = false;
   private static boolean pageDownDown = false;
   private static volatile boolean preloadStarted = false;

   private StealthOverlay() {
   }

   public static boolean isOpen() {
      return open;
   }

   public static boolean isWdaVerified() {
      return wdaVerified;
   }

   public static String windowSizeSummary() {
      return winW + "x" + winH;
   }

   public static boolean isSupported() {
      if (!WinCapture.isWindows()) {
         return false;
      }

      try {
         return !StealthOverlay.GraphicsEnvironmentSafe.isHeadless();
      } catch (Throwable ignored) {
         return false;
      }
   }

   public static boolean canTryOverlay() {
      Config cfg = Config.get();
      if (!cfg.hide_on_capture) {
         return false;
      } else {
         return cfg.stealth_only_on_share && !DiscordGuard.isSharing() ? false : isSupported();
      }
   }

   public static void preloadAsync() {
      if (!preloadStarted && isSupported()) {
         preloadStarted = true;
         Thread t = new Thread(() -> {
            try {
               SwingCanvas.warmup();
               ensureInitialMetrics();
            } catch (Throwable var1) {
            }
         }, "evohelper-overlay-warmup");
         t.setDaemon(true);
         t.setPriority(1);
         t.start();
      }
   }

   private static void markActive() {
      dirty = true;
      activeUntilMs = System.currentTimeMillis() + 700L;
   }

   private static int computeLogicalW(int physicalW) {
      return Math.max(450, Math.min(1280, (int)Math.round(physicalW / baseScale)));
   }

   private static int computeLogicalH(int physicalH) {
      return Math.max(290, Math.min(820, (int)Math.round(physicalH / baseScale)));
   }

   private static Rectangle virtualBounds() {
      try {
         GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
         Rectangle total = new Rectangle();

         for (GraphicsDevice gd : ge.getScreenDevices()) {
            Rectangle b = gd.getDefaultConfiguration().getBounds();
            if (total.isEmpty()) {
               total.setBounds(b);
            } else {
               total = total.union(b);
            }
         }

         if (!total.isEmpty()) {
            return total;
         }
      } catch (Throwable var7) {
      }

      Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
      return new Rectangle(0, 0, scr.width, scr.height);
   }

   private static Rectangle primaryBounds() {
      try {
         Rectangle b = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
         if (!b.isEmpty()) {
            return b;
         }
      } catch (Throwable var1) {
      }

      Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
      return new Rectangle(0, 0, scr.width, scr.height);
   }

   private static synchronized Rectangle resolveInitialBounds() {
      Rectangle primary = primaryBounds();
      Rectangle vbounds = virtualBounds();
      baseScale = Math.max(1.25, Math.min(1.65, primary.height * 0.56 / 290.0));
      int defW = (int)Math.round(470.0 * baseScale);
      int defH = (int)Math.round(290.0 * baseScale);
      int maxW = Math.max(450, vbounds.width - 16);
      int maxH = Math.max(290, vbounds.height - 16);
      Config cfg = Config.get();
      int w = cfg.overlay_w >= 450 ? Math.min(cfg.overlay_w, maxW) : Math.min(defW, Math.max(450, primary.width - 24));
      int h = cfg.overlay_h >= 290 ? Math.min(cfg.overlay_h, maxH) : Math.min(defH, Math.max(290, primary.height - 48));
      int x = cfg.overlay_x;
      int y = cfg.overlay_y;
      boolean validPos = x != -1 || y != -1;
      if (validPos) {
         Rectangle inter = vbounds.intersection(new Rectangle(x, y, w, h));
         if (inter.width < 100 || inter.height < 60) {
            validPos = false;
         }
      }

      if (!validPos) {
         x = primary.x + (primary.width - w) / 2;
         y = primary.y + Math.max(24, (primary.height - h) / 2);
      }

      return new Rectangle(x, y, w, h);
   }

   private static synchronized void ensureInitialMetrics() {
      if (!metricsInitialized) {
         Rectangle b = resolveInitialBounds();
         winW = b.width;
         winH = b.height;
         logicalW = computeLogicalW(winW);
         logicalH = computeLogicalH(winH);
         metricsInitialized = true;
      }
   }

   private static void saveWindowBounds() {
      JDialog d = dialog;
      if (d != null) {
         Rectangle b = d.getBounds();
         Config cfg = Config.get();
         cfg.overlay_x = b.x;
         cfg.overlay_y = b.y;
         cfg.overlay_w = b.width;
         cfg.overlay_h = b.height;
         Config.save();
      }
   }

   private static synchronized void ensureRenderLoop() {
      if (renderExec == null) {
         renderExec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "evohelper-overlay");
            t.setDaemon(true);
            return t;
         });
         renderExec.scheduleAtFixedRate(StealthOverlay::pumpFrameSafe, 8L, 16L, TimeUnit.MILLISECONDS);
      }
   }

   private static void pumpFrameSafe() {
      if (open) {
         long now = System.currentTimeMillis();
         boolean active = dirty || !inputQueue.isEmpty() || now < activeUntilMs;
         if (active || now - lastRenderMs >= 140L) {
            float delta = lastRenderMs == 0L ? 1.0F : Math.max(0.25F, Math.min(3.0F, (float)(now - lastRenderMs) / 16.666F));
            lastRenderMs = now;
            dirty = false;
            renderFrameNow(delta);
         }
      }
   }

   public static void openPreferred(Minecraft client) {
      if (client != null) {
         if (!canTryOverlay()) {
            client.gui.setScreen(new EvoScreen());
         } else {
            WinCapture.prepareHeadlessIfWindows();
            preloadAsync();
            openOverlay(client);
         }
      }
   }

   public static void openInGameMenu() {
      Minecraft mc = Minecraft.getInstance();
      if (mc != null) {
         mc.execute(() -> {
            suppressCursorRemoved = true;
            open = false;
            draggingWindow = false;
            resizeEdge = 0;
            hideDialogLater();
            mc.gui.setScreen(new EvoScreen());
            suppressCursorRemoved = false;
         });
      }
   }

   public static void toggle(Minecraft client) {
      if (client != null) {
         if (!open && !(client.gui.screen() instanceof StealthCursorScreen)) {
            if (client.gui.screen() instanceof EvoScreen s) {
               s.onClose();
            } else if (client.gui.screen() == null) {
               openPreferred(client);
            }
         } else {
            close();
         }
      }
   }

   private static void ensureView() {
      int targetW = logicalW;
      int targetH = logicalH;
      if (view == null) {
         view = new EvoMenuView(VirtualInput::new, StealthOverlay::close, null, true);
         view.init(targetW, targetH);
         viewReady = true;
         renderedLogW = targetW;
         renderedLogH = targetH;
      } else if (!viewReady) {
         view.init(targetW, targetH);
         viewReady = true;
         renderedLogW = targetW;
         renderedLogH = targetH;
      } else if (targetW != renderedLogW || targetH != renderedLogH) {
         view.resize(targetW, targetH);
         renderedLogW = targetW;
         renderedLogH = targetH;
      }

      int needW = Math.max(1, renderedLogW * 2);
      int needH = Math.max(1, renderedLogH * 2);
      if (backBuffer == null || backBuffer.getWidth() != needW || backBuffer.getHeight() != needH) {
         backBuffer = new BufferedImage(needW, needH, 1);
      }

      if (frontBuffer == null || frontBuffer.getWidth() != needW || frontBuffer.getHeight() != needH) {
         frontBuffer = new BufferedImage(needW, needH, 1);
      }
   }

   public static void openOverlay(Minecraft client) {
      openOverlay(client, false);
   }

   public static void openOverlay(Minecraft client, boolean autoFromStream) {
      if (client != null) {
         if (System.currentTimeMillis() - lastOpenMs >= 150L) {
            lastOpenMs = System.currentTimeMillis();
            ensureInitialMetrics();
            open = true;
            suppressCursorRemoved = false;
            draggingWindow = false;
            resizeEdge = 0;
            inputQueue.clear();
            mouseX = -100;
            mouseY = -100;
            lastRenderMs = 0L;
            markActive();
            ensureRenderLoop();
            client.gui.setScreen(new StealthCursorScreen());
            SwingUtilities.invokeLater(() -> {
               try {
                  ensureBuilt();
                  if (!dialog.isVisible()) {
                     applyOpacitySafe(dialog, 0.0F);
                     dialog.setVisible(true);
                  }

                  if (wdaVerified) {
                     finishShowOverlay(autoFromStream);
                     return;
                  }

                  tryEnableWdaAsync(0, autoFromStream);
               } catch (Throwable t) {
                  fallbackToAiScreen(t);
               }
            });
         }
      }
   }

   private static void tryEnableWdaAsync(int attempt, boolean autoFromStream) {
      if (open && dialog != null) {
         boolean ok = false;

         try {
            ok = WinCapture.excludeFromCapture("AIHelper-StealthOverlay-v1");
         } catch (Throwable t) {
            fallbackToAiScreen(t);
            return;
         }

         if (ok) {
            wdaVerified = true;
            finishShowOverlay(autoFromStream);
         } else if (attempt >= 5) {
            dialog.setVisible(false);
            open = false;
            EvoHelperClient.LOG.warn("StealthOverlay WDA unavailable ({}), fallback to EvoScreen", WinCapture.lastStatus());
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
               mc.execute(() -> {
                  if (mc.gui.screen() instanceof StealthCursorScreen) {
                     suppressCursorRemoved = true;
                     mc.gui.setScreen(new EvoScreen());
                     suppressCursorRemoved = false;
                  }
               });
            }
         } else {
            Timer timer = new Timer(16, ev -> tryEnableWdaAsync(attempt + 1, autoFromStream));
            timer.setRepeats(false);
            timer.start();
         }
      }
   }

   private static void finishShowOverlay(boolean autoFromStream) {
      if (open && dialog != null) {
         applyOpacitySafe(dialog, 1.0F);
         EvoHelperClient.LOG
            .info(
               "StealthOverlay opened {}x{} (logical {}x{}, auto={}) with WDA_EXCLUDEFROMCAPTURE ({})",
               new Object[]{winW, winH, logicalW, logicalH, autoFromStream, WinCapture.lastStatus()}
            );
         dialog.toFront();
         if (!autoFromStream) {
            dialog.requestFocus();
            if (canvasPanel != null) {
               canvasPanel.requestFocusInWindow();
            }
         }

         if (canvasPanel != null) {
            canvasPanel.repaint();
         }
      }
   }

   private static void fallbackToAiScreen(Throwable t) {
      open = false;
      wdaVerified = false;
      EvoHelperClient.LOG.warn("StealthOverlay failed to open: {}", t.toString());
      Minecraft mc = Minecraft.getInstance();
      if (mc != null) {
         mc.execute(() -> {
            if (mc.gui.screen() instanceof StealthCursorScreen) {
               suppressCursorRemoved = true;
               mc.gui.setScreen(new EvoScreen());
               suppressCursorRemoved = false;
            }
         });
      }
   }

   public static void renderFrameFromMcThread(float delta) {
   }

   private static void renderFrameNow(float delta) {
      if (open) {
         boolean rendered = false;
         synchronized (VIEW_LOCK) {
            if (!open) {
               return;
            }

            try {
               ensureView();
            } catch (Throwable t) {
               open = false;
               hideDialogLater();
               EvoHelperClient.LOG.warn("StealthOverlay ensureView failed: {}", t.toString());
               return;
            }

            Runnable r;
            while ((r = (Runnable)inputQueue.poll()) != null) {
               try {
                  r.run();
               } catch (ConcurrentModificationException ignored) {
                  dirty = true;
               } catch (Throwable t) {
                  EvoHelperClient.LOG.warn("StealthOverlay input error: {}", t.toString());
               }

               if (!open) {
                  return;
               }
            }

            BufferedImage img = backBuffer;
            Graphics2D g2 = img.createGraphics();

            label135: {
               try {
                  g2.setColor(new Color(14, 17, 23));
                  g2.fillRect(0, 0, img.getWidth(), img.getHeight());
                  SwingCanvas canvas = new SwingCanvas(g2);
                  float safeDelta = Float.isFinite(delta) ? Math.max(0.2F, Math.min(3.0F, delta)) : 1.0F;
                  view.render(canvas, mouseX, mouseY, safeDelta);
                  rendered = true;
                  break label135;
               } catch (ConcurrentModificationException ignored) {
                  dirty = true;
                  break label135;
               } catch (Throwable t) {
                  open = false;
                  inputQueue.clear();
                  hideDialogLater();
                  EvoHelperClient.LOG.warn("StealthOverlay render failed, fallback to EvoScreen", t);
                  Minecraft mc = Minecraft.getInstance();
                  if (mc != null) {
                     mc.execute(() -> {
                        if (mc.gui.screen() instanceof StealthCursorScreen) {
                           suppressCursorRemoved = true;
                           mc.gui.setScreen(new EvoScreen());
                           suppressCursorRemoved = false;
                        }
                     });
                  }
               } finally {
                  g2.dispose();
               }

               return;
            }

            if (rendered) {
               BufferedImage prevFront = frontBuffer;
               frontBuffer = img;
               backBuffer = prevFront;
               latestFrame = img;
            }
         }

         if (rendered) {
            JPanel p = canvasPanel;
            if (p != null && dialog != null && dialog.isVisible()) {
               p.repaint();
            }
         }
      }
   }

   public static void close() {
      if (open || dialog != null && dialog.isVisible()) {
         open = false;
         draggingWindow = false;
         resizeEdge = 0;
         pageUpDown = false;
         pageDownDown = false;
         inputQueue.clear();
         synchronized (VIEW_LOCK) {
            if (view != null) {
               try {
                  view.removed();
               } catch (Throwable var3) {
               }
            }
         }

         hideDialogLater();
         Minecraft mc = Minecraft.getInstance();
         if (mc != null) {
            mc.execute(() -> {
               if (mc.gui.screen() instanceof StealthCursorScreen) {
                  suppressCursorRemoved = true;
                  mc.gui.setScreen(null);
                  suppressCursorRemoved = false;
               }
            });
         }
      }
   }

   private static void hideDialogLater() {
      SwingUtilities.invokeLater(() -> {
         if (canvasPanel != null) {
            canvasPanel.setCursor(Cursor.getDefaultCursor());
         }

         if (dialog != null) {
            dialog.setVisible(false);
         }
      });
   }

   static void onCursorScreenRemoved() {
      if (!suppressCursorRemoved) {
         if (open) {
            open = false;
            draggingWindow = false;
            resizeEdge = 0;
            inputQueue.clear();
            hideDialogLater();
         }
      }
   }

   public static synchronized void shutdown() {
      open = false;
      draggingWindow = false;
      resizeEdge = 0;
      inputQueue.clear();
      ScheduledExecutorService ex = renderExec;
      renderExec = null;
      if (ex != null) {
         ex.shutdownNow();
      }

      SwingUtilities.invokeLater(() -> {
         if (dialog != null) {
            dialog.dispose();
            dialog = null;
            canvasPanel = null;
            wdaVerified = false;
         }
      });
   }

   private static void applyOpacitySafe(JDialog d, float alpha) {
      try {
         d.setOpacity(alpha);
      } catch (Throwable var3) {
      }
   }

   private static int toLogicalX(int sx) {
      int pw = canvasPanel != null ? Math.max(1, canvasPanel.getWidth()) : Math.max(1, winW);
      return (int)Math.round((double)sx * logicalW / pw);
   }

   private static int toLogicalY(int sy) {
      int ph = canvasPanel != null ? Math.max(1, canvasPanel.getHeight()) : Math.max(1, winH);
      return (int)Math.round((double)sy * logicalH / ph);
   }

   private static int hitTestResizeEdge(int x, int y, int w, int h) {
      if (w <= 0 || h <= 0) {
         return 0;
      }

      if (x >= w - 14 && y >= h - 14) {
         return 10;
      }

      int edge = 0;
      if (y < 7) {
         edge |= 1;
      } else if (y >= h - 7) {
         edge |= 2;
      }

      if (x < 7) {
         edge |= 4;
      } else if (x >= w - 7) {
         edge |= 8;
      }

      return edge;
   }

   private static Cursor cursorForEdge(int edge) {
      return switch (edge) {
         case 1 -> Cursor.getPredefinedCursor(8);
         case 2 -> Cursor.getPredefinedCursor(9);
         default -> Cursor.getDefaultCursor();
         case 4 -> Cursor.getPredefinedCursor(10);
         case 5 -> Cursor.getPredefinedCursor(6);
         case 6 -> Cursor.getPredefinedCursor(4);
         case 8 -> Cursor.getPredefinedCursor(11);
         case 9 -> Cursor.getPredefinedCursor(7);
         case 10 -> Cursor.getPredefinedCursor(5);
      };
   }

   private static void ensureBuilt() {
      if (dialog == null) {
         Rectangle b = resolveInitialBounds();
         winW = b.width;
         winH = b.height;
         logicalW = computeLogicalW(winW);
         logicalH = computeLogicalH(winH);
         metricsInitialized = true;
         dialog = new JDialog();
         dialog.setTitle("AIHelper-StealthOverlay-v1");
         dialog.setUndecorated(true);
         dialog.setAlwaysOnTop(true);
         dialog.setFocusableWindowState(true);
         dialog.setBackground(new Color(14, 17, 23));
         dialog.setBounds(b);
         dialog.addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
               StealthOverlay.close();
            }
         });
         canvasPanel = new JPanel(true) {
            protected void paintComponent(Graphics g) {
               BufferedImage frame = StealthOverlay.latestFrame;
               Graphics2D g2 = (Graphics2D)g;
               if (frame != null) {
                  g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                  g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
                  g2.drawImage(frame, 0, 0, this.getWidth(), this.getHeight(), null);
               } else {
                  g2.setColor(new Color(14, 17, 23));
                  g2.fillRect(0, 0, this.getWidth(), this.getHeight());
               }
            }
         };
         canvasPanel.setBackground(new Color(14, 17, 23));
         canvasPanel.setOpaque(true);
         canvasPanel.setFocusable(true);
         canvasPanel.setFocusTraversalKeysEnabled(false);
         MouseAdapter mouse = new MouseAdapter() {
            public void mouseMoved(MouseEvent e) {
               int edge = StealthOverlay.hitTestResizeEdge(e.getX(), e.getY(), StealthOverlay.canvasPanel.getWidth(), StealthOverlay.canvasPanel.getHeight());
               StealthOverlay.canvasPanel.setCursor(StealthOverlay.cursorForEdge(edge));
               StealthOverlay.mouseX = StealthOverlay.toLogicalX(e.getX());
               StealthOverlay.mouseY = StealthOverlay.toLogicalY(e.getY());
               StealthOverlay.markActive();
            }

            public void mouseExited(MouseEvent e) {
               if (!StealthOverlay.draggingWindow && StealthOverlay.resizeEdge == 0) {
                  StealthOverlay.canvasPanel.setCursor(Cursor.getDefaultCursor());
                  StealthOverlay.mouseX = -100;
                  StealthOverlay.mouseY = -100;
                  StealthOverlay.markActive();
               }
            }

            public void mousePressed(MouseEvent e) {
               StealthOverlay.canvasPanel.requestFocusInWindow();
               int btn = e.getButton() == 3 ? 1 : (e.getButton() == 1 ? 0 : -1);
               if (btn == 0) {
                  int edge = StealthOverlay.hitTestResizeEdge(e.getX(), e.getY(), StealthOverlay.canvasPanel.getWidth(), StealthOverlay.canvasPanel.getHeight());
                  if (edge != 0) {
                     StealthOverlay.resizeEdge = edge;
                     StealthOverlay.resizeStartScreen = e.getLocationOnScreen();
                     StealthOverlay.resizeStartBounds = StealthOverlay.dialog.getBounds();
                     StealthOverlay.canvasPanel.setCursor(StealthOverlay.cursorForEdge(edge));
                     return;
                  }
               }

               int lx = StealthOverlay.toLogicalX(e.getX());
               int ly = StealthOverlay.toLogicalY(e.getY());
               StealthOverlay.mouseX = lx;
               StealthOverlay.mouseY = ly;
               StealthOverlay.markActive();
               if (btn == 0 && StealthOverlay.view != null && StealthOverlay.view.isHeaderDragArea(lx, ly)) {
                  StealthOverlay.draggingWindow = true;
                  StealthOverlay.dragOffset = e.getPoint();
               } else {
                  if (btn >= 0) {
                     StealthOverlay.inputQueue.offer((Runnable)() -> {
                        StealthOverlay.view.mouseClicked(lx, ly, btn);
                        StealthOverlay.markActive();
                     });
                  }
               }
            }

            public void mouseDragged(MouseEvent e) {
               if (StealthOverlay.resizeEdge != 0 && StealthOverlay.resizeStartBounds != null && StealthOverlay.resizeStartScreen != null) {
                  Point loc = e.getLocationOnScreen();
                  int dx = loc.x - StealthOverlay.resizeStartScreen.x;
                  int dy = loc.y - StealthOverlay.resizeStartScreen.y;
                  Rectangle vbounds = StealthOverlay.virtualBounds();
                  int maxW = Math.max(450, vbounds.width - 16);
                  int maxH = Math.max(290, vbounds.height - 16);
                  int nx = StealthOverlay.resizeStartBounds.x;
                  int ny = StealthOverlay.resizeStartBounds.y;
                  int nw = StealthOverlay.resizeStartBounds.width;
                  int nh = StealthOverlay.resizeStartBounds.height;
                  if ((StealthOverlay.resizeEdge & 8) != 0) {
                     nw = Math.max(450, Math.min(maxW, StealthOverlay.resizeStartBounds.width + dx));
                  } else if ((StealthOverlay.resizeEdge & 4) != 0) {
                     int right = StealthOverlay.resizeStartBounds.x + StealthOverlay.resizeStartBounds.width;
                     nw = Math.max(450, Math.min(maxW, StealthOverlay.resizeStartBounds.width - dx));
                     nx = right - nw;
                  }

                  if ((StealthOverlay.resizeEdge & 2) != 0) {
                     nh = Math.max(290, Math.min(maxH, StealthOverlay.resizeStartBounds.height + dy));
                  } else if ((StealthOverlay.resizeEdge & 1) != 0) {
                     int bottom = StealthOverlay.resizeStartBounds.y + StealthOverlay.resizeStartBounds.height;
                     nh = Math.max(290, Math.min(maxH, StealthOverlay.resizeStartBounds.height - dy));
                     ny = bottom - nh;
                  }

                  StealthOverlay.dialog.setBounds(nx, ny, nw, nh);
                  StealthOverlay.winW = nw;
                  StealthOverlay.winH = nh;
                  StealthOverlay.logicalW = StealthOverlay.computeLogicalW(nw);
                  StealthOverlay.logicalH = StealthOverlay.computeLogicalH(nh);
                  StealthOverlay.markActive();
               } else if (StealthOverlay.draggingWindow && StealthOverlay.dragOffset != null) {
                  Point loc = e.getLocationOnScreen();
                  StealthOverlay.dialog.setLocation(loc.x - StealthOverlay.dragOffset.x, loc.y - StealthOverlay.dragOffset.y);
               } else {
                  int lx = StealthOverlay.toLogicalX(e.getX());
                  int ly = StealthOverlay.toLogicalY(e.getY());
                  StealthOverlay.mouseX = lx;
                  StealthOverlay.mouseY = ly;
                  StealthOverlay.markActive();
                  StealthOverlay.inputQueue.offer((Runnable)() -> StealthOverlay.view.mouseDragged(ly));
               }
            }

            public void mouseReleased(MouseEvent e) {
               if (StealthOverlay.resizeEdge == 0 && !StealthOverlay.draggingWindow) {
                  StealthOverlay.markActive();
                  StealthOverlay.inputQueue.offer((Runnable)() -> StealthOverlay.view.mouseReleased());
               } else {
                  StealthOverlay.resizeEdge = 0;
                  StealthOverlay.draggingWindow = false;
                  StealthOverlay.resizeStartScreen = null;
                  StealthOverlay.resizeStartBounds = null;
                  StealthOverlay.saveWindowBounds();
                  int edge = StealthOverlay.hitTestResizeEdge(e.getX(), e.getY(), StealthOverlay.canvasPanel.getWidth(), StealthOverlay.canvasPanel.getHeight());
                  StealthOverlay.canvasPanel.setCursor(StealthOverlay.cursorForEdge(edge));
                  StealthOverlay.markActive();
               }
            }

            public void mouseWheelMoved(MouseWheelEvent e) {
               double vertical = -e.getPreciseWheelRotation();
               StealthOverlay.markActive();
               StealthOverlay.inputQueue.offer((Runnable)() -> {
                  StealthOverlay.view.mouseScrolled(vertical);
                  StealthOverlay.markActive();
               });
            }
         };
         canvasPanel.addMouseListener(mouse);
         canvasPanel.addMouseMotionListener(mouse);
         canvasPanel.addMouseWheelListener(mouse);
         canvasPanel.addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) {
               int code = e.getKeyCode();
               if (code == 33) {
                  StealthOverlay.pageUpDown = true;
               }

               if (code == 34) {
                  StealthOverlay.pageDownDown = true;
               }

               boolean ctrl = e.isControlDown();
               boolean shift = e.isShiftDown();
               int glfw = StealthOverlay.awtToGlfw(code, e.getKeyLocation());
               boolean isEsc = code == 27;
               boolean comboRestore = StealthOverlay.matchesRestoreKey(glfw);
               StealthOverlay.markActive();
               StealthOverlay.inputQueue.offer((Runnable)() -> {
                  if (StealthOverlay.view.isBinding()) {
                     StealthOverlay.view.keyPressed(glfw, isEsc, false);
                     StealthOverlay.markActive();
                  } else if (isEsc) {
                     if (StealthOverlay.view.focusedInput() != null) {
                        StealthOverlay.view.clearFocus();
                     } else {
                        StealthOverlay.close();
                     }

                     StealthOverlay.markActive();
                  } else if (StealthOverlay.view.focusedInput() == null && glfw > 0 && StealthOverlay.matchesOpenKey(glfw)) {
                     StealthOverlay.close();
                  } else if (StealthOverlay.view.focusedInput() == null && comboRestore) {
                     StealthOverlay.close();
                  } else {
                     if (StealthOverlay.view.focusedInput() != null) {
                        if (code == 10) {
                           StealthOverlay.view.keyPressed(257, false, false);
                           StealthOverlay.markActive();
                           return;
                        }

                        StealthOverlay.view.onAwtKey(code, ctrl, shift);
                        StealthOverlay.markActive();
                     }
                  }
               });
            }

            public void keyReleased(KeyEvent e) {
               int code = e.getKeyCode();
               if (code == 33) {
                  StealthOverlay.pageUpDown = false;
               }

               if (code == 34) {
                  StealthOverlay.pageDownDown = false;
               }
            }

            public void keyTyped(KeyEvent e) {
               if (!e.isControlDown() && !e.isAltDown()) {
                  char ch = e.getKeyChar();
                  if (ch != '\uffff' && ch >= ' ' && ch != 127) {
                     StealthOverlay.markActive();
                     StealthOverlay.inputQueue.offer((Runnable)() -> {
                        StealthOverlay.view.charTyped(ch);
                        StealthOverlay.markActive();
                     });
                  }
               }
            }
         });
         dialog.setContentPane(canvasPanel);
      }
   }

   private static boolean matchesOpenKey(int glfw) {
      try {
         if (Keys.open == null) {
            return false;
         }

         Key k = InputConstants.getKey(Keys.open.saveString());
         return k.getType() == Type.KEYSYM && k.getValue() == glfw;
      } catch (Throwable ignored) {
         return false;
      }
   }

   private static boolean matchesRestoreKey(int glfw) {
      int rk = Config.get().restore_key;
      return rk <= 0 ? pageUpDown && pageDownDown : glfw > 0 && glfw == rk;
   }

   private static int awtToGlfw(int code, int loc) {
      if (code >= 65 && code <= 90) {
         return code;
      }

      if (code >= 48 && code <= 57) {
         return code;
      }

      if (code >= 112 && code <= 123) {
         return 290 + (code - 112);
      }

      return switch (code) {
         case 8 -> 259;
         case 9 -> 258;
         case 10 -> loc == 4 ? 335 : 257;
         case 16 -> loc == 3 ? 344 : 340;
         case 17 -> loc == 3 ? 345 : 341;
         case 18 -> loc == 3 ? 346 : 342;
         case 19 -> 284;
         case 20 -> 280;
         case 27 -> 256;
         case 32 -> 32;
         case 33 -> 266;
         case 34 -> 267;
         case 35 -> 269;
         case 36 -> 268;
         case 37 -> 263;
         case 38 -> 265;
         case 39 -> 262;
         case 40 -> 264;
         case 44 -> 44;
         case 45 -> 45;
         case 46 -> 46;
         case 47 -> 47;
         case 59 -> 59;
         case 61 -> 61;
         case 91 -> 91;
         case 92 -> 92;
         case 93 -> 93;
         case 127 -> 261;
         case 144 -> 282;
         case 145 -> 281;
         case 155 -> 260;
         case 192 -> 96;
         case 222 -> 39;
         default -> -1;
      };
   }

   private static final class GraphicsEnvironmentSafe {
      static boolean isHeadless() {
         return GraphicsEnvironment.isHeadless();
      }
   }
}
