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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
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

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"New Person","email":"rahul@example.com","mobile":"9000000001","password":"Secret@123"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").value("Already registered"));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"New Person","email":"new@example.com","mobile":"9000000001","password":"Secret@123"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));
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
