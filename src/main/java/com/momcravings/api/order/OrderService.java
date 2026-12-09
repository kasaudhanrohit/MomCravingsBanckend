package com.momcravings.api.order;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.momcravings.api.auth.AccountService;
import com.momcravings.api.catalog.CatalogDtos.FoodDto;
import com.momcravings.api.catalog.CatalogDtos.MealType;
import com.momcravings.api.catalog.CatalogService;
import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.coupon.Coupon;
import com.momcravings.api.coupon.CouponRepository;
import com.momcravings.api.coupon.CouponRules;
import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Item;
import com.momcravings.api.order.OrderDtos.ItemRequest;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.PlaceOrderRequest;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.PickupLocationRepository;
import com.momcravings.api.settings.SettingsRepository;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Places orders. Every amount is recomputed here from the catalogue, the coupon table and the business
 * settings; the client's cart is only a list of dish ids and quantities.
 */
@Service
@Transactional
public class OrderService {

    private final OrderRepository orders;
    private final AccountService accounts;
    private final CatalogService catalog;
    private final CouponRepository coupons;
    private final SettingsRepository settings;
    private final PickupLocationRepository pickupLocations;
    private final Clock clock;

    public OrderService(OrderRepository orders, AccountService accounts, CatalogService catalog, CouponRepository coupons,
                        SettingsRepository settings, PickupLocationRepository pickupLocations, Clock clock) {
        this.orders = orders;
        this.accounts = accounts;
        this.catalog = catalog;
        this.coupons = coupons;
        this.settings = settings;
        this.pickupLocations = pickupLocations;
        this.clock = clock;
    }

    public OrderDto place(String userId, PlaceOrderRequest request) {
        User user = accounts.current(userId);
        if (request.paymentMethod() == PaymentMethod.ONLINE) {
            throw invalid("Payment method unavailable", "Online payment isn't available yet. Please choose Cash on Delivery.",
                    "paymentMethod", "Not available yet");
        }
        BusinessSettings s = settings.findById(BusinessSettings.ID).orElseThrow(() -> ApiException.notFound("Business settings"));

        // Slot and date first: they decide which dishes can be served.
        OrderingRules.Slot slot = OrderingRules.slot(s, request.slotId())
                .orElseThrow(() -> invalid("Invalid time slot", "Please choose one of the listed time slots.", "slotId", "Unknown slot"));
        String closed = OrderingRules.closedReason(s, request.scheduledDate(), slot.period(), LocalDateTime.now(clock));
        if (closed != null) {
            throw invalid("Time slot unavailable", closed, "scheduledDate", "Not available");
        }

        List<Item> items = priceItems(request.items(), slot.period());
        int subtotal = items.stream().mapToInt(Item::lineTotal).sum();
        if (subtotal < s.getMinimumOrderAmount()) {
            throw ApiException.badRequest("Order too small", "The minimum order value is " + CouponRules.inr(s.getMinimumOrderAmount()) + ".");
        }

        int discount = 0;
        String couponCode = null;
        if (request.couponCode() != null && !request.couponCode().isBlank()) {
            Coupon coupon = coupons.findByCode(Coupon.normaliseCode(request.couponCode())).orElse(null);
            CouponRules.Result result = CouponRules.evaluate(coupon, subtotal, LocalDate.now(clock));
            if (!result.valid()) {
                throw invalid("Coupon not applied", result.message(), "couponCode", "Not valid");
            }
            discount = result.discount();
            couponCode = coupon.getCode();
        }

        Address address = null;
        String pickupLocationId = null;
        if (request.fulfilmentType() == FulfilmentType.DELIVERY) {
            address = user.getAddresses().stream().filter(a -> a.id().equals(request.addressId())).findFirst()
                    .orElseThrow(() -> invalid("Address required", "Please choose one of your saved delivery addresses.", "addressId", "Unknown address"));
        } else {
            pickupLocationId = request.pickupLocationId();
            if (pickupLocationId == null || !s.getPickupLocationIds().contains(pickupLocationId) || !pickupLocations.existsById(pickupLocationId)) {
                throw invalid("Pickup point required", "Please choose one of the listed pickup points.", "pickupLocationId", "Unknown pickup point");
            }
        }

        int deliveryCharge = deliveryCharge(s, subtotal - discount, request.fulfilmentType());
        String notes = request.notes() == null || request.notes().isBlank() ? null : request.notes().trim();
        Order.Draft draft = new Order.Draft(user.getId(), user.getFullName(), user.getMobile(), items, subtotal, discount,
                couponCode, deliveryCharge, request.fulfilmentType(), address, pickupLocationId, request.scheduledDate(),
                slot, request.paymentMethod(), notes);
        return orders.save(new Order(Ids.newId("o-"), newOrderNumber(), draft, clock.instant())).toDto();
    }

    /** The signed-in customer's latest orders, newest first. */
    @Transactional(readOnly = true)
    public List<OrderDto> mine(String userId) {
        accounts.current(userId);
        return orders.findByCustomerIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100)).stream().map(Order::toDto).toList();
    }

    /** Same rule as the frontend's deliveryChargeFor(). */
    static int deliveryCharge(BusinessSettings s, int payableBeforeDelivery, FulfilmentType fulfilment) {
        if (fulfilment == FulfilmentType.PICKUP || payableBeforeDelivery <= 0) {
            return 0;
        }
        return payableBeforeDelivery >= s.getFreeDeliveryAbove() ? 0 : s.getDeliveryCharge();
    }

    private List<Item> priceItems(List<ItemRequest> requested, OrderingRules.MealPeriod period) {
        Set<String> seen = new HashSet<>();
        for (ItemRequest r : requested) {
            if (!seen.add(r.foodId())) {
                throw ApiException.badRequest("Invalid order", "Each dish can appear only once in an order.");
            }
        }
        Map<String, FoodDto> foods = catalog.foodsByIds(seen).stream().collect(Collectors.toMap(FoodDto::id, Function.identity()));
        List<Item> items = new ArrayList<>();
        for (ItemRequest r : requested) {
            FoodDto food = foods.get(r.foodId());
            if (food == null || !food.available()) {
                throw new ApiException(HttpStatus.CONFLICT, "Item unavailable",
                        (food == null ? "A dish in your cart" : food.name()) + " is no longer available. Please update your cart.");
            }
            if (food.mealType() != MealType.BOTH && !food.mealType().name().equals(period.name())) {
                throw ApiException.badRequest("Item not served then", food.name() + " is only served at "
                        + food.mealType().name().toLowerCase(java.util.Locale.ROOT) + ". Please pick a "
                        + food.mealType().name().toLowerCase(java.util.Locale.ROOT) + " slot or remove it.");
            }
            items.add(new Item(food.id(), food.name(), food.price(), r.quantity(), food.price() * r.quantity()));
        }
        return items;
    }

    private String newOrderNumber() {
        String number;
        do {
            number = Ids.referenceNumber("MC", LocalDate.now(clock));
        } while (orders.existsByOrderNumber(number));
        return number;
    }

    private static ApiException invalid(String title, String detail, String field, String fieldMessage) {
        return new ApiException(HttpStatus.BAD_REQUEST, title, detail, Map.of(field, fieldMessage));
    }
}
