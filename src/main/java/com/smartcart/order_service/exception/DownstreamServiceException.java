package com.smartcart.order_service.exception;

public class DownstreamServiceException extends RuntimeException {

	private final String serviceName;
	private final FailureType failureType;
	private final Integer statusCode;

	public DownstreamServiceException(
			String serviceName,
			FailureType failureType,
			Integer statusCode,
			String message,
			Throwable cause
	) {
		super(message, cause);
		this.serviceName = serviceName;
		this.failureType = failureType;
		this.statusCode = statusCode;
	}

	public String getServiceName() {
		return serviceName;
	}

	public FailureType getFailureType() {
		return failureType;
	}

	public Integer getStatusCode() {
		return statusCode;
	}

	public enum FailureType {
		HTTP_ERROR,
		CONNECTION_FAILURE,
		RESPONSE_FAILURE
	}
}
