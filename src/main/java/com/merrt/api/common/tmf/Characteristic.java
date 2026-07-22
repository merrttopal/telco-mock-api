package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * TMF Characteristic — a typed name/value pair associated with an entity.
 *
 * <p>Used by ProductSpecification, ProductOffering, Customer, Product
 * (asset) etc. to express dynamic attributes without forcing a strict
 * schema (e.g. {@code dataAllowance = 50 GB}, {@code voiceMinutes = 1000}).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Characteristic {

    private String id;
    private String name;
    private Object value;
    private String valueType;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "Characteristic";

    public static Characteristic of(String name, Object value) {
        String detected = detectValueType(value);
        return Characteristic.builder()
                .name(name).value(value).valueType(detected).type("Characteristic")
                .build();
    }

    public static Characteristic of(String name, Object value, String valueType) {
        return Characteristic.builder()
                .name(name).value(value).valueType(valueType).type("Characteristic")
                .build();
    }

    private static String detectValueType(Object value) {
        if (value == null) return "Null";
        if (value instanceof String) return "String";
        if (value instanceof Boolean) return "Boolean";
        if (value instanceof Integer || value instanceof Long) return "Integer";
        if (value instanceof Number) return "Number";
        return value.getClass().getSimpleName();
    }
}
