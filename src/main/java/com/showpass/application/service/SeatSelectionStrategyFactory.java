package com.showpass.application.service;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.port.SeatSelectionStrategy;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Registry mapping each SeatSelectionMode to its concrete OCP strategy bean. */
@Component
public class SeatSelectionStrategyFactory {

  private final Map<SeatSelectionMode, SeatSelectionStrategy> strategies;

  public SeatSelectionStrategyFactory(List<SeatSelectionStrategy> strategyBeans) {
    Map<SeatSelectionMode, SeatSelectionStrategy> map = new EnumMap<>(SeatSelectionMode.class);
    for (SeatSelectionStrategy strategy : strategyBeans) {
      map.put(strategy.mode(), strategy);
    }
    this.strategies = Map.copyOf(map);
  }

  public SeatSelectionStrategy get(SeatSelectionMode mode) {
    SeatSelectionStrategy strategy = strategies.get(mode);
    if (strategy == null) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Unsupported seat selection mode: " + mode);
    }
    return strategy;
  }
}
