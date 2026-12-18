package com.cateringbox.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class MealOrderServiceTest {

  @Mock
  private MealOrderRepository mealOrderRepository;

  @Mock
  private MenuItemRepository menuItemRepository;

  @Mock
  private QuantityChangeLogRepository quantityChangeLogRepository;

  private MealOrderService mealOrderService;

  @BeforeEach
  void setUp() {
    mealOrderService = new MealOrderService(
        mealOrderRepository, menuItemRepository, quantityChangeLogRepository, "2026-12-16");
  }

  private MenuItem buildMenuItem(Long id, String name, int unitPrice, int dailyLimit) {
    MenuItem item = new MenuItem();
    item.setId(id);
    item.setName(name);
    item.setUnitPrice(unitPrice);
    item.setDailyLimit(dailyLimit);
    return item;
  }

  private CreateOrderRequest buildCreateRequest(Long menuItemId, String company, String date, Integer qty) {
    CreateOrderRequest req = new CreateOrderRequest();
    req.setMenuItemId(menuItemId);
    req.setCompanyName(company);
    req.setDeliveryDate(date);
    req.setQuantity(qty);
    return req;
  }

  @Test
  void createOrder_exceedingRemainingBoxes_throws409AndDoesNotSaveOrMutateDailyLimit() {
    MenuItem item = buildMenuItem(4L, "Com chay thap cam", 40000, 30);
    LocalDate date = LocalDate.of(2026, 12, 19);
    when(menuItemRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(item));
    when(mealOrderRepository.sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(eq(4L), eq(date), any()))
        .thenReturn(25);

    CreateOrderRequest req = buildCreateRequest(4L, "Cong ty Test A", "2026-12-19", 10);
    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.createOrder(req));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    assertEquals(30, item.getDailyLimit());
    verify(mealOrderRepository, never()).save(any());
  }

  @Test
  void createOrder_equalToRemainingBoxes_succeedsAndKeepsDailyLimitUnchanged() {
    MenuItem item = buildMenuItem(4L, "Com chay thap cam", 40000, 30);
    LocalDate date = LocalDate.of(2026, 12, 19);
    when(menuItemRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(item));
    when(mealOrderRepository.sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(eq(4L), eq(date), any()))
        .thenReturn(25);
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    CreateOrderRequest req = buildCreateRequest(4L, "Cong ty Test B", "2026-12-19", 5);
    MealOrder created = mealOrderService.createOrder(req);

    assertEquals(5, created.getQuantity());
    assertEquals(200000, created.getBaseAmount());
    assertEquals(OrderStatus.PENDING, created.getStatus());
    assertEquals(30, item.getDailyLimit());

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Collection<OrderStatus>> statusesCaptor = ArgumentCaptor.forClass(Collection.class);
    verify(mealOrderRepository)
        .sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(eq(4L), eq(date), statusesCaptor.capture());
    assertFalse(statusesCaptor.getValue().contains(OrderStatus.CANCELLED));
  }

  @Test
  void calculateRemainingBoxes_neverReturnsNegative() {
    MenuItem item = buildMenuItem(1L, "Com ga xoi mo", 45000, 60);
    LocalDate date = LocalDate.of(2026, 12, 18);
    when(mealOrderRepository.sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(eq(1L), eq(date), any()))
        .thenReturn(65);

    assertEquals(0, mealOrderService.calculateRemainingBoxes(item, date));
    assertEquals(60, item.getDailyLimit());
  }

  @Test
  void createOrder_quantityBelowMinimum_throws400() {
    CreateOrderRequest req = buildCreateRequest(4L, "Cong ty Test C", "2026-12-19", 4);
    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.createOrder(req));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createOrder_deliveryDateNotAfterToday_throws400() {
    CreateOrderRequest req = buildCreateRequest(4L, "Cong ty Test D", "2026-12-16", 5);
    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.createOrder(req));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createOrder_unknownMenuItem_throws404() {
    when(menuItemRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());
    CreateOrderRequest req = buildCreateRequest(999L, "Cong ty Test E", "2026-12-19", 5);
    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.createOrder(req));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  private MealOrder buildOrder(Long id, OrderStatus status, LocalDate deliveryDate) {
    MealOrder order = new MealOrder();
    order.setId(id);
    order.setStatus(status);
    order.setDeliveryDate(deliveryDate);
    return order;
  }

  @Test
  void listOrders_dateAndStatusCombined_usesAndQuery() {
    LocalDate date = LocalDate.of(2026, 12, 18);
    List<MealOrder> expected = List.of(buildOrder(5L, OrderStatus.PENDING, date));
    when(mealOrderRepository.findByDeliveryDateAndStatusOrderByIdAsc(date, OrderStatus.PENDING))
        .thenReturn(expected);

    List<MealOrder> result = mealOrderService.listOrders("PENDING", "2026-12-18");
    assertEquals(1, result.size());
    assertEquals(5L, result.get(0).getId());
  }

  @Test
  void listOrders_invalidDate_throws400() {
    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.listOrders(null, "2026-13-01"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void confirmOrder_pendingOnToday_succeeds() {
    MealOrder order = buildOrder(2L, OrderStatus.PENDING, LocalDate.of(2026, 12, 16));
    when(mealOrderRepository.findById(2L)).thenReturn(Optional.of(order));
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    MealOrder confirmed = mealOrderService.confirmOrder(2L);
    assertEquals(OrderStatus.CONFIRMED, confirmed.getStatus());
  }

  @Test
  void confirmOrder_pendingPastDeliveryDate_throws409() {
    MealOrder order = buildOrder(50L, OrderStatus.PENDING, LocalDate.of(2026, 12, 15));
    when(mealOrderRepository.findById(50L)).thenReturn(Optional.of(order));

    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.confirmOrder(50L));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    verify(mealOrderRepository, never()).save(any());
  }

  @Test
  void confirmOrder_nonPendingStatus_throws409() {
    MealOrder order = buildOrder(8L, OrderStatus.CANCELLED, LocalDate.of(2026, 12, 18));
    when(mealOrderRepository.findById(8L)).thenReturn(Optional.of(order));

    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.confirmOrder(8L));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void confirmOrder_notFound_throws404() {
    when(mealOrderRepository.findById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.confirmOrder(999L));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void calculateAddedFee_tierPricingAndHalfUpRounding() {
    assertEquals(225000, MealOrderService.calculateAddedFee(45000, 5));
    assertEquals(480000, MealOrderService.calculateAddedFee(48000, 10));
    assertEquals(696000, MealOrderService.calculateAddedFee(48000, 15));
    assertEquals(649000, MealOrderService.calculateAddedFee(55000, 12));
  }

  @Test
  void changeQuantity_usesOrderUnitPriceNotMenuItemPrice_andSavesLog() {
    MenuItem item = buildMenuItem(5L, "Mi Quang tom thit", 99000, 40);
    MealOrder order = buildOrder(7L, OrderStatus.PENDING, LocalDate.of(2026, 12, 18));
    order.setMenuItem(item);
    order.setQuantity(20);
    order.setUnitPrice(48000);
    order.setBaseAmount(960000);
    order.setModifyCount(0);
    order.setAddedAmount(0);

    when(mealOrderRepository.findById(7L)).thenReturn(Optional.of(order));
    when(menuItemRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(item));
    when(mealOrderRepository.sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(eq(5L), eq(LocalDate.of(2026, 12, 18)), any()))
        .thenReturn(20);
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(quantityChangeLogRepository.findByOrderIdOrderByIdAsc(7L)).thenReturn(List.of());

    Map<String, Object> result = mealOrderService.changeQuantity(7L, new IntNode(35));

    assertEquals(696000, result.get("fee"));
    assertEquals(35, order.getQuantity());
    assertEquals(1, order.getModifyCount());
    assertEquals(696000, order.getAddedAmount());
    assertEquals(960000, order.getBaseAmount());
    assertEquals(48000, order.getUnitPrice());
    verify(quantityChangeLogRepository).save(any(QuantityChangeLog.class));
  }

  @Test
  void changeQuantity_tomorrowDeliveryKitchenCutoff_throws409() {
    MealOrder order = buildOrder(3L, OrderStatus.CONFIRMED, LocalDate.of(2026, 12, 17));
    order.setQuantity(25);
    when(mealOrderRepository.findById(3L)).thenReturn(Optional.of(order));

    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.changeQuantity(3L, new IntNode(26)));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    assertEquals(25, order.getQuantity());
    verify(mealOrderRepository, never()).save(any());
  }

  @Test
  void changeQuantity_decimalOrStringOrMissing_throws400() {
    ApiException ex1 = assertThrows(ApiException.class, () -> mealOrderService.changeQuantity(7L, null));
    ApiException ex2 = assertThrows(ApiException.class, () -> mealOrderService.changeQuantity(7L, new DecimalNode(new BigDecimal("25.5"))));
    ApiException ex3 = assertThrows(ApiException.class, () -> mealOrderService.changeQuantity(7L, new TextNode("25")));
    assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, ex3.getStatus());
  }

  @Test
  void changeQuantity_exceedsMaxAddedBoxes30_throws400() {
    MealOrder order = buildOrder(21L, OrderStatus.PENDING, LocalDate.of(2026, 12, 23));
    order.setQuantity(10);
    when(mealOrderRepository.findById(21L)).thenReturn(Optional.of(order));

    ApiException ex = assertThrows(ApiException.class, () -> mealOrderService.changeQuantity(21L, new IntNode(41)));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void calculateServiceFee_andVat_roundingBoundariesAndCap() {
    // Order #1: subtotal=1350000, late=0 -> fee=68000, vat=113000, total=1531000
    assertEquals(68000, MealOrderService.calculateServiceFee(1350000, 0));
    assertEquals(113000, MealOrderService.calculateVatAmount(1350000, 68000));

    // Late 29 still pays fee; late 30 is free
    assertEquals(68000, MealOrderService.calculateServiceFee(1350000, 29));
    assertEquals(0, MealOrderService.calculateServiceFee(1350000, 30));

    // Rounding up to nearest 1000: 1224000 * 5% = 61200 -> 62000
    assertEquals(62000, MealOrderService.calculateServiceFee(1224000, 0));

    // Service fee cap: 3200000 * 5% = 160000 -> capped at 150000
    assertEquals(150000, MealOrderService.calculateServiceFee(3200000, 0));

    // VAT 500 VND HALF_UP boundary: 506250 * 8% = 40500 -> 41000; 506200 * 8% = 40496 -> 40000
    assertEquals(41000, MealOrderService.calculateVatAmount(506250, 0));
    assertEquals(40000, MealOrderService.calculateVatAmount(506200, 0));
  }

  @Test
  void deliverOrder_confirmedToday_defaultsLateMinutesTo0AndSavesTotals() {
    MealOrder order = buildOrder(1L, OrderStatus.CONFIRMED, LocalDate.of(2026, 12, 16));
    order.setBaseAmount(1350000);
    order.setAddedAmount(0);
    when(mealOrderRepository.findById(1L)).thenReturn(Optional.of(order));
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    MealOrder delivered = mealOrderService.deliverOrder(1L, null);
    assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
    assertEquals(0, delivered.getLateMinutes());
    assertEquals(68000, delivered.getServiceFee());
    assertEquals(113000, delivered.getVatAmount());
    assertEquals(1531000, delivered.getTotalAmount());
    assertEquals(LocalDate.of(2026, 12, 16), delivered.getDeliveredDate());
  }

  @Test
  void deliverOrder_invalidLateMinutes_throws400() {
    ApiException ex1 = assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(1L, new IntNode(-1)));
    ApiException ex2 = assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(1L, new DecimalNode(new BigDecimal("1.5"))));
    ApiException ex3 = assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(1L, new TextNode("10")));
    assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, ex3.getStatus());
  }

  @Test
  void deliverOrder_wrongStatusOrWrongDateOrNotFound() {
    MealOrder pending = buildOrder(2L, OrderStatus.PENDING, LocalDate.of(2026, 12, 16));
    when(mealOrderRepository.findById(2L)).thenReturn(Optional.of(pending));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(2L, new IntNode(0))).getStatus());

    MealOrder future = buildOrder(3L, OrderStatus.CONFIRMED, LocalDate.of(2026, 12, 17));
    when(mealOrderRepository.findById(3L)).thenReturn(Optional.of(future));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(3L, new IntNode(0))).getStatus());

    when(mealOrderRepository.findById(999L)).thenReturn(Optional.empty());
    assertEquals(HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> mealOrderService.deliverOrder(999L, new IntNode(0))).getStatus());
  }

  @Test
  void calculateOccupancyRate_halfUpAndZeroCapacitySafe() {
    // 90 / 240 = 37.5% -> 38%
    assertEquals(38, MealOrderService.calculateOccupancyRate(90, 240));
    assertEquals(40, MealOrderService.calculateOccupancyRate(100, 250));
    assertEquals(0, MealOrderService.calculateOccupancyRate(0, 250));
    assertEquals(0, MealOrderService.calculateOccupancyRate(50, 0));
  }

  @Test
  void getDailyReport_usesDynamicCapacityAndOnlyDeliveredOrders() {
    LocalDate date = LocalDate.of(2026, 12, 15);
    MealOrder d1 = buildOrder(12L, OrderStatus.DELIVERED, date);
    d1.setQuantity(90);
    d1.setTotalAmount(4000000);
    when(mealOrderRepository.findByDeliveryDateAndStatusOrderByIdAsc(date, OrderStatus.DELIVERED))
        .thenReturn(List.of(d1));
    when(menuItemRepository.findAllByOrderByIdAsc())
        .thenReturn(List.of(
            buildMenuItem(1L, "A", 45000, 100),
            buildMenuItem(2L, "B", 50000, 140)));

    DailyReportResponse report = mealOrderService.getDailyReport("2026-12-15");
    assertEquals("2026-12-15", report.getDate());
    assertEquals(1, report.getDeliveredOrderCount());
    assertEquals(90, report.getDeliveredQuantity());
    assertEquals(240, report.getTotalDailyCapacity());
    assertEquals(38, report.getOccupancyRate());
    assertEquals(4000000, report.getRevenue());
  }

  @Test
  void getDailyReport_missingOrInvalidDate_throws400() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> mealOrderService.getDailyReport(null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> mealOrderService.getDailyReport("2026-13-01")).getStatus());
  }
}
