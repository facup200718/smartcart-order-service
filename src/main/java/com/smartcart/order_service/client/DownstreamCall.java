package com.smartcart.order_service.client;

import com.smartcart.order_service.exception.DownstreamServiceException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.function.Supplier;

final class DownstreamCall {

	private DownstreamCall() {
	}

	static <T> T execute(String serviceName, Supplier<T> request) {
		try {
			return request.get();
		} catch (RestClientResponseException exception) {
			throw new DownstreamServiceException(
					serviceName,
					DownstreamServiceException.FailureType.HTTP_ERROR,
					exception.getStatusCode().value(),
					serviceName + " returned HTTP " + exception.getStatusCode().value(),
					exception
			);
		} catch (ResourceAccessException exception) {
			throw new DownstreamServiceException(
					serviceName,
					DownstreamServiceException.FailureType.CONNECTION_FAILURE,
					null,
					serviceName + " connection failed",
					exception
			);
		} catch (RestClientException exception) {
			throw new DownstreamServiceException(
					serviceName,
					DownstreamServiceException.FailureType.RESPONSE_FAILURE,
					null,
					serviceName + " response could not be processed",
					exception
			);
		}
	}
}
