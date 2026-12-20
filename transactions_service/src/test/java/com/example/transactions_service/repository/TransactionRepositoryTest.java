package com.example.transactions_service.repository;


import com.example.transactions_service.entities.Transaction;
import com.example.transactions_service.entities.Wallet;
import com.example.transactions_service.enums.TransactionType;
import com.example.transactions_service.enums.WalletType;
import com.example.transactions_service.repositories.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public class TransactionRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private TestEntityManager entityManager;

    private Wallet walletA;
    private Wallet walletB;
    private Wallet walletC;

    @BeforeEach
    void setUp() {
        walletA = entityManager.persistFlushFind(Wallet.builder()
                .ownerUserId(1L).walletType(WalletType.PERSONAL).balance(0L).build());
        walletB = entityManager.persistFlushFind(Wallet.builder()
                .ownerUserId(2L).walletType(WalletType.PERSONAL).balance(0L).build());
        walletC = entityManager.persistFlushFind(Wallet.builder()
                .ownerUserId(3L).walletType(WalletType.PERSONAL).balance(0L).build());
    }

    private Transaction transaction(Wallet sender, Wallet receiver, long amount) {
        return Transaction.builder()
                .senderWallet(sender)
                .receiverWallet(receiver)
                .type(TransactionType.TRANSFER)
                .amount(amount)
                .build();
    }

    private void persistFlush(Transaction tx) {
        entityManager.persist(tx);
        entityManager.flush();
    }

    @Test
    void findByWalletId_returnsEmptyWhenNoTransactions() {
        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result).isEmpty();
    }

    @Test
    void findByWalletId_returnsTransactionWhereWalletIsSender() {
        Transaction outgoing = transaction(walletA, walletB, 10L);
        persistFlush(outgoing);

        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTransactionId()).isEqualTo(outgoing.getTransactionId());
    }

    @Test
    void findByWalletId_returnsTransactionWhereWalletIsReceiver() {
        Transaction incoming = transaction(walletB, walletA, 20L);
        persistFlush(incoming);

        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTransactionId()).isEqualTo(incoming.getTransactionId());
    }

    @Test
    void findByWalletId_returnsUnionAndExcludesUnrelated() {
        Transaction outgoing = transaction(walletA, walletB, 10L);
        Transaction incoming = transaction(walletB, walletA, 20L);
        Transaction unrelated = transaction(walletB, walletC, 30L);
        persistFlush(outgoing);
        persistFlush(incoming);
        persistFlush(unrelated);

        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result)
                .extracting(Transaction::getTransactionId)
                .containsExactlyInAnyOrder(outgoing.getTransactionId(), incoming.getTransactionId());
    }

    @Test
    void findByWalletId_sortsByCreatedAtDesc() {
        Transaction oldest = transaction(walletA, walletB, 1L);
        Transaction middle = transaction(walletB, walletA, 2L);
        Transaction newest = transaction(walletA, walletC, 3L);

        persistFlush(oldest);
        // гарантируем разный createdAt, чтобы сортировка была детерминированной
        entityManager.getEntityManager()
                .createQuery("UPDATE Transaction t SET t.createdAt = :ts WHERE t.transactionId = :id")
                .setParameter("ts", java.time.LocalDateTime.of(2024, 1, 1, 10, 0))
                .setParameter("id", oldest.getTransactionId())
                .executeUpdate();
        entityManager.flush();

        persistFlush(middle);
        entityManager.getEntityManager()
                .createQuery("UPDATE Transaction t SET t.createdAt = :ts WHERE t.transactionId = :id")
                .setParameter("ts", java.time.LocalDateTime.of(2024, 2, 1, 10, 0))
                .setParameter("id", middle.getTransactionId())
                .executeUpdate();
        entityManager.flush();

        persistFlush(newest);
        entityManager.getEntityManager()
                .createQuery("UPDATE Transaction t SET t.createdAt = :ts WHERE t.transactionId = :id")
                .setParameter("ts", java.time.LocalDateTime.of(2024, 3, 1, 10, 0))
                .setParameter("id", newest.getTransactionId())
                .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result)
                .extracting(Transaction::getTransactionId)
                .containsExactly(
                        newest.getTransactionId(),
                        middle.getTransactionId(),
                        oldest.getTransactionId());
    }

    @Test
    void findByWalletId_selfTransferReturnedOnce() {
        Transaction self = transaction(walletA, walletA, 5L);
        persistFlush(self);

        List<Transaction> result = transactionRepository
                .findBySenderWallet_WalletIdOrReceiverWallet_WalletIdOrderByCreatedAtDesc(
                        walletA.getWalletId(), walletA.getWalletId());

        assertThat(result)
                .extracting(Transaction::getTransactionId)
                .containsExactly(self.getTransactionId());
    }

    @Test
    void saveAndFlush_persistsTransactionWithNullReceiver() {
        // сценарий PURCHASE: получателя нет
        Transaction purchase = Transaction.builder()
                .senderWallet(walletA)
                .receiverWallet(null)
                .type(TransactionType.PURCHASE)
                .amount(50L)
                .description("buy")
                .build();

        Transaction saved = transactionRepository.saveAndFlush(purchase);

        assertThat(saved.getTransactionId()).isNotNull();
        assertThat(saved.getSenderWallet().getWalletId()).isEqualTo(walletA.getWalletId());
        assertThat(saved.getReceiverWallet()).isNull();
    }

    @Test
    void saveAndFlush_persistsTransactionWithNullSender() {
        // сценарий REFUND: отправителя нет
        Transaction refund = Transaction.builder()
                .senderWallet(null)
                .receiverWallet(walletA)
                .type(TransactionType.REFUND)
                .amount(50L)
                .description("refund")
                .build();

        Transaction saved = transactionRepository.saveAndFlush(refund);

        assertThat(saved.getTransactionId()).isNotNull();
        assertThat(saved.getSenderWallet()).isNull();
        assertThat(saved.getReceiverWallet().getWalletId()).isEqualTo(walletA.getWalletId());
    }
}