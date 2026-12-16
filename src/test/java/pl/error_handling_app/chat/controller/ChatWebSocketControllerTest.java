package pl.error_handling_app.chat.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import pl.error_handling_app.chat.dto.ChatMessageDto;
import pl.error_handling_app.chat.service.ChatService;
import pl.error_handling_app.report.service.ReportService;

import java.security.Principal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatWebSocketControllerTest {

    @Mock
    private ChatService chatService;

    @Mock
    private ReportService reportService;

    @InjectMocks
    private ChatWebSocketController controller;

    //Sprawdzenie weryfikacji dostepu do zgłoszenia i wysłania wiadomości w odpowiedniej kolejności
    @Test
    void handleChatMessage_whenAuthorized_shouldVerifyReportAccessAndSendMessageInOrder() {
        Long reportId = 33L;
        String userEmail = "user@example.com";
        Principal principal = new UsernamePasswordAuthenticationToken(userEmail, "haslo");
        ChatMessageDto messageDto = new ChatMessageDto(
                reportId,
                "test@test.pl",
                "wiadomość",
                LocalDateTime.of(2026, 12, 15, 19, 25)
        );

        controller.handleChatMessage(messageDto, principal);

        InOrder inOrder = inOrder(reportService, chatService);
        inOrder.verify(reportService).getReportForChat(reportId, userEmail);
        inOrder.verify(chatService).sendMessage(messageDto, userEmail);
    }

    //Test przerwania wysyłki wiadomości gdy uzytkownik nie ma dostępu do zgłoszenia
    @Test
    void handleChatMessage_whenReportAccessDenied_shouldThrowExceptionAndNotSendMessage() {
        Long reportId = 33L;
        String userEmail = "test@test.pl";
        Principal principal = new UsernamePasswordAuthenticationToken(userEmail, "password");
        ChatMessageDto messageDto = new ChatMessageDto(
                reportId,
                userEmail,
                "próba wysłania wiadomości",
                null
        );

        when(reportService.getReportForChat(reportId, userEmail))
                .thenThrow(new SecurityException("Brak dostepu do zgłoszenia"));

        assertThatThrownBy(() -> controller.handleChatMessage(messageDto, principal))
                .isInstanceOf(SecurityException.class)
                .hasMessage("Brak dostepu do zgłoszenia");

        verify(reportService).getReportForChat(reportId, userEmail);
        verifyNoInteractions(chatService);
    }

    //Spradzenie propagacji wyjątku gdy zapis lub publikacja wiadomości w ChatService nie uda sie
    @Test
    void handleChatMessage_whenChatServiceThrowsException_shouldPropagateException() {
        Long reportId = 33L;
        String userEmail = "test@test.pl";
        Principal principal = new UsernamePasswordAuthenticationToken(userEmail, "haslo");
        ChatMessageDto messageDto = new ChatMessageDto(
                reportId,
                userEmail,
                "wiadomość",
                null
        );

        doThrow(new IllegalArgumentException("Nieprawidłowa treść wiadomości"))
                .when(chatService)
                .sendMessage(messageDto, userEmail);

        assertThatThrownBy(() -> controller.handleChatMessage(messageDto, principal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Nieprawidłowa treść wiadomości");

        verify(reportService).getReportForChat(reportId, userEmail);
        verify(chatService).sendMessage(messageDto, userEmail);
    }
    
    //Sprawdzenie czy kiedy Principal to null to zostanie rzucony wyjatek NullPointerException
    @Test
    void handleChatMessage_whenPrincipalIsNull_shouldThrowNullPointerException() {
        ChatMessageDto messageDto = new ChatMessageDto(
                33L,
                "szymon@test.pl",
                "wiadomość - bez uwierzytelnienia",
                null
        );

        assertThatThrownBy(() -> controller.handleChatMessage(messageDto, null))
                .isInstanceOf(NullPointerException.class);

        verifyNoInteractions(reportService, chatService);
    }
}