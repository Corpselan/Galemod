package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.settings.KeyBinding;

/** Private KeyBinding members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
   @Accessor("pressTime")
   int gale$getPressTime();

   @Accessor("pressTime")
   void gale$setPressTime(int value);

   @Accessor("pressed")
   void gale$setPressed(boolean value);
}
