package com.campus.events.repository;

import com.campus.events.model.OrganizerApplication;
import com.campus.events.model.OrganizerApplicationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface OrganizerApplicationRepository extends JpaRepository<OrganizerApplication, UUID> {
  boolean existsByUser_Id(UUID userId);

  boolean existsByUser_IdAndStatus(UUID userId, OrganizerApplicationStatus status);

  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  List<OrganizerApplication> findByUser_IdOrderByCreatedAtDesc(UUID userId);

  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  List<OrganizerApplication> findByStatusOrderByCreatedAtAsc(OrganizerApplicationStatus status);

  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  List<OrganizerApplication> findAllByOrderByCreatedAtDesc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  Optional<OrganizerApplication> findById(UUID id);
}
