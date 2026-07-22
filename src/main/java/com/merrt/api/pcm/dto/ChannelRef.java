package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Reference to a sales channel (e.g. {@code RETAIL}, {@code ONLINE}, {@code CALL_CENTER}). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChannelRef {

    private String id;
    private String href;
    private String name;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "ChannelRef";

    @JsonProperty("@referredType")
    @Builder.Default
    private String referredType = "Channel";
}
