package com.campus.events.service;

import com.campus.events.dto.EventDtos.CampusEventResponse;
import com.campus.events.dto.EventDtos.EventSummary;
import com.campus.events.dto.EventDtos.EventRequest;
import com.campus.events.dto.EventDtos.TicketTierResponse;
import com.campus.events.dto.EventDtos.TicketTierRequest;
import com.campus.events.dto.EventDtos.UserSummary;
import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketTierRepository;
import com.campus.events.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CampusEventService {
  private final CampusEventRepository events;
  private final UserRepository users;
  private final TicketTierRepository tiers;
  private final TextSanitizer textSanitizer;

  public CampusEventService(
    CampusEventRepository events,
    UserRepository users,
    TicketTierRepository tiers,
    TextSanitizer textSanitizer
  ) {
    this.events = events;
    this.users = users;
    this.tiers = tiers;
    this.textSanitizer = textSanitizer;
  }

  @Transactional(readOnly = true)
  @Cacheable(cacheNames = "published_events")
  public List<CampusEventResponse> published() {
    return toResponses(events.findByStatusOrderByStartAtAsc(EventStatus.PUBLISHED));
  }

  @Transactional(readOnly = true)
  public List<CampusEventResponse> findAll(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    List<CampusEvent> visible = switch (actor.getRole()) {
      case SUPER_ADMIN -> events.findAll();
      case EVENT_ORGANIZER -> events.findByOrganizer_Id(actor.getId());
      case ATTENDEE -> events.findByStatusOrderByStartAtAsc(EventStatus.PUBLISHED);
    };
    return toResponses(visible);
  }

  @Transactional(readOnly = true)
  public CampusEventResponse findOne(UUID id, User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    CampusEvent event = events.findById(id).orElseThrow(() -> notFound("Event not found"));
    if (actor.getRole() == Role.ATTENDEE && event.getStatus() != EventStatus.PUBLISHED) {
      throw notFound("Event not found");
    }
    if (actor.getRole() == Role.EVENT_ORGANIZER) ensureCanManage(actor, event);
    return toResponses(List.of(event)).get(0);
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail"}, allEntries = true)
  public CampusEventResponse create(EventRequest request, User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    if (actor.getRole() == Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendees cannot create events");
    }
    validateEventDates(request.startAt(), request.endAt());
    User organizer = actor;
    if (actor.getRole() == Role.SUPER_ADMIN && request.organizerId() != null) {
      organizer = users.findById(request.organizerId())
        .orElseThrow(() -> badRequest("Organizer not found"));
    }

    CampusEvent event = new CampusEvent();
    event.setTitle(textSanitizer.plainText(request.title()));
    event.setDescription(textSanitizer.plainText(request.description()));
    event.setVenue(textSanitizer.plainText(request.venue()));
    event.setCategory(request.category() == null ? "OTHER" : request.category());
    event.setPosterUrl(request.posterUrl());
    event.setStartAt(request.startAt());
    event.setEndAt(request.endAt());
    event.setOrganizer(organizer);
    event.setStatus(actor.getRole() == Role.SUPER_ADMIN && request.status() != null
      ? request.status()
      : EventStatus.PENDING_APPROVAL);
    event = events.save(event);
    if (request.tiers() != null) {
      for (TicketTierRequest tierRequest : request.tiers()) {
        validateTier(tierRequest);
        TicketTier tier = new TicketTier();
        tier.setEvent(event);
        tier.setName(tierRequest.name().trim());
        tier.setPriceInCentavos(tierRequest.priceInCentavos());
        tier.setCapacity(tierRequest.capacity());
        tiers.save(tier);
      }
    }
    return toResponses(List.of(event)).get(0);
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail"}, allEntries = true)
  public CampusEventResponse update(UUID id, EventRequest request, User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    CampusEvent event = events.findById(id).orElseThrow(() -> notFound("Event not found"));
    ensureCanManage(actor, event);

    Instant startAt = request.startAt() == null ? event.getStartAt() : request.startAt();
    Instant endAt = request.endAt() == null ? event.getEndAt() : request.endAt();
    validateEventDates(startAt, endAt);

    if (request.title() != null) {
      if (request.title().isBlank()) throw badRequest("Event title cannot be blank");
      event.setTitle(textSanitizer.plainText(request.title()));
    }
    if (request.description() != null) {
      if (request.description().isBlank()) throw badRequest("Event description cannot be blank");
      event.setDescription(textSanitizer.plainText(request.description()));
    }
    if (request.venue() != null) {
      if (request.venue().isBlank()) throw badRequest("Event venue cannot be blank");
      event.setVenue(textSanitizer.plainText(request.venue()));
    }
    if (request.category() != null) event.setCategory(request.category());
    if (request.posterUrl() != null) event.setPosterUrl(request.posterUrl());
    if (request.startAt() != null) event.setStartAt(request.startAt());
    if (request.endAt() != null) event.setEndAt(request.endAt());
    if (actor.getRole() == Role.SUPER_ADMIN && request.status() != null) {
      event.setStatus(request.status());
      if (request.status() != EventStatus.REJECTED) event.setRejectionReason(null);
    }
    event.setUpdatedAt(Instant.now());
    return toResponses(List.of(events.save(event))).get(0);
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail"}, allEntries = true)
  public CampusEventResponse setStatus(UUID id, EventStatus status, String rejectionReason) {
    CampusEvent event = events.findById(id).orElseThrow(() -> notFound("Event not found"));
    event.setStatus(status);
    event.setRejectionReason(
      status == EventStatus.REJECTED && rejectionReason != null
        ? textSanitizer.plainText(rejectionReason.trim())
        : null
    );
    event.setUpdatedAt(Instant.now());
    return toResponses(List.of(events.save(event))).get(0);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> salesReport(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    return events.findSalesReportRows().stream()
      .filter(row -> actor.getRole() == Role.SUPER_ADMIN
        || row.getOrganizerId().equals(actor.getId()))
      .map(row -> Map.<String, Object>of(
        "eventId", row.getEventId(),
        "title", row.getTitle(),
        "status", row.getStatus(),
        "revenueInCentavos", row.getRevenueInCentavos()
      ))
      .toList();
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail"}, allEntries = true)
  public void delete(UUID id) {
    if (!events.existsById(id)) throw notFound("Event not found");
    events.deleteById(id);
  }

  private List<CampusEventResponse> toResponses(List<CampusEvent> eventList) {
    if (eventList.isEmpty()) return List.of();
    List<UUID> eventIds = eventList.stream().map(CampusEvent::getId).toList();
    Map<UUID, List<com.campus.events.model.TicketTier>> tiersByEvent = new HashMap<>();
    tiers.findByEvent_IdIn(eventIds).forEach(tier ->
      tiersByEvent.computeIfAbsent(tier.getEvent().getId(), ignored -> new ArrayList<>()).add(tier)
    );

    return eventList.stream().map(event -> new CampusEventResponse(
      event.getId(),
      event.getTitle(),
      event.getDescription(),
      event.getVenue(),
      event.getCategory(),
      event.getPosterUrl(),
      event.getStartAt(),
      event.getEndAt(),
      event.getStatus(),
      event.getRejectionReason(),
      new UserSummary(
        event.getOrganizer().getId(),
        event.getOrganizer().getUsername(),
        event.getOrganizer().getRole()
      ),
      event.getCreatedAt(),
      event.getUpdatedAt(),
      tiersByEvent.getOrDefault(event.getId(), List.of()).stream()
        .map(this::toTierResponse)
        .toList()
    )).toList();
  }

  private TicketTierResponse toTierResponse(TicketTier tier) {
    return new TicketTierResponse(
      tier.getId(),
      new EventSummary(
        tier.getEvent().getId(),
        tier.getEvent().getTitle(),
        tier.getEvent().getStatus()
      ),
      tier.getName(),
      tier.getPriceInCentavos(),
      tier.getCapacity(),
      tier.getSoldCount()
    );
  }

  public void ensureCanManage(User actor, CampusEvent event) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    if (actor.getRole() == Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendees cannot manage events");
    }
    if (actor.getRole() != Role.SUPER_ADMIN
      && (actor.getRole() != Role.EVENT_ORGANIZER
        || !event.getOrganizer().getId().equals(actor.getId()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot manage this event");
    }
  }

  private void validateTier(TicketTierRequest request) {
    if (request.name() == null || request.name().isBlank()) {
      throw badRequest("Ticket tier name is required");
    }
    if (request.priceInCentavos() == null || request.priceInCentavos() < 0) {
      throw badRequest("Ticket tier price cannot be negative");
    }
    if (request.capacity() == null || request.capacity() < 1) {
      throw badRequest("Ticket tier capacity must be at least one");
    }
  }

  private void validateEventDates(Instant startAt, Instant endAt) {
    if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
      throw badRequest("Event end time must be after its start time");
    }
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
