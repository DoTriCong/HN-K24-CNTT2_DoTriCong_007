package com.banking.models.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLimitRequest {

    @NotNull(message = "Daily limit is required")
    @DecimalMin(value = "0.00", message = "Daily limit must be non-negative")
    private BigDecimal dailyLimit;
}
