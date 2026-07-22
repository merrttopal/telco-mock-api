package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * TMF RelatedParty — a party associated with a resource in a particular role
 * (e.g. {@code Customer}, {@code Subscriber}, {@code Payer}, {@code Owner}).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RelatedParty {

    private String id;
    private String href;
    private String name;
    private String role;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "RelatedParty";

    @JsonProperty("@referredType")
    private String referredType;

    public static RelatedParty of(String id, String name, String role) {
        return RelatedParty.builder()
                .id(id).name(name).role(role)
                .type("RelatedParty").referredType("Individual")
                .build();
    }

    public static RelatedParty of(String id, String name, String role, String referredType) {
        return RelatedParty.builder()
                .id(id).name(name).role(role)
                .type("RelatedParty").referredType(referredType)
                .build();
    }
}
