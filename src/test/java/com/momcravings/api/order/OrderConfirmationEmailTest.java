package com.momcravings.api.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Item;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.order.OrderDtos.Status;
import com.momcravings.api.order.OrderingRules.MealPeriod;
import com.momcravings.api.order.OrderingRules.Slot;
import com.momcravings.api.settings.PickupLocation;
import com.momcravings.api.settings.SettingsFixture;
import com.momcravings.api.user.Address;
import org.junit.jupiter.api.Test;

class OrderConfirmationEmailTest {

    private static OrderDto order(FulfilmentType type, Address address, String pickupId, String notes) {
        return new OrderDto("o-1", "MC-20261215-4821", "u-1", "Asha <script>", "9876500000",
                List.of(new Item("f-1", "Paneer Thali", 149, 2, 298), new Item("f-2", "Gulab \"Jamun\"", 40, 1, 40)),
                338, 50, "WELCOME50", type == FulfilmentType.DELIVERY ? 30 : 0, type == FulfilmentType.DELIVERY ? 318 : 288,
                type, address, pickupId, LocalDate.of(2026, 12, 15),
                new Slot("LUNCH-12:00", MealPeriod.LUNCH, "12:00 PM – 1:00 PM", "12:00", "13:00"),
                PaymentMethod.COD, null, OrderDtos.PaymentStatus.COD_PENDING, Status.PENDING, List.of(), null, notes, Instant.parse("2026-12-14T08:00:00Z"));
    }

    private static final Address HOME = new Address("a-1", "Home", "B-12 <b>", null, "Noida", "Uttar Pradesh", "201301", "Park", true);

    @Test
    void deliveryEmailHasEverything() {
        var email = new OrderConfirmationEmail(order(FulfilmentType.DELIVERY, HOME, null, "Less spicy & ring twice"),
                SettingsFixture.standard().toDto(), null, "https://mom-cravings-project.vercel.app/my-orders/o-1");
        assertThat(email.subject()).isEqualTo("Order MC-20261215-4821 placed – MomCravings");
        assertThat(email.text())
                .startsWith("Hi Asha <script>,")
                .contains("Order number: MC-20261215-4821")
                .contains("Delivery: Tuesday, 15 December 2026, 12:00 PM – 1:00 PM")
                .contains("Deliver to: B-12 <b>, near Park, Noida – 201301")
                .contains("Paneer Thali x 2   ₹298")
                .contains("Coupon WELCOME50: -₹50")
                .contains("Delivery charge: ₹30")
                .contains("Total: ₹318")
                .contains("Pay ₹318 in cash or UPI on delivery.")
                .contains("Your note: Less spicy & ring twice")
                .contains("https://mom-cravings-project.vercel.app/my-orders/o-1");
        // Customer-typed and catalogue values are escaped in the HTML.
        assertThat(email.html())
                .contains("Thank you, Asha &lt;script&gt;!")
                .doesNotContain("<script>")
                .contains("B-12 &lt;b&gt;")
                .contains("Gulab &quot;Jamun&quot;")
                .contains("Less spicy &amp; ring twice")
                .contains("href=\"https://mom-cravings-project.vercel.app/my-orders/o-1\"")
                .contains("width=\"100%\"");
    }

    @Test
    void pickupEmailNamesThePickupPoint() {
        var pickup = new PickupLocation.Dto("pl-sector-62", "Sector 62 Pickup Point", "Near Fortis gate, Sector 62", "Lunch 12:30", null);
        var email = new OrderConfirmationEmail(order(FulfilmentType.PICKUP, null, "pl-sector-62", null),
                SettingsFixture.standard().toDto(), pickup, "https://x/my-orders/o-1");
        assertThat(email.text())
                .contains("Pickup: Tuesday")
                .contains("Pick up from: Sector 62 Pickup Point, Near Fortis gate, Sector 62")
                .contains("Pickup: FREE")
                .contains("at pickup.")
                .doesNotContain("Your note");
    }

    @Test
    void deliveredEmailThanksTheCustomer() {
        var delivered = order(FulfilmentType.DELIVERY, HOME, null, null);
        delivered = new OrderDto(delivered.id(), delivered.orderNumber(), delivered.customerId(), delivered.customerName(),
                delivered.customerMobile(), delivered.items(), delivered.subtotal(), delivered.discount(), delivered.couponCode(),
                delivered.deliveryCharge(), delivered.total(), delivered.fulfilmentType(), delivered.deliveryAddress(),
                delivered.pickupLocationId(), delivered.scheduledDate(), delivered.slot(), delivered.paymentMethod(),
                delivered.paymentId(), OrderDtos.PaymentStatus.COD_COLLECTED, Status.DELIVERED, delivered.history(),
                delivered.deliveryPersonId(), delivered.notes(), delivered.createdAt());
        var email = new OrderConfirmationEmail(delivered, SettingsFixture.standard().toDto(), null, "https://x/my-orders/o-1",
                OrderConfirmationEmail.Kind.DELIVERED, "  ");
        assertThat(email.subject()).isEqualTo("Order MC-20261215-4821 delivered – MomCravings");
        assertThat(email.text())
                .contains("Your order has been delivered.")
                .contains("Paneer Thali x 2   ₹298")
                .contains("Total: ₹318")
                .contains("Paid ₹318 in cash / UPI.")
                .contains("View your order: https://x/my-orders/o-1")
                .doesNotContain("Note from our kitchen");
        assertThat(email.html()).contains("Enjoy your meal, Asha &lt;script&gt;!").contains("View your order");
    }

    @Test
    void cancelledEmailGivesTheReason() {
        var pickup = new PickupLocation.Dto("pl-sector-62", "Sector 62 Pickup Point", "Near Fortis gate, Sector 62", "Lunch 12:30", null);
        var email = new OrderConfirmationEmail(order(FulfilmentType.PICKUP, null, "pl-sector-62", null),
                SettingsFixture.standard().toDto(), pickup, "https://x/my-orders/o-1",
                OrderConfirmationEmail.Kind.CANCELLED, "Out of paneer <today>");
        assertThat(email.subject()).isEqualTo("Order MC-20261215-4821 cancelled – MomCravings");
        assertThat(email.text())
                .contains("your order has been cancelled by our kitchen")
                .contains("Reason: Out of paneer <today>")
                .contains("Total: ₹288")
                .contains("Nothing to pay")
                .doesNotContain("Pay ₹");
        assertThat(email.html())
                .contains("<b>Reason:</b> Out of paneer &lt;today&gt;")
                .doesNotContain("<today>");
    }

    @Test
    void amountsUseIndianGrouping() {
        assertThat(OrderConfirmationEmail.inr(123456)).isEqualTo("₹1,23,456");
        assertThat(OrderConfirmationEmail.inr(99)).isEqualTo("₹99");
    }
}
