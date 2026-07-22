package com.merrt.api.cpq.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * PATCH payload for updating the lifecycle state of a TMF622 ProductOrder.
 *
 * <p>Supported transitions:
 * {@code acknowledged → inProgress → completed} or
 * {@code * → cancelled}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OrderStateUpdateRequest {

    @NotNull
    private String state;

    private String reason;
    private String cancellationReason;
}
