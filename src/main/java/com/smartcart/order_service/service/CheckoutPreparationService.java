package com.smartcart.order_service.service;

import com.smartcart.order_service.client.CartItemResponse;
import com.smartcart.order_service.client.CartResponse;
import com.smartcart.order_service.client.CartServiceClient;
import com.smartcart.order_service.client.ProductCheckoutDetailsRequest;
import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;
import com.smartcart.order_service.client.ProductServiceClient;
import com.smartcart.order_service.client.ProductStatus;
import com.smartcart.order_service.exception.DownstreamContractException;
import com.smartcart.order_service.exception.MixedCurrencyCartException;
import com.smartcart.order_service.exception.ProductUnavailableException;
import org.springframework.stereotype.Service;

import java.util.Currency;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class CheckoutPreparationService {

	private static final String CART_SERVICE = "Cart Service";
	private static final String PRODUCT_SERVICE = "Product Service";

	private final CartServiceClient cartServiceClient;
	private final ProductServiceClient productServiceClient;

	public CheckoutPreparationService(
			CartServiceClient cartServiceClient,
			ProductServiceClient productServiceClient
	) {
		this.cartServiceClient = cartServiceClient;
		this.productServiceClient = productServiceClient;
	}

	public CheckoutPreparation prepare(UUID cartId) {
		Objects.requireNonNull(cartId, "cartId");

		CartResponse cart = cartServiceClient.getCart(cartId);
		validateCart(cartId, cart);

		ProductCheckoutDetailsRequest request = new ProductCheckoutDetailsRequest(
				cart.items().stream()
						.map(item -> new ProductCheckoutDetailsRequest.Item(item.productId(), item.quantity()))
						.toList()
		);
		List<ProductCheckoutDetailsResponse> productDetails =
				productServiceClient.getCheckoutDetails(request);

		validateProductDetails(cart.items(), productDetails);
		return new CheckoutPreparation(cart, productDetails);
	}

	private void validateCart(UUID requestedCartId, CartResponse cart) {
		if (cart.id() == null || !requestedCartId.equals(cart.id())) {
			throw new DownstreamContractException("Cart Service returned a cart with a mismatched id");
		}
		if (cart.items() == null) {
			throw new DownstreamContractException("Cart Service returned a cart without an items array");
		}
		for (CartItemResponse item : cart.items()) {
			if (item == null || item.productId() == null) {
				throw new DownstreamContractException("Cart Service returned an item without a product id");
			}
		}
	}

	private void validateProductDetails(
			List<CartItemResponse> cartItems,
			List<ProductCheckoutDetailsResponse> productDetails
	) {
		if (productDetails == null) {
			throw new DownstreamContractException("Product Service returned no checkout details");
		}
		for (ProductCheckoutDetailsResponse detail : productDetails) {
			if (detail == null || detail.productId() == null || detail.status() == null) {
				throw new DownstreamContractException(
						"Product Service returned checkout details without a product id or status"
				);
			}
		}
		if (!countCartItems(cartItems).equals(countProductDetails(productDetails))) {
			throw new DownstreamContractException(
					"Product Service checkout details do not match the requested products and quantities"
			);
		}

		for (ProductCheckoutDetailsResponse detail : productDetails) {
			if (detail.status() != ProductStatus.ACTIVE) {
				throw new ProductUnavailableException(detail.productId(), detail.status());
			}
			validateActiveProduct(detail);
		}

		Set<String> currencies = new HashSet<>();
		for (ProductCheckoutDetailsResponse detail : productDetails) {
			currencies.add(detail.currency());
		}
		if (currencies.size() > 1) {
			throw new MixedCurrencyCartException(currencies);
		}
	}

	private Map<ProductQuantity, Integer> countCartItems(List<CartItemResponse> items) {
		Map<ProductQuantity, Integer> counts = new HashMap<>();
		for (CartItemResponse item : items) {
			ProductQuantity key = new ProductQuantity(item.productId(), item.quantity());
			counts.merge(key, 1, Integer::sum);
		}
		return counts;
	}

	private Map<ProductQuantity, Integer> countProductDetails(
			List<ProductCheckoutDetailsResponse> items
	) {
		Map<ProductQuantity, Integer> counts = new HashMap<>();
		for (ProductCheckoutDetailsResponse item : items) {
			ProductQuantity key = new ProductQuantity(item.productId(), item.quantity());
			counts.merge(key, 1, Integer::sum);
		}
		return counts;
	}

	private void validateActiveProduct(ProductCheckoutDetailsResponse detail) {
		if (detail.name() == null || detail.unitPrice() == null || detail.currency() == null) {
			throw new DownstreamContractException(
					"Product Service returned incomplete details for active product " + detail.productId()
			);
		}
		try {
			Currency.getInstance(detail.currency());
		} catch (IllegalArgumentException exception) {
			throw new DownstreamContractException(
					"Product Service returned an invalid currency for product " + detail.productId()
			);
		}
	}

	private record ProductQuantity(UUID productId, int quantity) {
	}
}
