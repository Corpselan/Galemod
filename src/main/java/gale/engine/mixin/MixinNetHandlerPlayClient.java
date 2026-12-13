package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's SEND packet event (cancel / replace on the game thread) and the camera reset on server teleports. */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClient {
   @Shadow
   @Final
   private NetworkManager netManager;

   @Inject(method = "addToSendQueue", at = @At("HEAD"), cancellable = true)
   private void gale$send(Packet packet, CallbackInfo ci) {
      Packet out = EngineHooks.onSendPacket(packet);
      if (out == null) {
         ci.cancel();
      } else if (out != packet) {
         this.netManager.sendPacket(out);
         ci.cancel();
      }
   }

   @Inject(method = "handlePlayerPosLook", at = @At("TAIL"))
   private void gale$positionLook(S08PacketPlayerPosLook packet, CallbackInfo ci) {
      EngineHooks.onServerPositionLook(packet);
   }

   /** Augustus's partial knockback (Velocity): only the horizontal or the vertical part (game thread, after the enqueue check). */
   @Inject(method = "handleEntityVelocity", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketThreadUtil;checkThreadAndEnqueue(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V", shift = At.Shift.AFTER), cancellable = true)
   private void gale$velocity(S12PacketEntityVelocity packet, CallbackInfo ci) {
      if (gale.engine.vanilla.PacketExt.applyVelocity(packet)) {
         ci.cancel();
      }
   }

   /** Augustus's explosion knockback reset (Velocity): instead of vanilla's adding, after the explosion is shown. */
   @Inject(method = "handleExplosion", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Explosion;doExplosionB(Z)V", shift = At.Shift.AFTER), cancellable = true)
   private void gale$explosion(S27PacketExplosion packet, CallbackInfo ci) {
      if (gale.engine.vanilla.PacketExt.applyExplosion(packet)) {
         ci.cancel();
      }
   }
}
