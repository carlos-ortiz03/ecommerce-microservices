package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration(proxyBeanMethods = false)
public class KafkaTopicConfig {

	// A service declares only the topics it publishes to, which includes its own dead-letter topics
	@Bean
	NewTopic stockTopic() {
		return TopicBuilder.name(Topics.STOCK).partitions(Topics.PARTITIONS).replicas(1).build();
	}

	@Bean
	KafkaAdmin.NewTopics deadLetterTopics(@Value("${spring.kafka.consumer.group-id}") String group) {
		return new KafkaAdmin.NewTopics(
				deadLetter(Topics.ORDERS, group),
				deadLetter(Topics.PAYMENTS, group));
	}

	private static NewTopic deadLetter(String topic, String group) {
		return TopicBuilder.name(Topics.deadLetter(topic, group)).partitions(Topics.PARTITIONS).replicas(1).build();
	}

}
