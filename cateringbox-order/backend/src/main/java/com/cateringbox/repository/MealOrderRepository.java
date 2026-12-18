package com.cateringbox.repository;

import com.cateringbox.model.MealOrder;
import com.cateringbox.model.OrderStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MealOrderRepository extends JpaRepository<MealOrder, Long> {
  List<MealOrder> findAllByOrderByIdAsc();

  List<MealOrder> findByStatusOrderByIdAsc(OrderStatus status);

  List<MealOrder> findByDeliveryDateOrderByIdAsc(LocalDate deliveryDate);

  List<MealOrder> findByDeliveryDateAndStatusOrderByIdAsc(LocalDate deliveryDate, OrderStatus status);

  @Query("select coalesce(sum(o.quantity), 0) from MealOrder o "
      + "where o.menuItem.id = :menuItemId and o.deliveryDate = :deliveryDate and o.status in :statuses")
  int sumQuantityByMenuItemIdAndDeliveryDateAndStatusIn(
      @Param("menuItemId") Long menuItemId,
      @Param("deliveryDate") LocalDate deliveryDate,
      @Param("statuses") Collection<OrderStatus> statuses);
}
