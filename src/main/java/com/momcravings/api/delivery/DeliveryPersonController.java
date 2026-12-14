package com.momcravings.api.delivery;

import java.util.List;

import com.momcravings.api.common.ApiException;
import com.momcravings.api.common.Ids;
import com.momcravings.api.order.OrderRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin: the kitchen's riders. */
@RestController
@RequestMapping("/api/v1/admin/delivery-persons")
@Transactional
public class DeliveryPersonController {

    private final DeliveryPersonRepository persons;
    private final OrderRepository orders;

    public DeliveryPersonController(DeliveryPersonRepository persons, OrderRepository orders) {
        this.persons = persons;
        this.orders = orders;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<DeliveryPerson.Dto> list() {
        return persons.findAllByOrderByNameAsc().stream().map(DeliveryPerson::toDto).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryPerson.Dto create(@Valid @RequestBody DeliveryPerson.Request request) {
        if (persons.existsByMobile(request.mobile())) {
            throw duplicateMobile();
        }
        DeliveryPerson person = new DeliveryPerson(Ids.newId("dp-"));
        person.apply(request);
        return persons.save(person).toDto();
    }

    @PutMapping("/{id}")
    public DeliveryPerson.Dto update(@PathVariable String id, @Valid @RequestBody DeliveryPerson.Request request) {
        DeliveryPerson person = persons.findById(id).orElseThrow(() -> ApiException.notFound("Delivery person"));
        if (persons.existsByMobileAndIdNot(request.mobile(), id)) {
            throw duplicateMobile();
        }
        person.apply(request);
        return person.toDto();
    }

    /** Refused while the rider still has orders that aren't delivered or cancelled. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        DeliveryPerson person = persons.findById(id).orElseThrow(() -> ApiException.notFound("Delivery person"));
        long open = orders.countOpenForDeliveryPerson(id);
        if (open > 0) {
            throw ApiException.conflict("Delivery person busy",
                    "This rider has " + open + " open order(s). Assign them to someone else first, or mark the rider inactive.", null, null);
        }
        persons.delete(person);
    }

    private static ApiException duplicateMobile() {
        return ApiException.conflict("Duplicate rider", "A rider with this mobile number already exists.", "mobile", "Already exists");
    }
}
