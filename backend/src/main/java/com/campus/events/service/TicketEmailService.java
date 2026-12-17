package com.campus.events.service;

import com.campus.events.model.TicketOrder;
import com.campus.events.repository.TicketOrderRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.util.ByteArrayDataSource;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketEmailService {
  private final JavaMailSender mailSender;
  private final TicketOrderRepository orders;
  private final boolean enabled;
  private final String from;

  public TicketEmailService(
    JavaMailSender mailSender,
    TicketOrderRepository orders,
    @Value("${app.email-verification.enabled:false}") boolean enabled,
    @Value("${app.email-verification.from:}") String from
  ) {
    this.mailSender = mailSender;
    this.orders = orders;
    this.enabled = enabled;
    this.from = from;
  }

  @Async
  public void sendPaidTicketAsync(TicketOrder order) {
    if (order.getQrEmailSentAt() != null) return;
    try {
      send(order);
    } catch (Exception exception) {
      org.slf4j.LoggerFactory.getLogger(TicketEmailService.class)
        .error("Automatic ticket email failed for order {}", order.getId(), exception);
    }
  }

  @Transactional
  public void resend(TicketOrder order) {
    if (!enabled || from.isBlank()) {
      throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
        "Ticket email is not configured"
      );
    }
    order.setQrEmailSentAt(null);
    send(order);
  }

  private void send(TicketOrder order) {
    if (!enabled || from.isBlank()) {
      throw new IllegalStateException("Ticket email is not configured");
    }
    MimeMessage message = mailSender.createMimeMessage();
    try {
      MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
      helper.setFrom(from);
      helper.setTo(order.getAttendee().getEmail());
      helper.setSubject("Your ticket for " + order.getTier().getEvent().getTitle());

      BitMatrix matrix = new QRCodeWriter().encode(
        order.getTicketUuid().toString(),
        BarcodeFormat.QR_CODE,
        320,
        320
      );
      java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
      MatrixToImageWriter.writeToStream(matrix, "PNG", png);
      String html = """
        <h2>%s</h2>
        <p><strong>Attendee:</strong> %s</p>
        <p><strong>Date:</strong> %s</p>
        <p><strong>Venue:</strong> %s</p>
        <p><strong>Tier:</strong> %s</p>
        <p><strong>Order:</strong> %s</p>
        <p><strong>Payment reference:</strong> %s</p>
        <p><strong>Amount paid:</strong> PHP %.2f</p>
        <img src="cid:ticket-qr" alt="Ticket QR code" />
        <p><strong>Ticket UUID:</strong> %s</p>
        """.formatted(
          order.getTier().getEvent().getTitle(),
          order.getAttendee().getFullName(),
          order.getTier().getEvent().getStartAt(),
          order.getTier().getEvent().getVenue(),
          order.getTier().getName(),
          order.getId(),
          order.getPaymentReference(),
          (order.getUnitPriceInCentavos() * order.getQuantity()) / 100.0,
          order.getTicketUuid()
        );
      helper.setText(html, true);
      helper.addInline("ticket-qr",
        new ByteArrayResource(png.toByteArray()) {
          @Override public String getFilename() { return "ticket-qr.png"; }
        },
        "image/png");
      mailSender.send(message);
      order.setQrEmailSentAt(Instant.now());
      orders.save(order);
    } catch (Exception exception) {
      throw new RuntimeException("Unable to build or send ticket email", exception);
    }
  }
}
