package com.smartcart.order_service.client;

import com.smartcart.order_service.exception.DownstreamContractException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class ProductServiceClient {

	private static final String SERVICE_NAME = "Product Service";
	private static final ParameterizedTypeReference<List<ProductCheckoutDetailsResponse>> RESPONSE_TYPE =
			new ParameterizedTypeReference<>() {
			};

	private final RestClient restClient;

	public ProductServiceClient(
			RestClient.Builder restClientBuilder,
			@Value("${smartcart.clients.product.base-url}") String baseUrl
	) {
		this.restClient = restClientBuilder.clone()
				.baseUrl(baseUrl)
				.build();
	}

	public List<ProductCheckoutDetailsResponse> getCheckoutDetails(
			ProductCheckoutDetailsRequest request
	) {
		List<ProductCheckoutDetailsResponse> details = DownstreamCall.execute(
				SERVICE_NAME,
				() -> restClient.post()
						.uri("/api/v1/products/checkout-details")
						.body(request)
						.retrieve()
						.body(RESPONSE_TYPE)
		);
		if (details == null) {
			throw new DownstreamContractException(SERVICE_NAME + " returned an empty checkout response");
		}
		return List.copyOf(details);
	}
}
