package com.showpass.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "event_attractions")
public class EventAttractionEntity {

  @EmbeddedId private EventAttractionId id;

  @Column(name = "billing_order", nullable = false)
  private int billingOrder;

  protected EventAttractionEntity() {}

  public EventAttractionEntity(UUID eventId, UUID attractionId, int billingOrder) {
    this.id = new EventAttractionId(eventId, attractionId);
    this.billingOrder = billingOrder;
  }

  public EventAttractionId getId() {
    return id;
  }

  public int getBillingOrder() {
    return billingOrder;
  }

  @Embeddable
  public static class EventAttractionId implements Serializable {
    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "attraction_id", nullable = false)
    private UUID attractionId;

    protected EventAttractionId() {}

    public EventAttractionId(UUID eventId, UUID attractionId) {
      this.eventId = eventId;
      this.attractionId = attractionId;
    }

    public UUID getEventId() {
      return eventId;
    }

    public UUID getAttractionId() {
      return attractionId;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof EventAttractionId that)) return false;
      return Objects.equals(eventId, that.eventId)
          && Objects.equals(attractionId, that.attractionId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(eventId, attractionId);
    }
  }
}
