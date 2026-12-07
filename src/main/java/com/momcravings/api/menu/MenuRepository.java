package com.momcravings.api.menu;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuRepository extends JpaRepository<DailyMenu, String> {

    Optional<DailyMenu> findByDate(LocalDate date);

    List<DailyMenu> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);
}
