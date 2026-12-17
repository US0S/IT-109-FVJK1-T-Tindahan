package com.campus.events.repository;

import com.campus.events.model.PasswordResetRequest;
import com.campus.events.model.PasswordResetRequestStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetRequestRepository extends
  JpaRepository<PasswordResetRequest, UUID>,
  JpaSpecificationExecutor<PasswordResetRequest> {
  boolean existsByEmailAndStatus(String email, PasswordResetRequestStatus status);

  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  Optional<PasswordResetRequest> findFirstByUser_IdAndStatusInOrderByCreatedAtDesc(
    UUID userId,
    Collection<PasswordResetRequestStatus> statuses
  );

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  @Query("select request from PasswordResetRequest request where request.id = :id")
  Optional<PasswordResetRequest> findByIdForUpdate(@Param("id") UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  @Query("""
    select request from PasswordResetRequest request
    where request.tokenHash = :tokenHash
      and request.status = com.campus.events.model.PasswordResetRequestStatus.APPROVED
    """)
  Optional<PasswordResetRequest> findApprovedByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

  long countByStatus(PasswordResetRequestStatus status);

  @Override
  @EntityGraph(attributePaths = {"user", "reviewedBy"})
  Page<PasswordResetRequest> findAll(
    Specification<PasswordResetRequest> specification,
    Pageable pageable
  );

  @Modifying
  @Query("""
    update PasswordResetRequest request
    set request.status = com.campus.events.model.PasswordResetRequestStatus.EXPIRED
    where request.status = com.campus.events.model.PasswordResetRequestStatus.APPROVED
      and request.tokenExpiresAt <= :now
    """)
  int expireApprovedRequests(@Param("now") Instant now);
}
