package com.showpass.application.usecase.delivery;

import com.showpass.domain.model.DeliveryModels.AdminEventRow;
import com.showpass.domain.model.DeliveryModels.AdminOrganizerRow;
import com.showpass.domain.model.DeliveryModels.AdminOverview;
import com.showpass.domain.model.DeliveryModels.AuditLogRow;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.AdminStore;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Authorizer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Application service for Admin platform governance, moderation, and audit logs. */
@Service
public class AdminGovernanceService {

  private final Authorizer authorizer;
  private final AdminStore adminStore;
  private final AuditLogger auditLogger;

  public AdminGovernanceService(
      Authorizer authorizer, AdminStore adminStore, AuditLogger auditLogger) {
    this.authorizer = authorizer;
    this.adminStore = adminStore;
    this.auditLogger = auditLogger;
  }

  public AdminOverview getOverview() {
    authorizer.requireRole(Role.ADMIN);
    return adminStore.getOverview();
  }

  public List<AdminOrganizerRow> listOrganizers() {
    authorizer.requireRole(Role.ADMIN);
    return adminStore.listOrganizers();
  }

  public void updateOrganizerStatus(UUID organizerUserId, String status) {
    authorizer.requireRole(Role.ADMIN);
    UUID adminId = authorizer.requireCurrentUserId();
    adminStore.updateOrganizerStatus(organizerUserId, status);
    auditLogger.log(
        adminId,
        "ADMIN_ORGANIZER_STATUS_CHANGED",
        "USER",
        organizerUserId,
        Map.of("verificationStatus", status.trim().toUpperCase()),
        null);
  }

  public List<AdminEventRow> listEvents() {
    authorizer.requireRole(Role.ADMIN);
    return adminStore.listEvents();
  }

  public void updateEventModeration(UUID eventId, String moderationStatus) {
    authorizer.requireRole(Role.ADMIN);
    UUID adminId = authorizer.requireCurrentUserId();
    adminStore.updateEventModeration(eventId, moderationStatus);
    auditLogger.log(
        adminId,
        "ADMIN_EVENT_MODERATED",
        "EVENT",
        eventId,
        Map.of("moderationStatus", moderationStatus.trim().toUpperCase()),
        null);
  }

  public List<AuditLogRow> listAuditLogs(String actionFilter, int limit) {
    authorizer.requireRole(Role.ADMIN);
    return adminStore.listAuditLogs(actionFilter, limit);
  }
}
