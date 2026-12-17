package com.campus.events.service;

import com.campus.events.dto.OrganizerSalesReport;
import com.campus.events.dto.PagedResponse;
import com.campus.events.dto.SalesOrderRow;
import com.campus.events.model.CampusEvent;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrganizerSalesReportService {
  private static final int MAX_PAGE_SIZE = 15;
  private static final int CSV_BATCH_SIZE = 500;
  private final CampusEventRepository events;
  private final TicketTierRepository tiers;
  private final TicketOrderRepository orders;

  public OrganizerSalesReportService(
    CampusEventRepository events,
    TicketTierRepository tiers,
    TicketOrderRepository orders
  ) {
    this.events = events;
    this.tiers = tiers;
    this.orders = orders;
  }

  @Transactional(readOnly = true)
  public List<OrganizerSalesReport> details(
    User actor,
    UUID eventId,
    LocalDate from,
    LocalDate to
  ) {
    DateRange range = dateRange(from, to);
    List<CampusEvent> visibleEvents = visibleEvents(actor, eventId);
    if (visibleEvents.isEmpty()) return List.of();

    List<UUID> eventIds = visibleEvents.stream().map(CampusEvent::getId).toList();
    Map<UUID, List<TicketTier>> tiersByEvent = new HashMap<>();
    tiers.findByEvent_IdIn(eventIds).forEach(tier ->
      tiersByEvent.computeIfAbsent(tier.getEvent().getId(), ignored -> new ArrayList<>()).add(tier)
    );
    Map<UUID, List<TicketOrder>> ordersByEvent = new HashMap<>();
    for (TicketOrder order : reportOrders(actor)) {
      UUID id = order.getTier().getEvent().getId();
      if (eventIds.contains(id)) {
        ordersByEvent.computeIfAbsent(id, ignored -> new ArrayList<>()).add(order);
      }
    }

    return visibleEvents.stream()
      .map(event -> buildReport(
        event,
        tiersByEvent.getOrDefault(event.getId(), List.of()),
        ordersByEvent.getOrDefault(event.getId(), List.of()),
        range
      ))
      .toList();
  }

  @Transactional(readOnly = true)
  public PagedResponse<SalesOrderRow> orders(
    User actor,
    UUID eventId,
    LocalDate from,
    LocalDate to,
    int page,
    int requestedSize
  ) {
    DateRange range = dateRange(from, to);
    visibleEvents(actor, eventId);
    int safePage = Math.max(0, page);
    int pageSize = Math.max(1, Math.min(MAX_PAGE_SIZE, requestedSize));
    UUID organizerId = actor.getRole() == Role.SUPER_ADMIN ? null : actor.getId();
    Page<TicketOrder> result = orders.findPaidOrdersForReport(
      eventId,
      organizerId,
      range.fromInclusive(),
      range.toExclusive(),
      PageRequest.of(safePage, pageSize)
    );
    return new PagedResponse<>(
      result.getContent().stream().map(this::toOrderRow).toList(),
      safePage,
      pageSize,
      result.getTotalElements(),
      result.getTotalPages(),
      result.hasPrevious(),
      result.hasNext()
    );
  }

  @Transactional(readOnly = true)
  public byte[] exportCsv(User actor, UUID eventId, LocalDate from, LocalDate to) {
    DateRange range = dateRange(from, to);
    visibleEvents(actor, eventId);
    UUID organizerId = actor.getRole() == Role.SUPER_ADMIN ? null : actor.getId();
    StringBuilder csv = new StringBuilder("\uFEFF");
    appendCsvRow(csv, List.of(
      "Order ID", "Attendee", "Event", "Ticket tier", "Quantity", "Status",
      "Payment reference", "Unit price (centavos)", "Total (centavos)", "Paid at (UTC)"
    ));

    for (int page = 0; ; page++) {
      Page<TicketOrder> batch = orders.findPaidOrdersForReport(
        eventId,
        organizerId,
        range.fromInclusive(),
        range.toExclusive(),
        PageRequest.of(page, CSV_BATCH_SIZE)
      );
      batch.getContent().forEach(order -> {
        SalesOrderRow row = toOrderRow(order);
        appendCsvRow(csv, List.of(
          row.orderId().toString(),
          row.attendeeName(),
          row.eventTitle(),
          row.tierName(),
          Integer.toString(row.quantity()),
          row.status().name(),
          row.paymentReference() == null ? "" : row.paymentReference(),
          Integer.toString(row.unitPriceInCentavos()),
          Long.toString(row.totalInCentavos()),
          row.paidAt().toString()
        ));
      });
      if (!batch.hasNext()) break;
    }
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private List<CampusEvent> visibleEvents(User actor, UUID eventId) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    List<CampusEvent> visible = actor.getRole() == Role.SUPER_ADMIN
      ? events.findAll()
      : events.findByOrganizer_Id(actor.getId());
    if (eventId == null) return visible;
    return visible.stream()
      .filter(event -> event.getId().equals(eventId))
      .findFirst()
      .map(List::of)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
  }

  private List<TicketOrder> reportOrders(User actor) {
    return actor.getRole() == Role.SUPER_ADMIN
      ? orders.findAll()
      : orders.findByTier_Event_Organizer_Id(actor.getId());
  }

  private OrganizerSalesReport buildReport(
    CampusEvent event,
    List<TicketTier> eventTiers,
    List<TicketOrder> eventOrders,
    DateRange range
  ) {
    int totalCapacity = eventTiers.stream().mapToInt(TicketTier::getCapacity).sum();
    int reserved = 0;
    int paid = 0;
    int used = 0;
    long revenue = 0;
    Map<UUID, TierTotals> totalsByTier = new HashMap<>();
    Map<LocalDate, DayTotals> daily = new TreeMap<>();

    for (TicketOrder order : eventOrders) {
      boolean activeReservation = order.getStatus() != TicketStatus.CANCELLED;
      if (activeReservation) reserved = Math.addExact(reserved, order.getQuantity());
      if (!isPaidInRange(order, range)) continue;

      paid = Math.addExact(paid, order.getQuantity());
      long orderRevenue = Math.multiplyExact(
        (long) order.getUnitPriceInCentavos(),
        order.getQuantity()
      );
      revenue = Math.addExact(revenue, orderRevenue);

      TierTotals tierTotals = totalsByTier.computeIfAbsent(
        order.getTier().getId(),
        ignored -> new TierTotals()
      );
      tierTotals.paid = Math.addExact(tierTotals.paid, order.getQuantity());
      tierTotals.revenue = Math.addExact(tierTotals.revenue, orderRevenue);

      if (order.getStatus() == TicketStatus.USED) {
        used = Math.addExact(used, order.getQuantity());
        tierTotals.used = Math.addExact(tierTotals.used, order.getQuantity());
      }
      LocalDate paidDate = order.getPaidAt().atZone(ZoneOffset.UTC).toLocalDate();
      DayTotals day = daily.computeIfAbsent(paidDate, ignored -> new DayTotals());
      day.orders = Math.addExact(day.orders, 1);
      day.tickets = Math.addExact(day.tickets, order.getQuantity());
      day.revenue = Math.addExact(day.revenue, orderRevenue);
    }

    List<OrganizerSalesReport.TierBreakdown> tierBreakdown = eventTiers.stream()
      .sorted(Comparator.comparing(TicketTier::getName, String.CASE_INSENSITIVE_ORDER))
      .map(tier -> {
        TierTotals values = totalsByTier.getOrDefault(tier.getId(), new TierTotals());
        int tierReserved = eventOrders.stream()
          .filter(order -> order.getTier().getId().equals(tier.getId()))
          .filter(order -> order.getStatus() != TicketStatus.CANCELLED)
          .mapToInt(TicketOrder::getQuantity)
          .sum();
        return new OrganizerSalesReport.TierBreakdown(
          tier.getId(),
          tier.getName(),
          tier.getPriceInCentavos(),
          tier.getCapacity(),
          tierReserved,
          values.paid,
          values.used,
          values.revenue
        );
      })
      .toList();

    List<OrganizerSalesReport.DailySales> dailySales = daily.entrySet().stream()
      .map(entry -> new OrganizerSalesReport.DailySales(
        entry.getKey(),
        entry.getValue().orders,
        entry.getValue().tickets,
        entry.getValue().revenue
      ))
      .toList();

    return new OrganizerSalesReport(
      event.getId(),
      event.getTitle(),
      event.getStatus(),
      revenue,
      totalCapacity,
      reserved,
      paid,
      used,
      tierBreakdown,
      dailySales
    );
  }

  private boolean isPaidInRange(TicketOrder order, DateRange range) {
    return (order.getStatus() == TicketStatus.PAID || order.getStatus() == TicketStatus.USED)
      && order.getPaidAt() != null
      && (range.fromInclusive() == null || !order.getPaidAt().isBefore(range.fromInclusive()))
      && (range.toExclusive() == null || order.getPaidAt().isBefore(range.toExclusive()));
  }

  private SalesOrderRow toOrderRow(TicketOrder order) {
    String attendeeName = order.getAttendee().getFullName();
    if (attendeeName == null || attendeeName.isBlank()) {
      attendeeName = order.getAttendee().getUsername();
    }
    return new SalesOrderRow(
      order.getId(),
      attendeeName,
      order.getTier().getEvent().getTitle(),
      order.getTier().getName(),
      order.getQuantity(),
      order.getStatus(),
      order.getPaymentReference(),
      order.getUnitPriceInCentavos(),
      Math.multiplyExact((long) order.getUnitPriceInCentavos(), order.getQuantity()),
      order.getPaidAt()
    );
  }

  private DateRange dateRange(LocalDate from, LocalDate to) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The start date must be on or before the end date");
    }
    Instant fromInclusive = from == null
      ? null
      : from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant toExclusive = to == null
      ? null
      : to.plus(1, ChronoUnit.DAYS).atStartOfDay(ZoneOffset.UTC).toInstant();
    return new DateRange(fromInclusive, toExclusive);
  }

  private void appendCsvRow(StringBuilder csv, List<String> cells) {
    csv.append(cells.stream().map(this::csvCell).reduce((left, right) -> left + "," + right).orElse(""))
      .append("\r\n");
  }

  private String csvCell(String value) {
    String safeValue = value == null ? "" : value;
    if (!safeValue.isEmpty() && "=+-@".indexOf(safeValue.charAt(0)) >= 0) {
      safeValue = "'" + safeValue;
    }
    return "\"" + safeValue.replace("\"", "\"\"") + "\"";
  }

  private record DateRange(Instant fromInclusive, Instant toExclusive) {}

  private static final class TierTotals {
    private int paid;
    private int used;
    private long revenue;
  }

  private static final class DayTotals {
    private int orders;
    private int tickets;
    private long revenue;
  }
}
