package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Generic TMF entity reference.
 *
 * <p>Lightweight pointer to another resource — exposes the {@code id} and
 * {@code href} of the target plus optional {@code name} and the canonical
 * {@code @referredType} discriminator.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EntityRef {

    private String id;
    private String href;
    private String name;

    @JsonProperty("@type")
    private String type;

    @JsonProperty("@referredType")
    private String referredType;

    public static EntityRef of(String id, String referredType) {
        return EntityRef.builder().id(id).referredType(referredType).type("EntityRef").build();
    }

    public static EntityRef of(String id, String name, String referredType) {
        return EntityRef.builder().id(id).name(name).referredType(referredType).type("EntityRef").build();
    }
}
