package com.carlosortiz.ecommerce.stripecheckout;

import com.carlosortiz.ecommerce.payment.PaymentServiceApplication;
import com.carlosortiz.ecommerce.payment.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

@CucumberContextConfiguration
@AutoConfigureMockMvc
@SpringBootTest(classes = PaymentServiceApplication.class, properties = {
		"payment.provider=stripe",
		"payment.stripe.secret-key=sk_test_simulated",
		"payment.stripe.webhook-secret=" + StripeSpringConfiguration.WEBHOOK_SECRET,
		"payment.unfinished-check-interval=1h"})
@Import(TestcontainersConfiguration.class)
public class StripeSpringConfiguration {

	static final String WEBHOOK_SECRET = "whsec_simulated";

	static final WireMockServer STRIPE = new WireMockServer(wireMockConfig().dynamicPort().http2PlainDisabled(true));

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		STRIPE.start();
		registry.add("payment.stripe.api-base", STRIPE::baseUrl);
	}

}
