package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketThreadUtil;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.util.IThreadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's READ packet event: when a packet is handled on the game thread; cancelling drops it as vanilla does. */
@Mixin(PacketThreadUtil.class)
public abstract class MixinPacketThreadUtil {
   @Inject(method = "checkThreadAndEnqueue", at = @At("HEAD"))
   private static void gale$read(Packet packet, INetHandler handler, IThreadListener scheduler, CallbackInfo ci) {
      if (scheduler.isCallingFromMinecraftThread() && EngineHooks.onReadPacket(packet)) {
         throw ThreadQuickExitException.INSTANCE;
      }
   }
}
