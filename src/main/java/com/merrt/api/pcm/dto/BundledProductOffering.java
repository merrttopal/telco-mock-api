package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** TMF620 BundledProductOffering — a component of a bundle product offering. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BundledProductOffering {

    private String id;
    private String href;
    private String name;
    private Integer lowerLimit;
    private Integer upperLimit;
    private String lifecycleStatus;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "BundledProductOffering";

    @JsonProperty("@referredType")
    @Builder.Default
    private String referredType = "ProductOffering";
}
