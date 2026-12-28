package com.carlosortiz.ecommerce.observability;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.server.observation.ServerRequestObservationContext;

@AutoConfiguration
public class ObservabilityAutoConfiguration {

	// Never trace or measure actuator calls: Prometheus scrapes would bury the real requests
	@Bean
	ObservationPredicate ignoreActuatorRequests() {
		return (name, context) -> !(context instanceof ServerRequestObservationContext request
				&& request.getCarrier().getRequestURI().startsWith("/actuator"));
	}

}
