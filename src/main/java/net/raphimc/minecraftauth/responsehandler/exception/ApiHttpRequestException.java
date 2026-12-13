package net.raphimc.minecraftauth.responsehandler.exception;

import net.lenni0451.commons.httpclient.HttpResponse;
import net.lenni0451.commons.httpclient.exceptions.HttpRequestException;

public class ApiHttpRequestException extends HttpRequestException {
   private final String error;
   private final String errorMessage;

   public ApiHttpRequestException(HttpResponse response, String error, String errorMessage) {
      super(response, "status: " + response.getStatusCode() + " " + response.getStatusMessage() + ", error: " + error + ", error message: " + errorMessage);
      this.error = error;
      this.errorMessage = errorMessage;
   }
   public String getError() {
      return this.error;
   }
   public String getErrorMessage() {
      return this.errorMessage;
   }
}
