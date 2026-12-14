package com.momcravings.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import com.momcravings.api.otp.EmailOtpSender;
import com.momcravings.api.otp.OtpVerification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-at-least-32-bytes-long",
        "app.bootstrap.admin-email=Admin@MomCravings.in",
        "app.bootstrap.admin-password=Admin@123",
        "app.bootstrap.demo-customers=true",
        "app.cors.allowed-origins=https://mom-cravings-project.vercel.app",
})
@AutoConfigureMockMvc
class ApiIntegrationTest {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        if (postgres == null) {
            postgres = EmbeddedPostgres.builder().start();
        }
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        if (postgres != null) {
            postgres.close();
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    /** Stands in for SMTP: the tests read the emailed code from it. */
    @MockitoBean
    EmailOtpSender mail;
    /** Stands in for the mailer used by order confirmations. */
    @MockitoBean
    com.momcravings.api.mail.Mailer mailer;

    @BeforeEach
    void mailChannel() {
        org.mockito.Mockito.when(mail.channel()).thenReturn(OtpVerification.Channel.EMAIL);
        org.mockito.Mockito.when(mailer.configured()).thenReturn(true);
    }

    // ---- Public catalogue -------------------------------------------------------------------

    @Test
    void settingsAndCategoriesAreSeeded() throws Exception {
        mvc.perform(get("/api/v1/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessName").value("MomCravings"))
                .andExpect(jsonPath("$.lunchCutoff").value("10:30"))
                .andExpect(jsonPath("$.workingDays", hasSize(6)));
        mvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[0].id").value("c-regular-thali"));
    }

    @Test
    void foodSearchMatchesFrontendQuery() throws Exception {
        mvc.perform(get("/api/v1/foods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(17)))
                .andExpect(jsonPath("$[0].slug").value("regular-veg-thali")) // most popular first
                .andExpect(jsonPath("$[0].gallery", hasSize(2)))
                .andExpect(jsonPath("$[0].createdAt").value("2026-06-01T09:00:00Z"));
        // Dishes without an MRP must not send "mrp": null.
        mvc.perform(get("/api/v1/foods/slug/dal-rice-box"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("\"mrp\""))));
        mvc.perform(get("/api/v1/foods").param("dietType", "NON_VEG").param("sort", "price-asc"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].slug").value("egg-curry-thali"));
        mvc.perform(get("/api/v1/foods").param("search", "kidney"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].slug").value("rajma-rice"));
        mvc.perform(get("/api/v1/foods").param("availableOnly", "true"))
                .andExpect(jsonPath("$", hasSize(16)));
        mvc.perform(get("/api/v1/foods").param("ids", "f-paneer-thali").param("ids", "f-veg-poha"))
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/v1/foods/slug/no-such-dish"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("We could not find that dish."));
    }

    @Test
    void couponRulesMatchFrontend() throws Exception {
        validate("momlove10", 1000).andExpect(jsonPath("$.valid").value(true)).andExpect(jsonPath("$.discount").value(60));
        // FLAT coupon without a cap: maxDiscount is absent, so the frontend must not treat it as 0.
        validate("WELCOME50", 300)
                .andExpect(jsonPath("$.discount").value(50))
                .andExpect(content().string(not(containsString("maxDiscount"))));
        validate("WELCOME50", 100)
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.message").value("Add items worth ₹99 more to use WELCOME50 (min. order ₹199)."));
        validate("FESTIVE100", 600).andExpect(jsonPath("$.message").value("This coupon has expired."));
        validate("SUMMER15", 600).andExpect(jsonPath("$.message").value("This coupon is no longer active."));
        validate("NOPE", 600).andExpect(jsonPath("$.valid").value(false)).andExpect(jsonPath("$.coupon").doesNotExist());
        mvc.perform(get("/api/v1/coupons/offers")).andExpect(jsonPath("$", hasSize(3)));
    }

    private org.springframework.test.web.servlet.ResultActions validate(String code, int subtotal) throws Exception {
        return mvc.perform(post("/api/v1/coupons/validate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"subtotal\":" + subtotal + "}")).andExpect(status().isOk());
    }

    @Test
    void contactFormReturnsReference() throws Exception {
        mvc.perform(post("/api/v1/contact-messages").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Asha","email":"Asha@Example.com","mobile":"9876543211","subject":"BULK_ORDER","message":"Need 40 thalis on Friday."}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(containsString("ENQ-")));
        mvc.perform(post("/api/v1/contact-messages").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Asha","email":"bad","mobile":"123","subject":"GENERAL","message":"hi"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.mobile").exists());
    }

    // ---- Auth -------------------------------------------------------------------------------

    @Test
    void loginRegisterAndProfile() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));

        JsonNode login = body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Priya@Example.com\",\"password\":\"Customer@123\"}")).andExpect(status().isOk()));
        String token = login.get("accessToken").asText();
        org.assertj.core.api.Assertions.assertThat(login.get("expiresAt").asLong()).isGreaterThan(System.currentTimeMillis());
        org.assertj.core.api.Assertions.assertThat(login.at("/user/addresses/0/isDefault").asBoolean()).isTrue();
        org.assertj.core.api.Assertions.assertThat(login.at("/user/passwordHash").isMissingNode()).isTrue();

        mvc.perform(auth(get("/api/v1/auth/me"), token)).andExpect(jsonPath("$.email").value("priya@example.com"));

        // Add an address marked default: it becomes the only default.
        mvc.perform(auth(post("/api/v1/users/me/addresses"), token).contentType(MediaType.APPLICATION_JSON).content("""
                        {"label":"Gym","line1":"Plot 4","city":"Noida","state":"Uttar Pradesh","pincode":"201301","isDefault":true}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addresses", hasSize(3)))
                .andExpect(jsonPath("$.addresses[0].isDefault").value(false))
                .andExpect(jsonPath("$.addresses[2].isDefault").value(true));

        mvc.perform(auth(put("/api/v1/users/me/password"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"nope-nope\",\"newPassword\":\"Another@123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value("Incorrect"));

    }

    // ---- Registration with email OTP ---------------------------------------------------------

    @Test
    void registrationNeedsTheEmailedCode() throws Exception {
        String details = """
                {"fullName":"New Person","email":"New@Example.com","mobile":"9000000001","password":"Secret@123"}""";
        // The old one-step endpoint is gone: an account can't be created without the code.
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(details))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/register/request-otp").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"New Person","email":"rahul@example.com","mobile":"9000000001","password":"Secret@123"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").value("Already registered"));

        // Three wrong codes discard the pending signup; even the right code is refused afterwards.
        JsonNode first = requestOtp(details);
        org.assertj.core.api.Assertions.assertThat(first.get("destination").asText()).isEqualTo("new@example.com");
        org.assertj.core.api.Assertions.assertThat(first.get("attemptsLeft").asInt()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(first.get("channel").asText()).isEqualTo("EMAIL");
        String id = first.get("verificationId").asText();
        String code = lastCode("new@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";
        verifyOtp(id, wrong).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.attemptsLeft").value(2))
                .andExpect(jsonPath("$.errors.code").value("Incorrect code"));
        verifyOtp(id, wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.attemptsLeft").value(1))
                .andExpect(jsonPath("$.detail").value("That code is incorrect. You have 1 attempt left."));
        verifyOtp(id, wrong).andExpect(status().isGone()).andExpect(jsonPath("$.attemptsLeft").value(0));
        verifyOtp(id, code).andExpect(status().isGone());
        verifyOtp(id, "12ab").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.code").exists());

        // Start again: a new code; asking for yet another one straight away is throttled.
        String id2 = requestOtp(details).get("verificationId").asText();
        String code2 = lastCode("new@example.com");
        mvc.perform(post("/api/v1/auth/register/request-otp").contentType(MediaType.APPLICATION_JSON).content(details))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        verifyOtp(id2, code2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
        // Used codes can't be replayed, and the new account signs in normally.
        verifyOtp(id2, code2).andExpect(status().isGone());
        login("new@example.com", "Secret@123");
    }

    private JsonNode requestOtp(String details) throws Exception {
        return body(mvc.perform(post("/api/v1/auth/register/request-otp").contentType(MediaType.APPLICATION_JSON).content(details))
                .andExpect(status().isAccepted()));
    }

    private org.springframework.test.web.servlet.ResultActions verifyOtp(String id, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/register/verify-otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"verificationId\":\"" + id + "\",\"code\":\"" + code + "\"}"));
    }

    /** The code most recently "emailed" to the address. */
    private String lastCode(String email) {
        org.mockito.ArgumentCaptor<String> code = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(mail, org.mockito.Mockito.atLeastOnce())
                .send(org.mockito.ArgumentMatchers.eq(email), org.mockito.ArgumentMatchers.any(), code.capture(), org.mockito.ArgumentMatchers.any());
        return code.getValue();
    }

    /** Registers through both OTP steps and signs in. */
    private String registerAndLogin(String fullName, String email, String mobile, String password) throws Exception {
        String id = requestOtp("{\"fullName\":\"" + fullName + "\",\"email\":\"" + email + "\",\"mobile\":\"" + mobile
                + "\",\"password\":\"" + password + "\"}").get("verificationId").asText();
        verifyOtp(id, lastCode(email)).andExpect(status().isCreated());
        return login(email, password);
    }

    // ---- Orders (Phase 3 checkout) ---------------------------------------------------------

    @Test
    void pickupLocationsArePublic() throws Exception {
        mvc.perform(get("/api/v1/settings/pickup-locations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value("pl-sector-63"))
                .andExpect(jsonPath("$[0].mapUrl").doesNotExist());
    }

    @Test
    void customerPlacesOrders() throws Exception {
        String token = registerAndLogin("Order Tester", "orders@example.com", "9000000077", "Secret@123");
        String addressId = body(mvc.perform(auth(post("/api/v1/users/me/addresses"), token).contentType(MediaType.APPLICATION_JSON).content("""
                        {"label":"Home","line1":"B-12","city":"Noida","state":"Uttar Pradesh","pincode":"201301","isDefault":true}"""))
                .andExpect(status().isOk())).at("/addresses/0/id").asText();

        // The next working day (Mon-Sat) after today: its cut-off times are always in the future.
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalDate date = today.plusDays(1);
        if (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
        }
        LocalDate sunday = today.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY));

        String lunchItems = "[{\"foodId\":\"f-roti-sabzi-box\",\"quantity\":2},{\"foodId\":\"f-dal-rice-box\",\"quantity\":1}]";
        String delivery = order(lunchItems, "LUNCH-12:00", date, "\"fulfilmentType\":\"DELIVERY\",\"addressId\":\"" + addressId + "\"", "COD", "\"couponCode\":\"welcome50\",");

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(delivery))
                .andExpect(status().isUnauthorized());

        // 2 x 89 + 79 = 257; WELCOME50 takes 50 off; 207 is below free delivery (299), so 30 delivery.
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON).content(delivery))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.startsWith("MC-")))
                .andExpect(jsonPath("$.customerName").value("Order Tester"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(89))
                .andExpect(jsonPath("$.items[0].lineTotal").value(178))
                .andExpect(jsonPath("$.subtotal").value(257))
                .andExpect(jsonPath("$.discount").value(50))
                .andExpect(jsonPath("$.couponCode").value("WELCOME50"))
                .andExpect(jsonPath("$.deliveryCharge").value(30))
                .andExpect(jsonPath("$.total").value(237))
                .andExpect(jsonPath("$.deliveryAddress.id").value(addressId))
                .andExpect(jsonPath("$.pickupLocationId").doesNotExist())
                .andExpect(jsonPath("$.scheduledDate").value(date.toString()))
                .andExpect(jsonPath("$.slot.label").value("12:00 PM – 1:00 PM"))
                .andExpect(jsonPath("$.slot.period").value("LUNCH"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.history[0].status").value("PENDING"))
                .andExpect(jsonPath("$.history[0].at").isString());
        // The customer is emailed after the order is saved (asynchronously).
        org.mockito.Mockito.verify(mailer, org.mockito.Mockito.timeout(5000)).send(
                org.mockito.ArgumentMatchers.eq("orders@example.com"),
                org.mockito.ArgumentMatchers.startsWith("Order MC-"),
                org.mockito.ArgumentMatchers.contains("Total: ₹237"),
                org.mockito.ArgumentMatchers.contains("Track your order"));

        // Pickup: no delivery charge.
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-special-dinner-box\",\"quantity\":1}]", "DINNER-19:30", date,
                                "\"fulfilmentType\":\"PICKUP\",\"pickupLocationId\":\"pl-sector-62\"", "COD", "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deliveryCharge").value(0))
                .andExpect(jsonPath("$.total").value(129))
                .andExpect(jsonPath("$.pickupLocationId").value("pl-sector-62"))
                .andExpect(jsonPath("$.deliveryAddress").doesNotExist());

        String home = "\"fulfilmentType\":\"DELIVERY\",\"addressId\":\"" + addressId + "\"";
        // A lunch-only dish in a dinner slot.
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order(lunchItems, "DINNER-19:30", date, home, "COD", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("only served at lunch")));
        // Kitchen closed on Sundays (or too far ahead when today is Sunday).
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order(lunchItems, "LUNCH-12:00", sunday, home, "COD", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.scheduledDate").exists());
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order(lunchItems, "LUNCH-03:00", date, home, "COD", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slotId").exists());
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order(lunchItems, "LUNCH-12:00", date, "\"fulfilmentType\":\"DELIVERY\",\"addressId\":\"a-not-mine\"", "COD", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.addressId").exists());
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order(lunchItems, "LUNCH-12:00", date, home, "ONLINE", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentMethod").exists());
        // Below the ₹99 minimum order.
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-mini-lunch-box\",\"quantity\":1}]", "LUNCH-12:00", date, home, "COD", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The minimum order value is ₹99."));
        // Coupon below its minimum: rejected, not silently dropped.
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-roti-sabzi-box\",\"quantity\":2}]", "LUNCH-12:00", date, home, "COD", "\"couponCode\":\"THALI20\",")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.couponCode").exists());
        mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-unknown\",\"quantity\":1}]", "LUNCH-12:00", date, home, "COD", "")))
                .andExpect(status().isConflict());

        mvc.perform(auth(get("/api/v1/orders/my"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].fulfilmentType").value("PICKUP"));
        // Another customer sees only their own orders.
        String rahul = login("rahul@example.com", "Customer@123");
        mvc.perform(auth(get("/api/v1/orders/my"), rahul))
                .andExpect(jsonPath("$", hasSize(0)));

        // Order details and cancellation (Phase 4).
        String orderId = body(mvc.perform(auth(get("/api/v1/orders/my"), token))).at("/0/id").asText();
        mvc.perform(auth(get("/api/v1/orders/my/" + orderId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(auth(get("/api/v1/orders/my/" + orderId), rahul)).andExpect(status().isNotFound());
        mvc.perform(auth(post("/api/v1/orders/my/" + orderId + "/cancel"), rahul)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/orders/my/" + orderId)).andExpect(status().isUnauthorized());
        // Tomorrow's (or later) meal: still before its cut-off.
        mvc.perform(auth(post("/api/v1/orders/my/" + orderId + "/cancel"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.history", hasSize(2)))
                .andExpect(jsonPath("$.history[1].status").value("CANCELLED"))
                .andExpect(jsonPath("$.history[1].note").value("Cancelled by customer"));
        mvc.perform(auth(post("/api/v1/orders/my/" + orderId + "/cancel"), token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This order is already cancelled."));
        // Customers can't reach the admin order list.
        mvc.perform(auth(get("/api/v1/orders"), token)).andExpect(status().isForbidden());
    }

    // ---- Subscriptions (Phase 4) -------------------------------------------------------------

    @Test
    void customerManagesSubscriptions() throws Exception {
        String token = registerAndLogin("Tiffin Tester", "tiffin@example.com", "9000000088", "Secret@123");
        String addressId = body(mvc.perform(auth(post("/api/v1/users/me/addresses"), token).contentType(MediaType.APPLICATION_JSON).content("""
                        {"label":"Office","line1":"Tower B","city":"Noida","state":"Uttar Pradesh","pincode":"201309","isDefault":true}"""))
                .andExpect(status().isOk())).at("/addresses/0/id").asText();

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalDate start = today.plusDays(1);
        if (start.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) {
            start = start.plusDays(1);
        }
        LocalDate sunday = today.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY));
        String weeklyLunch = subscribe("p-weekly-lunch", start, addressId, "COD");

        mvc.perform(post("/api/v1/subscriptions").contentType(MediaType.APPLICATION_JSON).content(weeklyLunch))
                .andExpect(status().isUnauthorized());
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-weekly-lunch", start, addressId, "ONLINE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentMethod").exists());
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-weekly-lunch", sunday, addressId, "COD")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startDate").exists());
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-weekly-lunch", start, "a-not-mine", "COD")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.addressId").exists());
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-unknown", start, addressId, "COD")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.planId").exists());

        JsonNode sub = body(mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON).content(weeklyLunch))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subscriptionNumber").value(org.hamcrest.Matchers.startsWith("SUB-")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.planName").value("Weekly Lunch Plan"))
                .andExpect(jsonPath("$.amountPaid").value(549))
                .andExpect(jsonPath("$.paymentMethod").value("COD"))
                .andExpect(jsonPath("$.startDate").value(start.toString()))
                .andExpect(jsonPath("$.deliveryAddress.id").value(addressId))
                .andExpect(jsonPath("$.mealsConsumed").value(0))
                .andExpect(jsonPath("$.schedule", hasSize(6)))
                .andExpect(jsonPath("$.schedule[0].date").value(start.toString()))
                .andExpect(jsonPath("$.schedule[0].period").value("LUNCH"))
                .andExpect(jsonPath("$.schedule[0].status").value("SCHEDULED")));
        String id = sub.get("id").asText();
        String base = "/api/v1/subscriptions/my/" + id;
        org.assertj.core.api.Assertions.assertThat(sub.findValuesAsText("date")).doesNotContain(sunday.toString());

        // Lunch overlaps the new plan; dinner doesn't.
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-monthly-both", start, addressId, "COD")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("already have a lunch or dinner subscription")));
        mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-weekly-dinner", start, addressId, "COD")))
                .andExpect(status().isCreated());
        mvc.perform(auth(get("/api/v1/subscriptions/my"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].planName").value("Weekly Dinner Plan"));

        // Skipping a meal adds one at the end.
        String lastDate = sub.at("/schedule/5/date").asText();
        mvc.perform(auth(post(base + "/skip"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + start + "\",\"period\":\"LUNCH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedule", hasSize(7)))
                .andExpect(jsonPath("$.schedule[0].status").value("SKIPPED"))
                .andExpect(jsonPath("$.endDate").value(not(lastDate)));
        mvc.perform(auth(post(base + "/skip"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + start + "\",\"period\":\"LUNCH\"}"))
                .andExpect(status().isNotFound());

        // Pause drops the upcoming meals; resume schedules the six owed meals again.
        mvc.perform(auth(post(base + "/resume"), token)).andExpect(status().isConflict());
        mvc.perform(auth(post(base + "/pause"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.pausedOn").value(today.toString()))
                .andExpect(jsonPath("$.schedule", hasSize(1)));
        mvc.perform(auth(post(base + "/skip"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + start + "\",\"period\":\"LUNCH\"}"))
                .andExpect(status().isConflict());
        mvc.perform(auth(post(base + "/resume"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.pausedOn").doesNotExist())
                .andExpect(jsonPath("$.schedule", hasSize(7)));

        // Other customers can't see or change it.
        String rahul = login("rahul@example.com", "Customer@123");
        mvc.perform(auth(get(base), rahul)).andExpect(status().isNotFound());
        mvc.perform(auth(post(base + "/cancel"), rahul)).andExpect(status().isNotFound());
        mvc.perform(auth(get("/api/v1/subscriptions"), token)).andExpect(status().isForbidden());

        mvc.perform(auth(post(base + "/cancel"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.schedule", hasSize(1)));
        mvc.perform(auth(post(base + "/cancel"), token)).andExpect(status().isConflict());
        mvc.perform(auth(get(base), token)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        // The lunch slot is free again.
        String monthly = body(mvc.perform(auth(post("/api/v1/subscriptions"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(subscribe("p-monthly-lunch", start, addressId, "COD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("COD_PENDING"))
                .andExpect(jsonPath("$.schedule", hasSize(26)))).get("id").asText();

        // The kitchen sees every customer's subscriptions and can change them with the same rules.
        String admin = login("admin@momcravings.in", "Admin@123");
        mvc.perform(auth(get("/api/v1/subscriptions").param("status", "CANCELLED"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == '" + monthly + "')]").doesNotExist());
        mvc.perform(auth(post("/api/v1/subscriptions/" + id + "/resume"), admin)).andExpect(status().isConflict());
        mvc.perform(auth(post("/api/v1/subscriptions/" + monthly + "/pause"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));
        mvc.perform(auth(patch("/api/v1/subscriptions/" + monthly + "/payment"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentStatus\":\"COD_COLLECTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COD_COLLECTED"));
        mvc.perform(auth(get("/api/v1/subscriptions/my/" + monthly), token))
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.paymentStatus").value("COD_COLLECTED"));
        mvc.perform(auth(get("/api/v1/subscriptions/s-unknown"), admin)).andExpect(status().isNotFound());
    }

    @Test
    void adminRunsOrdersRidersAndCustomers() throws Exception {
        String admin = login("admin@momcravings.in", "Admin@123");
        String token = registerAndLogin("Ops Tester", "ops@example.com", "9000000099", "Secret@123");
        JsonNode me = body(mvc.perform(auth(post("/api/v1/users/me/addresses"), token).contentType(MediaType.APPLICATION_JSON).content("""
                        {"label":"Home","line1":"C-7","city":"Noida","state":"Uttar Pradesh","pincode":"201301","isDefault":true}"""))
                .andExpect(status().isOk()));
        String userId = me.get("id").asText();
        String addressId = me.at("/addresses/0/id").asText();

        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        if (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
        }
        JsonNode placed = body(mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-dal-rice-box\",\"quantity\":3}]", "LUNCH-12:00", date,
                                "\"fulfilmentType\":\"DELIVERY\",\"addressId\":\"" + addressId + "\"", "COD", "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("COD_PENDING")));
        String id = placed.get("id").asText();
        String number = placed.get("orderNumber").asText();
        String base = "/api/v1/orders/" + id;

        // Admin list: date range, filters and search.
        mvc.perform(auth(get("/api/v1/orders").param("from", date.toString()).param("to", date.toString()), token))
                .andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/orders").param("from", date.toString()).param("to", date.minusDays(1).toString()), admin))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(get("/api/v1/orders").param("from", date.toString()).param("to", date.toString())
                        .param("search", number.toLowerCase(java.util.Locale.ROOT)), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].customerName").value("Ops Tester"));
        mvc.perform(auth(get("/api/v1/orders").param("from", date.toString()).param("to", date.toString())
                        .param("search", number).param("status", "DELIVERED"), admin))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(auth(get(base), admin)).andExpect(status().isOk()).andExpect(jsonPath("$.orderNumber").value(number));

        // Status flow: forward only, along the delivery steps.
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"READY_FOR_PICKUP\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("out for delivery")));
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\",\"note\":\"Called the customer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.history[1].note").value("Called the customer"));
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PENDING\"}"))
                .andExpect(status().isConflict());

        // Riders.
        String rider = "{\"name\":\"Ravi Kumar\",\"mobile\":\"9811100001\",\"vehicle\":\"Scooter\",\"active\":true}";
        mvc.perform(auth(post("/api/v1/admin/delivery-persons"), token).contentType(MediaType.APPLICATION_JSON).content(rider))
                .andExpect(status().isForbidden());
        String riderId = body(mvc.perform(auth(post("/api/v1/admin/delivery-persons"), admin).contentType(MediaType.APPLICATION_JSON).content(rider))
                .andExpect(status().isCreated())).get("id").asText();
        mvc.perform(auth(post("/api/v1/admin/delivery-persons"), admin).contentType(MediaType.APPLICATION_JSON).content(rider))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.mobile").exists());
        mvc.perform(auth(post("/api/v1/admin/delivery-persons"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"mobile\":\"12345\",\"active\":true}"))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(patch(base + "/delivery-person"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"deliveryPersonId\":\"dp-unknown\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(patch(base + "/delivery-person"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deliveryPersonId\":\"" + riderId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPersonId").value(riderId));
        mvc.perform(auth(delete("/api/v1/admin/delivery-persons/" + riderId), admin)).andExpect(status().isConflict());

        // Delivered: cash counts as collected; the order is then closed.
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OUT_FOR_DELIVERY\"}"))
                .andExpect(status().isOk());
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COD_COLLECTED"))
                .andExpect(jsonPath("$.history", hasSize(4)));
        // The customer is emailed that the order was delivered, with its summary.
        org.mockito.Mockito.verify(mailer, org.mockito.Mockito.timeout(5000)).send(
                org.mockito.ArgumentMatchers.eq("ops@example.com"),
                org.mockito.ArgumentMatchers.eq("Order " + number + " delivered – MomCravings"),
                org.mockito.ArgumentMatchers.contains("Paid ₹"),
                org.mockito.ArgumentMatchers.contains("Enjoy your meal"));
        mvc.perform(auth(patch(base + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isConflict());
        mvc.perform(auth(patch(base + "/payment"), admin).contentType(MediaType.APPLICATION_JSON).content("{\"paymentStatus\":\"COD_PENDING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COD_PENDING"));
        mvc.perform(auth(delete("/api/v1/admin/delivery-persons/" + riderId), admin)).andExpect(status().isNoContent());

        // Customers: totals, then block and unblock.
        mvc.perform(auth(get("/api/v1/admin/customers"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.user.email == 'admin@momcravings.in')]").doesNotExist())
                .andExpect(jsonPath("$[?(@.user.id == '" + userId + "')].orders").value(org.hamcrest.Matchers.contains(1)))
                .andExpect(jsonPath("$[?(@.user.id == '" + userId + "')].spent").value(org.hamcrest.Matchers.contains(placed.get("total").asInt())));
        String block = "{\"status\":\"BLOCKED\"}";
        mvc.perform(auth(patch("/api/v1/admin/customers/" + userId + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content(block))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"));
        mvc.perform(auth(get("/api/v1/orders/my"), token)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ops@example.com\",\"password\":\"Secret@123\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(auth(patch("/api/v1/admin/customers/" + userId + "/status"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        // Cancelled by the kitchen: the customer is emailed the reason and the order summary.
        JsonNode second = body(mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-dal-rice-box\",\"quantity\":3}]", "LUNCH-12:00", date,
                                "\"fulfilmentType\":\"DELIVERY\",\"addressId\":\"" + addressId + "\"", "COD", "")))
                .andExpect(status().isCreated()));
        mvc.perform(auth(patch("/api/v1/orders/" + second.get("id").asText() + "/status"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\",\"note\":\"Kitchen closed for a family emergency\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        org.mockito.Mockito.verify(mailer, org.mockito.Mockito.timeout(5000)).send(
                org.mockito.ArgumentMatchers.eq("ops@example.com"),
                org.mockito.ArgumentMatchers.eq("Order " + second.get("orderNumber").asText() + " cancelled – MomCravings"),
                org.mockito.ArgumentMatchers.contains("Reason: Kitchen closed for a family emergency"),
                org.mockito.ArgumentMatchers.contains("Nothing to pay"));

        // A collected pickup order gets no "delivered" email.
        JsonNode pickup = body(mvc.perform(auth(post("/api/v1/orders"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(order("[{\"foodId\":\"f-dal-rice-box\",\"quantity\":3}]", "LUNCH-12:00", date,
                                "\"fulfilmentType\":\"PICKUP\",\"pickupLocationId\":\"pl-sector-62\"", "COD", "")))
                .andExpect(status().isCreated()));
        mvc.perform(auth(patch("/api/v1/orders/" + pickup.get("id").asText() + "/status"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));
        org.mockito.Mockito.verify(mailer, org.mockito.Mockito.after(1500).never()).send(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.startsWith("Order " + pickup.get("orderNumber").asText() + " delivered"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
        mvc.perform(auth(get("/api/v1/orders/my"), token)).andExpect(status().isOk());
        String adminId = body(mvc.perform(auth(get("/api/v1/auth/me"), admin))).get("id").asText();
        mvc.perform(auth(patch("/api/v1/admin/customers/" + adminId + "/status"), admin).contentType(MediaType.APPLICATION_JSON).content(block))
                .andExpect(status().isNotFound());

        // Pickup points: a new one isn't offered until the settings list it.
        String point = "{\"name\":\"Sector 18 Market\",\"address\":\"Atta Market, Sector 18\",\"timings\":\"Lunch 12:30 – 14:00\"}";
        String pointId = body(mvc.perform(auth(post("/api/v1/admin/pickup-locations"), admin).contentType(MediaType.APPLICATION_JSON).content(point))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mapUrl").doesNotExist())).get("id").asText();
        mvc.perform(get("/api/v1/settings/pickup-locations")).andExpect(jsonPath("$[?(@.id == '" + pointId + "')]").doesNotExist());
        mvc.perform(auth(get("/api/v1/admin/pickup-locations"), admin)).andExpect(jsonPath("$[?(@.id == '" + pointId + "')]").exists());
        mvc.perform(auth(put("/api/v1/admin/pickup-locations/" + pointId), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(point.replace("}", ",\"mapUrl\":\"javascript:alert(1)\"}")))
                .andExpect(status().isBadRequest());

        JsonNode settings = body(mvc.perform(get("/api/v1/settings")));
        ((com.fasterxml.jackson.databind.node.ArrayNode) settings.get("pickupLocationIds")).add(pointId);
        mvc.perform(auth(put("/api/v1/settings"), admin).contentType(MediaType.APPLICATION_JSON).content(settings.toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/settings/pickup-locations")).andExpect(jsonPath("$[?(@.id == '" + pointId + "')]").exists());
        ((com.fasterxml.jackson.databind.node.ArrayNode) settings.get("pickupLocationIds")).add("pl-unknown");
        mvc.perform(auth(put("/api/v1/settings"), admin).contentType(MediaType.APPLICATION_JSON).content(settings.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pickupLocationIds").exists());

        // Deleting it also stops offering it.
        mvc.perform(auth(delete("/api/v1/admin/pickup-locations/" + pointId), admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/settings")).andExpect(jsonPath("$.pickupLocationIds", not(org.hamcrest.Matchers.hasItem(pointId))));
    }

    private static String subscribe(String planId, LocalDate start, String addressId, String payment) {
        return "{\"planId\":\"" + planId + "\",\"startDate\":\"" + start + "\",\"addressId\":\"" + addressId
                + "\",\"paymentMethod\":\"" + payment + "\"}";
    }

    private static String order(String items, String slotId, LocalDate date, String fulfilment, String payment, String extra) {
        return "{" + extra + "\"items\":" + items + ",\"slotId\":\"" + slotId + "\",\"scheduledDate\":\"" + date + "\","
                + fulfilment + ",\"paymentMethod\":\"" + payment + "\"}";
    }

    @Test
    void writesNeedAdmin() throws Exception {
        String category = "{\"name\":\"Breakfast\",\"description\":\"Morning\",\"imageUrl\":\"\",\"active\":true,\"sortOrder\":8}";
        mvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content(category))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(auth(post("/api/v1/categories"), login("rahul@example.com", "Customer@123"))
                        .contentType(MediaType.APPLICATION_JSON).content(category))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/coupons")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/foods").header("Authorization", "Bearer not-a-jwt")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminManagesCatalogue() throws Exception {
        String admin = login("admin@momcravings.in", "Admin@123");

        JsonNode cat = body(mvc.perform(auth(post("/api/v1/categories"), admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Combos & Meals\",\"description\":\"\",\"imageUrl\":\"\",\"active\":true,\"sortOrder\":9}"))
                .andExpect(status().isCreated()));
        String catId = cat.get("id").asText();
        org.assertj.core.api.Assertions.assertThat(cat.get("slug").asText()).isEqualTo("combos-meals");
        mvc.perform(auth(post("/api/v1/categories"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"combos & meals\",\"active\":true,\"sortOrder\":1}"))
                .andExpect(status().isConflict());

        String food = """
                {"name":"Paneer Thali","description":"Second paneer thali","categoryId":"%s","mealType":"LUNCH","dietType":"VEG",
                 "price":120,"imageUrl":"images/foods/paneer-thali.svg","gallery":[],"ingredients":["Paneer"],"dietaryInfo":[],
                 "spiceLevel":1,"available":true,"featured":false}""".formatted(catId);
        JsonNode created = body(mvc.perform(auth(post("/api/v1/foods"), admin).contentType(MediaType.APPLICATION_JSON).content(food))
                .andExpect(status().isCreated()));
        String foodId = created.get("id").asText();
        org.assertj.core.api.Assertions.assertThat(created.get("slug").asText()).isEqualTo("paneer-thali-2");
        org.assertj.core.api.Assertions.assertThat(created.get("popularity").asInt()).isEqualTo(50);

        mvc.perform(auth(patch("/api/v1/foods/" + foodId + "/availability"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":false}"))
                .andExpect(jsonPath("$.available").value(false));
        mvc.perform(auth(delete("/api/v1/categories/" + catId), admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Category in use"));
        mvc.perform(auth(delete("/api/v1/foods/" + foodId), admin)).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/api/v1/categories/" + catId), admin)).andExpect(status().isNoContent());

        mvc.perform(auth(post("/api/v1/coupons"), admin).contentType(MediaType.APPLICATION_JSON).content("""
                        {"code":"half","description":"Too much","discountType":"PERCENT","value":150,"minOrderValue":0,"expiryDate":"2030-01-01","active":true}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dailyMenuLifecycle() throws Exception {
        String admin = login("admin@momcravings.in", "Admin@123");
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(30);
        mvc.perform(get("/api/v1/menus/" + date)).andExpect(status().isNotFound());

        String slot = "{\"enabled\":true,\"foodIds\":[\"f-paneer-thali\",\"f-dal-rice-box\"],\"specialFoodIds\":[\"f-paneer-thali\"],"
                + "\"cutoffTime\":\"10:30\",\"serveFrom\":\"12:00\",\"serveTo\":\"14:30\"}";
        String menu = "{\"id\":\"\",\"date\":\"" + date + "\",\"lunch\":" + slot + ",\"dinner\":" + slot + "}";
        JsonNode saved = body(mvc.perform(auth(post("/api/v1/menus"), admin).contentType(MediaType.APPLICATION_JSON).content(menu))
                .andExpect(status().isCreated()));
        String id = saved.get("id").asText();
        mvc.perform(auth(post("/api/v1/menus"), admin).contentType(MediaType.APPLICATION_JSON).content(menu))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/menus/" + date))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lunch.specialFoodIds[0]").value("f-paneer-thali"))
                .andExpect(jsonPath("$.note").doesNotExist());

        String updated = "{\"id\":\"" + id + "\",\"date\":\"" + date + "\",\"lunch\":" + slot + ",\"dinner\":" + slot + ",\"note\":\"Diwali!\"}";
        mvc.perform(auth(put("/api/v1/menus/" + date), admin).contentType(MediaType.APPLICATION_JSON).content(updated))
                .andExpect(jsonPath("$.note").value("Diwali!"));
        mvc.perform(get("/api/v1/menus").param("from", date.toString()).param("to", date.plusDays(1).toString()))
                .andExpect(jsonPath("$", hasSize(1)));

        String badSlot = slot.replace("f-dal-rice-box", "f-unknown");
        mvc.perform(auth(post("/api/v1/menus"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + date.plusDays(1) + "\",\"lunch\":" + badSlot + ",\"dinner\":" + slot + "}"))
                .andExpect(status().isBadRequest());

        mvc.perform(auth(delete("/api/v1/menus/id/" + id), admin)).andExpect(status().isNoContent());

        // Clearing past menus: only days before the chosen date (today at the latest) are removed.
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        for (LocalDate d : List.of(today.minusDays(40), today.minusDays(10), today, today.plusDays(5))) {
            mvc.perform(auth(post("/api/v1/menus"), admin).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"" + d + "\",\"lunch\":" + slot + ",\"dinner\":" + slot + "}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(get("/api/v1/admin/menus/past")).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/v1/admin/menus/past"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.oldest").value(today.minusDays(40).toString()));
        mvc.perform(auth(delete("/api/v1/admin/menus/past").param("before", today.plusDays(1).toString()), admin))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(delete("/api/v1/admin/menus/past").param("before", today.minusDays(20).toString()), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/v1/menus/" + today.minusDays(40))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/menus/" + today.minusDays(10))).andExpect(status().isOk());
        mvc.perform(auth(delete("/api/v1/admin/menus/past"), admin)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/menus/" + today.minusDays(10))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/menus/" + today)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/menus/" + today.plusDays(5))).andExpect(status().isOk());
        mvc.perform(auth(get("/api/v1/admin/menus/past"), admin))
                .andExpect(jsonPath("$.count").value(0))
                .andExpect(jsonPath("$.oldest").doesNotExist());
    }

    @Test
    void corsAllowsTheFrontendOrigin() throws Exception {
        mvc.perform(options("/api/v1/foods")
                        .header("Origin", "https://mom-cravings-project.vercel.app")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://mom-cravings-project.vercel.app"));
        mvc.perform(options("/api/v1/foods")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
    }

    // ---- helpers ----------------------------------------------------------------------------

    private String login(String email, String password) throws Exception {
        return body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andExpect(status().isOk()))
                .get("accessToken").asText();
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
