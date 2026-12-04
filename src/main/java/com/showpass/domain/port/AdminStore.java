package com.showpass.domain.port;

import com.showpass.domain.model.DeliveryModels.AdminEventRow;
import com.showpass.domain.model.DeliveryModels.AdminOrganizerRow;
import com.showpass.domain.model.DeliveryModels.AdminOverview;
import com.showpass.domain.model.DeliveryModels.AuditLogRow;
import java.util.List;
import java.util.UUID;

/** Port for platform-level Admin governance and audit trail queries. */
public interface AdminStore {

  AdminOverview getOverview();

  List<AdminOrganizerRow> listOrganizers();

  void updateOrganizerStatus(UUID userId, String status);

  List<AdminEventRow> listEvents();

  void updateEventModeration(UUID eventId, String moderationStatus);

  List<AuditLogRow> listAuditLogs(String actionFilter, int limit);
}
