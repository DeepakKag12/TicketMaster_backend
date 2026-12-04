package com.showpass.infrastructure.persistence.entity;

import com.showpass.domain.model.ShowSeatStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "show_seats")
public class ShowSeatEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "showtime_id", nullable = false)
  private ShowtimeEntity showtime;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "seat_id", nullable = false)
  private SeatEntity seat;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private ShowSeatStatus status;

  @Column(name = "locked_by_user_id")
  private UUID lockedByUserId;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  @Column(name = "current_price_minor_units", nullable = false)
  private long currentPriceMinorUnits;

  @Column(nullable = false, length = 3)
  private String currency;

  @Version
  @Column(nullable = false)
  private long version;

  protected ShowSeatEntity() {}

  public ShowSeatEntity(
      UUID id,
      ShowtimeEntity showtime,
      SeatEntity seat,
      ShowSeatStatus status,
      long currentPriceMinorUnits,
      String currency) {
    this.id = id;
    this.showtime = showtime;
    this.seat = seat;
    this.status = status;
    this.currentPriceMinorUnits = currentPriceMinorUnits;
    this.currency = currency;
  }

  public UUID getId() {
    return id;
  }

  public ShowtimeEntity getShowtime() {
    return showtime;
  }

  public SeatEntity getSeat() {
    return seat;
  }

  public ShowSeatStatus getStatus() {
    return status;
  }

  public long getCurrentPriceMinorUnits() {
    return currentPriceMinorUnits;
  }
}
