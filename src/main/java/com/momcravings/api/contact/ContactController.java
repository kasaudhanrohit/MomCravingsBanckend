package com.momcravings.api.contact;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.momcravings.api.common.Ids;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/contact-messages")
public class ContactController {

    private final ContactRepository messages;
    private final Clock clock;

    public ContactController(ContactRepository messages, Clock clock) {
        this.messages = messages;
        this.clock = clock;
    }

    /** Public: the contact form. Returns a reference such as ENQ-20261207-4821. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> send(@Valid @RequestBody ContactMessage.Request request) {
        String reference;
        do {
            reference = Ids.referenceNumber("ENQ", LocalDate.now(clock));
        } while (messages.existsByReference(reference));
        ContactMessage saved = messages.save(new ContactMessage(Ids.newId("msg-"), reference, request, clock.instant()));
        return Map.of("reference", saved.getReference());
    }

    /** Admin: the latest 200 messages. */
    @GetMapping
    @Transactional(readOnly = true)
    public List<ContactMessage.Dto> list() {
        return messages.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 200)).map(ContactMessage::toDto).getContent();
    }
}
