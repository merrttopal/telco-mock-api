package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Lightweight reference to a {@link Category}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CategoryRef {

    private String id;
    private String href;
    private String name;
    private String version;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "CategoryRef";

    @JsonProperty("@referredType")
    @Builder.Default
    private String referredType = "Category";
}
