package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.AdminEventRow;
import com.showpass.domain.model.DeliveryModels.AdminOrganizerRow;
import com.showpass.domain.model.DeliveryModels.AdminOverview;
import com.showpass.domain.model.DeliveryModels.AuditLogRow;
import com.showpass.domain.port.AdminStore;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter for platform-wide Admin moderation, organizer verification, and audit logs. */
@Repository
public class JdbcAdminStoreAdapter implements AdminStore {

  private static final Set<String> ALLOWED_ORG_STATUSES =
      Set.of("PENDING", "APPROVED", "SUSPENDED");
  private static final Set<String> ALLOWED_MODERATION = Set.of("ACTIVE", "SUSPENDED");

  private final JdbcTemplate jdbc;

  public JdbcAdminStoreAdapter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public AdminOverview getOverview() {
    long totalUsers = queryCount("SELECT COUNT(*) FROM users");
    long totalOrganizers =
        queryCount("SELECT COUNT(*) FROM users WHERE role IN ('ORGANIZER', 'ADMIN')");
    long pendingOrganizers =
        queryCount("SELECT COUNT(*) FROM organizer_profiles WHERE verification_status = 'PENDING'");
    long totalEvents = queryCount("SELECT COUNT(*) FROM events");
    long suspendedEvents =
        queryCount("SELECT COUNT(*) FROM events WHERE moderation_status = 'SUSPENDED'");
    long totalOrders = queryCount("SELECT COUNT(*) FROM orders WHERE status = 'CONFIRMED'");
    Long gmv =
        jdbc.queryForObject(
            "SELECT COALESCE(SUM(grand_total_minor), 0) FROM orders WHERE status = 'CONFIRMED'",
            Long.class);
    long totalAuditLogs = queryCount("SELECT COUNT(*) FROM audit_logs");

    return new AdminOverview(
        totalUsers,
        totalOrganizers,
        pendingOrganizers,
        totalEvents,
        suspendedEvents,
        totalOrders,
        gmv == null ? 0L : gmv,
        totalAuditLogs);
  }

  @Override
  public List<AdminOrganizerRow> listOrganizers() {
    return jdbc.query(
        """
        SELECT u.id, u.full_name, u.email,
               COALESCE(op.display_name, u.full_name) AS display_name,
               COALESCE(op.support_email, u.email) AS support_email,
               op.gstin,
               COALESCE(op.verification_status, 'PENDING') AS verification_status,
               COUNT(e.id) AS event_count,
               u.created_at
        FROM users u
        LEFT JOIN organizer_profiles op ON op.user_id = u.id
        LEFT JOIN events e ON e.organizer_id = u.id
        WHERE u.role IN ('ORGANIZER', 'ADMIN')
        GROUP BY u.id, u.full_name, u.email, op.display_name, op.support_email, op.gstin, op.verification_status, u.created_at
        ORDER BY u.created_at DESC
        """,
        (rs, rowNum) ->
            new AdminOrganizerRow(
                rs.getObject("id", UUID.class),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("display_name"),
                rs.getString("support_email"),
                rs.getString("gstin"),
                rs.getString("verification_status"),
                rs.getLong("event_count"),
                rs.getTimestamp("created_at").toInstant()));
  }

  @Override
  public void updateOrganizerStatus(UUID userId, String status) {
    String normalized = status == null ? "" : status.trim().toUpperCase();
    if (!ALLOWED_ORG_STATUSES.contains(normalized)) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Invalid organizer verification status: " + status);
    }
    int updated =
        jdbc.update(
            """
            INSERT INTO organizer_profiles (user_id, display_name, support_email, verification_status)
            SELECT id, full_name, email, ?
            FROM users WHERE id = ?
            ON CONFLICT (user_id) DO UPDATE
            SET verification_status = EXCLUDED.verification_status, updated_at = NOW()
            """,
            normalized,
            userId);
    if (updated == 0) {
      throw new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Organizer user not found.");
    }
  }

  @Override
  public List<AdminEventRow> listEvents() {
    return jdbc.query(
        """
        SELECT e.id, e.slug, e.title, u.email AS organizer_email, e.category, e.status,
               e.moderation_status, e.created_at
        FROM events e
        JOIN users u ON u.id = e.organizer_id
        ORDER BY e.created_at DESC
        LIMIT 100
        """,
        (rs, rowNum) ->
            new AdminEventRow(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("organizer_email"),
                rs.getString("category"),
                rs.getString("status"),
                rs.getString("moderation_status"),
                rs.getTimestamp("created_at").toInstant()));
  }

  @Override
  public void updateEventModeration(UUID eventId, String moderationStatus) {
    String normalized = moderationStatus == null ? "" : moderationStatus.trim().toUpperCase();
    if (!ALLOWED_MODERATION.contains(normalized)) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Invalid moderation status: " + moderationStatus);
    }
    int updated =
        jdbc.update(
            "UPDATE events SET moderation_status = ?, updated_at = NOW() WHERE id = ?",
            normalized,
            eventId);
    if (updated == 0) {
      throw new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Event not found.");
    }
  }

  @Override
  public List<AuditLogRow> listAuditLogs(String actionFilter, int limit) {
    int safeLimit = Math.max(1, Math.min(limit, 200));
    if (actionFilter != null && !actionFilter.isBlank()) {
      String pattern = "%" + actionFilter.trim().toUpperCase() + "%";
      return jdbc.query(
          """
          SELECT a.id, a.actor_id, u.email AS actor_email, a.action, a.target_type, a.target_id,
                 a.metadata::text AS metadata_json, a.ip_address, a.created_at
          FROM audit_logs a
          LEFT JOIN users u ON u.id = a.actor_id
          WHERE UPPER(a.action) LIKE ?
          ORDER BY a.created_at DESC
          LIMIT ?
          """,
          (rs, rowNum) ->
              new AuditLogRow(
                  rs.getObject("id", UUID.class),
                  rs.getObject("actor_id", UUID.class),
                  rs.getString("actor_email"),
                  rs.getString("action"),
                  rs.getString("target_type"),
                  rs.getObject("target_id", UUID.class),
                  rs.getString("metadata_json"),
                  rs.getString("ip_address"),
                  rs.getTimestamp("created_at").toInstant()),
          pattern,
          safeLimit);
    }
    return jdbc.query(
        """
        SELECT a.id, a.actor_id, u.email AS actor_email, a.action, a.target_type, a.target_id,
               a.metadata::text AS metadata_json, a.ip_address, a.created_at
        FROM audit_logs a
        LEFT JOIN users u ON u.id = a.actor_id
        ORDER BY a.created_at DESC
        LIMIT ?
        """,
        (rs, rowNum) ->
            new AuditLogRow(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("actor_email"),
                rs.getString("action"),
                rs.getString("target_type"),
                rs.getObject("target_id", UUID.class),
                rs.getString("metadata_json"),
                rs.getString("ip_address"),
                rs.getTimestamp("created_at").toInstant()),
        safeLimit);
  }

  private long queryCount(String sql) {
    Long count = jdbc.queryForObject(sql, Long.class);
    return count == null ? 0L : count;
  }
}
