package com.carlosortiz.ecommerce.payment;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.carlosortiz.ecommerce.payment.repository.PaymentRepository;
import com.carlosortiz.ecommerce.payment.service.PaymentService;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

public class PaymentSteps {

	private final UUID orderId = UUID.randomUUID();

	private final PaymentService service;

	private final PaymentRepository payments;

	private final RecordingPaymentProvider provider;

	private final KafkaTemplate<String, Object> kafka;

	private final ConsumerFactory<?, ?> consumers;

	private final BigDecimal declineAbove;

	private final JdbcClient jdbc;

	private StockReserved event;

	public PaymentSteps(PaymentService service, PaymentRepository payments, RecordingPaymentProvider provider,
			KafkaTemplate<String, Object> kafka, ConsumerFactory<?, ?> consumers, JdbcClient jdbc,
			@Value("${payment.fake-provider.decline-above}") BigDecimal declineAbove) {
		this.service = service;
		this.payments = payments;
		this.provider = provider;
		this.kafka = kafka;
		this.consumers = consumers;
		this.jdbc = jdbc;
		this.declineAbove = declineAbove;
	}

	@Given("the provider declines amounts above {bigdecimal}")
	public void providerDeclinesAbove(BigDecimal limit) {
		assertThat(declineAbove).isEqualByComparingTo(limit);
	}

	@When("stock is reserved for an order of {bigdecimal}")
	public void stockIsReserved(BigDecimal total) {
		event = new StockReserved(orderId, total);
		service.pay(event);
	}

	@Given("a payment of {bigdecimal} was started but its result was never saved")
	public void paymentWasInterrupted(BigDecimal amount) {
		payments.saveAndFlush(Payment.pending(orderId, amount));
	}

	@When("the same event is delivered again")
	public void sameEventAgain() {
		service.pay(event);
	}

	@When("the order is cancelled")
	public void orderIsCancelled() {
		service.cancel(orderId);
	}

	@Then("the result {string} is published once")
	public void resultIsPublishedOnce(String expected) {
		assertThat(publishedResults()).singleElement().isInstanceOf(
				expected.equals("SUCCEEDED") ? PaymentSucceeded.class : PaymentFailed.class);
		paymentIsStoredAs(expected);
	}

	@Then("no result is published")
	public void noResultIsPublished() {
		assertThat(publishedResults()).isEmpty();
	}

	@Then("the payment is stored as {string}")
	public void paymentIsStoredAs(String expected) {
		assertThat(payments.findById(orderId).orElseThrow().getStatus()).hasToString(expected);
	}

	@Then("the provider was asked to charge the order {int} time(s)")
	public void providerWasAskedToCharge(int times) {
		assertThat(provider.chargesFor(orderId)).hasSize(times);
	}

	@Then("{bigdecimal} was refunded {int} time(s)")
	public void wasRefunded(BigDecimal amount, int times) {
		assertThat(provider.refundsFor(orderId)).hasSize(times)
				.allSatisfy(refund -> assertThat(refund.amount()).isEqualByComparingTo(amount));
	}

	@Then("nothing was refunded")
	public void nothingWasRefunded() {
		assertThat(provider.refundsFor(orderId)).isEmpty();
	}

	@When("a stock reservation for {bigdecimal} arrives on the stock topic")
	public void stockReservationArrives(BigDecimal total) {
		kafka.send(Topics.STOCK, orderId.toString(), new StockReserved(orderId, total)).join();
	}

	@When("the cancellation arrives on the orders topic")
	public void cancellationArrives() {
		kafka.send(Topics.ORDERS, orderId.toString(), new OrderCancelled(orderId)).join();
	}

	@Then("the payment is eventually stored as {string}")
	public void paymentIsEventuallyStoredAs(String expected) {
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> paymentIsStoredAs(expected));
	}

	@Then("a successful payment of {bigdecimal} is published on the payments topic")
	public void successfulPaymentIsPublished(BigDecimal amount) {
		paymentIsEventuallyStoredAs("SUCCEEDED");
		assertThat(publishedResults()).containsExactly(new PaymentSucceeded(orderId, amount));
	}

	@When("an unreadable message {string} arrives on the stock topic")
	public void unreadableMessageArrives(String message) {
		kafka.send(Topics.STOCK, orderId.toString(), message.getBytes(StandardCharsets.UTF_8)).join();
	}

	@Then("the message {string} is moved unchanged to the dead-letter topic")
	public void messageIsDeadLettered(String message) {
		ConsumerFactory<String, String> asText = new DefaultKafkaConsumerFactory<>(
				consumers.getConfigurationProperties(), new StringDeserializer(), new StringDeserializer());
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(
				valuesFor(asText, Topics.deadLetter(Topics.STOCK, "payment-service"))).containsExactly(message));
	}

	private List<Object> publishedResults() {
		await().atMost(Duration.ofSeconds(30)).until(() -> jdbc
				.sql("SELECT count(*) FROM outbox_events WHERE record_key = :key").param("key", orderId.toString())
				.query(Long.class).single() == 0);
		return valuesFor(consumers, Topics.PAYMENTS);
	}

	private List<Object> valuesFor(ConsumerFactory<?, ?> factory, String topic) {
		List<Object> values = new ArrayList<>();
		try (Consumer<?, ?> consumer = factory.createConsumer("test-" + UUID.randomUUID(), null)) {
			List<TopicPartition> partitions = consumer.partitionsFor(topic).stream()
					.map(partition -> new TopicPartition(topic, partition.partition())).toList();
			consumer.assign(partitions);
			consumer.seekToBeginning(partitions);
			Map<TopicPartition, Long> ends = consumer.endOffsets(partitions);
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (orderId.toString().equals(received.key())) {
						values.add(received.value());
					}
				});
				return ends.entrySet().stream().allMatch(end -> consumer.position(end.getKey()) >= end.getValue());
			});
		}
		return values;
	}

}
