package pl.error_handling_app.chat.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import pl.error_handling_app.chat.dto.ChatMessageDto;
import pl.error_handling_app.config.chat.RabbitMQConfig;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ChatProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private ChatProducer chatProducer;

    //sprawdzenie wysłania wiadomosci na właściwy exchange i routing key
    @Test
    void send_shouldPublishMessageToConfiguredExchangeAndRoutingKey() {
        ChatMessageDto message = new ChatMessageDto(
                10L,
                "test@test.pl",
                "wiadomość",
                LocalDateTime.of(2026, 12, 13, 23, 30)
        );
        chatProducer.send(message);
        verify(rabbitTemplate).convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                RabbitMQConfig.ROUTING_KEY,
                message
        );
    }

    //sprawdzenie przekazania wartości null do RabbitTemplate bez błędów po stronie producenta
    @Test
    void send_whenMessageIsNull_shouldPassNullToRabbitTemplate() {
        chatProducer.send(null);
        verify(rabbitTemplate).convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                RabbitMQConfig.ROUTING_KEY,
                (Object) null
        );
    }

    //Sprawdzenie wyjatku AmqpException w przypadku błędu brokera RabbitMQ
    @Test
    void send_whenRabbitTemplateThrowsException_shouldPropagateException() {
        ChatMessageDto message = new ChatMessageDto(
                10L,
                "test@test.pl",
                "wiadomość",
                LocalDateTime.now()
        );
        doThrow(new AmqpException("Broker unavailable"))
                .when(rabbitTemplate)
                .convertAndSend(RabbitMQConfig.EXCHANGE_NAME, RabbitMQConfig.ROUTING_KEY, message);

        assertThatThrownBy(() -> chatProducer.send(message))
                .isInstanceOf(AmqpException.class)
                .hasMessage("Broker unavailable");
    }
}