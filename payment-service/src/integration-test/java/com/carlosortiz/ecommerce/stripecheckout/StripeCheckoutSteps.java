package com.carlosortiz.ecommerce.stripecheckout;

import com.carlosortiz.ecommerce.contracts.PaymentRequired;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.payment.PublishedEvents;
import com.carlosortiz.ecommerce.payment.repository.PaymentRepository;
import com.carlosortiz.ecommerce.payment.service.PaymentService;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.stripe.net.Webhook;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.github.tomakehurst.wiremock.client.WireMock.badRequest;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

public class StripeCheckoutSteps {

	private static final String SESSIONS = "/v1/checkout/sessions";

	private final WireMockServer stripe = StripeSpringConfiguration.STRIPE;

	private UUID orderId = UUID.randomUUID();

	private final String sessionId = "cs_test_" + orderId;

	private final PaymentService service;

	private final PaymentRepository payments;

	private final MockMvc http;

	private final JdbcClient jdbc;

	private final PublishedEvents events;

	private StockReserved reservation;

	private int webhookStatus;

	public StripeCheckoutSteps(PaymentService service, PaymentRepository payments, MockMvc http, JdbcClient jdbc,
			ConsumerFactory<?, ?> consumers) {
		this.service = service;
		this.payments = payments;
		this.http = http;
		this.jdbc = jdbc;
		this.events = new PublishedEvents(consumers, jdbc);
	}

	@Given("the customer has a checkout for an order of {bigdecimal}")
	public void customerHasAPaymentPage(BigDecimal total) {
		stripe.resetAll();
		stripe.stubFor(post(SESSIONS).willReturn(okJson(session("open", "unpaid"))));
		stripe.stubFor(post(SESSIONS + "/" + sessionId + "/expire").willReturn(okJson(session("expired", "unpaid"))));
		stripe.stubFor(post("/v1/refunds").willReturn(okJson("{\"id\": \"re_1\", \"object\": \"refund\"}")));
		stripeReports("open", "unpaid");
		reservation = new StockReserved(orderId, total);
		service.pay(reservation);
	}

	@When("the same stock reservation is delivered again")
	public void sameReservationAgain() {
		service.pay(reservation);
	}

	@Given("the customer pays")
	public void customerPays() {
		stripeReports("complete", "paid");
	}

	@Given("the time to pay ran out")
	public void timeToPayRanOut() {
		stripeReports("expired", "unpaid");
	}

	@Given("Stripe is down")
	public void stripeIsDown() {
		stripe.stubFor(get(SESSIONS + "/" + sessionId).willReturn(serverError()
				.withBody("{\"error\": {\"type\": \"api_error\", \"message\": \"Simulated outage\"}}")));
	}

	@When("Stripe is back and reports the payment")
	public void stripeIsBack() {
		stripeReports("complete", "paid");
	}

	@Given("the checkout was never saved")
	public void paymentPageWasNeverSaved() {
		jdbc.sql("UPDATE payments SET checkout_id = NULL WHERE order_id = :id").param("id", orderId).update();
	}

	@Given("Stripe refuses new checkouts")
	public void stripeRefusesNewPages() {
		stripe.stubFor(post(SESSIONS).willReturn(badRequest().withBody(
				"{\"error\": {\"type\": \"invalid_request_error\", \"message\": \"Simulated refusal\"}}")));
	}

	@When("stock is reserved for another order")
	public void stockIsReservedForAnotherOrder() {
		orderId = UUID.randomUUID();
		service.pay(new StockReserved(orderId, new BigDecimal("50.00")));
	}

	@Then("Stripe was not asked about the payment")
	public void stripeWasNotAsked() {
		stripe.verify(0, getRequestedFor(urlEqualTo(SESSIONS + "/" + sessionId)));
	}

	@Given("the payment was started {int} hours ago")
	public void paymentWasStartedEarlier(int hours) {
		jdbc.sql("UPDATE payments SET created_at = created_at - make_interval(hours => :hours) WHERE order_id = :id")
				.param("hours", hours).param("id", orderId).update();
	}

	@When("unfinished payments are checked")
	public void unfinishedPaymentsAreChecked() {
		service.finishUnfinished();
	}

	@When("Stripe sends the {string} webhook")
	public void stripeSendsTheWebhook(String type) throws Exception {
		send(type, StripeSpringConfiguration.WEBHOOK_SECRET, Instant.now());
	}

