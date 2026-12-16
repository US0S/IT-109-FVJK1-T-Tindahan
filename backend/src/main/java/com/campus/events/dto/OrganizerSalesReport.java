package com.campus.events.dto;

import com.campus.events.model.EventStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record OrganizerSalesReport(
  UUID eventId,
  String title,
  EventStatus status,
  long revenueInCentavos,
  int totalCapacity,
  int reservedTickets,
  int paidTickets,
  int usedTickets,
  List<TierBreakdown> tiers,
  List<DailySales> dailySales
) {
  public record TierBreakdown(
    UUID tierId,
    String name,
    int priceInCentavos,
    int capacity,
    int reservedTickets,
    int paidTickets,
    int usedTickets,
    long revenueInCentavos
  ) {}

  public record DailySales(
    LocalDate date,
    int orders,
    int tickets,
    long revenueInCentavos
  ) {}
}
