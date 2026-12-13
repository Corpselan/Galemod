package gale.engine.vendor.security;

/** Augustus hashed its session token here for its own server; the port has none and only keeps a harmless value. */
public class TokenObfuscationProcessor {
   public String processToken(String token) {
      return token == null ? "" : Integer.toHexString(token.hashCode());
   }
}
