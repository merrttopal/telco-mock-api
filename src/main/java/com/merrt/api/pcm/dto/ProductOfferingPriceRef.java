package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Lightweight reference to a {@link ProductOfferingPrice}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductOfferingPriceRef {

    private String id;
    private String href;
    private String name;
    private String version;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "ProductOfferingPriceRef";

    @JsonProperty("@referredType")
    @Builder.Default
    private String referredType = "ProductOfferingPrice";
}
