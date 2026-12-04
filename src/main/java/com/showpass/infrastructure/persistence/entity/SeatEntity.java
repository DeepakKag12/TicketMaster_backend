package com.showpass.infrastructure.persistence.entity;

import com.showpass.domain.model.SeatType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "seats")
public class SeatEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "section_id", nullable = false)
  private VenueSectionEntity section;

  @Column(name = "row_label", nullable = false, length = 16)
  private String rowLabel;

  @Column(name = "seat_number", nullable = false, length = 16)
  private String seatNumber;

  @Enumerated(EnumType.STRING)
  @Column(name = "seat_type", nullable = false, length = 32)
  private SeatType seatType;

  @Column(name = "grid_x", nullable = false)
  private int gridX;

  @Column(name = "grid_y", nullable = false)
  private int gridY;

  protected SeatEntity() {}

  public SeatEntity(
      UUID id,
      VenueSectionEntity section,
      String rowLabel,
      String seatNumber,
      SeatType seatType,
      int gridX,
      int gridY) {
    this.id = id;
    this.section = section;
    this.rowLabel = rowLabel;
    this.seatNumber = seatNumber;
    this.seatType = seatType;
    this.gridX = gridX;
    this.gridY = gridY;
  }

  public UUID getId() {
    return id;
  }

  public VenueSectionEntity getSection() {
    return section;
  }

  public String getRowLabel() {
    return rowLabel;
  }

  public String getSeatNumber() {
    return seatNumber;
  }

  public SeatType getSeatType() {
    return seatType;
  }

  public int getGridX() {
    return gridX;
  }

  public int getGridY() {
    return gridY;
  }
}
