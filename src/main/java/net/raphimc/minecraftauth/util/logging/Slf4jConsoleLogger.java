package net.raphimc.minecraftauth.util.logging;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** MinecraftAuth's default logger, on Minecraft's log4j (Gale has no slf4j); the class name is kept for MinecraftAuth. */
public class Slf4jConsoleLogger implements ILogger {
   private final Logger logger;

   public Slf4jConsoleLogger() {
      this(LogManager.getLogger("MinecraftAuth"));
   }

   public Slf4jConsoleLogger(Logger logger) {
      this.logger = logger;
   }

   @Override
   public void info(String message) {
      this.logger.info(message);
   }

   @Override
   public void warn(String message) {
      this.logger.warn(message);
   }

   @Override
   public void error(String message) {
      this.logger.error(message);
   }
}
