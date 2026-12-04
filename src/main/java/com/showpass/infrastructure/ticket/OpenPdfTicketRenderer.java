package com.showpass.infrastructure.ticket;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.showpass.domain.model.OrderModels.TicketView;
import com.showpass.domain.port.TicketRenderer;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

/** OpenPDF ticket pass generator producing clean printable PDF passes. */
@Component
public class OpenPdfTicketRenderer implements TicketRenderer {

  private static final DateTimeFormatter DATE_FMT =
      DateTimeFormatter.ofPattern("EEE, dd MMM yyyy • h:mm a z")
          .withZone(ZoneId.of("Asia/Kolkata"));

  @Override
  public byte[] renderPdfPass(TicketView ticket, String orderNumber) {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Document doc = new Document();
      PdfWriter.getInstance(doc, out);
      doc.open();

      Font brandFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new Color(79, 70, 229));
      Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.BLACK);
      Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11, Color.DARK_GRAY);
      Font codeFont = FontFactory.getFont(FontFactory.COURIER_BOLD, 13, Color.BLACK);

      doc.add(new Paragraph("SHOWPASS — OFFICIAL DIGITAL PASS", brandFont));
      doc.add(new Paragraph(" "));
      doc.add(new Paragraph(ticket.eventTitle(), titleFont));
      doc.add(new Paragraph(ticket.venueName() + ", " + ticket.cityName(), bodyFont));
      doc.add(new Paragraph("Showtime: " + DATE_FMT.format(ticket.showtimeStart()), bodyFont));
      doc.add(new Paragraph(" "));

      String seatLine =
          ticket.rowLabel() != null && ticket.seatNumber() != null
              ? ticket.sectionName()
                  + " • Row "
                  + ticket.rowLabel()
                  + ", Seat "
                  + ticket.seatNumber()
              : ticket.sectionName() + " • General Admission × " + ticket.quantity();
      doc.add(new Paragraph("Admission: " + seatLine, titleFont));
      doc.add(new Paragraph("Order Reference: " + orderNumber, bodyFont));
      doc.add(new Paragraph("Ticket Code: " + ticket.ticketCode(), codeFont));
      doc.add(new Paragraph("Status: " + ticket.status().name(), bodyFont));
      doc.add(new Paragraph(" "));
      doc.add(
          new Paragraph(
              "Note: Live entry requires the rotating SafeTix-style QR in your ShowPass wallet. Screenshots expire every 15 seconds.",
              bodyFont));

      doc.close();
      return out.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to generate ticket PDF", ex);
    }
  }
}
