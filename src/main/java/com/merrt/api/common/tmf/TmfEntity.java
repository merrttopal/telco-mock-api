package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Common base for every TM Forum entity exposed by the merrt mock engine.
 *
 * <p>Provides the canonical {@code id}, {@code href} and polymorphism
 * discriminators ({@code @type}, {@code @baseType}, {@code @schemaLocation})
 * required by the TMF Open API JSON contract.</p>
 *
 * <p>This is a structural base only — there is no behaviour. Concrete
 * subclasses are simple Lombok-annotated POJOs with their TMF-specific
 * fields plus a {@code @SuperBuilder} that includes everything declared
 * here.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public abstract class TmfEntity {

    private String id;
    private String href;

    @JsonProperty("@type")
    private String type;

    @JsonProperty("@baseType")
    private String baseType;

    @JsonProperty("@schemaLocation")
    private String schemaLocation;
}
