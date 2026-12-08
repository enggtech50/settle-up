package com.techengg.settleup.security.filter;

import com.techengg.settleup.security.model.CurrentUser;
import com.techengg.settleup.security.store.IdempotencyStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Makes retried mutations safe. When a POST/PUT/PATCH/DELETE carries an {@code Idempotency-Key} header:
 * <ul>
 *   <li>first request: a record is reserved (unique per user+key), the request runs, and a 2xx/4xx response is stored;</li>
 *   <li>retry with the same key and same request: the stored response is replayed ({@code Idempotency-Replayed: true});</li>
 *   <li>retry while the first is still running: 409 {@code IDEMPOTENCY_IN_PROGRESS};</li>
 *   <li>same key, different request body/path: 422 {@code IDEMPOTENCY_KEY_REUSED};</li>
 *   <li>5xx responses release the reservation so the client may retry.</li>
 * </ul>
 * Creation endpoints additionally persist the key on the created record with a unique index, so even a crash
 * between commit and response storage cannot produce a duplicate financial record.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

  public static final String HEADER = "Idempotency-Key";
  private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9:_-]{8,100}$");
  private static final int MAX_BODY = 1024 * 1024;

  private final IdempotencyStore store;

  public IdempotencyFilter(IdempotencyStore store) {
    this.store = store;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String m = request.getMethod();
    boolean mutating = "POST".equals(m) || "PUT".equals(m) || "PATCH".equals(m) || "DELETE".equals(m);
    String contentType = request.getContentType();
    boolean multipart = contentType != null && contentType.toLowerCase().startsWith("multipart/");
    return !mutating || multipart || request.getHeader(HEADER) == null
      || !request.getRequestURI().startsWith("/api/v1/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    throws ServletException, IOException {
    String key = request.getHeader(HEADER);
    Optional<String> userId = currentUserId();
    if (userId.isEmpty()) {
      chain.doFilter(request, response); // unauthenticated requests are rejected downstream anyway
      return;
    }
    if (!KEY.matcher(key).matches()) {
      writeError(response, HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_INVALID",
        "Idempotency-Key must be 8-100 characters of letters, digits, ':', '_' or '-'.");
      return;
    }
    byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
    if (body.length > MAX_BODY) {
      writeError(response, HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE", "Request body is too large.");
      return;
    }
    String fingerprint = fingerprint(request.getMethod(), request.getRequestURI(), request.getQueryString(), body);
    String recordId = userId.get() + ":" + key;

    IdempotencyStore.Reservation reservation = store.reserve(recordId, fingerprint);
    switch (reservation) {
      case IdempotencyStore.Reservation.Reserved r -> {
        // proceed below
      }
      case IdempotencyStore.Reservation.InProgress p -> {
        writeError(response, HttpStatus.CONFLICT, "IDEMPOTENCY_IN_PROGRESS",
          "The original request is still being processed. Retry shortly.");
        return;
      }
      case IdempotencyStore.Reservation.Mismatch m -> {
        writeError(response, HttpStatus.UNPROCESSABLE_CONTENT, "IDEMPOTENCY_KEY_REUSED",
          "This Idempotency-Key was already used for a different request.");
        return;
      }
      case IdempotencyStore.Reservation.Completed c -> {
        response.setStatus(c.status());
        response.setHeader("Idempotency-Replayed", "true");
        if (c.contentType() != null) {
          response.setContentType(c.contentType());
        }
        if (c.body() != null) {
          response.getOutputStream().write(c.body().getBytes(StandardCharsets.UTF_8));
        }
        return;
      }
    }

    ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
    boolean completed = false;
    try {
      chain.doFilter(new CachedBodyRequest(request, body), wrapped);
      int status = wrapped.getStatus();
      if (status < 500) {
        String responseBody = new String(wrapped.getContentAsByteArray(), StandardCharsets.UTF_8);
        store.complete(recordId, status, wrapped.getContentType(), responseBody);
        completed = true;
      }
    } finally {
      if (!completed) {
        store.release(recordId);
      }
      wrapped.copyBodyToResponse();
    }
  }

  private static Optional<String> currentUserId() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
      return Optional.of(user.userId());
    }
    return Optional.empty();
  }

  static String fingerprint(String method, String uri, String query, byte[] body) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      md.update((method + " " + uri + "?" + (query == null ? "" : query) + "\n").getBytes(StandardCharsets.UTF_8));
      md.update(body);
      return HexFormat.of().formatHex(md.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void writeError(HttpServletResponse response, HttpStatus status, String code, String detail)
    throws IOException {
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getWriter().write("{\"title\":\"" + status.getReasonPhrase() + "\",\"status\":" + status.value()
      + ",\"code\":\"" + code + "\",\"detail\":\"" + detail + "\"}");
  }

  /** Request wrapper that replays the already-read body to downstream consumers. */
  static final class CachedBodyRequest extends HttpServletRequestWrapper {
    private final byte[] body;

    CachedBodyRequest(HttpServletRequest request, byte[] body) {
      super(request);
      this.body = body;
    }

    @Override
    public ServletInputStream getInputStream() {
      ByteArrayInputStream in = new ByteArrayInputStream(body);
      return new ServletInputStream() {
        @Override
        public boolean isFinished() {
          return in.available() == 0;
        }

        @Override
        public boolean isReady() {
          return true;
        }

        @Override
        public void setReadListener(ReadListener listener) {
          throw new UnsupportedOperationException();
        }

        @Override
        public int read() {
          return in.read();
        }

        @Override
        public int read(byte[] b, int off, int len) {
          return in.read(b, off, len);
        }
      };
    }

    @Override
    public BufferedReader getReader() {
      return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
    }

    @Override
    public int getContentLength() {
      return body.length;
    }

    @Override
    public long getContentLengthLong() {
      return body.length;
    }
  }
}
