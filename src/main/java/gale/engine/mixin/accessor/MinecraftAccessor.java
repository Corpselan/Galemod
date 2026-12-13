package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.Minecraft;

/** Private Minecraft members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
   @Accessor("timer")
   net.minecraft.util.Timer gale$getTimer();

   @Accessor("leftClickCounter")
   int gale$getLeftClickCounter();

   @Accessor("leftClickCounter")
   void gale$setLeftClickCounter(int value);

   @Accessor("rightClickDelayTimer")
   int gale$getRightClickDelayTimer();

   @Accessor("rightClickDelayTimer")
   void gale$setRightClickDelayTimer(int value);

   @Invoker("clickMouse")
   void gale$invokeClickMouse();

   @Invoker("rightClickMouse")
   void gale$invokeRightClickMouse();

   @Invoker("middleClickMouse")
   void gale$invokeMiddleClickMouse();

   @Invoker("sendClickBlockToController")
   void gale$invokeSendClickBlockToController(boolean leftClick);
}
