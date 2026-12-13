package gale.engine.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** Augustus's chat helpers, printing through Gale's chat (only you see it, with Gale's prefix plus "[Aug]"). */
public class ChatUtil {
   private static void print(String text) {
      if (Minecraft.getMinecraft().thePlayer == null) {
         return;
      }

      gale.util.ChatUtil.print("&7[Aug]&r " + text);
   }

   public static void sendPrefixedChat(String prefix, String text) {
      print(prefix + " " + text);
   }

   public static String sendFormattedChat(String prefix, String text) {
      String line = prefix + " " + text;
      print(line);
      return line;
   }

   public static IChatComponent parseChatComponent(String text) {
      return new ChatComponentText(text);
   }

   public static void sendChat3(String text) {
      print(text);
   }

   public static void sendChat(Object obj) {
      print(String.valueOf(obj));
   }

   public static void sendChat2(float f) {
      print(String.valueOf(f));
   }

   public static void sendChat4(double d) {
      print(String.valueOf(d));
   }
}
