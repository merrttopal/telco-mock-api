package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.merrt.api.common.tmf.TimePeriod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * TMF620 {@code ProductSpecCharacteristic} — a typed attribute exposed by
 * a {@link ProductSpecification} (e.g. {@code dataAllowance}, {@code voiceMinutes}).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductSpecCharacteristic {

    private String id;
    private String name;
    private String description;
    private String valueType;
    private Boolean configurable;
    private Boolean isUnique;
    private Integer minCardinality;
    private Integer maxCardinality;
    private TimePeriod validFor;
    private List<ProductSpecCharacteristicValue> productSpecCharacteristicValue;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "ProductSpecCharacteristic";
}
