package com.carlosortiz.ecommerce.messaging;

import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.messaging.MessageHandlingException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.ExponentialBackOff;

import java.time.Duration;

@AutoConfiguration
public class ErrorHandlingAutoConfiguration {

	// Retry in place, never through retry topics: those would let an order's later events overtake the failed one
	@Bean
	DefaultErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka,
			@Value("${spring.kafka.consumer.group-id}") String group,
			@Value("${messaging.retry.initial-interval:1s}") Duration initialInterval,
			@Value("${messaging.retry.max-interval:10s}") Duration maxInterval,
			@Value("${messaging.retry.max-retries:5}") int maxRetries) {
		ExponentialBackOff backOff = new ExponentialBackOff(initialInterval.toMillis(), 2);
		backOff.setMaxInterval(maxInterval.toMillis());
		backOff.setMaxAttempts(maxRetries);
		DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka, (failed, ex) ->
				new TopicPartition(Topics.deadLetter(failed.topic(), group), failed.partition())), backOff);
		// Never retry a message the listener cannot accept, e.g. one without a required header: it blocks the events behind it
		handler.addNotRetryableExceptions(MessageHandlingException.class);
		ExponentialBackOff untilDatabaseIsBack = new ExponentialBackOff(initialInterval.toMillis(), 2);
		untilDatabaseIsBack.setMaxInterval(maxInterval.toMillis());
		handler.setBackOffFunction((failed, ex) -> isDatabaseDown(ex) ? untilDatabaseIsBack : null);
		return handler;
	}

	// Never dead-letter an event because the database is down: every event after it would fail the same way
	private static boolean isDatabaseDown(Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof DataAccessResourceFailureException || cause instanceof CannotCreateTransactionException) {
				return true;
			}
		}
		return false;
	}

}
