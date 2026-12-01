package com.finsight.config;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the Neon connection warm while the backend is running, so the first
 * page load after a few idle minutes doesn't wait for the database to wake up.
 */
@Component
public class DatabaseKeepAlive {

    @PersistenceContext
    private EntityManager entityManager;

    @Scheduled(fixedRate = 240000) // every 4 minutes
    @Transactional(readOnly = true)
    public void ping() {
        entityManager.createNativeQuery("SELECT 1").getSingleResult();
    }
}