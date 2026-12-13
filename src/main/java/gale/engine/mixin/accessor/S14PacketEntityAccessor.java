package gale.engine.mixin.accessor;

import net.minecraft.network.play.server.S14PacketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** S14PacketEntity's entity id (protected in vanilla; Augustus added getEntityId()). */
@Mixin(S14PacketEntity.class)
public interface S14PacketEntityAccessor {
   @Accessor("entityId")
   int gale$getEntityId();
}
