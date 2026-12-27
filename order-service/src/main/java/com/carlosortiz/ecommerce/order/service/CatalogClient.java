package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.UnknownProductException;
import com.carlosortiz.ecommerce.order.model.CatalogProduct;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class CatalogClient {

	private final RestClient client;

	private final CircuitBreaker breaker;

	// Build HTTP clients from the injected builder: RestClient.create() skips the configured timeouts
	public CatalogClient(RestClient.Builder builder, CircuitBreakerRegistry breakers,
			@Value("${catalog.base-url}") String baseUrl) {
		this.client = builder.baseUrl(baseUrl).build();
		this.breaker = breakers.circuitBreaker("catalog");
	}

	public CatalogProduct getProduct(UUID id) {
		CatalogProduct product;
		try {
			product = breaker.executeSupplier(
					() -> client.get().uri("/api/products/{id}", id).retrieve().body(CatalogProduct.class));
		}
		catch (HttpClientErrorException.NotFound ex) {
			throw new UnknownProductException(id);
		}
		catch (RestClientException | CallNotPermittedException ex) {
			throw new CatalogUnavailableException(ex);
		}
		if (product == null || product.price() == null) {
			throw new CatalogUnavailableException(null);
		}
		return product;
	}

}
