package com.showpass.application.service.orders;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.port.TicketQrSigner;
import com.showpass.domain.port.TicketStore;
import com.showpass.domain.port.TicketStore.IssueTicketCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Issues digital tickets with unique codes and per-ticket HMAC QR secrets. */
@Service
public class ShowPassTicketIssuer {

  private final TicketStore ticketStore;
  private final TicketQrSigner qrSigner;

  public ShowPassTicketIssuer(TicketStore ticketStore, TicketQrSigner qrSigner) {
    this.ticketStore = ticketStore;
    this.qrSigner = qrSigner;
  }

  public void issueForOrder(OrderDetail order) {
    List<IssueTicketCommand> commands = new ArrayList<>();
    for (OrderItemRecord item : order.items()) {
      String code =
          "SP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
      String secret = qrSigner.generateSecret();
      commands.add(
          new IssueTicketCommand(
              order.id(),
              item.id(),
              order.userId(),
              order.showtimeId(),
              item.showSeatId(),
              item.sectionId(),
              item.sectionName(),
              item.rowLabel(),
              item.seatNumber(),
              item.quantity(),
              item.unitPriceMinorUnits(),
              item.currency(),
              code,
              secret));
    }
    ticketStore.issueTickets(commands);
  }
}
