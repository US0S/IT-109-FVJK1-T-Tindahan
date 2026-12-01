package com.campus.events.repository;

import com.campus.events.model.TicketOrder;
import java.util.Collection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketOrderRepository extends JpaRepository<TicketOrder, UUID> {
  Optional<TicketOrder> findByTicketUuid(UUID ticketUuid);

  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer"})
  List<TicketOrder> findByTier_Event_Organizer_Id(UUID organizerId);

  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer", "paymentSession"})
  List<TicketOrder> findByAttendee_Id(UUID attendeeId);

  @Override
  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer"})
  List<TicketOrder> findAll();

  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer", "paymentSession"})
  @Query("select ticketOrder from TicketOrder ticketOrder where ticketOrder.id in :ids")
  List<TicketOrder> findForCheckoutByIdIn(@Param("ids") Collection<UUID> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer", "paymentSession"})
  @Query("select ticketOrder from TicketOrder ticketOrder where ticketOrder.id in :ids")
  List<TicketOrder> findForCheckoutByIdInForUpdate(@Param("ids") Collection<UUID> ids);

  @EntityGraph(attributePaths = {"attendee", "tier", "tier.event", "tier.event.organizer"})
  List<TicketOrder> findByPaymentSession_Id(UUID paymentSessionId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select ticketOrder from TicketOrder ticketOrder where ticketOrder.ticketUuid = :ticketUuid")
  Optional<TicketOrder> findByTicketUuidForUpdate(@Param("ticketUuid") UUID ticketUuid);
}
