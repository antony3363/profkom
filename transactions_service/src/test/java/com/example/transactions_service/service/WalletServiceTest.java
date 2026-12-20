package com.example.transactions_service.service;

import com.example.transactions_service.DTOs.WalletResponseDTO;
import com.example.transactions_service.entities.Wallet;
import com.example.transactions_service.enums.WalletType;
import com.example.transactions_service.exceptions.EntityNotFoundException;
import com.example.transactions_service.repositories.WalletRepository;
import com.example.transactions_service.services.WalletService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @InjectMocks
    private WalletService walletService;

    private static final long USER_ID = 42L;
    private static final long SCHOOL_ID = 7L;

    private Wallet personalWallet(long userId, boolean unlimited) {
        return Wallet.builder()
                .walletId(UUID.randomUUID())
                .walletType(WalletType.PERSONAL)
                .ownerUserId(userId)
                .balance(100L)
                .unlimited(unlimited)
                .build();
    }

    private Wallet schoolWallet(long schoolId) {
        return Wallet.builder()
                .walletId(UUID.randomUUID())
                .walletType(WalletType.SCHOOL)
                .schoolId(schoolId)
                .balance(500L)
                .unlimited(false)
                .build();
    }

    @Nested
    @DisplayName("getOrCreatePersonalWallet")
    class GetOrCreatePersonalWallet {

        @Test
        @DisplayName("возвращает существующий кошелёк, если он найден")
        void returnsExistingWallet() {
            Wallet existing = personalWallet(USER_ID, false);
            when(walletRepository.findByOwnerUserIdAndWalletType(USER_ID, WalletType.PERSONAL))
                    .thenReturn(Optional.of(existing));

            Wallet result = walletService.getOrCreatePersonalWallet(USER_ID, true);

            assertThat(result).isSameAs(existing);
            verify(walletRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("создаёт новый кошелёк с балансом 0 и флагом unlimited для админа")
        void createsNewAdminWallet() {
            when(walletRepository.findByOwnerUserIdAndWalletType(USER_ID, WalletType.PERSONAL))
                    .thenReturn(Optional.empty());
            when(walletRepository.saveAndFlush(any(Wallet.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            Wallet result = walletService.getOrCreatePersonalWallet(USER_ID, true);

            assertThat(result.getWalletType()).isEqualTo(WalletType.PERSONAL);
            assertThat(result.getOwnerUserId()).isEqualTo(USER_ID);
            assertThat(result.getBalance()).isZero();
            assertThat(result.isUnlimited()).isTrue();
            verify(walletRepository).saveAndFlush(any(Wallet.class));
        }

        @Test
        @DisplayName("создаёт новый кошелёк с unlimited=false для обычного пользователя")
        void createsNewRegularWallet() {
            when(walletRepository.findByOwnerUserIdAndWalletType(USER_ID, WalletType.PERSONAL))
                    .thenReturn(Optional.empty());
            when(walletRepository.saveAndFlush(any(Wallet.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            Wallet result = walletService.getOrCreatePersonalWallet(USER_ID, false);

            assertThat(result.isUnlimited()).isFalse();
            assertThat(result.getOwnerUserId()).isEqualTo(USER_ID);
        }
    }

    @Nested
    @DisplayName("getOrCreateSchoolWallet")
    class GetOrCreateSchoolWallet {

        @Test
        @DisplayName("возвращает существующий кошелёк школы")
        void returnsExistingSchoolWallet() {
            Wallet existing = schoolWallet(SCHOOL_ID);
            when(walletRepository.findBySchoolIdAndWalletType(SCHOOL_ID, WalletType.SCHOOL))
                    .thenReturn(Optional.of(existing));

            Wallet result = walletService.getOrCreateSchoolWallet(SCHOOL_ID);

            assertThat(result).isSameAs(existing);
            verify(walletRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("создаёт кошелёк школы с балансом 0 и unlimited=false")
        void createsNewSchoolWallet() {
            when(walletRepository.findBySchoolIdAndWalletType(SCHOOL_ID, WalletType.SCHOOL))
                    .thenReturn(Optional.empty());
            when(walletRepository.saveAndFlush(any(Wallet.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            Wallet result = walletService.getOrCreateSchoolWallet(SCHOOL_ID);

            assertThat(result.getWalletType()).isEqualTo(WalletType.SCHOOL);
            assertThat(result.getSchoolId()).isEqualTo(SCHOOL_ID);
            assertThat(result.getBalance()).isZero();
            assertThat(result.isUnlimited()).isFalse();
            verify(walletRepository).saveAndFlush(any(Wallet.class));
        }
    }

    @Nested
    @DisplayName("getWalletById")
    class GetWalletById {

        @Test
        @DisplayName("возвращает DTO для найденного кошелька")
        void returnsDto() {
            Wallet wallet = personalWallet(USER_ID, false);
            when(walletRepository.findById(wallet.getWalletId())).thenReturn(Optional.of(wallet));

            WalletResponseDTO dto = walletService.getWalletById(wallet.getWalletId());

            assertThat(dto.getWalletId()).isEqualTo(wallet.getWalletId());
            assertThat(dto.getOwnerUserId()).isEqualTo(USER_ID);
            assertThat(dto.getBalance()).isEqualTo(100L);
            assertThat(dto.getWalletType()).isEqualTo(WalletType.PERSONAL);
        }

        @Test
        @DisplayName("бросает EntityNotFoundException, если кошелёк не найден")
        void throwsWhenNotFound() {
            UUID id = UUID.randomUUID();
            when(walletRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> walletService.getWalletById(id))
                    .isInstanceOf(EntityNotFoundException.class)
                    .hasMessageContaining(id.toString());
        }
    }

    @Nested
    @DisplayName("getMyPersonalWallet / getSchoolWallet")
    class GetMyAndSchoolWallet {

        @Test
        @DisplayName("getMyPersonalWallet возвращает DTO созданного кошелька")
        void getMyPersonalWalletReturnsDto() {
            when(walletRepository.findByOwnerUserIdAndWalletType(USER_ID, WalletType.PERSONAL))
                    .thenReturn(Optional.empty());
            when(walletRepository.saveAndFlush(any(Wallet.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            WalletResponseDTO dto = walletService.getMyPersonalWallet(USER_ID, false);

            assertThat(dto.getOwnerUserId()).isEqualTo(USER_ID);
            assertThat(dto.isUnlimited()).isFalse();
        }

        @Test
        @DisplayName("getSchoolWallet возвращает DTO кошелька школы")
        void getSchoolWalletReturnsDto() {
            when(walletRepository.findBySchoolIdAndWalletType(SCHOOL_ID, WalletType.SCHOOL))
                    .thenReturn(Optional.of(schoolWallet(SCHOOL_ID)));

            WalletResponseDTO dto = walletService.getSchoolWallet(SCHOOL_ID);

            assertThat(dto.getSchoolId()).isEqualTo(SCHOOL_ID);
            assertThat(dto.getWalletType()).isEqualTo(WalletType.SCHOOL);
        }
    }

    @Nested
    @DisplayName("mapToResponseDTO")
    class MapToResponseDto {

        @Test
        @DisplayName("корректно маппит все поля кошелька")
        void mapsAllFields() {
            LocalDateTime updatedAt = LocalDateTime.of(2024, 1, 1, 10, 0, 0);
            Wallet wallet = Wallet.builder()
                    .walletId(UUID.randomUUID())
                    .walletType(WalletType.SCHOOL)
                    .schoolId(SCHOOL_ID)
                    .balance(1234L)
                    .unlimited(true)
                    .build();
            wallet.setUpdatedAt(updatedAt);

            WalletResponseDTO dto = walletService.mapToResponseDTO(wallet);

            assertThat(dto.getWalletId()).isEqualTo(wallet.getWalletId());
            assertThat(dto.getWalletType()).isEqualTo(WalletType.SCHOOL);
            assertThat(dto.getSchoolId()).isEqualTo(SCHOOL_ID);
            assertThat(dto.getBalance()).isEqualTo(1234L);
            assertThat(dto.isUnlimited()).isTrue();
            assertThat(dto.getUpdatedAt()).isEqualTo(updatedAt);
        }
    }
}
