package com.smartcart.order_service.client;

import com.smartcart.order_service.exception.DownstreamServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CartServiceClientTests {

	private static final String BASE_URL = "http://cart.test";

	private MockRestServiceServer server;
	private CartServiceClient cartServiceClient;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		cartServiceClient = new CartServiceClient(builder, BASE_URL);
	}

	@Test
	void returnsCartIncludingGuestUserAndItems() {
		UUID cartId = UUID.randomUUID();
		UUID productId = UUID.randomUUID();
		server.expect(requestTo(BASE_URL + "/api/v1/carts/" + cartId))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("""
						{
						  "id": "%s",
						  "userId": null,
						  "items": [{"productId": "%s", "quantity": 3}],
						  "createdAt": "2026-12-22T10:00:00Z",
						  "updatedAt": "2026-12-22T10:05:00Z"
						}
						""".formatted(cartId, productId), MediaType.APPLICATION_JSON));

		CartResponse cart = cartServiceClient.getCart(cartId);

		assertEquals(cartId, cart.id());
		assertNull(cart.userId());
		assertEquals(productId, cart.items().get(0).productId());
		assertEquals(3, cart.items().get(0).quantity());
		assertEquals("2026-12-22T10:00:00Z", cart.createdAt().toString());
		server.verify();
	}

	@Test
	void reportsCartNotFoundAsDownstreamHttpFailure() {
		UUID cartId = UUID.randomUUID();
		server.expect(requestTo(BASE_URL + "/api/v1/carts/" + cartId))
				.andRespond(withStatus(HttpStatus.NOT_FOUND));

		DownstreamServiceException exception = assertThrows(
				DownstreamServiceException.class,
				() -> cartServiceClient.getCart(cartId)
		);

		assertEquals("Cart Service", exception.getServiceName());
		assertEquals(DownstreamServiceException.FailureType.HTTP_ERROR, exception.getFailureType());
		assertEquals(404, exception.getStatusCode());
		server.verify();
	}

	@Test
	void reportsCartConnectionFailureExplicitly() {
		UUID cartId = UUID.randomUUID();
		server.expect(requestTo(BASE_URL + "/api/v1/carts/" + cartId))
				.andRespond(withException(new IOException("connection refused")));

		DownstreamServiceException exception = assertThrows(
				DownstreamServiceException.class,
				() -> cartServiceClient.getCart(cartId)
		);

		assertEquals(DownstreamServiceException.FailureType.CONNECTION_FAILURE, exception.getFailureType());
		assertNull(exception.getStatusCode());
		server.verify();
	}
}
