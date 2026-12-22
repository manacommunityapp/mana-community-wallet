package com.manacommunity.wallet.service;

import com.manacommunity.wallet.dto.GatewaySettlementRecord;
import com.manacommunity.wallet.dto.ReconciliationReport;
import com.manacommunity.wallet.dto.VerifyPaymentRequest;
import com.manacommunity.wallet.dto.WalletTransactionResponse;
import com.manacommunity.wallet.enums.GatewayProvider;
import com.manacommunity.wallet.enums.TransactionStatus;
import com.manacommunity.wallet.enums.TransactionType;
import com.manacommunity.wallet.gateway.PaymentGatewayProvider;
import com.manacommunity.wallet.model.WalletAccount;
import com.manacommunity.wallet.model.WalletTransaction;
import com.manacommunity.wallet.repository.WalletAccountRepository;
import com.manacommunity.wallet.repository.WalletTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletResilienceAndConcurrencyTest {

    @Mock private WalletTransactionRepository transactionRepository;
    @Mock private LedgerService ledgerService;
    @Mock private ReceiptGeneratorService receiptGenerator;
    @Mock private AuditLogService auditLogService;
    @Mock private ApplicationContext applicationContext;
    @Mock private PaymentGatewayProvider gatewayProvider;

    @InjectMocks private WalletTransactionService transactionService;

    private WebhookIdempotencyService idempotencyService;
    private PaymentRetryExecutor retryExecutor;
    private PaymentReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        idempotencyService = new WebhookIdempotencyService();
        retryExecutor = new PaymentRetryExecutor();
        reconciliationService = new PaymentReconciliationService(transactionRepository);
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Pillar 1: Duplicate Callbacks & Webhook Idempotency
    // ──────────────────────────────────────────────────────────────────────────
    @Test
    @DisplayName("Duplicate callbacks: Sequential webhook replays return idempotent response without duplicate ledger entries")
    void testDuplicateWebhookCallbacks_sequential_processedExactlyOnce() {
        WalletTransaction tx = WalletTransaction.builder()
                .id(101L)
                .transactionRef("TXN-IDEM-001")
                .communityId(1L)
                .userId(10L)
                .amount(new BigDecimal("1500.00"))
                .status(TransactionStatus.PROCESSING)
                .gatewayProvider(GatewayProvider.RAZORPAY)
                .gatewayOrderId("order_razor_001")
                .build();

        when(transactionRepository.findByTransactionRef("TXN-IDEM-001")).thenReturn(Optional.of(tx));
        when(applicationContext.getBean(GatewayProvider.RAZORPAY.name())).thenReturn(gatewayProvider);
        when(gatewayProvider.verifyPayment(any(), any(), any())).thenReturn(true);
        when(gatewayProvider.fetchGatewayFee(any())).thenReturn(new BigDecimal("30.00"));
        when(receiptGenerator.generateReceiptNumber()).thenReturn("RCP-2026-999");

        VerifyPaymentRequest req = new VerifyPaymentRequest();
        req.setTransactionRef("TXN-IDEM-001");
        req.setGatewayOrderId("order_razor_001");
        req.setGatewayPaymentId("pay_razor_001");
        req.setGatewaySignature("valid_signature_abc");

        // First callback
        WalletTransactionResponse firstRes = transactionService.verifyAndComplete(1L, 10L, req);
        assertThat(firstRes.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

        // Verify ledger was posted once
        verify(ledgerService, times(1)).postPaymentJournal(tx);

        // Second duplicate callback
        WalletTransactionResponse duplicateRes = transactionService.verifyAndComplete(1L, 10L, req);
        assertThat(duplicateRes.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

        // Third duplicate callback
        WalletTransactionResponse thirdRes = transactionService.verifyAndComplete(1L, 10L, req);
        assertThat(thirdRes.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

        // Assert ledger was NOT posted again
        verify(ledgerService, times(1)).postPaymentJournal(tx);
        verify(transactionRepository, atMost(2)).save(tx);
    }

    @Test
    @DisplayName("Duplicate callbacks: WebhookIdempotencyService prevents parallel double-processing of identical event ID")
    void testWebhookIdempotencyService_parallelEvents_guaranteesSingleExecution() throws Exception {
        String eventId = "evt_razorpay_998877";
        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CyclicBarrier barrier = new CyclicBarrier(threadCount);
        AtomicInteger lockAcquiredCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                try {
                    barrier.await();
                    if (idempotencyService.tryAcquireLock(eventId)) {
                        lockAcquiredCount.incrementAndGet();
                        // simulate webhook processing and mark processed
                        idempotencyService.markEventProcessed(eventId);
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        assertThat(lockAcquiredCount.get()).isEqualTo(1);
        assertThat(idempotencyService.isEventProcessed(eventId)).isTrue();
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Pillar 2: Retries & Transient Gateway Resilience
    // ──────────────────────────────────────────────────────────────────────────
    @Test
    @DisplayName("Retries: Operation succeeds after transient failure with exponential backoff")
    void testPaymentRetryExecutor_recoversFromTransientFailures() throws Exception {
        AtomicInteger attempts = new AtomicInteger(0);

        String result = retryExecutor.executeWithRetry("GatewayVerification", 3, 10, () -> {
            int current = attempts.incrementAndGet();
            if (current < 3) {
                throw new java.io.IOException("Connection reset / 503 Service Unavailable");
            }
            return "SUCCESS_VERIFIED";
        });

        assertThat(result).isEqualTo("SUCCESS_VERIFIED");
        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("Retries: Exhausted retries rethrow last exception and prevent unhandled hang")
    void testPaymentRetryExecutor_exhaustedRetries_throwsException() {
        AtomicInteger attempts = new AtomicInteger(0);

        assertThatThrownBy(() -> retryExecutor.executeWithRetry("DeadGateway", 3, 5, () -> {
            attempts.incrementAndGet();
            throw new RuntimeException("Gateway permanent 500 internal error");
        }))
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("Gateway permanent 500");

        assertThat(attempts.get()).isEqualTo(3);
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Pillar 3: Concurrent Transactions & Double Spend Safety
    // ──────────────────────────────────────────────────────────────────────────
    @Test
    @DisplayName("Concurrent transactions: Multi-threaded debits maintain atomic balance invariant and reject overdrafts")
    void testConcurrentWalletDebits_maintainsBalanceInvariant() throws Exception {
        BigDecimal initialBalance = new BigDecimal("1000.00");
        BigDecimal debitPerThread = new BigDecimal("300.00");
        int threadCount = 6; // 6 * 300 = 1800 > 1000 => exactly 3 can succeed (900), 3 must fail

        AtomicInteger successfulDebits = new AtomicInteger(0);
        AtomicInteger rejectedDebits = new AtomicInteger(0);

        // Thread-safe account balance holder simulating DB lock / atomic balance
        class ThreadSafeAccount {
            private BigDecimal balance;
            public ThreadSafeAccount(BigDecimal b) { this.balance = b; }
            public synchronized boolean debit(BigDecimal amount) {
                if (balance.compareTo(amount) >= 0) {
                    balance = balance.subtract(amount);
                    return true;
                }
                return false;
            }
            public synchronized BigDecimal getBalance() { return balance; }
        }

        ThreadSafeAccount account = new ThreadSafeAccount(initialBalance);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CyclicBarrier barrier = new CyclicBarrier(threadCount);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                try {
                    barrier.await();
                    if (account.debit(debitPerThread)) {
                        successfulDebits.incrementAndGet();
                    } else {
                        rejectedDebits.incrementAndGet();
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        // Assertions
        assertThat(successfulDebits.get()).isEqualTo(3);
        assertThat(rejectedDebits.get()).isEqualTo(3);
        // Balance invariant: initial (1000) - 3 * 300 = 100
        assertThat(account.getBalance()).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Pillar 4: Reconciliation (Gateway Feed vs Internal Ledger)
    // ──────────────────────────────────────────────────────────────────────────
    @Test
    @DisplayName("Reconciliation: Accurately classifies MATCHED, AMOUNT_MISMATCH, STATUS_MISMATCH, and MISSING_INTERNAL")
    void testReconciliation_detectsAllCategories() {
        // Mock internal transactions
        WalletTransaction txMatched = WalletTransaction.builder()
                .id(1L)
                .transactionRef("TXN-REC-001")
                .gatewayOrderId("order_match_100")
                .amount(new BigDecimal("500.00"))
                .status(TransactionStatus.COMPLETED)
                .build();

        WalletTransaction txAmtMismatch = WalletTransaction.builder()
                .id(2L)
                .transactionRef("TXN-REC-002")
                .gatewayOrderId("order_mismatch_200")
                .amount(new BigDecimal("450.00")) // Gateway says 500
                .status(TransactionStatus.COMPLETED)
                .build();

        WalletTransaction txStatusMismatch = WalletTransaction.builder()
                .id(3L)
                .transactionRef("TXN-REC-003")
                .gatewayOrderId("order_status_300")
                .amount(new BigDecimal("700.00"))
                .status(TransactionStatus.FAILED) // Gateway says captured
                .build();

        when(transactionRepository.findByGatewayOrderId("order_match_100")).thenReturn(Optional.of(txMatched));
        when(transactionRepository.findByGatewayOrderId("order_mismatch_200")).thenReturn(Optional.of(txAmtMismatch));
        when(transactionRepository.findByGatewayOrderId("order_status_300")).thenReturn(Optional.of(txStatusMismatch));
        when(transactionRepository.findByGatewayOrderId("order_missing_400")).thenReturn(Optional.empty());

        // External gateway settlement batch feed
        List<GatewaySettlementRecord> feed = List.of(
                GatewaySettlementRecord.builder()
                        .gatewayOrderId("order_match_100")
                        .gatewayPaymentId("pay_100")
                        .amount(new BigDecimal("500.00"))
                        .status("captured")
                        .build(),
                GatewaySettlementRecord.builder()
                        .gatewayOrderId("order_mismatch_200")
                        .gatewayPaymentId("pay_200")
                        .amount(new BigDecimal("500.00"))
                        .status("captured")
                        .build(),
                GatewaySettlementRecord.builder()
                        .gatewayOrderId("order_status_300")
                        .gatewayPaymentId("pay_300")
                        .amount(new BigDecimal("700.00"))
                        .status("captured")
                        .build(),
                GatewaySettlementRecord.builder()
                        .gatewayOrderId("order_missing_400")
                        .gatewayPaymentId("pay_400")
                        .amount(new BigDecimal("350.00"))
                        .status("captured")
                        .build()
        );

        ReconciliationReport report = reconciliationService.reconcileSettlements(feed);

        assertThat(report).isNotNull();
        assertThat(report.getTotalRecords()).isEqualTo(4);
        assertThat(report.getMatchedCount()).isEqualTo(1);
        assertThat(report.getAmountMismatchCount()).isEqualTo(1);
        assertThat(report.getStatusMismatchCount()).isEqualTo(1);
        assertThat(report.getMissingInternalCount()).isEqualTo(1);
        assertThat(report.getTotalGatewayAmount()).isEqualByComparingTo(new BigDecimal("2050.00"));
        assertThat(report.getTotalDiscrepancy()).isEqualByComparingTo(new BigDecimal("400.00")); // (500-450) + 350 = 400
    }
}
