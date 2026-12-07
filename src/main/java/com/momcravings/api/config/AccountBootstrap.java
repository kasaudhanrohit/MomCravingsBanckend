package com.momcravings.api.config;

import java.time.Clock;
import java.util.List;

import com.momcravings.api.auth.AccountService;
import com.momcravings.api.user.Address;
import com.momcravings.api.user.User;
import com.momcravings.api.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first admin account from ADMIN_EMAIL / ADMIN_PASSWORD, so no password is ever stored
 * in a migration. Existing accounts are left alone, so changing ADMIN_PASSWORD later has no effect.
 */
@Component
public class AccountBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountBootstrap.class);
    private static final String DEMO_PASSWORD = "Customer@123";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;
    private final Clock clock;

    public AccountBootstrap(UserRepository users, PasswordEncoder encoder, AppProperties props, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.Bootstrap b = props.bootstrap();
        if (b.adminEmail() == null || b.adminEmail().isBlank()) {
            log.info("ADMIN_EMAIL not set: no admin account is created.");
        } else if (b.adminPassword() == null || b.adminPassword().length() < 8) {
            log.warn("ADMIN_PASSWORD missing or shorter than 8 characters: admin account {} not created.", b.adminEmail());
        } else {
            create("u-admin", b.adminName(), b.adminEmail(), b.adminMobile(), b.adminPassword(), User.Role.ADMIN, List.of());
        }

        if (b.demoCustomers()) {
            create("u-priya", "Priya Mehta", "priya@example.com", "9876543210", DEMO_PASSWORD, User.Role.CUSTOMER, List.of(
                    new Address("a-priya-home", "Home", "Flat 302, Shanti Apartments", "Sector 50", "Noida", "Uttar Pradesh",
                            "201301", "Near Sector 50 Metro Station", true),
                    new Address("a-priya-office", "Office", "5th Floor, Tech Park Tower B", "Sector 62", "Noida", "Uttar Pradesh",
                            "201309", null, false)));
            create("u-rahul", "Rahul Verma", "rahul@example.com", "9822012345", DEMO_PASSWORD, User.Role.CUSTOMER, List.of(
                    new Address("a-rahul-home", "PG", "Room 12, Sai Krupa PG", "Sector 15", "Noida", "Uttar Pradesh",
                            "201301", null, true)));
        }
    }

    private void create(String id, String name, String rawEmail, String mobile, String password, User.Role role, List<Address> addresses) {
        String email = AccountService.normaliseEmail(rawEmail);
        if (users.existsByEmail(email) || users.existsById(id)) {
            return;
        }
        if (users.existsByMobile(mobile)) {
            log.warn("Mobile {} is already used; account {} not created.", mobile, email);
            return;
        }
        User user = new User(id, name, email, mobile, encoder.encode(password), role, clock.instant());
        user.setAddresses(addresses);
        users.save(user);
        log.info("Created {} account {}", role, email);
    }
}
