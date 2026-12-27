package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
public class KafkaTopicConfig {

	// A service declares only the topic it publishes to
	@Bean
	NewTopic paymentsTopic() {
		return TopicBuilder.name(Topics.PAYMENTS).partitions(Topics.PARTITIONS).replicas(1).build();
	}

}
