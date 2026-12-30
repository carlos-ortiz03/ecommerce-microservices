package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.catalog.model.Product;
import com.carlosortiz.ecommerce.catalog.model.Size;
import com.carlosortiz.ecommerce.catalog.model.Style;
import com.carlosortiz.ecommerce.catalog.repository.ProductRepository;
import com.carlosortiz.ecommerce.catalog.repository.StyleRepository;
import com.carlosortiz.ecommerce.contracts.EventHeaders;
import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.StockEvent;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class StockReservationIT {

	@Autowired
	private StockService stock;

	@Autowired
	private ProductRepository products;

	@Autowired
	private StyleRepository styles;

	@Autowired
	private KafkaTemplate<String, Object> kafka;

	@Autowired
	private ConsumerFactory<?, ?> consumers;

	@Test
	void reservingTakesStockOnceEvenWhenTheEventIsRepeated() {
		UUID mug = productWithStock(5);
		OrderCreated order = order(item(mug, 2));

		assertThat(stock.reserve(order)).contains(new StockReserved(order.orderId(), order.total()));
		assertThat(stock.reserve(order)).contains(new StockReserved(order.orderId(), order.total()));

		assertThat(stockOf(mug)).isEqualTo(3);
	}

	@Test
	void orderIsRejectedAsAWholeWhenOneProductIsShort() {
		UUID mug = productWithStock(5);
		UUID pen = productWithStock(1);

		assertThat(stock.reserve(order(item(mug, 1), item(pen, 2)))).containsInstanceOf(StockRejected.class);

		assertThat(stockOf(mug)).isEqualTo(5);
		assertThat(stockOf(pen)).isEqualTo(1);
	}

	@Test
	void rejectionStaysARejectionAfterARestock() {
		UUID mug = productWithStock(0);
		OrderCreated order = order(item(mug, 1));
		assertThat(stock.reserve(order)).containsInstanceOf(StockRejected.class);

		Product restocked = products.findById(mug).orElseThrow();
		restocked.returnStock(10);
		products.saveAndFlush(restocked);

		assertThat(stock.reserve(order)).containsInstanceOf(StockRejected.class);
		assertThat(stockOf(mug)).isEqualTo(10);
	}

	@Test
	void deletedProductIsRejected() {
		assertThat(stock.reserve(order(item(UUID.randomUUID(), 1)))).containsInstanceOf(StockRejected.class);
	}

	@Test
	void releasingTwiceReturnsStockOnce() {
		UUID mug = productWithStock(5);
		OrderCreated order = order(item(mug, 2));
		stock.reserve(order);

		stock.release(order.orderId());
		stock.release(order.orderId());

		assertThat(stockOf(mug)).isEqualTo(5);
	}

	@Test
	void orderCancelledBeforeItsCreationArrivesTakesNoStock() {
		UUID mug = productWithStock(5);
		OrderCreated order = order(item(mug, 2));

		stock.release(order.orderId());

		assertThat(stock.reserve(order)).isEmpty();
		assertThat(stockOf(mug)).isEqualTo(5);
	}

	@Test
	void simultaneousOrdersNeverOversell() throws Exception {
		UUID mug = productWithStock(5);
		UUID pen = productWithStock(5);
		List<Callable<Optional<StockEvent>>> orders = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			OrderCreated order = order(item(mug, 1), item(pen, 1));
			orders.add(() -> stock.reserve(order));
		}

		int reserved = 0;
		try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
			for (Future<Optional<StockEvent>> result : pool.invokeAll(orders)) {
				if (result.get().orElseThrow() instanceof StockReserved) {
					reserved++;
				}
			}
		}

		assertThat(reserved).isEqualTo(5);
		assertThat(stockOf(mug)).isZero();
		assertThat(stockOf(pen)).isZero();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void eventsReserveStockAndGiveItBack(boolean cancelled) {
		UUID mug = productWithStock(5);
		OrderCreated order = order(item(mug, 2));

		send(Topics.ORDERS, order.orderId(), order);
		awaitStock(mug, 3);
		assertThat(stockEventFor(order.orderId())).isEqualTo(new StockReserved(order.orderId(), order.total()));

		if (cancelled) {
			send(Topics.ORDERS, order.orderId(), new OrderCancelled(order.orderId()));
		}
		else {
			send(Topics.PAYMENTS, order.orderId(), new PaymentFailed(order.orderId(), "Card declined"));
		}
		awaitStock(mug, 5);
	}

	@Test
	void repeatedEventIsAnsweredWithTheSameEventId() {
		OrderCreated order = order(item(productWithStock(5), 2));

		send(Topics.ORDERS, order.orderId(), order);
		send(Topics.ORDERS, order.orderId(), order);

		List<ConsumerRecord<?, ?>> answers = stockRecordsFor(order.orderId(), 2);
		assertThat(answers).extracting(StockReservationIT::eventIdOf)
				.hasSize(2).containsOnly(eventIdOf(answers.getFirst()));
	}

	private static String eventIdOf(ConsumerRecord<?, ?> event) {
		return new String(event.headers().lastHeader(EventHeaders.EVENT_ID).value());
	}

	private void send(String topic, UUID order, Object event) {
		kafka.send(topic, order.toString(), event).join();
	}

	private Object stockEventFor(UUID order) {
		return stockRecordsFor(order, 1).getFirst().value();
	}

	private List<ConsumerRecord<?, ?>> stockRecordsFor(UUID order, int count) {
		List<ConsumerRecord<?, ?>> events = new ArrayList<>();
		try (Consumer<?, ?> consumer = consumers.createConsumer("test-" + UUID.randomUUID(), null)) {
			consumer.subscribe(List.of(Topics.STOCK));
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (order.toString().equals(received.key())) {
						events.add(received);
					}
				});
				return events.size() >= count;
			});
		}
		return events;
	}

	private void awaitStock(UUID product, int expected) {
		await().atMost(Duration.ofSeconds(30)).until(() -> stockOf(product) == expected);
	}

	private UUID productWithStock(int quantity) {
		String sku = "STOCK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
		Style style = new Style("Shirt", null, BigDecimal.TEN);
		UUID id = style.addSize(sku, Size.M, quantity).getId();
		styles.saveAndFlush(style);
		return id;
	}

	private int stockOf(UUID product) {
		return products.findById(product).orElseThrow().getStock();
	}

	private static OrderCreated order(OrderCreated.Item... items) {
		return new OrderCreated(UUID.randomUUID(), new BigDecimal("20.00"), Arrays.asList(items));
	}

	private static OrderCreated.Item item(UUID product, int quantity) {
		return new OrderCreated.Item(product, quantity);
	}

}
