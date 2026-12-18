package com.cateringbox.repository;

import com.cateringbox.model.MenuItem;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
  List<MenuItem> findAllByOrderByIdAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select m from MenuItem m where m.id = :id")
  Optional<MenuItem> findByIdForUpdate(@Param("id") Long id);
}
