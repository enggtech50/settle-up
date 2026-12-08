package com.techengg.settleup.security.utility;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientInfo {
  private ClientInfo() {
  }

  /** Remote address as resolved by the servlet container (honours trusted proxy headers when configured). */
  public static String ip(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

  public static String userAgent(HttpServletRequest request) {
    String ua = request.getHeader("User-Agent");

    if (ua == null) {
      return "unknown";
    }
    return ua.length() > 200 ? ua.substring(0, 200) : ua;
  }
}
