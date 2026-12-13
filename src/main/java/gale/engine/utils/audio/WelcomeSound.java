package gale.engine.utils.audio;

import gale.Gale;
import gale.module.impl.client.HUD;
import java.io.BufferedInputStream;
import java.io.InputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * "Welcome to GaleMod" (assets/galemod/sounds/engine/welcome_to_galemod.mp3) the first time the main menu opens, as
 * Augustus greeted you with its own. Played with Gale's mp3 decoder (JLayer, as the NetEase player does) at the game's
 * master volume; HUD's "Welcome sound" switches it off.
 */
public final class WelcomeSound {
   private static final String FILE = "/assets/galemod/sounds/engine/welcome_to_galemod.mp3";
   private static boolean played;

   private WelcomeSound() {
   }

   public static void install() {
      MinecraftForge.EVENT_BUS.register(new WelcomeSound());
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent event) {
      if (played || !(event.gui instanceof GuiMainMenu)) {
         return;
      }

      played = true;
      HUD hud = Gale.modules().get(HUD.class);
      if (hud != null && !hud.welcomeSound.get()) {
         return;
      }

      float volume = Minecraft.getMinecraft().gameSettings.getSoundLevel(SoundCategory.MASTER);
      if (volume > 0.0F) {
         Thread thread = new Thread(() -> play(volume), "Gale welcome sound");
         thread.setDaemon(true);
         thread.start();
      }
   }

   public static boolean hasPlayed() {
      return played;
   }

   /** How long the file is, decoded (for the tests); -1 if it cannot be read. */
   public static long decodedMillis() {
      try (InputStream in = WelcomeSound.class.getResourceAsStream(FILE)) {
         if (in == null) {
            return -1L;
         }

         Bitstream bitstream = new Bitstream(new BufferedInputStream(in));
         Decoder decoder = new Decoder();
         float ms = 0.0F;
         Header header;
         while ((header = bitstream.readFrame()) != null) {
            decoder.decodeFrame(header, bitstream);
            ms += header.ms_per_frame();
            bitstream.closeFrame();
         }

         return (long)ms;
      } catch (Exception e) {
         return -1L;
      }
   }

   /** Decodes and plays the whole file (on its own thread). */
   static void play(float volume) {
      SourceDataLine line = null;
      try (InputStream in = WelcomeSound.class.getResourceAsStream(FILE)) {
         if (in == null) {
            return;
         }

         Bitstream bitstream = new Bitstream(new BufferedInputStream(in));
         Decoder decoder = new Decoder();
         Header header;
         while ((header = bitstream.readFrame()) != null) {
            SampleBuffer samples;
            try {
               samples = (SampleBuffer)decoder.decodeFrame(header, bitstream);
            } catch (Exception e) {
               bitstream.closeFrame();
               continue;
            }

            int channels = Math.max(1, samples.getChannelCount());
            if (line == null) {
               AudioFormat format = new AudioFormat((float)header.frequency(), 16, channels, true, false);
               line = AudioSystem.getSourceDataLine(format);
               line.open(format);
               line.start();
            }

            int length = samples.getBufferLength();
            short[] pcm = samples.getBuffer();
            byte[] data = new byte[length * 2];
            for (int i = 0; i < length; i++) {
               int s = (int)((float)pcm[i] * volume);
               data[i * 2] = (byte)s;
               data[i * 2 + 1] = (byte)(s >> 8);
            }

            line.write(data, 0, data.length);
            bitstream.closeFrame();
         }

         if (line != null) {
            line.drain();
         }
      } catch (Throwable t) {
         Gale.LOG.warn("[Engine] the welcome sound could not play", t);
      } finally {
         if (line != null) {
            line.close();
         }
      }
   }
}
