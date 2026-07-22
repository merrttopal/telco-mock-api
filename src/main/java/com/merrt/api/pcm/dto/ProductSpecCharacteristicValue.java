package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.merrt.api.common.tmf.TimePeriod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** TMF620 ProductSpecCharacteristicValue — an allowed value for a characteristic. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductSpecCharacteristicValue {

    private Object value;
    private String valueType;
    private String unitOfMeasure;
    private Boolean isDefault;
    private TimePeriod validFor;
    private Object valueFrom;
    private Object valueTo;
    private String rangeInterval;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "ProductSpecCharacteristicValue";
}
