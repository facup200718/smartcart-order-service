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
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProductServiceClientTests {

	private static final String BASE_URL = "http://product.test";

	private MockRestServiceServer server;
	private ProductServiceClient productServiceClient;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		productServiceClient = new ProductServiceClient(builder, BASE_URL);
	}

	@Test
	void postsProductIdsAndQuantitiesAndReturnsCheckoutDetails() {
		UUID productId = UUID.randomUUID();
		server.expect(requestTo(BASE_URL + "/api/v1/products/checkout-details"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().json("""
						{"items":[{"productId":"%s","quantity":2}]}
						""".formatted(productId)))
				.andRespond(withSuccess("""
						[{
						  "productId": "%s",
						  "name": "Wireless speaker",
						  "unitPrice": 24.9900,
						  "currency": "USD",
						  "quantity": 2,
						  "status": "ACTIVE"
						}]
						""".formatted(productId), MediaType.APPLICATION_JSON));

		List<ProductCheckoutDetailsResponse> details = productServiceClient.getCheckoutDetails(
				new ProductCheckoutDetailsRequest(
						List.of(new ProductCheckoutDetailsRequest.Item(productId, 2))
				)
		);

		assertEquals(1, details.size());
		assertEquals(productId, details.get(0).productId());
		assertEquals(new BigDecimal("24.9900"), details.get(0).unitPrice());
		assertEquals(ProductStatus.ACTIVE, details.get(0).status());
		server.verify();
	}

	@Test
	void reportsProductHttpFailureExplicitly() {
		server.expect(requestTo(BASE_URL + "/api/v1/products/checkout-details"))
				.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

		DownstreamServiceException exception = assertThrows(
				DownstreamServiceException.class,
				() -> productServiceClient.getCheckoutDetails(new ProductCheckoutDetailsRequest(List.of()))
		);

		assertEquals("Product Service", exception.getServiceName());
		assertEquals(503, exception.getStatusCode());
		assertEquals(DownstreamServiceException.FailureType.HTTP_ERROR, exception.getFailureType());
		server.verify();
	}

	@Test
	void reportsProductConnectionFailureExplicitly() {
		server.expect(requestTo(BASE_URL + "/api/v1/products/checkout-details"))
				.andRespond(withException(new IOException("connection refused")));

		DownstreamServiceException exception = assertThrows(
				DownstreamServiceException.class,
				() -> productServiceClient.getCheckoutDetails(new ProductCheckoutDetailsRequest(List.of()))
		);

		assertEquals(DownstreamServiceException.FailureType.CONNECTION_FAILURE, exception.getFailureType());
		server.verify();
	}
}
