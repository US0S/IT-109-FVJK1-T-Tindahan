package com.campus.events.repository;

import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.TicketStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CampusEventRepository extends JpaRepository<CampusEvent, UUID> {
  Optional<CampusEvent> findByTitle(String title);
  @EntityGraph(attributePaths = "organizer")
  List<CampusEvent> findByStatusOrderByStartAtAsc(EventStatus status);

  @EntityGraph(attributePaths = "organizer")
  List<CampusEvent> findAll();

  @EntityGraph(attributePaths = "organizer")
  List<CampusEvent> findByOrganizer_Id(UUID organizerId);

  @EntityGraph(attributePaths = "organizer")
  List<CampusEvent> findByStatusOrOrganizer_IdOrderByStartAtAsc(EventStatus status, UUID organizerId);

  @EntityGraph(attributePaths = "organizer")
  Optional<CampusEvent> findById(UUID id);

  @Query("""
    select e.id as eventId,
      e.title as title,
      e.status as status,
      e.organizer.id as organizerId,
      coalesce(sum(case when o.status = com.campus.events.model.TicketStatus.PAID
          or o.status = com.campus.events.model.TicketStatus.USED
        then (cast(o.quantity as long) * o.unitPriceInCentavos) else 0 end), 0L) as revenueInCentavos
    from CampusEvent e
    left join TicketTier t on t.event = e
    left join TicketOrder o on o.tier = t
    group by e.id, e.title, e.status, e.organizer.id
    """)
  List<SalesReportRow> findSalesReportRows();

  interface SalesReportRow {
    UUID getEventId();
    String getTitle();
    EventStatus getStatus();
    UUID getOrganizerId();
    Long getRevenueInCentavos();
  }
}
