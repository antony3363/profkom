package com.example.transactions_service.controller;



import com.example.transactions_service.DTOs.WalletResponseDTO;
import com.example.transactions_service.controllers.WalletController;
import com.example.transactions_service.services.WalletService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WalletController.class)
class WalletControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private WalletService walletService;

    @Test
    @DisplayName("getMyWallet: успешное получение собственного кошелька")
    void getMyWallet_Success() throws Exception {
        WalletResponseDTO mockWallet = WalletResponseDTO.builder()
                .walletId(UUID.randomUUID())
                .balance(100L)
                .build();

        when(walletService.getMyPersonalWallet(eq(1L), anyBoolean()))
                .thenReturn(mockWallet);

        mockMvc.perform(get("/api/v1/wallets/me")
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100));
    }

    @Test
    @DisplayName("getMyWallet: попытка получения кошелька от не авторизированного пользователя")
    void getMyWallet_Unauthorized_WhenNoHeader() throws Exception {
        mockMvc.perform(get("/api/v1/wallets/me"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("getWalletById: успешное получение кошелька")
    void getWalletById_Success_AsOwner() throws Exception {
        UUID walletId = UUID.randomUUID();
        WalletResponseDTO mockWallet = WalletResponseDTO.builder()
                .walletId(walletId)
                .ownerUserId(1L)
                .balance(500L)
                .build();

        when(walletService.getWalletById(walletId)).thenReturn(mockWallet);

        mockMvc.perform(get("/api/v1/wallets/{walletId}", walletId)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(500));
    }










    //!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!
    @Test
    @DisplayName("getWalletById: успешное получение кошелька")
    void getWalletById_Success_AsProforgOfSameSchool() throws Exception { // доработать после grpc
        UUID walletId = UUID.randomUUID();
        WalletResponseDTO mockWallet = WalletResponseDTO.builder()
                .walletId(walletId)
                .schoolId(10L)
                .build();

        when(walletService.getWalletById(walletId)).thenReturn(mockWallet);

        mockMvc.perform(get("/api/v1/wallets/{walletId}", walletId)
                        .header("X-Lichnost-Id", 99L)
                        .header("X-User-Role", "PROFORG_SCHOOL")
                        .header("X-School-Id", 10L))
                .andExpect(status().isOk());
    }
    //!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!








    @Test
    @DisplayName("getWalletById: нет доступа к кошельку другого пользователя")
    void getWalletById_Forbidden_ForOtherUser() throws Exception {
        UUID walletId = UUID.randomUUID();
        WalletResponseDTO mockWallet = WalletResponseDTO.builder()
                .walletId(walletId)
                .ownerUserId(2L)
                .schoolId(10L)
                .build();

        when(walletService.getWalletById(walletId)).thenReturn(mockWallet);

        mockMvc.perform(get("/api/v1/wallets/{walletId}", walletId)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "USER"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("getSchoolWallet: успешное получение доступа к кошельку школы админом")
    void getSchoolWallet_Success_AsAdmin() throws Exception {
        WalletResponseDTO mockWallet = WalletResponseDTO.builder()
                .walletId(UUID.randomUUID())
                .schoolId(10L)
                .balance(1000L)
                .build();

        when(walletService.getSchoolWallet(10L)).thenReturn(mockWallet);

        mockMvc.perform(get("/api/v1/wallets/school/{schoolId}", 10L)
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1000));
    }

    @Test
    @DisplayName("getSchoolWallet: нет доступа к кошельку школы другого пользователя")
    void getSchoolWallet_Forbidden_ForOtherSchoolProforg() throws Exception {
        mockMvc.perform(get("/api/v1/wallets/school/{schoolId}", 10L)
                        .header("X-User-Role", "PROFORG_SCHOOL")
                        .header("X-School-Id", 20L)) // другая школа
                .andExpect(status().isForbidden());
    }
}
