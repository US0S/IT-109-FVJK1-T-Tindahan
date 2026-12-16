package com.campus.events.repository;

import com.campus.events.model.EmailChangeRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailChangeRequestRepository extends JpaRepository<EmailChangeRequest, UUID> {
  Optional<EmailChangeRequest> findByTokenHashAndUsedAtIsNull(String tokenHash);
  List<EmailChangeRequest> findByUser_IdAndUsedAtIsNull(UUID userId);
  boolean existsByNewEmailAndUsedAtIsNull(String newEmail);
}
