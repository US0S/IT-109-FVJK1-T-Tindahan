package com.campus.events.repository;

import com.campus.events.model.EmailVerificationToken;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, UUID> {
  Optional<EmailVerificationToken> findByTokenHashAndUsedAtIsNull(String tokenHash);
  List<EmailVerificationToken> findByUser_IdAndUsedAtIsNull(UUID userId);
}
