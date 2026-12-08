package com.techengg.settleup.security.config;

import com.techengg.settleup.security.model.CurrentUser;

import java.util.Optional;

/** SPI implemented by the identity module: resolves a raw session token (from the cookie) to a user. */
public interface SessionAuthenticator {
  Optional<CurrentUser> authenticate(String rawSessionToken);
}
