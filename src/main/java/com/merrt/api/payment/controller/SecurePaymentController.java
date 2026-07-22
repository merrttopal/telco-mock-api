package com.merrt.api.payment.controller;

import com.merrt.api.payment.dto.PaymentRequest;
import com.merrt.api.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping(path = "/tmf-api/securePayments/v1",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE })
@Tag(name = "Secure Payments", description = "3-D Secure session lifecycle and challenge callbacks")
public class SecurePaymentController {

    private final PaymentService paymentService;

    public SecurePaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/session")
    @Operation(
            summary = "Open a secure payment session",
            description = """
                    **Business Use Case**: Begin a 3-D Secure authentication flow before
                    capturing a card payment.

                    **Dynamic Behavior**: Generates a `sessionId`, echoes the masked card
                    number and brand, and returns a redirect URL for the challenge UI.
                    Sets `threeDsRequired=true` when the supplied card maps to the 3DS test
                    pattern (ends in `0036`) or `threeDsRequested=true` is set on the request.
                    """
    )
    public Map<String, Object> openSession(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = PaymentRequest.class),
                            examples = {
                                    @ExampleObject(name = "3DS challenge (card ends 0036)",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "amount": 500.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4000000000000036",
                                                      "cardholderName": "Demo Customer One",
                                                      "expiryDate": "12/28",
                                                      "cvv": "123"
                                                    }"""),
                                    @ExampleObject(name = "Force 3DS via flag",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "amount": 250.00,
                                                      "currency": "TRY",
                                                      "cardNumber": "4111111111111111",
                                                      "cvv": "123",
                                                      "threeDsRequested": true
                                                    }""")
                            }))
            @Valid @RequestBody PaymentRequest request) {
        return paymentService.openSecureSession(request);
    }

    @PostMapping("/session/{sessionId}/callback")
    @Operation(
            summary = "Handle a 3-D Secure callback",
            description = """
                    **Business Use Case**: Receives the result of a customer-facing 3DS
                    challenge and finalises the payment outcome.

                    **Dynamic Behavior**: Returns `captured` when the supplied `status` is
                    `succeeded`/`approved` (or omitted); returns `declined` otherwise. Echoes
                    `sessionId` and the supplied `authCode` (or generates one).
                    """
    )
    public Map<String, Object> handleCallback(@PathVariable String sessionId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String authCode) {
        return paymentService.handleSecureCallback(sessionId, status, authCode);
    }

    @GetMapping("/configuration")
    @Operation(
            summary = "Resolve whether a given payment must use the secure flow",
            description = """
                    **Business Use Case**: Pre-flight check by the front-office before deciding
                    which payment widget to render.

                    **Dynamic Behavior**: Returns `secureRequired=true` when `amount >= 100`.
                    Echoes `channel` and `paymentMethod`. Includes the configured
                    `secureLimit` and `toleratedSystemFailure` flags so the caller can render
                    appropriate UI messaging.
                    """
    )
    public Map<String, Object> configuration(@RequestParam BigDecimal amount,
                                             @RequestParam(required = false) String channel,
                                             @RequestParam(required = false) String paymentMethod) {
        return paymentService.secureConfiguration(amount, channel, paymentMethod);
    }
}
