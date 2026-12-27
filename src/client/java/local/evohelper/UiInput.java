package local.evohelper;

import java.util.function.Consumer;

public interface UiInput {
   String getValue();

   void setValue(String var1);

   void setX(int var1);

   void setY(int var1);

   void setWidth(int var1);

   void setVisible(boolean var1);

   boolean isVisible();

   boolean isFocused();

   void setFocused(boolean var1);

   default boolean isVirtual() {
      return false;
   }

   default void render(UiCanvas g, boolean masked) {
   }

   default void onChar(char c) {
   }

   default boolean onKey(int awtKeyCode, boolean ctrl, boolean shift, UiCanvas clipboard) {
      return false;
   }

   default Object nativeHandle() {
      return null;
   }

   @FunctionalInterface
   interface Factory {
      UiInput create(String var1, int var2, String var3, Consumer<String> var4);
   }
}
