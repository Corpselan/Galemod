package net.raphimc.minecraftauth.util;


public enum OAuthEnvironment {
   LIVE("https://login.live.com/", "oauth20_connect.srf", "oauth20_authorize.srf", "oauth20_token.srf", "oauth20_desktop.srf"),
   MICROSOFT_ONLINE_COMMON("https://login.microsoftonline.com/common/oauth2/", "v2.0/devicecode", "v2.0/authorize", "v2.0/token", "nativeclient"),
   MICROSOFT_ONLINE_CONSUMERS("https://login.microsoftonline.com/consumers/oauth2/", "v2.0/devicecode", "v2.0/authorize", "v2.0/token", "nativeclient");

   private final String baseUrl;
   private final String deviceCodePath;
   private final String authorizePath;
   private final String tokenPath;
   private final String nativeClientPath;

   public String getDeviceCodeUrl() {
      return this.baseUrl + this.deviceCodePath;
   }

   public String getAuthorizeUrl() {
      return this.baseUrl + this.authorizePath;
   }

   public String getTokenUrl() {
      return this.baseUrl + this.tokenPath;
   }

   public String getNativeClientUrl() {
      return this.baseUrl + this.nativeClientPath;
   }
   public String getBaseUrl() {
      return this.baseUrl;
   }
   public String getDeviceCodePath() {
      return this.deviceCodePath;
   }
   public String getAuthorizePath() {
      return this.authorizePath;
   }
   public String getTokenPath() {
      return this.tokenPath;
   }
   public String getNativeClientPath() {
      return this.nativeClientPath;
   }
   private OAuthEnvironment(String baseUrl, String deviceCodePath, String authorizePath, String tokenPath, String nativeClientPath) {
      this.baseUrl = baseUrl;
      this.deviceCodePath = deviceCodePath;
      this.authorizePath = authorizePath;
      this.tokenPath = tokenPath;
      this.nativeClientPath = nativeClientPath;
   }
}
