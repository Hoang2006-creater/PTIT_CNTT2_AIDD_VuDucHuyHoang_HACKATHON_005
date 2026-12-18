package com.cateringbox.dto;

public class DailyReportResponse {
  private final String date;
  private final int deliveredOrderCount;
  private final int deliveredQuantity;
  private final int totalDailyCapacity;
  private final int occupancyRate;
  private final int revenue;

  public DailyReportResponse(
      String date,
      int deliveredOrderCount,
      int deliveredQuantity,
      int totalDailyCapacity,
      int occupancyRate,
      int revenue) {
    this.date = date;
    this.deliveredOrderCount = deliveredOrderCount;
    this.deliveredQuantity = deliveredQuantity;
    this.totalDailyCapacity = totalDailyCapacity;
    this.occupancyRate = occupancyRate;
    this.revenue = revenue;
  }

  public String getDate() { return date; }
  public int getDeliveredOrderCount() { return deliveredOrderCount; }
  public int getDeliveredQuantity() { return deliveredQuantity; }
  public int getTotalDailyCapacity() { return totalDailyCapacity; }
  public int getOccupancyRate() { return occupancyRate; }
  public int getRevenue() { return revenue; }
}
