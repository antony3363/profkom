package com.example.transactions_service.repository;

import com.example.transactions_service.entities.Wallet;
import com.example.transactions_service.enums.WalletType;
import com.example.transactions_service.repositories.WalletRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public class WalletRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private WalletRepository walletRepository;
    @Autowired
    private TestEntityManager entityManager;

    // ---------- findByOwnerUserIdAndWalletType ----------

    @Test
    void findByOwnerUserId_returnsWallet() {
        entityManager.persist(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.PERSONAL).balance(100L).build());
        entityManager.flush();

        Optional<Wallet> found = walletRepository.findByOwnerUserIdAndWalletType(1L, WalletType.PERSONAL);
        assertThat(found).isPresent();
        assertThat(found.get().getBalance()).isEqualTo(100L);
    }

    @Test
    void findByOwnerUserId_returnsEmptyWhenNotFound() {
        Optional<Wallet> found = walletRepository.findByOwnerUserIdAndWalletType(999L, WalletType.PERSONAL);
        assertThat(found).isEmpty();
    }

    @Test
    void findByOwnerUserId_filtersByWalletType() {
        entityManager.persist(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.PERSONAL).balance(10L).build());
        entityManager.persist(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.SCHOOL).balance(20L).build());
        entityManager.flush();

        Optional<Wallet> personal = walletRepository.findByOwnerUserIdAndWalletType(1L, WalletType.PERSONAL);
        Optional<Wallet> school = walletRepository.findByOwnerUserIdAndWalletType(1L, WalletType.SCHOOL);

        assertThat(personal).isPresent();
        assertThat(personal.get().getBalance()).isEqualTo(10L);
        assertThat(school).isPresent();
        assertThat(school.get().getBalance()).isEqualTo(20L);
    }

    // ---------- findBySchoolIdAndWalletType ----------

    @Test
    void findBySchoolId_returnsWallet() {
        entityManager.persist(Wallet.builder()
                .schoolId(7L).walletType(WalletType.SCHOOL).balance(500L).build());
        entityManager.flush();

        Optional<Wallet> found = walletRepository.findBySchoolIdAndWalletType(7L, WalletType.SCHOOL);
        assertThat(found).isPresent();
        assertThat(found.get().getBalance()).isEqualTo(500L);
    }

    @Test
    void findBySchoolId_returnsEmptyWhenNotFound() {
        Optional<Wallet> found = walletRepository.findBySchoolIdAndWalletType(999L, WalletType.SCHOOL);
        assertThat(found).isEmpty();
    }

    // ---------- уникальность ----------

    @Test
    void duplicatePersonalWallet_throwsConstraintViolation() {
        entityManager.persist(Wallet.builder().ownerUserId(1L).walletType(WalletType.PERSONAL).build());
        entityManager.flush();

        Wallet duplicate = Wallet.builder().ownerUserId(1L).walletType(WalletType.PERSONAL).build();

        assertThatThrownBy(() -> walletRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateSchoolWallet_throwsConstraintViolation() {
        entityManager.persist(Wallet.builder().schoolId(7L).walletType(WalletType.SCHOOL).build());
        entityManager.flush();

        Wallet duplicate = Wallet.builder().schoolId(7L).walletType(WalletType.SCHOOL).build();

        assertThatThrownBy(() -> walletRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void differentOwnersWithSameType_doesNotConflict() {
        entityManager.persist(Wallet.builder().ownerUserId(1L).walletType(WalletType.PERSONAL).build());
        entityManager.persist(Wallet.builder().ownerUserId(2L).walletType(WalletType.PERSONAL).build());
        // не должно бросить
        entityManager.flush();

        assertThat(walletRepository.findByOwnerUserIdAndWalletType(1L, WalletType.PERSONAL)).isPresent();
        assertThat(walletRepository.findByOwnerUserIdAndWalletType(2L, WalletType.PERSONAL)).isPresent();
    }

    // ---------- findWithLockByWalletId ----------

    @Test
    void findWithLock_returnsWallet() {
        Wallet saved = entityManager.persistFlushFind(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.PERSONAL).balance(42L).build());

        Optional<Wallet> found = walletRepository.findWithLockByWalletId(saved.getWalletId());
        assertThat(found).isPresent();
        assertThat(found.get().getWalletId()).isEqualTo(saved.getWalletId());
    }

    @Test
    void findWithLock_returnsEmptyWhenNotFound() {
        Optional<Wallet> found = walletRepository.findWithLockByWalletId(UUID.randomUUID());
        assertThat(found).isEmpty();
    }

    @Test
    void unlimitedFlag_isPersisted() {
        entityManager.persist(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.PERSONAL).balance(0L).unlimited(true).build());
        entityManager.persist(Wallet.builder()
                .ownerUserId(2L).walletType(WalletType.PERSONAL).balance(0L).unlimited(false).build());
        entityManager.flush();

        assertThat(walletRepository.findByOwnerUserIdAndWalletType(1L, WalletType.PERSONAL)
                .orElseThrow().isUnlimited()).isTrue();
        assertThat(walletRepository.findByOwnerUserIdAndWalletType(2L, WalletType.PERSONAL)
                .orElseThrow().isUnlimited()).isFalse();
    }
}