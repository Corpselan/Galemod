package net.lenni0451.commons.httpclient.constants;


public final class RequestMethods {
   public static final String GET = "GET";
   public static final String HEAD = "HEAD";
   public static final String POST = "POST";
   public static final String PUT = "PUT";
   public static final String DELETE = "DELETE";
   public static final String CONNECT = "CONNECT";
   public static final String OPTIONS = "OPTIONS";
   public static final String TRACE = "TRACE";
   public static final String PATCH = "PATCH";
   private RequestMethods() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
