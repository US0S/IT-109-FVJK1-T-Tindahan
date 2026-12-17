package com.campus.events.controller;

import com.campus.events.dto.EventDtos.EventRequest;
import com.campus.events.dto.EventDtos.CampusEventResponse;
import com.campus.events.dto.EventDtos.RejectEventRequest;
import com.campus.events.dto.OrganizerSalesReport;
import com.campus.events.dto.PagedResponse;
import com.campus.events.dto.SalesOrderRow;
import com.campus.events.model.EventStatus;
import com.campus.events.model.User;
import com.campus.events.service.CampusEventService;
import com.campus.events.service.OrganizerSalesReportService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/campus-events")
public class CampusEventController {
  private final CampusEventService events;
  private final OrganizerSalesReportService salesReports;

  public CampusEventController(CampusEventService events, OrganizerSalesReportService salesReports) {
    this.events = events;
    this.salesReports = salesReports;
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
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public CampusEventResponse create(
    @Valid @RequestBody EventRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return events.create(request, actor);
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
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
    return events.setStatus(id, EventStatus.PUBLISHED, null);
  }

  @PostMapping("/{id}/reject")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public CampusEventResponse reject(
    @PathVariable UUID id,
    @Valid @RequestBody RejectEventRequest request
  ) {
    return events.setStatus(id, EventStatus.REJECTED, request.reviewNotes());
  }

  @GetMapping("/reports/sales")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<Map<String, Object>> salesReport(@AuthenticationPrincipal User actor) {
    return events.salesReport(actor);
  }

  @GetMapping("/reports/sales/details")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<OrganizerSalesReport> detailedSalesReport(
    @AuthenticationPrincipal User actor,
    @RequestParam(required = false) UUID eventId,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
  ) {
    return salesReports.details(actor, eventId, from, to);
  }

  @GetMapping("/reports/sales/orders")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public PagedResponse<SalesOrderRow> reportOrders(
    @AuthenticationPrincipal User actor,
    @RequestParam(required = false) UUID eventId,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
    @RequestParam(defaultValue = "0") int page,
    @RequestParam(defaultValue = "15") int size
  ) {
    return salesReports.orders(actor, eventId, from, to, page, size);
  }

  @GetMapping(value = "/reports/sales/export", produces = "text/csv")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public ResponseEntity<byte[]> exportSalesReport(
    @AuthenticationPrincipal User actor,
    @RequestParam(required = false) UUID eventId,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
  ) {
    return ResponseEntity.ok()
      .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"campus-event-sales.csv\"")
      .contentType(new MediaType("text", "csv"))
      .body(salesReports.exportCsv(actor, eventId, from, to));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public void delete(@PathVariable UUID id) {
    events.delete(id);
  }
}
