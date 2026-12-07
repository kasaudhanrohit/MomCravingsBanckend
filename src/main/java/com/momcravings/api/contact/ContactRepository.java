package com.momcravings.api.contact;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactRepository extends JpaRepository<ContactMessage, String> {

    boolean existsByReference(String reference);

    Page<ContactMessage> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
