package com.campus.events.repository;

import com.campus.events.model.PaymentWebhookEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, UUID> {
  boolean existsByEventKey(String eventKey);
}
