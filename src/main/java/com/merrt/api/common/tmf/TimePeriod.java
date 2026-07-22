package com.merrt.api.common.tmf;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * TMF TimePeriod — a half-open interval [startDateTime, endDateTime).
 *
 * <p>Used everywhere in TMF specs for {@code validFor} fields on catalog
 * entities, agreements, characteristics etc.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TimePeriod {

    private OffsetDateTime startDateTime;
    private OffsetDateTime endDateTime;

    @JsonProperty("@type")
    @Builder.Default
    private String type = "TimePeriod";

    public static TimePeriod of(OffsetDateTime start, OffsetDateTime end) {
        return TimePeriod.builder().startDateTime(start).endDateTime(end).type("TimePeriod").build();
    }
}
