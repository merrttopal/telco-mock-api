package com.merrt.api.payment.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.payment.dto.PaymentDecision;
import com.merrt.api.payment.dto.PaymentRequest;
import com.merrt.api.payment.dto.RecurringPaymentRequest;
import com.merrt.api.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * TMF676 Payment Management — one-time and recurring payments, payment methods.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/paymentManagement/v1",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE }
)
@Tag(name = "TMF676 Payment", description = "Payments, payment methods and recurring schedules")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/payment")
    @Operation(
            summary = "Process a one-time payment (conditional routing)",
            description = """
                    **Business Use Case**: Captures a one-time payment for an order, top-up,
                    or settlement of a bill. The response shape follows TMF676; the engine
                    routes the request through a deterministic decision tree so test clients
                    can exercise every payment outcome.

                    **Dynamic Behavior** (decision tree, first match wins):
                    | Trigger | Outcome | HTTP | Decline code |
                    |---|---|---|---|
                    | Card ends in `0002` | DECLINED | 402 | 51 (INSUFFICIENT_FUNDS) |
                    | Card ends in `0036` OR `threeDsRequested=true` | 3DS challenge | 202 | 3DS_REQUIRED |
                    | Card ends in `0069` | DECLINED | 402 | 14 (INVALID_CARD) |
                    | Card BIN starts with `9` | DECLINED | 402 | 99 (GENERAL_DECLINE) |
                    | CVV equals `000` | DECLINED | 402 | 82 (CVV_INVALID) |
                    | Amount > 50 000 | DECLINED | 402 | 61 (LIMIT_EXCEEDED) |
                    | Amount > 10 000 | Fraud review | 202 | FRAUD_REVIEW |
                    | otherwise | APPROVED | 201 | 00 |

                    Brand detection from BIN: 4→Visa, 5→Mastercard, 34/37→Amex, 6→Discover.
                    The card number is masked to `**** lastFour` in the response — raw PAN is
                    never echoed back. `customerId`, `customerName`, `amount`, `currency`,
                    `description`, `channel`, `billingAccountId` are all echoed.
                    """
    )
    public ResponseEntity<JsonNode> processPayment(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = PaymentRequest.class),
                            examples = {
                                    @ExampleObject(name = "1. APPROVED — Visa, standard amount",
                                            summary = "Card 4111… + amount 899.90 TRY → 201 Created, status=succeeded",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "billingAccountId": "bill-acct-1001",
                                                      "amount": 899.90,
                                                      "currency": "TRY",
                                                      "cardNumber": "4111111111111111",
                                                      "cardholderName": "Demo Customer One",
                                                      "expiryDate": "12/28",
                                                      "cvv": "123",
                                                      "description": "Monthly fibre charge"
                                                    }"""),
                                    @ExampleObject(name = "2. DECLINED — Insufficient funds (card ends 0002)",
                                            summary = "Card 4000…0002 → 402, code 51 INSUFFICIENT_FUNDS",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "amount": 100.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4000000000000002",
                                                      "cvv": "123"
                                                    }"""),
                                    @ExampleObject(name = "3. 3DS CHALLENGE — card ends 0036",
                                            summary = "Card 4000…0036 → 202, threeDs.required=true + challengeUrl",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "amount": 500.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4000000000000036",
                                                      "cvv": "123"
                                                    }"""),
                                    @ExampleObject(name = "4. FRAUD REVIEW — amount > 10 000",
                                            summary = "Amount 15 000 → 202, status=pending, reasonCode FRAUD_REVIEW",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "amount": 15000.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4111111111111111",
                                                      "cvv": "123"
                                                    }"""),
                                    @ExampleObject(name = "5. LIMIT EXCEEDED — amount > 50 000",
                                            summary = "Amount 75 000 → 402, code 61 LIMIT_EXCEEDED",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "amount": 75000.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4111111111111111",
                                                      "cvv": "123"
                                                    }"""),
                                    @ExampleObject(name = "6. Mastercard — brand detection demo",
                                            summary = "Card 5555…2222 → cardBrand=Mastercard",
                                            value = """
                                                    {
                                                      "customerId": "cust-1077",
                                                      "customerName": "Demo Customer Two",
                                                      "billingAccountId": "bill-acct-1077",
                                                      "amount": 549.90,
                                                      "currency": "TRY",
                                                      "cardNumber": "5555444433332222",
                                                      "cardholderName": "Demo Customer Two",
                                                      "expiryDate": "08/27",
                                                      "cvv": "456"
                                                    }""")
                            }))
            @Valid @RequestBody PaymentRequest request) {
        PaymentService.PaymentResult result = service.process(request);
        HttpStatus status = switch (result.decision().getOutcome()) {
            case APPROVED -> HttpStatus.CREATED;
            case DECLINED -> HttpStatus.PAYMENT_REQUIRED;
            case THREE_DS_CHALLENGE, FRAUD_REVIEW -> HttpStatus.ACCEPTED;
        };
        return ResponseEntity.status(status)
                .header("X-Payment-Outcome", result.decision().getOutcome().name())
                .header("X-Payment-Code", result.decision().getReasonCode())
                .body(result.body());
    }

    @GetMapping("/payment")
    @Operation(
            summary = "List payment history",
            description = """
                    **Business Use Case**: Customer or agent reviews recent payments.

                    **Dynamic Behavior**: Filter by `customerId` (matches payer.id) and `status`
                    (succeeded | failed | pending). All filters are optional and case-insensitive.
                    """
    )
    public JsonNode listPayments(@RequestParam(required = false) String customerId,
                                 @RequestParam(required = false) String status) {
        return service.listPayments(customerId, status);
    }

    @GetMapping("/payment/{id}")
    @Operation(
            summary = "Retrieve a payment by id",
            description = "**Business Use Case**: Receipt detail view. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getPayment(@PathVariable String id) {
        return service.getPayment(id);
    }


    @PostMapping("/recurringPayment")
    @Operation(
            summary = "Schedule a recurring payment (dynamic next-date)",
            description = """
                    **Business Use Case**: Sets up an automatic debit schedule for a subscription
                    (monthly mobile fee, quarterly enterprise plan, …).

                    **Dynamic Behavior**:
                    - `nextDebitDate` is computed from `startDate + frequency`:
                      DAILY → +1d, WEEKLY → +7d, MONTHLY → +1 month, QUARTERLY → +3 months,
                      ANNUALLY → +1 year, HOURLY → +1h.
                    - `customerId`, `paymentMethodId`, `billingAccountId`, `amount`, `currency`,
                      `description`, `endDate`, `maxOccurrences` are all echoed.
                    - `status` is initialised to `ACTIVE`.
                    """
    )
    public JsonNode scheduleRecurring(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = RecurringPaymentRequest.class),
                            examples = {
                                    @ExampleObject(name = "Monthly fibre charge",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "paymentMethodId": "pm-cust-1001-visa",
                                                      "billingAccountId": "bill-acct-1001",
                                                      "amount": 899.90,
                                                      "currency": "TRY",
                                                      "frequency": "MONTHLY",
                                                      "startDate": "2026-06-01",
                                                      "description": "Monthly Infinity Fiber subscription"
                                                    }"""),
                                    @ExampleObject(name = "Weekly demo",
                                            summary = "Weekly debit, nextDebitDate = startDate + 7d",
                                            value = """
                                                    {
                                                      "customerId": "cust-1077",
                                                      "paymentMethodId": "pm-cust-1077-mc",
                                                      "billingAccountId": "bill-acct-1077",
                                                      "amount": 49.90,
                                                      "currency": "TRY",
                                                      "frequency": "WEEKLY",
                                                      "startDate": "2026-05-13",
                                                      "maxOccurrences": 8
                                                    }"""),
                                    @ExampleObject(name = "Quarterly enterprise pool",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "paymentMethodId": "pm-cust-2050-bank-transfer",
                                                      "billingAccountId": "bill-acct-2050",
                                                      "amount": 14970.00,
                                                      "currency": "TRY",
                                                      "frequency": "QUARTERLY",
                                                      "startDate": "2026-07-01",
                                                      "endDate": "2028-07-01",
                                                      "description": "Enterprise pool quarterly invoice"
                                                    }""")
                            }))
            @Valid @RequestBody RecurringPaymentRequest request) {
        return service.scheduleRecurring(request);
    }

    @GetMapping("/recurringPayment")
    @Operation(
            summary = "List recurring payment schedules",
            description = """
                    **Business Use Case**: Self-care portal showing active subscriptions.

                    **Dynamic Behavior**: Optional `customerId` and `status` filters.
                    """
    )
    public JsonNode listRecurring(@RequestParam(required = false) String customerId,
                                  @RequestParam(required = false) String status) {
        return service.listRecurring(customerId, status);
    }

    @GetMapping("/recurringPayment/{id}")
    @Operation(
            summary = "Retrieve a recurring payment schedule by id",
            description = "**Business Use Case**: Subscription detail. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getRecurring(@PathVariable String id) {
        return service.getRecurring(id);
    }

    @PostMapping("/recurringPayment/{id}/cancel")
    @Operation(
            summary = "Cancel a recurring payment schedule",
            description = """
                    **Business Use Case**: Customer-initiated cancellation of a subscription.

                    **Dynamic Behavior**: Sets `status=CANCELLED` and echoes the supplied
                    cancellation `reason`. `cancelledDate` regenerated to now.
                    """
    )
    public JsonNode cancelRecurring(@PathVariable String id,
                                    @RequestParam(required = false) String reason) {
        return service.cancelRecurring(id, reason);
    }

    @PostMapping("/payment/{id}/refund")
    @Operation(
            summary = "Refund a payment",
            description = """
                    **Business Use Case**: Issue a refund against a previously-captured payment.

                    **Dynamic Behavior**: Generates a new refund record (`rfn-*`) linked to the
                    original payment via `refundedFrom`. The refunded `amount` is negated (so it
                    represents a credit). Echoes the supplied `reason`. The original payment is
                    untouched in the corpus.
                    """
    )
    public JsonNode refundPayment(@PathVariable String id,
                                  @RequestParam(required = false) java.math.BigDecimal amount,
                                  @RequestParam(required = false) String reason) {
        return service.refundPayment(id, amount, reason);
    }

    @PostMapping("/payment/{id}/retry")
    @Operation(
            summary = "Retry a failed payment",
            description = """
                    **Business Use Case**: Re-attempt a payment that previously declined.

                    **Dynamic Behavior**: Generates a new payment record (`ret-*`) linked to the
                    original via `retriedFrom`. The retry is always returned as `succeeded`
                    with a fresh authorization code — the original failure stays in history.
                    To exercise a still-failing retry, hit the endpoint with `X-Mock-Scenario:
                    payment-declined`.
                    """
    )
    public JsonNode retryPayment(@PathVariable String id) {
        return service.retryPayment(id);
    }

    @PostMapping("/recurringPayment/{id}/retry")
    @Operation(
            summary = "Retry a failed recurring debit",
            description = """
                    **Business Use Case**: Schedule a fresh attempt against a recurring
                    payment that bounced (e.g. card expired, insufficient funds).

                    **Dynamic Behavior**: Sets `status=ACTIVE`, increments `retryCount`,
                    stamps `lastRetryDate=now` and computes `nextDebitDate=today+1d`.
                    """
    )
    public JsonNode retryRecurring(@PathVariable String id) {
        return service.retryRecurring(id);
    }
}
