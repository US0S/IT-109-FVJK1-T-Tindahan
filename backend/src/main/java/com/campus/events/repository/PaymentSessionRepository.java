package com.campus.events.repository;

import com.campus.events.model.PaymentSession;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentSessionRepository extends JpaRepository<PaymentSession, UUID> {
  @EntityGraph(attributePaths = "user")
  Optional<PaymentSession> findByReferenceIdAndUser_Id(String referenceId, UUID userId);

  @EntityGraph(attributePaths = "user")
  Optional<PaymentSession> findByExternalSessionId(String externalSessionId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select paymentSession from PaymentSession paymentSession where paymentSession.id = :id")
  Optional<PaymentSession> findByIdForUpdate(@Param("id") UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select paymentSession from PaymentSession paymentSession where paymentSession.externalSessionId = :externalSessionId")
  Optional<PaymentSession> findByExternalSessionIdForUpdate(@Param("externalSessionId") String externalSessionId);
}
