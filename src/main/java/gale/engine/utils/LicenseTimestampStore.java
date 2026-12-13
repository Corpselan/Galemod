package gale.engine.utils;

/**
 * Build timestamp the original client used as a time bomb: 46 module checks only pass while
 * {@code now - timestamp <= 6 days}. The shipped jar stamped it into the first 8 bytes of logo_64x64.png; this
 * source tree has a normal PNG there (and the field started out null), so every one of those checks failed and
 * features such as AutoGapple eating or BowAimbot targeting silently never ran. Stamp the launch time instead.
 */
public class LicenseTimestampStore {
   public static byte[] timestampBytes;

   static {
      timestampBytes = now();
   }

   public static byte[] now() {
      long time = System.currentTimeMillis();
      byte[] bytes = new byte[8];
      for (int i = 7; i >= 0; i--) {
         bytes[i] = (byte)((int)(time & 255L));
         time >>= 8;
      }

      return bytes;
   }
}
