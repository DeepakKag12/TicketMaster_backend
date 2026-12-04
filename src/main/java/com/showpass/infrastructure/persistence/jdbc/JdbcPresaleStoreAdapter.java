package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.EventSaleStatus;
import com.showpass.domain.model.DeliveryModels.PresaleCode;
import com.showpass.domain.model.DeliveryModels.PresaleStage;
import com.showpass.domain.model.DeliveryModels.PresaleValidationResult;
import com.showpass.domain.port.PresaleStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter for presale stages, access codes, and atomic redemption enforcement. */
@Repository
public class JdbcPresaleStoreAdapter implements PresaleStore {

  private final JdbcTemplate jdbc;

  public JdbcPresaleStoreAdapter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<PresaleStage> listStagesForEvent(UUID eventId) {
    List<PresaleStageRow> stageRows =
        jdbc.query(
            """
            SELECT id, event_id, name, stage_type, starts_at, ends_at, ticket_limit_override, sort_order
            FROM presale_stages
            WHERE event_id = ?
            ORDER BY sort_order ASC, starts_at ASC
            """,
            (rs, rowNum) ->
                new PresaleStageRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    rs.getString("name"),
                    rs.getString("stage_type"),
                    rs.getTimestamp("starts_at").toInstant(),
                    rs.getTimestamp("ends_at").toInstant(),
                    rs.getObject("ticket_limit_override", Integer.class),
                    rs.getInt("sort_order")),
            eventId);
    if (stageRows.isEmpty()) {
      return List.of();
    }

    List<PresaleCode> codeRows =
        jdbc.query(
            """
            SELECT pc.id, pc.stage_id, pc.code, pc.max_uses, pc.uses_count, pc.per_user_limit
            FROM presale_codes pc
            JOIN presale_stages ps ON ps.id = pc.stage_id
            WHERE ps.event_id = ?
            ORDER BY pc.created_at ASC
            """,
            (rs, rowNum) ->
                new PresaleCode(
                    rs.getObject("id", UUID.class),
                    rs.getObject("stage_id", UUID.class),
                    rs.getString("code"),
                    rs.getInt("max_uses"),
                    rs.getInt("uses_count"),
                    rs.getInt("per_user_limit")),
            eventId);

    Map<UUID, List<PresaleCode>> codesByStage = new LinkedHashMap<>();
    for (PresaleCode c : codeRows) {
      codesByStage.computeIfAbsent(c.stageId(), ignored -> new ArrayList<>()).add(c);
    }

