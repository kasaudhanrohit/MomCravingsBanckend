package com.momcravings.api.order;

import com.momcravings.api.mail.Mailer;
import com.momcravings.api.settings.BusinessSettings;
import com.momcravings.api.settings.PickupLocation;
import com.momcravings.api.settings.PickupLocationRepository;
import com.momcravings.api.settings.SettingsRepository;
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
 * Emails the customer when an order is placed. Runs after the order is committed and on a separate thread,
 * so a slow or failing mailer never delays or fails the order; failures are only logged.
 */
@Component
public class OrderNotifier {

    private static final Logger log = LoggerFactory.getLogger(OrderNotifier.class);

    private final Mailer mailer;
    private final SettingsRepository settings;
    private final PickupLocationRepository pickupLocations;
    private final String siteUrl;

    public OrderNotifier(Mailer mailer, SettingsRepository settings, PickupLocationRepository pickupLocations,
                         @Value("${app.site-url}") String siteUrl) {
        this.mailer = mailer;
        this.settings = settings;
        this.pickupLocations = pickupLocations;
        this.siteUrl = siteUrl.endsWith("/") ? siteUrl : siteUrl + "/";
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void orderPlaced(OrderPlacedEvent event) {
        var order = event.order();
        if (!mailer.configured()) {
            log.info("Email not configured: no confirmation sent for order {}", order.orderNumber());
            return;
        }
        try {
            var s = settings.findById(BusinessSettings.ID).orElseThrow().toDto();
            PickupLocation.Dto pickup = order.pickupLocationId() == null ? null
                    : pickupLocations.findById(order.pickupLocationId()).map(PickupLocation::toDto).orElse(null);
            var email = new OrderConfirmationEmail(order, s, pickup, siteUrl + "my-orders/" + order.id());
            mailer.send(event.customerEmail(), email.subject(), email.text(), email.html());
            log.info("Order confirmation for {} sent to {}", order.orderNumber(), event.customerEmail());
        } catch (Mailer.NotSentException e) {
            log.warn("Order confirmation for {} not sent: {}", order.orderNumber(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Order confirmation for {} failed", order.orderNumber(), e);
        }
    }
}
