package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * TMF Money — a monetary amount expressed in a specific currency.
 *
 * <p>Per TMF schemas, {@code unit} carries the ISO-4217 currency code and
 * {@code value} carries the numeric amount.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Money {

    /** ISO-4217 currency code (e.g. {@code TRY}, {@code EUR}, {@code USD}). */
    private String unit;

    /** Monetary amount. */
    private BigDecimal value;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "Money";

    public static Money of(String currency, BigDecimal value) {
        return Money.builder().unit(currency).value(value).type("Money").build();
    }

    public static Money of(String currency, double value) {
        return of(currency, BigDecimal.valueOf(value));
    }
}
