package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.model.PricingModels.PromoDiscountType;
import com.showpass.domain.port.PromoCodePort;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter reading promo_codes and promo_redemptions. */
@Repository
public class JdbcPromoCodeAdapter implements PromoCodePort {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcPromoCodeAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<PromoCodeRecord> findByNormalizedCode(String code) {
    if (code == null || code.isBlank()) {
      return Optional.empty();
    }
    String normalized = code.trim().toUpperCase(Locale.ROOT);
    List<PromoCodeRecord> rows =
        jdbc.query(
            """
            SELECT id, code, description, discount_type, discount_value, max_discount_minor,
                   min_order_minor, event_id, max_total_uses, used_count, max_uses_per_user,
                   valid_from, valid_until, active
            FROM promo_codes
            WHERE UPPER(code) = :code
            """,
            Map.of("code", normalized),
            (rs, rowNum) -> {
              long maxDisc = rs.getLong("max_discount_minor");
              Long maxDiscountMinor = rs.wasNull() ? null : maxDisc;
              int maxUses = rs.getInt("max_total_uses");
              Integer maxTotalUses = rs.wasNull() ? null : maxUses;
              return new PromoCodeRecord(
                  rs.getObject("id", UUID.class),
                  rs.getString("code"),
                  rs.getString("description"),
                  PromoDiscountType.valueOf(rs.getString("discount_type")),
                  rs.getLong("discount_value"),
                  maxDiscountMinor,
                  rs.getLong("min_order_minor"),
                  rs.getObject("event_id", UUID.class),
                  maxTotalUses,
                  rs.getInt("used_count"),
                  rs.getInt("max_uses_per_user"),
                  rs.getTimestamp("valid_from").toInstant(),
                  rs.getTimestamp("valid_until").toInstant(),
                  rs.getBoolean("active"));
            });
    return rows.stream().findFirst();
  }

  @Override
  public int countUserRedemptions(UUID promoCodeId, UUID userId) {
    if (userId == null) {
      return 0;
    }
    Integer count =
        jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM promo_redemptions
            WHERE promo_code_id = :promoCodeId AND user_id = :userId
            """,
            Map.of("promoCodeId", promoCodeId, "userId", userId),
            Integer.class);
    return count == null ? 0 : count;
  }
}