	@When("someone else sends the {string} webhook")
	public void someoneElseSendsTheWebhook(String type) throws Exception {
		send(type, "whsec_guessed", Instant.now());
	}

	@When("a webhook signed {int} minutes ago arrives")
	public void oldWebhookArrives(int minutes) throws Exception {
		send("checkout.session.completed", StripeSpringConfiguration.WEBHOOK_SECRET,
				Instant.now().minus(minutes, ChronoUnit.MINUTES));
	}

	@When("the order is cancelled")
	public void orderIsCancelled() {
		service.cancel(orderId);
	}

	@Then("the webhook is answered with {int}")
	public void webhookIsAnsweredWith(int status) {
		assertThat(webhookStatus).isEqualTo(status);
	}

	@Then("the published events are {string}")
	public void publishedEventsAre(String expected) {
		assertThat(events.publishedFor(orderId)).extracting(event -> event.getClass().getSimpleName())
				.containsExactly(expected.split(", "));
	}

	@Then("the payment is stored as {string}")
	public void paymentIsStoredAs(String expected) {
		assertThat(payments.findById(orderId).orElseThrow().getStatus()).hasToString(expected);
	}

	@Then("Stripe was asked for {int} checkout of {int} cents that is valid for {int} minutes")
	public void stripeWasAskedForAPaymentPage(int times, int cents, int minutes) {
		var requests = stripe.findAll(postRequestedFor(urlEqualTo(SESSIONS))
				.withHeader("Idempotency-Key", equalTo("pay-" + orderId)));
		assertThat(requests).hasSize(times);
		Map<String, String> form = Arrays.stream(requests.getFirst().getBodyAsString().split("&"))
				.map(field -> URLDecoder.decode(field, StandardCharsets.UTF_8).split("=", 2))
				.collect(Collectors.toMap(field -> field[0], field -> field[1]));
		Instant started = payments.findById(orderId).orElseThrow().getCreatedAt();
		assertThat(form).containsEntry("line_items[0][price_data][unit_amount]", String.valueOf(cents))
				.containsEntry("ui_mode", "elements")
				.containsEntry("return_url", "http://localhost:3001/orders/" + orderId + "?paid=1")
				.containsEntry("client_reference_id", orderId.toString())
				.containsEntry("allowed_payment_method_types[0]", "card")
				.containsEntry("line_items[0][price_data][currency]", "usd")
				.containsEntry("adaptive_pricing[enabled]", "false")
				.containsEntry("wallet_options[link][display]", "never")
				.containsEntry("expires_at",
						String.valueOf(started.plus(minutes, ChronoUnit.MINUTES).getEpochSecond()));
	}

	@Then("the customer gets the secret that opens the card form")
	public void customerGetsTheSecret() {
		assertThat(events.publishedFor(orderId)).contains(new PaymentRequired(orderId, sessionId + "_secret"));
	}

	@Then("the checkout was closed")
	public void paymentPageWasClosed() {
		stripe.verify(1, postRequestedFor(urlEqualTo(SESSIONS + "/" + sessionId + "/expire")));
	}

	@Then("nothing was refunded")
	public void nothingWasRefunded() {
		stripe.verify(0, postRequestedFor(urlEqualTo("/v1/refunds")));
	}

	@Then("the payment was refunded")
	public void paymentWasRefunded() {
		stripe.verify(1, postRequestedFor(urlEqualTo("/v1/refunds"))
				.withHeader("Idempotency-Key", equalTo("refund-" + orderId))
				.withRequestBody(containing("payment_intent=pi_1")));
	}

	private void stripeReports(String status, String paymentStatus) {
		stripe.stubFor(get(SESSIONS + "/" + sessionId).willReturn(okJson(session(status, paymentStatus))));
	}

	private String session(String status, String paymentStatus) {
		return """
				{"id": "%s", "object": "checkout.session", "status": "%s", "payment_status": "%s",
				 "payment_intent": "pi_1", "client_secret": "%s_secret"}
				""".formatted(sessionId, status, paymentStatus, sessionId);
	}

	private void send(String type, String secret, Instant signedAt) throws Exception {
		String body = """
				{"id": "evt_1", "object": "event", "type": "%s", "data": {"object": {"id": "%s"}}}
				""".formatted(type, sessionId);
		webhookStatus = http.perform(MockMvcRequestBuilders.post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON)
				.header("Stripe-Signature",
						Webhook.Signature.generateSignatureHeader(body, secret, signedAt.getEpochSecond()))
				.content(body)).andReturn().getResponse().getStatus();
	}

}
