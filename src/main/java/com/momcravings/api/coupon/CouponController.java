package com.momcravings.api.coupon;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/coupons")
@Transactional
public class CouponController {

    public record ValidateRequest(@NotBlank @Size(max = 30) String code, @PositiveOrZero @Max(1_000_000) int subtotal) {}

    private final CouponRepository coupons;
    private final Clock clock;

    public CouponController(CouponRepository coupons, Clock clock) {
        this.coupons = coupons;
        this.clock = clock;
    }

    /** Public: checks a code against a cart subtotal. The order API must re-check it when orders exist. */
    @PostMapping("/validate")
    @Transactional(readOnly = true)
    public CouponRules.Result validate(@Valid @RequestBody ValidateRequest request) {
        Coupon coupon = coupons.findByCode(Coupon.normaliseCode(request.code())).orElse(null);
        return CouponRules.evaluate(coupon, request.subtotal(), LocalDate.now(clock));
    }

    /** Public: active, unexpired coupons, shown to customers as offers. */
    @GetMapping("/offers")
    @Transactional(readOnly = true)
    public List<Coupon.Dto> offers() {
        return coupons.findByActiveTrueAndExpiryDateGreaterThanEqualOrderByMinOrderValueAsc(LocalDate.now(clock))
                .stream().map(Coupon::toDto).toList();
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Coupon.Dto> list() {
        return coupons.findAllByOrderByCodeAsc().stream().map(Coupon::toDto).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Coupon.Dto create(@Valid @RequestBody Coupon.Request request) {
        return save(new Coupon(Ids.newId("cp-")), request, null);
    }

    @PutMapping("/{id}")
    public Coupon.Dto update(@PathVariable String id, @Valid @RequestBody Coupon.Request request) {
        return save(coupons.findById(id).orElseThrow(() -> ApiException.notFound("Coupon")), request, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        coupons.delete(coupons.findById(id).orElseThrow(() -> ApiException.notFound("Coupon")));
    }

    private Coupon.Dto save(Coupon coupon, Coupon.Request request, String ignoreId) {
        if (request.discountType() == Coupon.DiscountType.PERCENT && request.value() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Validation failed", "A percentage discount can be at most 100.",
                    Map.of("value", "must be at most 100"));
        }
        if (coupons.codeTaken(Coupon.normaliseCode(request.code()), ignoreId)) {
            throw ApiException.conflict("Duplicate coupon", "A coupon with this code already exists.", "code", "Already exists");
        }
        coupon.apply(request);
        return coupons.save(coupon).toDto();
    }
}
