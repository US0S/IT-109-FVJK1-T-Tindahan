package com.campus.events.controller;

import com.campus.events.dto.EventDtos.EventRequest;
import com.campus.events.dto.EventDtos.CampusEventResponse;
import com.campus.events.model.EventStatus;
import com.campus.events.model.User;
import com.campus.events.service.CampusEventService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/campus-events")
public class CampusEventController {
  private final CampusEventService events;

  public CampusEventController(CampusEventService events) {
    this.events = events;
  }

  @GetMapping("/published")
  public List<CampusEventResponse> published() {
    return events.published();
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<CampusEventResponse> findAll(@AuthenticationPrincipal User actor) {
    return events.findAll(actor);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public CampusEventResponse findOne(@PathVariable UUID id, @AuthenticationPrincipal User actor) {
    return events.findOne(id, actor);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public CampusEventResponse create(
    @Valid @RequestBody EventRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return events.create(request, actor);
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public CampusEventResponse update(
    @PathVariable UUID id,
    @RequestBody EventRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return events.update(id, request, actor);
  }

  @PostMapping("/{id}/approve")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public CampusEventResponse approve(@PathVariable UUID id) {
    return events.setStatus(id, EventStatus.PUBLISHED);
  }

  @PostMapping("/{id}/reject")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public CampusEventResponse reject(@PathVariable UUID id) {
    return events.setStatus(id, EventStatus.REJECTED);
  }

  @GetMapping("/reports/sales")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<Map<String, Object>> salesReport(@AuthenticationPrincipal User actor) {
    return events.salesReport(actor);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public void delete(@PathVariable UUID id) {
    events.delete(id);
  }
}
