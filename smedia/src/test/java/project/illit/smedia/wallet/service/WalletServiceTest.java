package project.illit.smedia.wallet.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.dto.TopupRequest;
import project.illit.smedia.wallet.dto.TopupResponse;
import project.illit.smedia.wallet.dto.WalletResponse;
import project.illit.smedia.wallet.entity.TransactionStatus;
import project.illit.smedia.wallet.entity.TransactionType;
import project.illit.smedia.wallet.entity.Wallet;
import project.illit.smedia.wallet.entity.WalletTransaction;
import project.illit.smedia.wallet.repository.WalletRepository;
import project.illit.smedia.wallet.repository.WalletTransactionRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;
    @Mock
    private WalletTransactionRepository transactionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    private WalletServiceImpl walletService;
    private User fanUser;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        walletService = new WalletServiceImpl(walletRepository, transactionRepository, userRepository);
        walletService.setNotificationService(notificationService);

        fanUser = User.builder().id(2).name("GLLIT_Global").isActive(true).build();
        wallet = Wallet.builder().id(10).user(fanUser).balance(100).version(0).build();
    }

    @Test
    void getMyWalletCreatesZeroBalanceWalletWhenMissing() {
        when(walletRepository.findByUser_Id(2)).thenReturn(Optional.empty());
        when(userRepository.findById(2)).thenReturn(Optional.of(fanUser));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> {
            Wallet w = inv.getArgument(0);
            w.setId(11);
            return w;
        });

        WalletResponse response = walletService.getMyWallet(2);

        assertThat(response.userId()).isEqualTo(2);
        assertThat(response.balance()).isZero();
        assertThat(response.jellyRateCents()).isEqualTo(25);
    }

    @Test
    void topupCreditsPackTotalJellyAndRecordsBalanceAfter() {
        TopupRequest req = new TopupRequest("jelly_50", "SANDBOX", null);
        when(transactionRepository.findByGatewayNameAndExternalTransactionId("SANDBOX", "idem-1"))
                .thenReturn(Optional.empty());
        when(walletRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.save(any(WalletTransaction.class))).thenAnswer(inv -> {
            WalletTransaction tx = inv.getArgument(0);
            tx.setId(99);
            return tx;
        });

        TopupResponse response = walletService.topup(2, req, "idem-1");

        assertThat(response.wallet().balance()).isEqualTo(155);
        assertThat(response.transaction().amount()).isEqualTo(55);
        assertThat(response.transaction().signedAmount()).isEqualTo(55);
        assertThat(response.transaction().balanceAfter()).isEqualTo(155);
        assertThat(response.transaction().type()).isEqualTo(TransactionType.TOPUP.name());
    }

    @Test
    void topupReplaysExistingTransactionWhenIdempotencyKeyMatchesSameUser() {
        WalletTransaction existing = WalletTransaction.builder()
                .id(77)
                .wallet(wallet)
                .user(fanUser)
                .gatewayName("SANDBOX")
                .externalTransactionId("idem-dup")
                .type(TransactionType.TOPUP.name())
                .amount(55)
                .balanceAfter(155)
                .status(TransactionStatus.COMPLETED.name())
                .build();

        when(transactionRepository.findByGatewayNameAndExternalTransactionId("SANDBOX", "idem-dup"))
                .thenReturn(Optional.of(existing));
        when(walletRepository.findByUser_Id(2)).thenReturn(Optional.of(wallet));

        TopupResponse response = walletService.topup(2, new TopupRequest("jelly_50", null, "idem-dup"), null);

        assertThat(response.transaction().id()).isEqualTo(77);
        verify(walletRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void topupRejectsUnknownPack() {
        assertThatThrownBy(() -> walletService.topup(2, new TopupRequest("invalid_pack", null, "k1"), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void debitForOrderRejectsInsufficientBalance() {
        when(walletRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(wallet));

        assertThatThrownBy(() -> walletService.debitForOrder(2, 150, 1L, "WEV-SH-1", null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Insufficient Jelly balance");

        verify(walletRepository, never()).save(any());
    }

    @Test
    void debitAndRefundUpdateBalanceAndLedgerAccurately() {
        when(walletRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.save(any(WalletTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletTransaction debit = walletService.debitForOrder(2, 40, 5L, "WEV-SH-5", null);
        assertThat(debit.getBalanceAfter()).isEqualTo(60);
        assertThat(wallet.getBalance()).isEqualTo(60);

        WalletTransaction refund = walletService.creditRefund(2, 40, 5L, "WEV-SH-5", null);
        assertThat(refund.getBalanceAfter()).isEqualTo(100);
        assertThat(wallet.getBalance()).isEqualTo(100);
    }

    @Test
    void calculateRequiredJellyRoundsUp() {
        assertThat(walletService.calculateRequiredJelly(0)).isZero();
        assertThat(walletService.calculateRequiredJelly(25)).isEqualTo(1);
        assertThat(walletService.calculateRequiredJelly(26)).isEqualTo(2);
        assertThat(walletService.calculateRequiredJelly(1000)).isEqualTo(40);
    }
}
