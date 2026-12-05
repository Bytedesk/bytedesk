package com.bytedesk.core.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.aop.framework.ProxyFactory;

import jakarta.persistence.EntityManager;

class PushRepositoryTest {

    private LocalContainerEntityManagerFactoryBean factory;
    private EntityManager entityManager;
    private PushRepository repository;
    private TransactionTemplate transactions;

    @BeforeEach
    void setUp() {
        factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", ""));
        factory.setPackagesToScan("com.bytedesk.core.push");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop",
                "jakarta.persistence.validation.mode", "none"));
        factory.afterPropertiesSet();
        entityManager = SharedEntityManagerCreator.createSharedEntityManager(factory.getObject());
        repository = new JpaRepositoryFactory(entityManager).getRepository(PushRepository.class);
        var manager = new JpaTransactionManager(factory.getObject());
        transactions = new TransactionTemplate(manager);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(manager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var proxy = new ProxyFactory(repository);
        proxy.addAdvice(interceptor);
        repository = (PushRepository) proxy.getProxy();
    }

    @AfterEach
    void tearDown() {
        factory.destroy();
    }

    @Test
    void concurrentCorrectSubmissionsConsumeCodeExactlyOnce() throws Exception {
        PushEntity code = insert("user@example.test", null, ZonedDateTime.now().minusMinutes(1));
        try (var executor = Executors.newFixedThreadPool(8)) {
            List<Callable<Integer>> work = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                work.add(() -> transactions.execute(status -> repository.consumeCode(
                        code.getId(), 0, ZonedDateTime.now(), ZonedDateTime.now().minusMinutes(15))));
            }
            int consumed = 0;
            for (var result : executor.invokeAll(work)) {
                consumed += result.get();
            }
            assertThat(consumed).isEqualTo(1);
        }
    }

    @Test
    void conditionalConsumeRejectsExpiredAndFailedDeliveryRecords() {
        PushEntity expired = insert("old@example.test", null, ZonedDateTime.now().minusMinutes(16));
        assertThat(consume(expired)).isZero();
        PushEntity failed = insert("failed@example.test", null, ZonedDateTime.now());
        transactions.executeWithoutResult(status ->
                entityManager.find(PushEntity.class, failed.getId()).setSendSuccess(false));
        assertThat(consume(failed)).isZero();
    }

    @Test
    void lockRevokesOnlyEarlierCodesOfTheSameCountryIncludingLegacyDefault() {
        ZonedDateTime cutoff = ZonedDateTime.now().minusSeconds(10);
        PushEntity old = insert("18888888000", "86", cutoff.minusMinutes(1));
        PushEntity legacy = insert("18888888000", null, cutoff.minusMinutes(1));
        PushEntity otherCountry = insert("18888888000", "1", cutoff.minusMinutes(1));
        PushEntity newer = insert("18888888000", "86", cutoff.plusSeconds(1));

        int revoked = transactions.execute(status -> repository.revokeMobileCodes("18888888000", "86", cutoff));
        assertThat(revoked).isEqualTo(2);
        assertThat(consume(old)).isZero();
        assertThat(consume(legacy)).isZero();
        assertThat(consume(otherCountry)).isEqualTo(1);
        assertThat(consume(newer)).isEqualTo(1);
    }

    @Test
    void outerRollbackCannotRestoreRevokedCodes() {
        PushEntity code = insert("user@example.test", null, ZonedDateTime.now().minusMinutes(1));
        transactions.executeWithoutResult(status -> {
            repository.revokeEmailCodes("user@example.test", ZonedDateTime.now());
            status.setRollbackOnly();
        });
        assertThat(consume(code)).isZero();
    }

    @Test
    void emailRevocationIsCaseInsensitiveAndDoesNotAffectOtherReceivers() {
        PushEntity code = insert("User@Example.test", null, ZonedDateTime.now().minusMinutes(1));
        PushEntity other = insert("other@example.test", null, ZonedDateTime.now().minusMinutes(1));
        int revoked = transactions.execute(status ->
                repository.revokeEmailCodes("user@example.test", ZonedDateTime.now()));
        assertThat(revoked).isEqualTo(1);
        assertThat(consume(code)).isZero();
        assertThat(consume(other)).isEqualTo(1);
    }

    private int consume(PushEntity code) {
        return transactions.execute(status -> repository.consumeCode(code.getId(), 0,
                ZonedDateTime.now(), ZonedDateTime.now().minusMinutes(15)));
    }

    private PushEntity insert(String receiver, String country, ZonedDateTime issuedAt) {
        PushEntity code = PushEntity.builder().uid(UUID.randomUUID().toString()).receiver(receiver)
                .country(country).content("234567").sendSuccess(true)
                .createdAt(issuedAt).updatedAt(issuedAt).build();
        transactions.executeWithoutResult(status -> entityManager.persist(code));
        return code;
    }
}
