package com.finsight.repository;

import com.finsight.model.Payment;
import com.finsight.model.User;
import com.finsight.model.enums.PaymentStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private User user;

    @BeforeEach
    void setUp() {
        User u = new User();
        u.setFullName("Test Owner");
        u.setEmail("owner@example.com");
        u.setPasswordHash("hashed-password");
        user = userRepository.save(u);
    }

    private Payment payment(String reference) {
        Payment p = new Payment();
        p.setUser(user);
        p.setReference(reference);
        p.setMonths(12);
        p.setAmountCents(119900L);
        return p;
    }

    @Test
    void savesAmountCentsAndMonthsCorrectly() {
        Payment saved = paymentRepository.saveAndFlush(payment("REF-001"));
        entityManager.clear();

        Payment loaded = paymentRepository.findById(saved.getId()).orElseThrow();

        assertEquals(119900L, loaded.getAmountCents());
        assertEquals(12, loaded.getMonths());
        assertEquals("ZAR", loaded.getCurrency());
    }

    @Test
    void findByReferenceReturnsPaymentWhenItExists() {
        paymentRepository.saveAndFlush(payment("REF-002"));

        Optional<Payment> found = paymentRepository.findByReference("REF-002");

        assertTrue(found.isPresent());
        assertEquals("REF-002", found.get().getReference());
    }

    @Test
    void findByReferenceReturnsEmptyWhenMissing() {
        assertTrue(paymentRepository.findByReference("DOES-NOT-EXIST").isEmpty());
    }

    @Test
    void referenceMustBeUnique() {
        paymentRepository.saveAndFlush(payment("REF-003"));

        assertThrows(DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(payment("REF-003")));
    }

    @Test
    void statusIsStoredAsText() {
        Payment saved = paymentRepository.saveAndFlush(payment("REF-004"));
        entityManager.clear();

        Object raw = entityManager
                .createNativeQuery("SELECT status FROM payments WHERE id = :id")
                .setParameter("id", saved.getId())
                .getSingleResult();

        assertEquals(PaymentStatus.PENDING.name(), raw.toString());
    }
}
