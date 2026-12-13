package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Entity server positions from movement packets (network thread), and the position the server was last told. */
@Mixin(NetworkManager.class)
public abstract class MixinNetworkManager {
   @Shadow
   @Final
   private EnumPacketDirection direction;

   @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;)V", at = @At("HEAD"))
   private void gale$read(ChannelHandlerContext ctx, Packet packet, CallbackInfo ci) {
      EngineHooks.onNettyRead(packet, this.direction);
   }

   @Inject(method = "sendPacket(Lnet/minecraft/network/Packet;)V", at = @At("HEAD"))
   private void gale$leaving(Packet packet, CallbackInfo ci) {
      EngineHooks.onPacketLeaving(packet);
   }
}
