package gale.engine.clickgui;

/** Augustus's ClickGui screen: the port shows its settings in Gale's GUI, this only carries the window state settings read. */
public class ClickGuiScreen extends net.minecraft.client.gui.GuiScreen {
   private final MainClickGuiWindow mainWindow = new MainClickGuiWindow();

   public MainClickGuiWindow getMainWindow() {
      return this.mainWindow;
   }
}
