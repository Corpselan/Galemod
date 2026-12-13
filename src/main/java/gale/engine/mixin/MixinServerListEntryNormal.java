package gale.engine.mixin;

import gale.engine.ui.account.AccountEntry;
import gale.engine.vanilla.Sessions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Augustus's ban statistics on the server list ("Icon" style): over the server's icon, whether the account in use is
 * banned there (red), was seen not banned (green) or is unknown.
 */
@Mixin(ServerListEntryNormal.class)
public abstract class MixinServerListEntryNormal {
   private static final ResourceLocation ICON_NOT_BANNED = new ResourceLocation("galemod", "engine/pictures/true.png");
   private static final ResourceLocation ICON_BANNED = new ResourceLocation("galemod", "engine/pictures/false.png");
   private static final ResourceLocation ICON_UNKNOWN = new ResourceLocation("galemod", "engine/pictures/unknown.png");

   @Shadow
   @Final
   private ServerData server;

   @Inject(method = "drawEntry", at = @At("TAIL"))
   private void gale$banIcon(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected, CallbackInfo ci) {
      Minecraft mc = Minecraft.getMinecraft();
      AccountEntry account = Sessions.getAccountEntry(mc.getSession());
      if (account == null || this.server == null || this.server.serverIP == null) {
         return;
      }

      String ip = this.server.serverIP;
      ResourceLocation icon = account.isBannedOnServer(ip) ? ICON_BANNED : (account.isUnbannedOnServer(ip) ? ICON_NOT_BANNED : ICON_UNKNOWN);
      mc.getTextureManager().bindTexture(icon);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 0.6F);
      GlStateManager.enableBlend();
      Gui.drawModalRectWithCustomSizedTexture(x + 4, y + 4, 0.0F, 0.0F, 22, 22, 22.0F, 22.0F);
      GlStateManager.disableBlend();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }
}
