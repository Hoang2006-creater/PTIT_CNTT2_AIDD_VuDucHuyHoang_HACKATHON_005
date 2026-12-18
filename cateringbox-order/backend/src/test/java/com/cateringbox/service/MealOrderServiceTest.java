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
import com.cateringbox.exception.ApiException;
import com.cateringbox.model.MealOrder;
import com.cateringbox.model.MenuItem;
import com.cateringbox.model.OrderStatus;
import com.cateringbox.repository.MealOrderRepository;
import com.cateringbox.repository.MenuItemRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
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

  private MealOrderService mealOrderService;

  @BeforeEach
  void setUp() {
    mealOrderService = new MealOrderService(mealOrderRepository, menuItemRepository, "2026-12-16");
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
}
