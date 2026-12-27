package local.evohelper;

public interface UiCanvas {
   void fill(int var1, int var2, int var3, int var4, int var5);

   void text(String var1, int var2, int var3, int var4);

   void enableScissor(int var1, int var2, int var3, int var4);

   void disableScissor();

   default void nextStratum() {
   }

   int width(String var1);

   String plainSubstrByWidth(String var1, int var2);

   String getClipboard();

   void setClipboard(String var1);

   default void rounded(int x, int y, int w, int h, int argb) {
      this.fill(x + 2, y, x + w - 2, y + 1, argb);
      this.fill(x + 1, y + 1, x + w - 1, y + 2, argb);
      this.fill(x, y + 2, x + w, y + h - 2, argb);
      this.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, argb);
      this.fill(x + 2, y + h - 1, x + w - 2, y + h, argb);
   }

   default void roundedOutline(int x, int y, int w, int h, int argb) {
      this.fill(x + 2, y, x + w - 2, y + 1, argb);
      this.fill(x + 2, y + h - 1, x + w - 2, y + h, argb);
      this.fill(x, y + 2, x + 1, y + h - 2, argb);
      this.fill(x + w - 1, y + 2, x + w, y + h - 2, argb);
   }

   default void fillGradient(int x, int y, int w, int h, int topArgb, int bottomArgb) {
      int mid = Math.max(1, h / 2);
      this.fill(x, y, x + w, y + mid, topArgb);
      this.fill(x, y + mid, x + w, y + h, bottomArgb);
   }
}
