package com.momcravings.api.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByMobile(String mobile);

    boolean existsByMobileAndIdNot(String mobile, String id);

    List<User> findByRoleOrderByCreatedAtDesc(User.Role role);

    Optional<User> findByIdAndRole(String id, User.Role role);
}
