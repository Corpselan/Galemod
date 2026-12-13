package net.raphimc.minecraftauth.util;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECKey;
import java.util.Arrays;
import java.util.Base64;
import org.jetbrains.annotations.ApiStatus.Internal;

/**
 * MinecraftAuth's JWT helpers on the JDK alone (Gale has no jjwt): ES256 signatures in the JWS (r||s) form, as Xbox
 * Live wants them on Java 8 (which has no "SHA256withECDSAinP1363Format"), and signed-JWT parsing (ES256 / ES384, used
 * by the Bedrock chain).
 */
@Internal
public class JwtUtil {
   private static final Gson GSON = new Gson();

   public static JwtUtil.Jwt parseSignedJwt(String jwt, PublicKey publicKey) {
      String[] parts = jwt.split("\\.");
      if (parts.length != 3) {
         throw new IllegalArgumentException("Not a signed JWT");
      }

      Base64.Decoder decoder = Base64.getUrlDecoder();
      JsonObject header = new JsonParser().parse(new String(decoder.decode(parts[0]), StandardCharsets.UTF_8)).getAsJsonObject();
      String alg = header.has("alg") ? header.get("alg").getAsString() : "";
      String algorithm;
      int size;
      if (alg.equals("ES256")) {
         algorithm = "SHA256withECDSA";
         size = 32;
      } else if (alg.equals("ES384")) {
         algorithm = "SHA384withECDSA";
         size = 48;
      } else {
         throw new IllegalArgumentException("Unsupported JWT algorithm " + alg);
      }

      try {
         Signature verifier = Signature.getInstance(algorithm);
         verifier.initVerify(publicKey);
         verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
         if (!verifier.verify(rawToDer(decoder.decode(parts[2]), size))) {
            throw new SecurityException("JWT signature does not match");
         }
      } catch (SecurityException e) {
         throw e;
      } catch (Exception e) {
         throw new SecurityException("Could not verify JWT", e);
      }

      final JsonObject payload = new JsonParser().parse(new String(decoder.decode(parts[1]), StandardCharsets.UTF_8)).getAsJsonObject();
      long now = System.currentTimeMillis() / 1000L;
      if (payload.has("exp") && payload.get("exp").getAsLong() + 60L < now) {
         throw new SecurityException("JWT expired");
      }

      if (payload.has("nbf") && payload.get("nbf").getAsLong() - 60L > now) {
         throw new SecurityException("JWT not valid yet");
      }

      return new JwtUtil.Jwt() {
         @Override
         public <T> T getClaim(String claimName, Class<T> requiredType) {
            JsonElement value = payload.get(claimName);
            return value == null || value.isJsonNull() ? null : GSON.fromJson(value, requiredType);
         }
      };
   }

   public static byte[] signES256(PrivateKey privateKey, byte[] data) {
      try {
         Signature signer = Signature.getInstance("SHA256withECDSA");
         signer.initSign(privateKey);
         signer.update(data);
         int size = privateKey instanceof ECKey ? (((ECKey)privateKey).getParams().getCurve().getField().getFieldSize() + 7) / 8 : 32;
         return derToRaw(signer.sign(), size);
      } catch (Exception e) {
         throw new RuntimeException("Could not sign with ES256", e);
      }
   }

   /** DER (SEQUENCE of two INTEGERs) to r||s, each left-padded to size bytes. */
   static byte[] derToRaw(byte[] der, int size) {
      int offset = 2;
      if ((der[1] & 0x80) != 0) {
         offset = 2 + (der[1] & 0x7F);
      }

      byte[] out = new byte[size * 2];
      for (int i = 0; i < 2; i++) {
         if (der[offset] != 0x02) {
            throw new IllegalArgumentException("Bad DER signature");
         }

         int length = der[offset + 1] & 0xFF;
         int start = offset + 2;
         byte[] unsigned = new BigInteger(1, Arrays.copyOfRange(der, start, start + length)).toByteArray();
         int skip = unsigned.length > size ? unsigned.length - size : 0;
         int count = unsigned.length - skip;
         System.arraycopy(unsigned, skip, out, i * size + (size - count), count);
         offset = start + length;
      }

      return out;
   }

   /** r||s to DER. */
   static byte[] rawToDer(byte[] raw, int size) {
      byte[] r = new BigInteger(1, Arrays.copyOfRange(raw, 0, size)).toByteArray();
      byte[] s = new BigInteger(1, Arrays.copyOfRange(raw, size, size * 2)).toByteArray();
      int body = 2 + r.length + 2 + s.length;
      byte[] lengthBytes = body < 128 ? new byte[]{(byte)body} : new byte[]{(byte)0x81, (byte)body};
      byte[] der = new byte[1 + lengthBytes.length + body];
      int i = 0;
      der[i++] = 0x30;
      for (byte b : lengthBytes) {
         der[i++] = b;
      }

      der[i++] = 0x02;
      der[i++] = (byte)r.length;
      System.arraycopy(r, 0, der, i, r.length);
      i += r.length;
      der[i++] = 0x02;
      der[i++] = (byte)s.length;
      System.arraycopy(s, 0, der, i, s.length);
      return der;
   }

   public interface Jwt {
      <T> T getClaim(String str, Class<T> clazz);
   }
}
