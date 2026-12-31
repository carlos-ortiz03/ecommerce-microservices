Feature: Paying by card with Stripe
  The customer types the card into Stripe's fields inside the shop. Stripe reports the result later through a signed webhook.

  Background:
    Given the customer has a card payment for an order of 50.00

  Scenario: The customer gets one payment to pay
    When the same stock reservation is delivered again
    Then the published events are "PaymentRequired"
    And the customer gets the secret that opens the card form
    And Stripe was asked for 1 card payment of 5000 cents

  Scenario: A paid order is announced once, even when Stripe repeats the webhook
    Given the customer pays
    When Stripe sends the "payment_intent.succeeded" webhook
    And Stripe sends the "payment_intent.succeeded" webhook
    Then the webhook is answered with 200
    And the published events are "PaymentRequired, PaymentSucceeded"
    And the payment is stored as "SUCCEEDED"

  Scenario: A declined card leaves the order open for another try
    When Stripe sends the "payment_intent.payment_failed" webhook
    Then the webhook is answered with 200
    And Stripe was not asked about the payment
    And the published events are "PaymentRequired"
    And the payment is stored as "PENDING"

  Scenario: An unpaid order fails when the time to pay runs out
    Given the payment was started 31 minutes ago
    When unfinished payments are checked
    Then the payment was closed at Stripe
    And the published events are "PaymentRequired, PaymentFailed"
    And the payment is stored as "FAILED"

  Scenario: An unpaid order stays open until the time to pay runs out
    Given the payment was started 29 minutes ago
    When unfinished payments are checked
    Then Stripe was not asked about the payment
    And the payment is stored as "PENDING"

  Scenario: Paying at the last moment is accepted, not failed
    Given the payment was started 31 minutes ago
    And the customer pays while the payment is being closed
    When unfinished payments are checked
    Then the payment is stored as "PENDING"
    When unfinished payments are checked
    Then the published events are "PaymentRequired, PaymentSucceeded"

  Scenario: A payment closed in Stripe's dashboard fails the order
    Given the payment was closed at Stripe by someone else
    When Stripe sends the "payment_intent.canceled" webhook
    Then the published events are "PaymentRequired, PaymentFailed"

  Scenario: A webhook that Stripe did not sign changes nothing
    Given the customer pays
    When someone else sends the "payment_intent.succeeded" webhook
    Then the webhook is answered with 400
    And the payment is stored as "PENDING"

  Scenario: An old webhook that is sent again later is refused
    Given the customer pays
    When a webhook signed 10 minutes ago arrives
    Then the webhook is answered with 400
    And the payment is stored as "PENDING"

  Scenario: The webhook alone does not prove a payment
    When Stripe sends the "payment_intent.succeeded" webhook
    Then the webhook is answered with 200
    And the payment is stored as "PENDING"

  Scenario: Stripe is asked to send the webhook again when the payment can't be checked
    Given Stripe is down
    When Stripe sends the "payment_intent.succeeded" webhook
    Then the webhook is answered with 503
    And the payment is stored as "PENDING"

  Scenario: A lost webhook is made up for
    Given the customer pays
    And the payment was started 120 minutes ago
    When unfinished payments are checked
    Then the published events are "PaymentRequired, PaymentSucceeded"

  Scenario: Cancelling an unpaid order closes the payment
    When the order is cancelled
    Then the payment was closed at Stripe
    And nothing was refunded
    And the payment is stored as "CANCELLED"

  Scenario: Cancelling just after the customer paid refunds the payment
    Given the customer pays
    When the order is cancelled
    Then the payment was refunded
    And the payment is stored as "REFUNDED"

  Scenario: Cancelling a paid order refunds it
    Given the customer pays
    And Stripe sends the "payment_intent.succeeded" webhook
    When the order is cancelled
    Then the payment was refunded
    And the payment is stored as "REFUNDED"

  Scenario: A refund that fails is tried again until it works
    Given the customer pays
    And Stripe sends the "payment_intent.succeeded" webhook
    And Stripe is down
    When the order is cancelled
    Then the payment is stored as "CANCELLING"
    When Stripe is back and reports the payment
    And unfinished payments are checked
    Then the payment was refunded
    And the payment is stored as "REFUNDED"

  Scenario: A payment that could not be closed in time is refunded, never accepted
    Given Stripe is down
    When the order is cancelled
    And Stripe is back and reports the payment
    And Stripe sends the "payment_intent.succeeded" webhook
    Then the published events are "PaymentRequired"
    When unfinished payments are checked
    Then the payment was refunded
    And the payment is stored as "REFUNDED"

  Scenario: A payment that never reached the customer fails instead of keeping the stock
    Given Stripe's answer was never saved
    And the payment was started 120 minutes ago
    When unfinished payments are checked
    Then the published events are "PaymentRequired, PaymentFailed"
    And Stripe was not asked about the payment

  Scenario: An order that Stripe refuses fails
    Given Stripe refuses new payments
    When stock is reserved for another order
    Then the published events are "PaymentFailed"
    And the payment is stored as "FAILED"
