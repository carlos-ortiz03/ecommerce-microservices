package com.carlosortiz.ecommerce.payment;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@CucumberContextConfiguration
@SpringBootTest
@Import({TestcontainersConfiguration.class, RecordingPaymentProvider.class})
public class CucumberSpringConfiguration {
}
