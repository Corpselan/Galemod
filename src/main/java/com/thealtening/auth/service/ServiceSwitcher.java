package com.thealtening.auth.service;

import com.mojang.authlib.yggdrasil.YggdrasilMinecraftSessionService;
import com.mojang.authlib.yggdrasil.YggdrasilUserAuthentication;
import java.net.URL;

public final class ServiceSwitcher {

   public ServiceSwitcher() {
      gale.engine.vanilla.Sessions.setStatic(YggdrasilMinecraftSessionService.class, "WHITELISTED_DOMAINS", new String[]{
         ".minecraft.net", ".mojang.com", ".thealtening.com"
      });
   }

   public AlteningServiceType switchToService(AlteningServiceType alteningServiceType) {
      try {
         String authServer = alteningServiceType.getAuthServer();
         // the URLs are what authlib reads at runtime (its BASE_URL strings are compile-time constants, inlined)
         gale.engine.vanilla.Sessions.setStatic(YggdrasilUserAuthentication.class, "ROUTE_AUTHENTICATE", new URL(authServer + "authenticate"));
         gale.engine.vanilla.Sessions.setStatic(YggdrasilUserAuthentication.class, "ROUTE_INVALIDATE", new URL(authServer + "invalidate"));
         gale.engine.vanilla.Sessions.setStatic(YggdrasilUserAuthentication.class, "ROUTE_REFRESH", new URL(authServer + "refresh"));
         gale.engine.vanilla.Sessions.setStatic(YggdrasilUserAuthentication.class, "ROUTE_VALIDATE", new URL(authServer + "validate"));
         gale.engine.vanilla.Sessions.setStatic(YggdrasilUserAuthentication.class, "ROUTE_SIGNOUT", new URL(authServer + "signout"));
         String sessionServer = alteningServiceType.getSessionServer();
         gale.engine.vanilla.Sessions.setStatic(YggdrasilMinecraftSessionService.class, "JOIN_URL", new URL(sessionServer + "session/minecraft/join"));
         gale.engine.vanilla.Sessions.setStatic(YggdrasilMinecraftSessionService.class, "CHECK_URL", new URL(sessionServer + "session/minecraft/hasJoined"));
         return alteningServiceType;
      } catch (Exception e) {
         e.printStackTrace();
         return AlteningServiceType.MOJANG;
      }
   }
}
