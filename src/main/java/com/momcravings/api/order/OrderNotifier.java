package com.momcravings.api.order;

import com.momcravings.api.mail.Mailer;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.PickupLocation;
import com.momcravings.api.settings.PickupLocationRepository;
import com.momcravings.api.settings.SettingsRepository;
import com.momcravings.api.user.User;
import com.momcravings.api.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails the customer when an order is placed, when the kitchen marks a delivery order Delivered, and when it
 * cancels an order. Runs after the order is committed and on a separate thread,
 * so a slow or failing mailer never delays or fails the order; failures are only logged.
 */
@Component
public class OrderNotifier {

    private static final Logger log = LoggerFactory.getLogger(OrderNotifier.class);

    private final Mailer mailer;
    private final SettingsRepository settings;
    private final PickupLocationRepository pickupLocations;
    private final UserRepository users;
    private final String siteUrl;

    public OrderNotifier(Mailer mailer, SettingsRepository settings, PickupLocationRepository pickupLocations,
                         UserRepository users, @Value("${app.site-url}") String siteUrl) {
        this.mailer = mailer;
        this.users = users;
        this.settings = settings;
        this.pickupLocations = pickupLocations;
        this.siteUrl = siteUrl.endsWith("/") ? siteUrl : siteUrl + "/";
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void orderPlaced(OrderPlacedEvent event) {
        send(event.order(), event.customerEmail(), OrderConfirmationEmail.Kind.PLACED, null);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void orderStatusChanged(OrderStatusEmailEvent event) {
        String email = users.findById(event.order().customerId()).map(User::getEmail).orElse(null);
        send(event.order(), email, event.kind(), event.note());
    }

    private void send(OrderDto order, String to, OrderConfirmationEmail.Kind kind, String note) {
        String what = kind.name().toLowerCase(java.util.Locale.ROOT) + " email";
        if (to == null || to.isBlank()) {
            log.info("No email address: {} not sent for order {}", what, order.orderNumber());
            return;
        }
        if (!mailer.configured()) {
            log.info("Email not configured: {} not sent for order {}", what, order.orderNumber());
            return;
        }
        try {
            var s = settings.findById(BusinessSettings.ID).orElseThrow().toDto();
            PickupLocation.Dto pickup = order.pickupLocationId() == null ? null
                    : pickupLocations.findById(order.pickupLocationId()).map(PickupLocation::toDto).orElse(null);
            var email = new OrderConfirmationEmail(order, s, pickup, siteUrl + "my-orders/" + order.id(), kind, note);
            mailer.send(to, email.subject(), email.text(), email.html());
            log.info("Order {} {} sent to {}", order.orderNumber(), what, to);
        } catch (Mailer.NotSentException e) {
            log.warn("Order {} {} not sent: {}", order.orderNumber(), what, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Order {} {} failed", order.orderNumber(), what, e);
        }
    }
}
