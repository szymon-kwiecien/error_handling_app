package pl.error_handling_app.chat.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import pl.error_handling_app.chat.dto.ChatMessageDto;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ChatConsumerTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private ChatConsumer chatConsumer;

    //Sprawdzenie czy odebrana wiadomosc idzie na temat WebSocket zgodny z reportId
    @Test
    void receive_shouldForwardMessageToReportSpecificTopic() {
        ChatMessageDto message = new ChatMessageDto(
                42L,
                "test@test.pl",
                "wiadomość",
                LocalDateTime.of(2026, 12, 13, 23, 50)
        );
        chatConsumer.receive(message);

        verify(messagingTemplate).convertAndSend("/topic/chat.42", message);
    }

    //Sprawdzam czy gdy przekazana wiadomość jest null to rzuci wyjatek
    @Test
    void receive_whenMessageIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> chatConsumer.receive(null))
                .isInstanceOf(NullPointerException.class);
    }

    //Sprawdzenie wyjątku MessagingException w przypadku błędu wysyłki przez WebSocket
    @Test
    void receive_whenMessagingTemplateThrowsException_shouldPropagateException() {
        ChatMessageDto message = new ChatMessageDto(
                7L,
                "szymon@test.pl",
                "wiadomość test test",
                LocalDateTime.now()
        );
        doThrow(new MessagingException("Websocket fail"))
                .when(messagingTemplate)
                .convertAndSend("/topic/chat.7", message);

        assertThatThrownBy(() -> chatConsumer.receive(message))
                .isInstanceOf(MessagingException.class)
                .hasMessage("Websocket fail");
    }
}