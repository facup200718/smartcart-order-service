package com.smartcart.order_service.exception;

import java.util.Set;

public class MixedCurrencyCartException extends RuntimeException {

	private final Set<String> currencies;

	public MixedCurrencyCartException(Set<String> currencies) {
		super("A cart containing multiple currencies cannot be prepared for checkout");
		this.currencies = Set.copyOf(currencies);
	}

	public Set<String> getCurrencies() {
		return currencies;
	}
}
