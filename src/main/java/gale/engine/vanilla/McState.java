package gale.engine.vanilla;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/**
 * State Augustus added to Minecraft and MovementInput, kept here (there is one of each). Updated by
 * gale.engine.mixin.MixinMinecraft and MixinMovementInputFromOptions where Augustus's patched classes did.
 */
public final class McState {
   /** The screen open at the end of the previous tick (Augustus's Minecraft.previousScreen). */
   public static GuiScreen previousScreen;
   public static int ticksWithoutScreen;
   public static boolean ranMultipleTicks;
   public static int remainingTicksInFrame;
   public static int ticksLookingAtEntity;
   public static int ticksNotLookingAtEntity;
   /** The movement keys as pressed, before sneaking and modules changed them (MovementInput.rawMoveForward / Strafe). */
   public static float rawMoveForward;
   public static float rawMoveStrafe;
   /** PlayerControllerMP.timeHelper (Augustus timed its block-break and attack delays with it). */
   public static final gale.engine.utils.TimeHelper CONTROLLER_TIME_HELPER = new gale.engine.utils.TimeHelper();

   private McState() {
   }

   /** No screen open now or at the end of last tick, and in a world (Augustus's Minecraft.isNotInGui). */
   public static boolean isNotInGui(Minecraft mc) {
      return mc.currentScreen == null && previousScreen == null && mc.thePlayer != null;
   }

   public static int getTicksWithoutScreen(Minecraft mc) {
      return ticksWithoutScreen;
   }
}
