package com.campus.events.service;

import com.campus.events.dto.EventDtos.EventSummary;
import com.campus.events.dto.EventDtos.TicketTierResponse;
import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketTierRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketTierService {
  private final TicketTierRepository tiers;
  private final CampusEventRepository events;

  public TicketTierService(TicketTierRepository tiers, CampusEventRepository events) {
    this.tiers = tiers;
    this.events = events;
  }

  @Transactional(readOnly = true)
  @Cacheable(cacheNames = "tier_remaining_counts", key = "'available-tiers'")
  public List<TicketTierResponse> findAvailable() {
    return tiers.findByEvent_Status(EventStatus.PUBLISHED).stream()
      .map(this::toResponse)
      .toList();
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail", "tier_remaining_counts"}, allEntries = true)
  public TicketTierResponse create(UUID eventId, String name, int priceInCentavos, int capacity, User actor) {
    requireActor(actor);
    CampusEvent event = events.findById(eventId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
    ensureCanManage(actor, event);
    validateTier(name, priceInCentavos, capacity);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName(name);
    tier.setPriceInCentavos(priceInCentavos);
    tier.setCapacity(capacity);
    return toResponse(tiers.save(tier));
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail", "tier_remaining_counts"}, allEntries = true)
  public TicketTierResponse update(
    UUID id,
    String name,
    Integer priceInCentavos,
    Integer capacity,
    User actor
  ) {
    requireActor(actor);
    TicketTier tier = tiers.findById(id)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tier not found"));
    ensureCanManage(actor, tier.getEvent());
    if (name != null) {
      if (name.isBlank()) throw badRequest("Tier name cannot be blank");
      tier.setName(name);
    }
    if (priceInCentavos != null) {
      if (priceInCentavos < 0) throw badRequest("Price cannot be negative");
      tier.setPriceInCentavos(priceInCentavos);
    }
    if (capacity != null) {
      if (capacity < 1 || capacity < tier.getSoldCount()) {
        throw badRequest("Capacity cannot be lower than tickets already sold");
      }
      tier.setCapacity(capacity);
    }
    return toResponse(tiers.save(tier));
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail", "tier_remaining_counts"}, allEntries = true)
  public void delete(UUID id, User actor) {
    requireActor(actor);
    TicketTier tier = tiers.findById(id)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tier not found"));
    ensureCanManage(actor, tier.getEvent());
    tiers.delete(tier);
  }

  private void ensureCanManage(User actor, CampusEvent event) {
    requireActor(actor);
    if (actor.getRole() == Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendees cannot manage ticket tiers");
    }
    if (actor.getRole() != Role.SUPER_ADMIN
      && (actor.getRole() != Role.EVENT_ORGANIZER
        || !event.getOrganizer().getId().equals(actor.getId()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot manage ticket tiers for this event");
    }
  }

  private void requireActor(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
  }

  private void validateTier(String name, int priceInCentavos, int capacity) {
    if (name == null || name.isBlank()) throw badRequest("Tier name is required");
    if (priceInCentavos < 0) throw badRequest("Price cannot be negative");
    if (capacity < 1) throw badRequest("Capacity must be at least one");
  }

  private TicketTierResponse toResponse(TicketTier tier) {
    CampusEvent event = tier.getEvent();
    return new TicketTierResponse(
      tier.getId(),
      new EventSummary(event.getId(), event.getTitle(), event.getStatus()),
      tier.getName(),
      tier.getPriceInCentavos(),
      tier.getCapacity(),
      tier.getSoldCount()
    );
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
