package com.momcravings.api.order;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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
import com.momcravings.api.delivery.DeliveryPerson;
import com.momcravings.api.delivery.DeliveryPersonRepository;
import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Item;
import com.momcravings.api.order.OrderDtos.ItemRequest;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.PaymentStatus;
import com.momcravings.api.order.OrderDtos.PlaceOrderRequest;
import com.momcravings.api.order.OrderDtos.Status;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.PickupLocationRepository;
import com.momcravings.api.settings.SettingsRepository;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import org.springframework.context.ApplicationEventPublisher;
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

    /** Longest date range the admin order list accepts, and the most orders it returns. */
    public static final int MAX_RANGE_DAYS = 120;
    public static final int MAX_RESULTS = 2000;

    private final OrderRepository orders;
    private final AccountService accounts;
    private final CatalogService catalog;
    private final CouponRepository coupons;
    private final SettingsRepository settings;
    private final PickupLocationRepository pickupLocations;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final DeliveryPersonRepository deliveryPersons;

    public OrderService(OrderRepository orders, AccountService accounts, CatalogService catalog, CouponRepository coupons,
                        SettingsRepository settings, PickupLocationRepository pickupLocations, Clock clock,
                        ApplicationEventPublisher events, DeliveryPersonRepository deliveryPersons) {
        this.orders = orders;
        this.accounts = accounts;
        this.catalog = catalog;
        this.coupons = coupons;
        this.settings = settings;
        this.pickupLocations = pickupLocations;
        this.clock = clock;
        this.events = events;
        this.deliveryPersons = deliveryPersons;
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
        OrderDto placed = orders.save(new Order(Ids.newId("o-"), newOrderNumber(), draft, clock.instant())).toDto();
        // The confirmation email goes out after commit, off this thread (OrderNotifier).
        events.publishEvent(new OrderPlacedEvent(placed, user.getEmail()));
        return placed;
    }

    /** The signed-in customer's latest orders, newest first. */
    @Transactional(readOnly = true)
    public List<OrderDto> mine(String userId) {
        accounts.current(userId);
        return orders.findByCustomerIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100)).stream().map(Order::toDto).toList();
    }

    /** One of the signed-in customer's orders; someone else's order is reported as not found. */
    @Transactional(readOnly = true)
    public OrderDto mine(String userId, String orderId) {
        accounts.current(userId);
        return own(userId, orderId).toDto();
    }

    /**
     * The customer may cancel while the kitchen hasn't started: the order is still PENDING or CONFIRMED and
     * the meal's cut-off time hasn't passed. Same rule as the frontend's canCancelOrder().
     */
    public OrderDto cancel(String userId, String orderId) {
        accounts.current(userId);
        Order order = own(userId, orderId);
        if (order.getStatus() != Status.PENDING && order.getStatus() != Status.CONFIRMED) {
            throw ApiException.conflict("Order can't be cancelled",
                    "This order is already " + label(order.getStatus()) + ".", null, null);
        }
        BusinessSettings s = settings.findById(BusinessSettings.ID).orElseThrow(() -> ApiException.notFound("Business settings"));
        if (!LocalDateTime.now(clock).isBefore(OrderingRules.cutoffAt(s, order.getScheduledDate(), order.getSlot().period()))) {
            throw ApiException.conflict("Order can't be cancelled",
                    "The kitchen has started preparing this meal. Please call us if you need to change it.", null, null);
        }
        order.cancel(clock.instant(), "Cancelled by customer");
        return order.toDto();
    }

    // ---- Admin --------------------------------------------------------------------------------

    /**
     * Orders whose meal falls between {@code from} and {@code to} (inclusive), newest meal first. Optional
     * filters: status, and a search over order number, customer name and mobile.
     */
    @Transactional(readOnly = true)
    public List<OrderDto> search(LocalDate from, LocalDate to, Status status, String search) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw ApiException.badRequest("Invalid range", "'to' must be on or after 'from' and at most " + MAX_RANGE_DAYS + " days later.");
        }
        String term = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        return orders.findByScheduledDateBetweenOrderByScheduledDateDescCreatedAtDesc(from, to, PageRequest.of(0, MAX_RESULTS))
                .stream().map(Order::toDto)
                .filter(o -> status == null || o.status() == status)
                .filter(o -> term.isEmpty() || o.orderNumber().toLowerCase(Locale.ROOT).contains(term)
                        || o.customerName().toLowerCase(Locale.ROOT).contains(term) || o.customerMobile().contains(term))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderDto get(String orderId) {
        return find(orderId).toDto();
    }

    /** Moves the order along its flow (OrderFlow); anything else is a 409 that names the allowed steps. */
    public OrderDto updateStatus(String orderId, Status next, String note) {
        Order order = find(orderId);
        List<Status> allowed = OrderFlow.next(order.getFulfilmentType(), order.getStatus());
        if (!allowed.contains(next)) {
            String detail = allowed.isEmpty()
                    ? "This order is already " + label(order.getStatus()) + "."
                    : "A " + label(order.getStatus()) + " order can move to: "
                        + String.join(", ", allowed.stream().map(OrderService::label).toList()) + ".";
            throw ApiException.conflict("Status not allowed", detail, "status", "Not allowed");
        }
        String text = note == null || note.isBlank() ? (next == Status.CANCELLED ? "Cancelled by the kitchen" : null) : note.trim();
        order.moveTo(next, clock.instant(), text);
        OrderDto updated = order.toDto();
        // Tell the customer when their meal is delivered to them or the kitchen cancels it (sent after commit).
        // A collected pickup order gets no email: the customer was there.
        boolean delivered = next == Status.DELIVERED && order.getFulfilmentType() == FulfilmentType.DELIVERY;
        if (delivered || next == Status.CANCELLED) {
            String customerNote = note == null || note.isBlank() ? null : note.trim();
            events.publishEvent(new OrderStatusEmailEvent(updated,
                    next == Status.DELIVERED ? OrderConfirmationEmail.Kind.DELIVERED : OrderConfirmationEmail.Kind.CANCELLED,
                    customerNote));
        }
        return updated;
    }

    /** Only delivery orders that are still open get a rider; null removes the rider. */
    public OrderDto assignDeliveryPerson(String orderId, String deliveryPersonId) {
        Order order = find(orderId);
        if (order.getFulfilmentType() != FulfilmentType.DELIVERY) {
            throw ApiException.badRequest("Not a delivery order", "Pickup orders don't need a rider.");
        }
        if (OrderFlow.isFinished(order.getStatus())) {
            throw ApiException.conflict("Order finished", "This order is already " + label(order.getStatus()) + ".", null, null);
        }
        if (deliveryPersonId != null && !deliveryPersonId.isBlank()) {
            DeliveryPerson person = deliveryPersons.findById(deliveryPersonId)
                    .filter(DeliveryPerson::isActive)
                    .orElseThrow(() -> invalid("Unknown rider", "Please choose one of the active riders.", "deliveryPersonId", "Unknown rider"));
            order.assignDeliveryPerson(person.getId());
        } else {
            order.assignDeliveryPerson(null);
        }
        return order.toDto();
    }

    public OrderDto setPaymentStatus(String orderId, PaymentStatus paymentStatus) {
        Order order = find(orderId);
        order.setPaymentStatus(paymentStatus);
        return order.toDto();
    }

    private Order find(String orderId) {
        return orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order"));
    }

    /** OUT_FOR_DELIVERY -> "out for delivery". */
    private static String label(Status status) {
        return status.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private Order own(String userId, String orderId) {
        return orders.findByIdAndCustomerId(orderId, userId).orElseThrow(() -> ApiException.notFound("Order"));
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
