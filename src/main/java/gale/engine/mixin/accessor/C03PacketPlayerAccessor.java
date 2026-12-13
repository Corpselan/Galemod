package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.network.play.client.C03PacketPlayer;

/** Private C03PacketPlayer members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(C03PacketPlayer.class)
public interface C03PacketPlayerAccessor {
   @Accessor("onGround")
   boolean gale$getOnGround();

   @Accessor("onGround")
   void gale$setOnGround(boolean value);
}
