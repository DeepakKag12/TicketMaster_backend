package com.showpass.domain.port;

import com.showpass.domain.model.OrderModels.TicketView;

/** Generates downloadable PDF ticket passes. */
public interface TicketRenderer {

  byte[] renderPdfPass(TicketView ticket, String orderNumber);
}
