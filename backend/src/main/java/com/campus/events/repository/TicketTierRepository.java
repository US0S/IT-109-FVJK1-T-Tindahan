package com.campus.events.repository;

import com.campus.events.model.TicketTier;
import com.campus.events.model.EventStatus;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketTierRepository extends JpaRepository<TicketTier, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select tier from TicketTier tier join fetch tier.event where tier.id = :id")
  Optional<TicketTier> findByIdForUpdate(@Param("id") UUID id);

  List<TicketTier> findByEvent_Id(UUID eventId);

  @EntityGraph(attributePaths = "event")
  List<TicketTier> findByEvent_IdIn(List<UUID> eventIds);

  @EntityGraph(attributePaths = {"event", "event.organizer"})
  List<TicketTier> findByEvent_Status(EventStatus status);
}
