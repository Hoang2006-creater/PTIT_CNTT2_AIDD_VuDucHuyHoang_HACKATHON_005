package com.cateringbox.service;

import com.cateringbox.dto.CreateOrderRequest;
import com.cateringbox.dto.DailyReportResponse;
import com.cateringbox.exception.ApiException;
import com.cateringbox.model.MealOrder;
import com.cateringbox.model.MenuItem;
import com.cateringbox.model.OrderStatus;
import com.cateringbox.model.QuantityChangeLog;
import com.cateringbox.repository.MealOrderRepository;
import com.cateringbox.repository.MenuItemRepository;
import com.cateringbox.repository.QuantityChangeLogRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MealOrderService {
  public static final int MIN_ORDER_QUANTITY = 5;
  public static final int MAX_MODIFY_COUNT = 2;
  public static final int MAX_ADDED_BOXES = 30;
  public static final int FULL_PRICE_ADDED_BOXES = 10;
  public static final int LATE_FREE_SERVICE_THRESHOLD = 30;
  public static final int SERVICE_FEE_CAP = 150000;
  private static final BigDecimal DISCOUNTED_ADDED_RATE = new BigDecimal("0.9");
  private static final BigDecimal SERVICE_FEE_RATE = new BigDecimal("0.05");
  private static final BigDecimal VAT_RATE = new BigDecimal("0.08");
  private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
  private static final List<OrderStatus> CAPACITY_HOLDING_STATUSES =
      List.of(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.DELIVERED);

  private final MealOrderRepository mealOrderRepository;
  private final MenuItemRepository menuItemRepository;
  private final QuantityChangeLogRepository quantityChangeLogRepository;
  private final String configuredToday;

  public MealOrderService(
      MealOrderRepository mealOrderRepository,
      MenuItemRepository menuItemRepository,
      QuantityChangeLogRepository quantityChangeLogRepository,
      @Value("${cateringbox.today:2026-12-16}") String configuredToday) {
    this.mealOrderRepository = mealOrderRepository;
    this.menuItemRepository = menuItemRepository;
    this.quantityChangeLogRepository = quantityChangeLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<MenuItem> listMenuItems() {
    return menuItemRepository.findAllByOrderByIdAsc();
  }

  public List<MealOrder> listOrders(String statusFilter, String dateFilter) {
    OrderStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = OrderStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    LocalDate deliveryDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      deliveryDate = parseStrictDate(dateFilter, "date");
    }

    if (deliveryDate != null && status != null) {
      return mealOrderRepository.findByDeliveryDateAndStatusOrderByIdAsc(deliveryDate, status);
    }
    if (deliveryDate != null) {
      return mealOrderRepository.findByDeliveryDateOrderByIdAsc(deliveryDate);
    }
    if (status != null) {
      return mealOrderRepository.findByStatusOrderByIdAsc(status);
    }
    return mealOrderRepository.findAllByOrderByIdAsc();
  }

  private MealOrder findOrder(Long orderId) {
    return mealOrderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  public static int calculateAddedFee(int unitPrice, int addedQuantity) {
    int fullPriceBoxes = Math.min(addedQuantity, FULL_PRICE_ADDED_BOXES);
    int discountedBoxes = Math.max(addedQuantity - FULL_PRICE_ADDED_BOXES, 0);
    BigDecimal fullPart = BigDecimal.valueOf(unitPrice).multiply(BigDecimal.valueOf(fullPriceBoxes));
    BigDecimal discountedPart = BigDecimal.valueOf(unitPrice)
        .multiply(BigDecimal.valueOf(discountedBoxes))
        .multiply(DISCOUNTED_ADDED_RATE);
    return fullPart.add(discountedPart).setScale(0, RoundingMode.HALF_UP).intValueExact();
  }

  private int parseStrictInteger(JsonNode node, String fieldName) {
    if (node == null || node.isNull()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is required");
    }
    if (!node.isIntegralNumber() || !node.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a whole integer");
    }
    return node.intValue();
  }

  public Map<String, Object> getOrderDetail(Long orderId) {
    MealOrder order = findOrder(orderId);
    List<QuantityChangeLog> history = quantityChangeLogRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", order, "history", history);
  }

  @Transactional
  public MealOrder confirmOrder(Long orderId) {
    MealOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be confirmed");
    }
    if (order.getDeliveryDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "The delivery date has passed");
    }
    order.setStatus(OrderStatus.CONFIRMED);
    return mealOrderRepository.save(order);
  }

  @Transactional
  public Map<String, Object> changeQuantity(Long orderId, JsonNode newQuantityNode) {
    int newQuantity = parseStrictInteger(newQuantityNode, "newQuantity");
    MealOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING or CONFIRMED orders can be changed");
    }
    int oldQuantity = order.getQuantity();
    if (newQuantity <= oldQuantity) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newQuantity must be greater than the current quantity");
    }
    int addedQuantity = newQuantity - oldQuantity;
    if (addedQuantity > MAX_ADDED_BOXES) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One change adds at most 30 boxes");
    }
    LocalDate today = getToday();
    if (!order.getDeliveryDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "The delivery day has come; boxes can no longer be added");
    }
    if (order.getDeliveryDate().equals(today.plusDays(1))) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Kitchen cutoff passed for tomorrow's delivery; boxes can no longer be added");
    }
    if (order.getModifyCount() >= MAX_MODIFY_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum change limit (2) reached");
    }

    MenuItem lockedMenuItem = menuItemRepository.findByIdForUpdate(order.getMenuItem().getId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Menu item not found"));
    int remainingBoxes = calculateRemainingBoxes(lockedMenuItem, order.getDeliveryDate());
    if (addedQuantity > remainingBoxes) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Not enough boxes left for this menu item on that day (remaining: " + remainingBoxes + ")");
    }

    int fee = calculateAddedFee(order.getUnitPrice(), addedQuantity);
    order.setQuantity(newQuantity);
    order.setModifyCount(order.getModifyCount() + 1);
    order.setAddedAmount(order.getAddedAmount() + fee);
    MealOrder saved = mealOrderRepository.save(order);

    QuantityChangeLog log = new QuantityChangeLog();
    log.setOrderId(orderId);
    log.setOldQuantity(oldQuantity);
    log.setNewQuantity(newQuantity);
    log.setAddedQuantity(addedQuantity);
    log.setFee(fee);
    log.setCreatedAt(today);
    quantityChangeLogRepository.save(log);

    List<QuantityChangeLog> history = quantityChangeLogRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", saved, "fee", fee, "history", history);
  }

  public int calculateRemainingBoxes(MenuItem menuItem, LocalDate deliveryDate) {
    int usedBoxes = mealOrderRepository.sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(
        menuItem.getId(), deliveryDate, CAPACITY_HOLDING_STATUSES);
    return Math.max(0, menuItem.getDailyLimit() - usedBoxes);
  }

  @Transactional
  public MealOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCompanyName() == null || request.getCompanyName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "companyName is required");
    }
    if (request.getMenuItemId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "menuItemId is required");
    }
    LocalDate deliveryDate = parseStrictDate(request.getDeliveryDate(), "deliveryDate");
    if (!deliveryDate.isAfter(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deliveryDate must be after today");
    }
    Integer quantity = request.getQuantity();
    if (quantity == null || quantity < MIN_ORDER_QUANTITY) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "quantity must be a whole number >= 5");
    }
    MenuItem menuItem = menuItemRepository.findByIdForUpdate(request.getMenuItemId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Menu item not found"));
    int remainingBoxes = calculateRemainingBoxes(menuItem, deliveryDate);
    if (quantity > remainingBoxes) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Not enough boxes left for this menu item on that day (remaining: " + remainingBoxes + ")");
    }

    MealOrder order = new MealOrder();
    order.setMenuItem(menuItem);
    order.setCompanyName(request.getCompanyName().trim());
    order.setDeliveryDate(deliveryDate);
    order.setQuantity(quantity);
    order.setUnitPrice(menuItem.getUnitPrice());
    order.setBaseAmount(quantity * menuItem.getUnitPrice());
    order.setStatus(OrderStatus.PENDING);
    return mealOrderRepository.save(order);
  }

  public static int calculateServiceFee(int subtotal, int lateMinutes) {
    if (lateMinutes >= LATE_FREE_SERVICE_THRESHOLD) {
      return 0;
    }
    int roundedUp = BigDecimal.valueOf(subtotal)
        .multiply(SERVICE_FEE_RATE)
        .divide(THOUSAND, 0, RoundingMode.CEILING)
        .multiply(THOUSAND)
        .intValueExact();
    return Math.min(roundedUp, SERVICE_FEE_CAP);
  }

  public static int calculateVatAmount(int subtotal, int serviceFee) {
    return BigDecimal.valueOf((long) subtotal + serviceFee)
        .multiply(VAT_RATE)
        .divide(THOUSAND, 0, RoundingMode.HALF_UP)
        .multiply(THOUSAND)
        .intValueExact();
  }

  private int parseOptionalNonNegativeInteger(JsonNode node, String fieldName) {
    if (node == null || node.isNull()) {
      return 0;
    }
    if (!node.isIntegralNumber() || !node.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
    }
    int value = node.intValue();
    if (value < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
    }
    return value;
  }

  @Transactional
  public MealOrder deliverOrder(Long orderId, JsonNode lateMinutesNode) {
    int lateMinutes = parseOptionalNonNegativeInteger(lateMinutesNode, "lateMinutes");
    MealOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only CONFIRMED orders can be delivered");
    }
    LocalDate today = getToday();
    if (!order.getDeliveryDate().equals(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Orders can only be delivered on their delivery date");
    }

    int subtotal = order.getBaseAmount() + order.getAddedAmount();
    int serviceFee = calculateServiceFee(subtotal, lateMinutes);
    int vatAmount = calculateVatAmount(subtotal, serviceFee);
    int totalAmount = subtotal + serviceFee + vatAmount;

    order.setLateMinutes(lateMinutes);
    order.setServiceFee(serviceFee);
    order.setVatAmount(vatAmount);
    order.setTotalAmount(totalAmount);
    order.setDeliveredDate(today);
    order.setStatus(OrderStatus.DELIVERED);
    return mealOrderRepository.save(order);
  }

  public static int calculateOccupancyRate(int deliveredQuantity, int totalDailyCapacity) {
    if (totalDailyCapacity <= 0 || deliveredQuantity <= 0) {
      return 0;
    }
    return BigDecimal.valueOf(deliveredQuantity)
        .multiply(BigDecimal.valueOf(100))
        .divide(BigDecimal.valueOf(totalDailyCapacity), 0, RoundingMode.HALF_UP)
        .intValueExact();
  }

  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate date = parseStrictDate(rawDate, "date");
    List<MealOrder> deliveredOrders =
        mealOrderRepository.findByDeliveryDateAndStatusOrderByIdAsc(date, OrderStatus.DELIVERED);

    int deliveredOrderCount = deliveredOrders.size();
    int deliveredQuantity = deliveredOrders.stream().mapToInt(MealOrder::getQuantity).sum();
    int revenue = deliveredOrders.stream().mapToInt(MealOrder::getTotalAmount).sum();
    int totalDailyCapacity = menuItemRepository.findAllByOrderByIdAsc().stream()
        .mapToInt(MenuItem::getDailyLimit)
        .sum();
    int occupancyRate = calculateOccupancyRate(deliveredQuantity, totalDailyCapacity);

    return new DailyReportResponse(
        date.toString(),
        deliveredOrderCount,
        deliveredQuantity,
        totalDailyCapacity,
        occupancyRate,
        revenue);
  }
}
