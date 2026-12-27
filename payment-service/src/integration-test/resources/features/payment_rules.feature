Feature: Paying for an order
  An order is charged once its stock is reserved, and the customer never pays twice or for a cancelled order.

  Background:
    Given the provider declines amounts above 1000.00

  Scenario Outline: The provider decides whether a payment succeeds
    When stock is reserved for an order of <total>
    Then the result "<result>" is published once
    And the provider was asked to charge the order 1 time

    Examples:
      | total   | result    |
      | 19.99   | SUCCEEDED |
      | 1000.00 | SUCCEEDED |
      | 1000.01 | FAILED    |

  Scenario Outline: A repeated event neither charges nor announces the result again
    Given stock is reserved for an order of <total>
    When the same event is delivered again
    Then the result "<result>" is published once
    And the provider was asked to charge the order 1 time

    Examples:
      | total   | result    |
      | 50.00   | SUCCEEDED |
      | 5000.00 | FAILED    |

  Scenario: Cancelling a paid order refunds it once
    Given stock is reserved for an order of 50.00
    When the order is cancelled
    And the order is cancelled
    Then the payment is stored as "REFUNDED"
    And 50.00 was refunded 1 time

  Scenario: Cancelling an order whose payment failed refunds nothing
    Given stock is reserved for an order of 5000.00
    When the order is cancelled
    Then the payment is stored as "FAILED"
    And nothing was refunded

  Scenario: An order cancelled before payment is never charged
    Given the order is cancelled
    When stock is reserved for an order of 50.00
    Then no result is published
    And the payment is stored as "CANCELLED"
    And the provider was asked to charge the order 0 times

  Scenario: A charge that was interrupted is finished when the event is delivered again
    Given a payment of 50.00 was started but its result was never saved
    When stock is reserved for an order of 50.00
    Then the result "SUCCEEDED" is published once

  Scenario: Cancelling an order whose charge was interrupted refunds it
    Given a payment of 50.00 was started but its result was never saved
    When the order is cancelled
    Then the payment is stored as "CANCELLED"
    And 50.00 was refunded 1 time

  Scenario: Payment results travel over Kafka
    When a stock reservation for 50.00 arrives on the stock topic
    Then a successful payment of 50.00 is published on the payments topic
    When the cancellation arrives on the orders topic
    Then the payment is eventually stored as "REFUNDED"

  Scenario: An unreadable message is set aside and does not block later events
    When an unreadable message "not json" arrives on the stock topic
    And a stock reservation for 50.00 arrives on the stock topic
    Then the payment is eventually stored as "SUCCEEDED"
    And the message "not json" is moved unchanged to the dead-letter topic