    return stageRows.stream()
        .map(
            s ->
                new PresaleStage(
                    s.id(),
                    s.eventId(),
                    s.name(),
                    s.stageType(),
                    s.startsAt(),
                    s.endsAt(),
                    s.ticketLimitOverride(),
                    s.sortOrder(),
                    codesByStage.getOrDefault(s.id(), List.of())))
        .toList();
  }

  @Override
  public PresaleStage createStage(
      UUID eventId,
      String name,
      String stageType,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride,
      List<String> codes,
      int maxUsesPerCode,
      int perUserLimit) {
    if (endsAt == null || startsAt == null || !endsAt.isAfter(startsAt)) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Presale stage endsAt must be after startsAt.");
    }
    UUID stageId = UUID.randomUUID();
    Integer nextSort =
        jdbc.queryForObject(
            "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM presale_stages WHERE event_id = ?",
            Integer.class,
            eventId);
    int sortOrder = nextSort == null ? 1 : nextSort;
    String normalizedType = stageType == null ? "CODE" : stageType.trim().toUpperCase();
    jdbc.update(
        """
        INSERT INTO presale_stages (id, event_id, name, stage_type, starts_at, ends_at, ticket_limit_override, sort_order)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        stageId,
        eventId,
        name.trim(),
        normalizedType,
        Timestamp.from(startsAt),
        Timestamp.from(endsAt),
        ticketLimitOverride,
        sortOrder);

    List<PresaleCode> createdCodes = new ArrayList<>();
    if (codes != null) {
      for (String rawCode : codes) {
        if (rawCode == null || rawCode.isBlank()) {
          continue;
        }
        String cleanCode = rawCode.trim().toUpperCase();
        UUID codeId = UUID.randomUUID();
        jdbc.update(
            """
            INSERT INTO presale_codes (id, stage_id, code, max_uses, uses_count, per_user_limit)
            VALUES (?, ?, ?, ?, 0, ?)
            """,
            codeId,
            stageId,
            cleanCode,
            maxUsesPerCode,
            perUserLimit);
        createdCodes.add(
            new PresaleCode(codeId, stageId, cleanCode, maxUsesPerCode, 0, perUserLimit));
      }
    }

    return new PresaleStage(
        stageId,
        eventId,
        name.trim(),
        normalizedType,
        startsAt,
        endsAt,
        ticketLimitOverride,
        sortOrder,
        createdCodes);
  }

  @Override
  public EventSaleStatus getEventSaleStatus(UUID eventId) {
    List<EventMeta> metas =
        jdbc.query(
            "SELECT id, on_sale_at, status, ticket_limit_per_order FROM events WHERE id = ?",
            (rs, rowNum) ->
                new EventMeta(
                    rs.getObject("id", UUID.class),
                    rs.getTimestamp("on_sale_at") == null
                        ? null
                        : rs.getTimestamp("on_sale_at").toInstant(),
                    rs.getString("status"),
                    rs.getInt("ticket_limit_per_order")),
            eventId);
    if (metas.isEmpty()) {
      throw new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Event not found.");
    }
    EventMeta meta = metas.getFirst();
    Instant now = Instant.now();

    if ("CANCELLED".equals(meta.status()) || "OFF_SALE".equals(meta.status())) {
      return new EventSaleStatus(
          eventId, "ENDED", meta.onSaleAt(), null, null, false, meta.ticketLimitPerOrder());
    }

    List<PresaleStageRow> activeStages =
        jdbc.query(
            """
            SELECT id, event_id, name, stage_type, starts_at, ends_at, ticket_limit_override, sort_order
            FROM presale_stages
            WHERE event_id = ? AND starts_at <= ? AND ends_at >= ?
            ORDER BY sort_order ASC
            """,
            (rs, rowNum) ->
                new PresaleStageRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    rs.getString("name"),
                    rs.getString("stage_type"),
                    rs.getTimestamp("starts_at").toInstant(),
                    rs.getTimestamp("ends_at").toInstant(),
                    rs.getObject("ticket_limit_override", Integer.class),
                    rs.getInt("sort_order")),
            eventId,
            Timestamp.from(now),
            Timestamp.from(now));

    boolean generalStarted = meta.onSaleAt() == null || !meta.onSaleAt().isAfter(now);
    if (generalStarted) {
      Integer limit =
          activeStages.isEmpty() || activeStages.getFirst().ticketLimitOverride() == null
              ? meta.ticketLimitPerOrder()
              : activeStages.getFirst().ticketLimitOverride();
      return new EventSaleStatus(
          eventId,
          "GENERAL_ON_SALE",
          meta.onSaleAt(),
          null,
          activeStages.isEmpty() ? null : activeStages.getFirst().name(),
          false,
          limit);
    }

    if (!activeStages.isEmpty()) {
      PresaleStageRow stage = activeStages.getFirst();
      Integer limit =
          stage.ticketLimitOverride() != null
              ? stage.ticketLimitOverride()
              : meta.ticketLimitPerOrder();
      return new EventSaleStatus(
          eventId,
          "PRESALE_ACTIVE",
          meta.onSaleAt(),
          meta.onSaleAt(),
          stage.name(),
          "CODE".equals(stage.stageType()),
          limit);
    }

    List<Timestamp> nextStageStarts =
        jdbc.queryForList(
            """
            SELECT starts_at FROM presale_stages
            WHERE event_id = ? AND starts_at > ?
            ORDER BY starts_at ASC LIMIT 1
            """,
            Timestamp.class,
            eventId,
            Timestamp.from(now));
    Instant nextWindow =
        nextStageStarts.isEmpty()
            ? meta.onSaleAt()
            : (nextStageStarts.getFirst().toInstant().isBefore(meta.onSaleAt())
                ? nextStageStarts.getFirst().toInstant()
                : meta.onSaleAt());

    return new EventSaleStatus(
        eventId, "UPCOMING", meta.onSaleAt(), nextWindow, null, false, meta.ticketLimitPerOrder());
  }

  @Override
  public PresaleValidationResult validateCode(UUID eventId, UUID userId, String code) {
    if (code == null || code.isBlank()) {
      return new PresaleValidationResult(false, null, null, null, null, "Presale code required.");
    }
    String normalized = code.trim().toUpperCase();
    Instant now = Instant.now();
    List<CodeLookup> rows =
        jdbc.query(
            """
            SELECT pc.id AS code_id, pc.stage_id, pc.max_uses, pc.uses_count, pc.per_user_limit,
                   ps.name AS stage_name, ps.starts_at, ps.ends_at, ps.ticket_limit_override
            FROM presale_codes pc
            JOIN presale_stages ps ON ps.id = pc.stage_id
            WHERE ps.event_id = ? AND UPPER(pc.code) = ?
            """,
            (rs, rowNum) ->
                new CodeLookup(
                    rs.getObject("code_id", UUID.class),
                    rs.getObject("stage_id", UUID.class),
                    rs.getInt("max_uses"),
                    rs.getInt("uses_count"),
                    rs.getInt("per_user_limit"),
                    rs.getString("stage_name"),
                    rs.getTimestamp("starts_at").toInstant(),
                    rs.getTimestamp("ends_at").toInstant(),
                    rs.getObject("ticket_limit_override", Integer.class)),
            eventId,
            normalized);

    if (rows.isEmpty()) {
      return new PresaleValidationResult(
          false, null, null, null, null, "Invalid presale code for this event.");
    }
    CodeLookup row = rows.getFirst();
    if (now.isBefore(row.startsAt()) || now.isAfter(row.endsAt())) {
      return new PresaleValidationResult(
          false,
          row.stageId(),
          row.codeId(),
          row.stageName(),
          null,
          "Presale window is not active.");
    }
    if (row.usesCount() >= row.maxUses()) {
      return new PresaleValidationResult(
          false,
          row.stageId(),
          row.codeId(),
          row.stageName(),
          null,
          "Presale code usage limit reached.");
    }
    if (userId != null) {
      Integer userUses =
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM presale_redemptions WHERE code_id = ? AND user_id = ?",
              Integer.class,
              row.codeId(),
              userId);
      if (userUses != null && userUses >= row.perUserLimit()) {
        return new PresaleValidationResult(
            false,
            row.stageId(),
            row.codeId(),
            row.stageName(),
            null,
            "You have already used this presale code.");
      }
    }
    return new PresaleValidationResult(
        true,
        row.stageId(),
        row.codeId(),
        row.stageName(),
        row.ticketLimitOverride(),
        "Presale unlocked: " + row.stageName());
  }

  @Override
  public OptionalLimit enforceSaleWindowAndRedeemIfPresale(
      UUID eventId, UUID userId, String presaleCode, String holdToken, int ticketCount) {
    EventSaleStatus saleStatus = getEventSaleStatus(eventId);
    if ("GENERAL_ON_SALE".equals(saleStatus.state())) {
      return new OptionalLimit(saleStatus.activeTicketLimit());
    }
    if ("UPCOMING".equals(saleStatus.state())) {
      throw new DomainException(
          ErrorCode.ON_SALE_NOT_STARTED,
          "Tickets are not on sale yet. On-sale opens at " + saleStatus.nextWindowStartsAt());
    }
    if ("ENDED".equals(saleStatus.state())) {
      throw new DomainException(
          ErrorCode.SHOWTIME_NOT_ON_SALE, "Ticket sales for this event have ended.");
    }

    // PRESALE_ACTIVE
    if (presaleCode == null || presaleCode.isBlank()) {
      throw new DomainException(
          ErrorCode.PRESALE_REQUIRED,
          "A valid presale access code is required during " + saleStatus.activePresaleName() + ".");
    }
    PresaleValidationResult validation = validateCode(eventId, userId, presaleCode);
    if (!validation.valid()) {
      throw new DomainException(ErrorCode.PRESALE_CODE_INVALID, validation.message());
    }

    int updated =
        jdbc.update(
            """
            UPDATE presale_codes
            SET uses_count = uses_count + 1
            WHERE id = ? AND uses_count < max_uses
            """,
            validation.codeId());
    if (updated == 0) {
      throw new DomainException(
          ErrorCode.PRESALE_CODE_EXHAUSTED, "Presale code usage limit reached.");
    }
    jdbc.update(
        """
        INSERT INTO presale_redemptions (id, code_id, user_id, hold_token, tickets_count)
        VALUES (?, ?, ?, ?, ?)
        """,
        UUID.randomUUID(),
        validation.codeId(),
        userId,
        holdToken,
        ticketCount);

    return new OptionalLimit(validation.ticketLimitOverride());
  }

  private record PresaleStageRow(
      UUID id,
      UUID eventId,
      String name,
      String stageType,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride,
      int sortOrder) {}

  private record EventMeta(UUID id, Instant onSaleAt, String status, int ticketLimitPerOrder) {}

  private record CodeLookup(
      UUID codeId,
      UUID stageId,
      int maxUses,
      int usesCount,
      int perUserLimit,
      String stageName,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride) {}
}
