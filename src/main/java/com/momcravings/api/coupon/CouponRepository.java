package com.momcravings.api.coupon;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CouponRepository extends JpaRepository<Coupon, String> {

    Optional<Coupon> findByCode(String code);

    List<Coupon> findByActiveTrueAndExpiryDateGreaterThanEqualOrderByMinOrderValueAsc(LocalDate today);

    List<Coupon> findAllByOrderByCodeAsc();

    @Query("select count(c) > 0 from Coupon c where c.code = ?1 and (?2 is null or c.id <> ?2)")
    boolean codeTaken(String code, String ignoreId);
}
