package com.momcravings.api.order;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.momcravings.api.order.OrderDtos.FulfilmentType;
import com.momcravings.api.order.OrderDtos.Item;
import com.momcravings.api.order.OrderDtos.OrderDto;
import com.momcravings.api.order.OrderDtos.PaymentMethod;
import com.momcravings.api.settings.PickupLocation;
import com.momcravings.api.settings.SettingsDto;
import com.momcravings.api.user.Address;
import org.springframework.web.util.HtmlUtils;

/**
 * The order emails (placed, delivered, cancelled): subject, plain text and HTML with the same content, each
 * with the full order summary. Everything the customer or admin typed (name, address, notes) and every
 * catalogue value is HTML-escaped.
 *
 * @param pickup   the pickup point for PICKUP orders, null otherwise or if it no longer exists
 * @param orderUrl link to the order on the website
 * @param kind     which email this is
 * @param note     the kitchen's note for a delivered or cancelled order (shown as the reason), or null
 */
public record OrderConfirmationEmail(OrderDto order, SettingsDto settings, PickupLocation.Dto pickup, String orderUrl,
                                     Kind kind, String note) {

    /** Which order email to write. */
    public enum Kind { PLACED, DELIVERED, CANCELLED }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);

    /** The "order placed" email. */
    public OrderConfirmationEmail(OrderDto order, SettingsDto settings, PickupLocation.Dto pickup, String orderUrl) {
        this(order, settings, pickup, orderUrl, Kind.PLACED, null);
    }

    public OrderConfirmationEmail {
        kind = kind == null ? Kind.PLACED : kind;
        note = note == null || note.isBlank() ? null : note.trim();
    }

    public String subject() {
        String what = switch (kind) {
            case PLACED -> "placed";
            case DELIVERED -> delivery() ? "delivered" : "picked up";
            case CANCELLED -> "cancelled";
        };
        return "Order " + order.orderNumber() + " " + what + " – MomCravings";
    }

    /** First line of the email body, after the greeting. */
    private String intro() {
        return switch (kind) {
            case PLACED -> "Thank you for your order! We've received it and will confirm it shortly.";
            case DELIVERED -> (delivery() ? "Your order has been delivered." : "Your order has been picked up.")
                    + " Thank you for eating with MomCravings – we hope you enjoy every bite!";
            case CANCELLED -> "We're sorry, your order has been cancelled by our kitchen.";
        };
    }

    private String heading() {
        return switch (kind) {
            case PLACED -> "Thank you, " + esc(order.customerName()) + "! Your order is placed.";
            case DELIVERED -> "Enjoy your meal, " + esc(order.customerName()) + "!";
            case CANCELLED -> "Sorry, " + esc(order.customerName()) + " – your order is cancelled.";
        };
    }

    private String noteLabel() {
        return kind == Kind.CANCELLED ? "Reason" : "Note from our kitchen";
    }

    private String buttonLabel() {
        return kind == Kind.PLACED ? "Track your order" : "View your order";
    }

    public String text() {
        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(order.customerName()).append(",\n\n")
          .append(intro()).append("\n");
        if (kind != Kind.PLACED && note != null) {
            sb.append(noteLabel()).append(": ").append(note).append('\n');
        }
        sb.append('\n')
          .append("Order number: ").append(order.orderNumber()).append('\n')
          .append(when()).append(": ").append(day(order.scheduledDate())).append(", ").append(order.slot().label()).append('\n')
          .append(placeLabel()).append(": ").append(placeText()).append("\n\n");
        for (Item i : order.items()) {
            sb.append("  ").append(i.name()).append(" x ").append(i.quantity()).append("   ").append(inr(i.lineTotal())).append('\n');
        }
        sb.append('\n').append("Item total: ").append(inr(order.subtotal())).append('\n');
        if (order.discount() > 0) {
            sb.append("Coupon ").append(order.couponCode()).append(": -").append(inr(order.discount())).append('\n');
        }
        sb.append(chargeLabel()).append(": ").append(order.deliveryCharge() > 0 ? inr(order.deliveryCharge()) : "FREE").append('\n')
          .append("Total: ").append(inr(order.total())).append("\n\n")
          .append(payment()).append("\n");
        if (order.notes() != null) {
            sb.append("Your note: ").append(order.notes()).append('\n');
        }
        sb.append('\n').append(buttonLabel()).append(": ").append(orderUrl).append("\n\n")
          .append("Questions? Call or WhatsApp us on ").append(settings.contactNumber()).append(".\n\n")
          .append("Made with Mom's Love,\nMomCravings");
        return sb.toString();
    }

    public String html() {
        StringBuilder rows = new StringBuilder();
        for (Item i : order.items()) {
            rows.append(row(esc(i.name()) + " <span style=\"color:#78716c\">× " + i.quantity() + "</span>", inr(i.lineTotal()), false));
        }
        StringBuilder totals = new StringBuilder(row("Item total", inr(order.subtotal()), false));
        if (order.discount() > 0) {
            totals.append(row("Coupon " + esc(order.couponCode()), "−" + inr(order.discount()), false));
        }
        totals.append(row(chargeLabel(), order.deliveryCharge() > 0 ? inr(order.deliveryCharge()) : "FREE", false))
              .append(row("Total", inr(order.total()), true));
        String notes = order.notes() == null ? ""
                : "<p style=\"margin:0 0 16px;color:#78716c\"><b style=\"color:#292524\">Your note:</b> " + esc(order.notes()) + "</p>";
        String kitchenNote = kind == Kind.PLACED || note == null ? ""
                : "<p style=\"margin:0 0 18px;padding:10px 14px;background:" + (kind == Kind.CANCELLED ? "#fef2f2" : "#f0fdf4")
                  + ";border-radius:10px\"><b>" + noteLabel() + ":</b> " + esc(note) + "</p>";

        return """
            <!doctype html>
            <html><body style="margin:0;padding:0;background:#fff7ed;font-family:Arial,Helvetica,sans-serif;color:#292524">
            <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#fff7ed;padding:24px 12px">
            <tr><td align="center">
            <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:560px;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #eee4d8">
              <tr><td style="background:#e87936;padding:20px 24px;color:#ffffff">
                <div style="font-size:22px;font-weight:bold">Mom<span style="color:#fff7ed">Cravings</span></div>
                <div style="font-size:13px;opacity:.9">Made with Mom's Love</div>
              </td></tr>
              <tr><td style="padding:24px">
                <h1 style="margin:0 0 8px;font-size:20px">%s</h1>
                <p style="margin:0 0 18px;color:#78716c">%s</p>
                %s
                <p style="margin:0 0 18px;padding:10px 14px;background:#fff7ed;border:1px dashed #e87936;border-radius:999px;display:inline-block">
                  Order number <b style="color:#cf6424;letter-spacing:.04em">%s</b></p>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="margin:0 0 18px;font-size:14px">
                  <tr><td style="padding:4px 0;color:#78716c;width:120px">%s</td><td style="padding:4px 0">%s<br>%s</td></tr>
                  <tr><td style="padding:4px 0;color:#78716c">%s</td><td style="padding:4px 0">%s</td></tr>
                  <tr><td style="padding:4px 0;color:#78716c">Payment</td><td style="padding:4px 0">%s</td></tr>
                </table>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="font-size:14px;border-top:1px dashed #eee4d8;padding-top:8px;margin-bottom:8px">%s</table>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="font-size:14px;border-top:1px dashed #eee4d8;padding-top:8px;margin-bottom:18px">%s</table>
                %s
                <p style="margin:0 0 20px"><a href="%s" style="display:inline-block;background:#e87936;color:#ffffff;text-decoration:none;padding:12px 22px;border-radius:999px;font-weight:bold">%s</a></p>
                <p style="margin:0;color:#78716c;font-size:13px">Questions? Call or WhatsApp us on %s.</p>
              </td></tr>
            </table>
            </td></tr></table>
            </body></html>
            """.formatted(
                heading(), esc(intro()), kitchenNote, esc(order.orderNumber()),
                when(), esc(day(order.scheduledDate())), esc(order.slot().label()),
                placeLabel(), esc(placeText()),
                esc(payment()),
                rows, totals, notes,
                esc(orderUrl), buttonLabel(), esc(settings.contactNumber()));
    }

    private boolean delivery() {
        return order.fulfilmentType() == FulfilmentType.DELIVERY;
    }

    private String when() {
        return delivery() ? "Delivery" : "Pickup";
    }

    private String placeLabel() {
        return delivery() ? "Deliver to" : "Pick up from";
    }

    private String chargeLabel() {
        return delivery() ? "Delivery charge" : "Pickup";
    }

    private String placeText() {
        if (delivery()) {
            Address a = order.deliveryAddress();
            if (a == null) {
                return "Your saved address";
            }
            StringBuilder sb = new StringBuilder(a.line1());
            if (a.line2() != null && !a.line2().isBlank()) {
                sb.append(", ").append(a.line2());
            }
            if (a.landmark() != null && !a.landmark().isBlank()) {
                sb.append(", near ").append(a.landmark());
            }
            return sb.append(", ").append(a.city()).append(" – ").append(a.pincode()).toString();
        }
        return pickup == null ? "Your chosen pickup point" : pickup.name() + ", " + pickup.address();
    }

    private String payment() {
        if (kind == Kind.CANCELLED) {
            return order.paymentMethod() == PaymentMethod.COD
                    ? "Nothing to pay – cash / UPI orders are only paid on delivery."
                    : "Your online payment will be refunded to the original payment method.";
        }
        if (kind == Kind.DELIVERED && order.paymentMethod() == PaymentMethod.COD) {
            return order.paymentStatus() == OrderDtos.PaymentStatus.COD_COLLECTED
                    ? "Paid " + inr(order.total()) + " in cash / UPI."
                    : "Pay " + inr(order.total()) + " in cash or UPI.";
        }
        if (order.paymentMethod() == PaymentMethod.COD) {
            return "Pay " + inr(order.total()) + " in cash or UPI " + (delivery() ? "on delivery." : "at pickup.");
        }
        return "Paid online.";
    }

    private static String row(String label, String amount, boolean strong) {
        String style = strong ? "padding:8px 0 4px;font-weight:bold;font-size:15px;border-top:1px solid #eee4d8" : "padding:4px 0";
        return "<tr><td style=\"" + style + "\">" + label + "</td><td align=\"right\" style=\"" + style + "\">" + amount + "</td></tr>";
    }

    private static String day(LocalDate date) {
        return date.format(DAY);
    }

    /** ₹1,23,456: Indian digit grouping (last three digits, then pairs), like the website. */
    static String inr(int amount) {
        String digits = Integer.toString(Math.abs(amount));
        if (digits.length() > 3) {
            String head = digits.substring(0, digits.length() - 3);
            StringBuilder grouped = new StringBuilder();
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) {
                    grouped.append(',');
                }
                grouped.append(head.charAt(i));
            }
            digits = grouped + "," + digits.substring(digits.length() - 3);
        }
        return (amount < 0 ? "-₹" : "₹") + digits;
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
