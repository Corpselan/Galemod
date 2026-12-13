package gale.engine.utils.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

/** Augustus's own sounds the port plays: the account manager's login success / failure (assets/augustus/sounds.json). */
public class ClientSounds {
   public static final String SOUND_LOGIN_SUCCESS = "engine.loginSuccessful";
   public static final String SOUND_LOGIN_FAILED = "engine.loginFailed";

   public static void playSound(String sound) {
      Minecraft mc = Minecraft.getMinecraft();
      if (mc.getSoundHandler() != null) {
         mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("galemod", sound), 1.0F));
      }
   }
}
