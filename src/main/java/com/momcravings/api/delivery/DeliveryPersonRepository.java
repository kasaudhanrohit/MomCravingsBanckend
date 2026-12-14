package com.momcravings.api.delivery;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryPersonRepository extends JpaRepository<DeliveryPerson, String> {

    List<DeliveryPerson> findAllByOrderByNameAsc();

    boolean existsByMobile(String mobile);

    boolean existsByMobileAndIdNot(String mobile, String id);
}
