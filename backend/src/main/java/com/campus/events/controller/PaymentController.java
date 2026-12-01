package com.campus.events.controller;

import com.campus.events.dto.PaymentDtos.CheckoutRequest;
import com.campus.events.dto.PaymentDtos.PaymentResponse;
import com.campus.events.model.User;
import com.campus.events.service.PaymentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasRole('ATTENDEE')")
public class PaymentController {
  private final PaymentService payments;

  public PaymentController(PaymentService payments) {
    this.payments = payments;
  }

  @PostMapping("/checkout")
  public PaymentResponse checkout(
    @Valid @RequestBody CheckoutRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return payments.checkout(request.orderIds(), request.contactName(), actor);
  }

  @GetMapping("/{referenceId}")
  public PaymentResponse get(
    @PathVariable String referenceId,
    @AuthenticationPrincipal User actor
  ) {
    return payments.get(referenceId, actor);
  }

  @PostMapping("/{referenceId}/sync")
  public PaymentResponse sync(
    @PathVariable String referenceId,
    @AuthenticationPrincipal User actor
  ) {
    return payments.sync(referenceId, actor);
  }
}
