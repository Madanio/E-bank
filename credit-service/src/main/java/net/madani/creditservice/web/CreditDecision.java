package net.madani.creditservice.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import net.madani.creditservice.model.CreditStatus;

public record CreditDecision(
    @NotNull CreditStatus status,
    @NotBlank @Size(max = 1000) String reason
) {}
