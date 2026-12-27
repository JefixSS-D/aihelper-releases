package local.evohelper;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class EvoScreen extends Screen {
   private final Font fnt = Minecraft.getInstance().font;
   private final EvoMenuView view = new EvoMenuView(this::createBox, this::onClose, this::focusInput, false);

   public EvoScreen() {
      super(Component.literal("EvoHelper"));
   }

   static int[] themeColors() {
      return EvoMenuView.themeColors();
   }

   private UiInput createBox(String hint, int max, String value, Consumer<String> onChange) {
      EditBox b = new EditBox(this.fnt, 0, 0, 100, 10, Component.literal(hint));
      b.setMaxLength(max);
      b.setBordered(false);
      b.setHint(Component.literal(hint));
      b.setValue(value == null ? "" : value);
      b.setResponder(onChange);
      b.visible = false;
      this.addRenderableWidget(b);
      return new EvoScreen.McInput(b);
   }

   private void focusInput(UiInput u) {
      if (u == null) {
         this.setFocused(null);
      } else if (u.nativeHandle() instanceof EditBox b) {
         this.setFocused(b);
      }
   }

   protected void init() {
      this.view.init(this.width, this.height);
   }

   public void removed() {
      this.view.removed();
      super.removed();
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
      if (!DiscordGuard.isSharing()) {
         this.view.render(new EvoScreen.McCanvas(g, this.fnt), mx, my, delta, () -> super.extractRenderState(g, mx, my, delta));
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.view.mouseClicked(event.x(), event.y(), event.button())) {
         return true;
      }

      double my = event.y();
      return AuthManager.isLocked() || !(my < this.view.viewY()) && !(my >= this.view.viewY() + this.view.viewH())
         ? super.mouseClicked(event, doubleClick)
         : false;
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      return this.view.mouseDragged(event.y()) ? true : super.mouseDragged(event, dx, dy);
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      this.view.mouseReleased();
      return super.mouseReleased(event);
   }

   public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
      return this.view.mouseScrolled(vertical);
   }

   public boolean keyPressed(KeyEvent event) {
      boolean matchesOpen = Keys.open != null && Keys.open.matches(event);
      return this.view.keyPressed(event.key(), event.isEscape(), matchesOpen) ? true : super.keyPressed(event);
   }

   private static final class McCanvas implements UiCanvas {
      private final GuiGraphicsExtractor g;
      private final Font fnt;

      McCanvas(GuiGraphicsExtractor g, Font fnt) {
         this.g = g;
         this.fnt = fnt;
      }

      @Override
      public void fill(int x1, int y1, int x2, int y2, int argb) {
         this.g.fill(x1, y1, x2, y2, argb);
      }

      @Override
      public void text(String s, int x, int y, int argb) {
         this.g.text(this.fnt, s, x, y, argb, false);
      }

      @Override
      public void enableScissor(int x1, int y1, int x2, int y2) {
         this.g.enableScissor(x1, y1, x2, y2);
      }

      @Override
      public void disableScissor() {
         this.g.disableScissor();
      }

      @Override
      public void nextStratum() {
         this.g.nextStratum();
      }

      @Override
      public int width(String s) {
         return this.fnt.width(s);
      }

      @Override
      public String plainSubstrByWidth(String s, int maxWidth) {
         return this.fnt.plainSubstrByWidth(s, maxWidth);
      }

      @Override
      public String getClipboard() {
         return Minecraft.getInstance().keyboardHandler.getClipboard();
      }

      @Override
      public void setClipboard(String s) {
         Minecraft.getInstance().keyboardHandler.setClipboard(s);
      }
   }

   private static final class McInput implements UiInput {
      private final EditBox b;

      McInput(EditBox b) {
         this.b = b;
      }

      @Override
      public String getValue() {
         return this.b.getValue();
      }

      @Override
      public void setValue(String v) {
         this.b.setValue(v);
      }

      @Override
      public void setX(int x) {
         this.b.setX(x);
      }

      @Override
      public void setY(int y) {
         this.b.setY(y);
      }

      @Override
      public void setWidth(int w) {
         this.b.setWidth(w);
      }

      @Override
      public void setVisible(boolean v) {
         this.b.visible = v;
      }

      @Override
      public boolean isVisible() {
         return this.b.visible;
      }

      @Override
      public boolean isFocused() {
         return this.b.isFocused();
      }

      @Override
      public void setFocused(boolean f) {
         this.b.setFocused(f);
      }

      @Override
      public Object nativeHandle() {
         return this.b;
      }
   }
}
