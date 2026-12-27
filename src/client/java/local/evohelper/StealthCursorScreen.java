package local.evohelper;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class StealthCursorScreen extends Screen {
   public StealthCursorScreen() {
      super(Component.empty());
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.isEscape()) {
         StealthOverlay.close();
         return true;
      } else if (!Config.get().safe_mode && Keys.open != null && Keys.open.matches(event)) {
         StealthOverlay.close();
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public void removed() {
      StealthOverlay.onCursorScreenRemoved();
      super.removed();
   }
}
