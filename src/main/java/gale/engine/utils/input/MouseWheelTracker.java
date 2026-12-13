package gale.engine.utils.input;

/** Augustus's last mouse-wheel step (its ClickGui scrolled sliders with it); Gale's GUI does that itself, so it stays 0. */
public class MouseWheelTracker {
   public int lastDelta;

   /** The wheel step of the mouse event being handled (Augustus's screens call this from handleMouseInput). */
   public int consumeDelta() {
      return org.lwjgl.input.Mouse.getEventDWheel();
   }
}
