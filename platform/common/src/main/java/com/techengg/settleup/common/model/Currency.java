package com.techengg.settleup.common.model;

/** Wire representation of an amount: integer minor units plus ISO currency code. */
public record Currency(long amountMinor, String currency) {
}
