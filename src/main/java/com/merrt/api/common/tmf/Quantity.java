package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * TMF Quantity — a generic measured amount with units.
 *
 * <p>Used for product characteristics like data allowance ({@code 50 GB}),
 * call minutes ({@code 1000 min}), validity periods etc.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Quantity {

    private BigDecimal amount;
    private String units;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "Quantity";

    public static Quantity of(BigDecimal amount, String units) {
        return Quantity.builder().amount(amount).units(units).type("Quantity").build();
    }

    public static Quantity of(double amount, String units) {
        return of(BigDecimal.valueOf(amount), units);
    }
}
