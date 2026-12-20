package com.example.transactions_service.controller;

import com.example.transactions_service.DTOs.EventRewardRequestDTO;
import com.example.transactions_service.DTOs.SchoolAwardRequestDTO;
import com.example.transactions_service.DTOs.TransactionResponseDTO;
import com.example.transactions_service.DTOs.TransferRequestDTO;
import com.example.transactions_service.controllers.TransactionController;
import com.example.transactions_service.services.TransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TransactionService transactionService;

    @Test
    @DisplayName("eventReward: успешное награждение баллами за посещение мероприятия")
    void eventReward_Success_AsAdmin() throws Exception {
        TransactionResponseDTO mockResponse = TransactionResponseDTO.builder()
                .transactionId(UUID.randomUUID())
                .amount(100L)
                .build();

        when(transactionService.eventReward(eq(1L), any(EventRewardRequestDTO.class)))
                .thenReturn(mockResponse);

        EventRewardRequestDTO dto = EventRewardRequestDTO.builder()
                .receiverUserId(2L)
                .amount(100L)
                .eventId(UUID.randomUUID())
                .description("Reward")
                .build();

        mockMvc.perform(post("/api/v1/transactions/event-reward")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "ADMIN")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(100));
    }

    @Test
    @DisplayName("eventReward: попытка награждения за посещение от обычного пользователя")
    void eventReward_Forbidden_AsRegularUser() throws Exception {
        EventRewardRequestDTO dto = EventRewardRequestDTO.builder()
                .receiverUserId(2L)
                .amount(100L)
                .eventId(UUID.randomUUID())
                .build();

        mockMvc.perform(post("/api/v1/transactions/event-reward")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "USER")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("transfer: успешный перевод средств от админа")
    void transfer_Success_AsAdmin() throws Exception {
        TransactionResponseDTO mockResponse = TransactionResponseDTO.builder()
                .transactionId(UUID.randomUUID())
                .amount(500L)
                .build();

        when(transactionService.transferFromAdmin(eq(1L), any(TransferRequestDTO.class)))
                .thenReturn(mockResponse);

        TransferRequestDTO dto = TransferRequestDTO.builder()
                .receiverUserId(2L)
                .amount(500L)
                .description("Test transfer")
                .build();

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "ADMIN")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(500));
    }

    @Test
    @DisplayName("transfer: попытка перевода от обычного пользователя")
    void transfer_Forbidden_AsRegularUser() throws Exception {
        TransferRequestDTO dto = TransferRequestDTO.builder()
                .receiverUserId(2L)
                .amount(500L)
                .build();

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Lichnost-Id", 1L)
                        .header("X-User-Role", "USER")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("schoolAward: успешное награждение со счета школы")
    void schoolAward_Success_AsProforg() throws Exception {
        TransactionResponseDTO mockResponse = TransactionResponseDTO.builder()
                .transactionId(UUID.randomUUID())
                .amount(300L)
                .build();

        when(transactionService.schoolAward(eq(10L), any(SchoolAwardRequestDTO.class)))
                .thenReturn(mockResponse);

        SchoolAwardRequestDTO dto = SchoolAwardRequestDTO.builder()
                .receiverUserId(2L)
                .amount(300L)
                .description("Award")
                .build();

        mockMvc.perform(post("/api/v1/transactions/school-award")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-User-Role", "PROFORG_SCHOOL")
                        .header("X-School-Id", 10L)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(300));
    }

    @Test
    @DisplayName("Исправить")
    void schoolAward_Forbidden_AsAdmin() throws Exception { // исправить
        SchoolAwardRequestDTO dto = SchoolAwardRequestDTO.builder()
                .receiverUserId(2L)
                .amount(300L)
                .build();

        mockMvc.perform(post("/api/v1/transactions/school-award")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-User-Role", "ADMIN")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("getHistory: успешный запрос истории транзакций")
    void getHistory_Success() throws Exception {
        UUID walletId = UUID.randomUUID();
        when(transactionService.getHistoryByWalletId(walletId))
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/transactions")
                        .param("walletId", walletId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}