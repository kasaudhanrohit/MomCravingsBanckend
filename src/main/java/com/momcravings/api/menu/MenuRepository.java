package com.momcravings.api.menu;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MenuRepository extends JpaRepository<DailyMenu, String> {

    Optional<DailyMenu> findByDate(LocalDate date);

    List<DailyMenu> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);

    long countByDateBefore(LocalDate date);

    Optional<DailyMenu> findFirstByDateBeforeOrderByDateAsc(LocalDate date);

    /** Deletes every menu dated before {@code date} in one statement; returns how many were removed. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from DailyMenu m where m.date < :date")
    int deleteByDateBefore(@Param("date") LocalDate date);
}
