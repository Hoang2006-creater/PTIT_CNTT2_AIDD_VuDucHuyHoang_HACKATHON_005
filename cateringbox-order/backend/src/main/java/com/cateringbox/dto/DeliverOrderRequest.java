package com.cateringbox.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class DeliverOrderRequest {
  private JsonNode lateMinutes;

  public JsonNode getLateMinutes() {
    return lateMinutes;
  }

  public void setLateMinutes(JsonNode lateMinutes) {
    this.lateMinutes = lateMinutes;
  }
}
