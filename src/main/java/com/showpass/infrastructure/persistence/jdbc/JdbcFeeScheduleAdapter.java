package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.PricingModels.FeeRule;
import com.showpass.domain.model.PricingModels.FeeType;
import com.showpass.domain.port.FeeSchedulePort;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter loading event-specific or global fee schedules. */
@Repository
public class JdbcFeeScheduleAdapter implements FeeSchedulePort {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcFeeScheduleAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<FeeRule> findActiveRulesForEvent(UUID eventId) {
    if (eventId != null) {
      List<FeeRule> eventSpecific =
          jdbc.query(
              """
              SELECT id, code, label, fee_type, rate_value, sort_order
              FROM fee_schedules
              WHERE event_id = :eventId AND active = TRUE
              ORDER BY sort_order ASC
              """,
              Map.of("eventId", eventId),
              this::mapRule);
      if (!eventSpecific.isEmpty()) {
        return eventSpecific;
      }
    }
    return jdbc.query(
        """
        SELECT id, code, label, fee_type, rate_value, sort_order
        FROM fee_schedules
        WHERE event_id IS NULL AND active = TRUE
        ORDER BY sort_order ASC
        """,
        Map.of(),
        this::mapRule);
  }

  private FeeRule mapRule(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
    return new FeeRule(
        rs.getObject("id", UUID.class),
        rs.getString("code"),
        rs.getString("label"),
        FeeType.valueOf(rs.getString("fee_type")),
        rs.getLong("rate_value"),
        rs.getInt("sort_order"));
  }
}
