package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Reference to a market segment (e.g. {@code CONSUMER}, {@code SMB}, {@code ENTERPRISE}). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MarketSegmentRef {

    private String id;
    private String href;
    private String name;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "MarketSegmentRef";

    @JsonProperty("@referredType")
    @Builder.Default
    private String referredType = "MarketSegment";
}
