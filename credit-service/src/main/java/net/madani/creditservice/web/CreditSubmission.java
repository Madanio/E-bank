package net.madani.creditservice.web;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreditSubmission(
    @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal amount,
    @NotNull @Min(1) @Max(360) Integer durationMonths
) {}
