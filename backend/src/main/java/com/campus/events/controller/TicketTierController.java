package com.campus.events.controller;

import com.campus.events.dto.EventDtos.TicketTierResponse;
import com.campus.events.model.User;
import com.campus.events.service.TicketTierService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ticket-tiers")
public class TicketTierController {
  public record TierRequest(
    @NotNull UUID eventId,
    @NotBlank String name,
    @NotNull @Min(0) Integer priceInCentavos,
    @NotNull @Positive Integer capacity
  ) {}

  private final TicketTierService tiers;

  public TicketTierController(TicketTierService tiers) {
    this.tiers = tiers;
  }

  @GetMapping
  public List<TicketTierResponse> findAll() {
    return tiers.findAvailable();
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public TicketTierResponse create(
    @Valid @RequestBody TierRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return tiers.create(
      request.eventId(),
      request.name(),
      request.priceInCentavos(),
      request.capacity(),
      actor
    );
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public TicketTierResponse update(
    @PathVariable UUID id,
    @RequestBody TierRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return tiers.update(id, request.name(), request.priceInCentavos(), request.capacity(), actor);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public void delete(@PathVariable UUID id, @AuthenticationPrincipal User actor) {
    tiers.delete(id, actor);
  }
}
