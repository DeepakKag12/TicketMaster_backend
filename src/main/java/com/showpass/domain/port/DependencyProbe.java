package com.showpass.domain.port;

/** Probe port for checking core infrastructure dependency readiness without coupling to drivers. */
public interface DependencyProbe {

  String componentName();

  ProbeStatus check();

  record ProbeStatus(boolean up, String detail) {
    public static ProbeStatus healthy(String detail) {
      return new ProbeStatus(true, detail);
    }

    public static ProbeStatus unhealthy(String detail) {
      return new ProbeStatus(false, detail);
    }
  }
}
