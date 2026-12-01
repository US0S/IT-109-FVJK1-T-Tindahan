package com.campus.events.dto;

import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class EventDtos {
  private EventDtos() {}

  public record EventRequest(
    @NotBlank String title,
    @NotBlank String description,
    @NotBlank String venue,
    String posterUrl,
    Instant startAt,
    Instant endAt,
    UUID organizerId,
    EventStatus status,
    List<@NotNull @Valid TicketTierRequest> tiers
  ) {}

  public record TicketTierRequest(
    @NotBlank String name,
    @NotNull @Min(0) Integer priceInCentavos,
    @NotNull @Positive Integer capacity
  ) {}

  public record UserSummary(UUID id, String username, Role role) {}

  public record EventSummary(UUID id, String title, EventStatus status) {}

  public record TicketTierResponse(
    UUID id,
    EventSummary event,
    String name,
    int priceInCentavos,
    int capacity,
    int soldCount
  ) {}

  public record CampusEventResponse(
    UUID id,
    String title,
    String description,
    String venue,
    String posterUrl,
    Instant startAt,
    Instant endAt,
    EventStatus status,
    UserSummary organizer,
    Instant createdAt,
    Instant updatedAt,
    List<TicketTierResponse> tiers
  ) {}
}
