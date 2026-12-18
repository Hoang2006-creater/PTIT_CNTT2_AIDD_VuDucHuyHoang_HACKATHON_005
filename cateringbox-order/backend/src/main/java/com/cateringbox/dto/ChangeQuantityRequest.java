package com.cateringbox.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class ChangeQuantityRequest {
  private JsonNode newQuantity;

  public JsonNode getNewQuantity() {
    return newQuantity;
  }

  public void setNewQuantity(JsonNode newQuantity) {
    this.newQuantity = newQuantity;
  }
}
