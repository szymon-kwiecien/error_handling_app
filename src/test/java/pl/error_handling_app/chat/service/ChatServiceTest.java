package pl.error_handling_app.chat.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import pl.error_handling_app.chat.dto.ChatMessageDto;
import pl.error_handling_app.chat.entity.ChatMessage;
import pl.error_handling_app.chat.messaging.ChatProducer;
import pl.error_handling_app.chat.repository.ChatMessageRepository;
import pl.error_handling_app.report.entity.Report;
import pl.error_handling_app.report.repository.ReportRepository;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.InOrder;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ChatProducer chatProducer;

    @InjectMocks
    private ChatService chatService;

    @Captor
    private ArgumentCaptor<Pageable> pageableCaptor;

    @Captor
    private ArgumentCaptor<ChatMessage> chatMessageCaptor;

    @Captor
    private ArgumentCaptor<ChatMessageDto> chatMessageDtoCaptor;


    //sprawdzenie pobranej strony wiadomosci i sortowania wg czasu
    @Test
    void getMessagesForReport_shouldReturnMappedPageSortedByTimestampDesc() {
        Long reportId = 42L;
        int page = 1;
        int size = 10;
        LocalDateTime firstTime = LocalDateTime.of(2026, 12, 10, 14, 30);
        LocalDateTime secondTime = LocalDateTime.of(2026, 12, 10, 14, 15);
        ChatMessage msg1 = new ChatMessage();
        msg1.setSender("testowy@test.pl");
        msg1.setContent("Pierwsza wiadomość");
        msg1.setTimestamp(firstTime);

        ChatMessage msg2 = new ChatMessage();
        msg2.setSender("testtest@test.pl");
        msg2.setContent("Druga wiadomość");
        msg2.setTimestamp(secondTime);

        Pageable expectedPageable = PageRequest.of(page, size, Sort.by("timestamp").descending());
        Page<ChatMessage> entityPage = new PageImpl<>(List.of(msg1, msg2), expectedPageable, 2);

        when(chatMessageRepository.findByReportId(eq(reportId), any(Pageable.class)))
                .thenReturn(entityPage);

        Page<ChatMessageDto> result = chatService.getMessagesForReport(reportId, page, size);

        verify(chatMessageRepository).findByReportId(eq(reportId), pageableCaptor.capture());
        Pageable capturedPageable = pageableCaptor.getValue();
        assertThat(capturedPageable.getPageNumber()).isEqualTo(page);
        assertThat(capturedPageable.getPageSize()).isEqualTo(size);
        assertThat(capturedPageable.getSort()).isEqualTo(Sort.by("timestamp").descending());

        assertThat(result.getTotalElements()).isEqualTo(12);
        assertThat(result.getContent()).hasSize(2);

        ChatMessageDto firstDto = result.getContent().get(0);
        assertThat(firstDto.reportId()).isEqualTo(reportId);
        assertThat(firstDto.sender()).isEqualTo("testowy@test.pl");
        assertThat(firstDto.content()).isEqualTo("Pierwsza wiadomość");
        assertThat(firstDto.timestamp()).isEqualTo(firstTime);

        ChatMessageDto secondDto = result.getContent().get(1);
        assertThat(secondDto.reportId()).isEqualTo(reportId);
        assertThat(secondDto.sender()).isEqualTo("testtest@test.pl");
        assertThat(secondDto.content()).isEqualTo("Druga wiadomość");
        assertThat(secondDto.timestamp()).isEqualTo(secondTime);
    }


    //sprawdzenie poprawnosci zapisu wiadomości do bazy i wysłania jej do brokera
    @Test
    void sendMessage_shouldSaveEntityWithReferenceAndPublishToProducer() {
        Long reportId = 15L;
        String senderEmail = "szymon@test.pl";
        String content = "Zgłoszenie zostało przyjete";
        ChatMessageDto incomingDto = new ChatMessageDto(reportId, "szymontest@test.pl", content, null);

        Report reportReference = new Report();
        when(reportRepository.getReferenceById(reportId)).thenReturn(reportReference);

        LocalDateTime beforeCall = LocalDateTime.now();
        chatService.sendMessage(incomingDto, senderEmail);
        LocalDateTime afterCall = LocalDateTime.now();

        verify(reportRepository).getReferenceById(reportId);
        verify(chatMessageRepository).save(chatMessageCaptor.capture());
        verify(chatProducer).send(chatMessageDtoCaptor.capture());

        InOrder inOrder = inOrder(chatMessageRepository, chatProducer);
        inOrder.verify(chatMessageRepository).save(any(ChatMessage.class));
        inOrder.verify(chatProducer).send(any(ChatMessageDto.class));

        ChatMessage savedEntity = chatMessageCaptor.getValue();
        assertThat(savedEntity.getContent()).isEqualTo(content);
        assertThat(savedEntity.getSender()).isEqualTo(senderEmail);
        assertThat(savedEntity.getReport()).isSameAs(reportReference);
        assertThat(savedEntity.getTimestamp())
                .isNotNull()
                .isAfterOrEqualTo(beforeCall)
                .isBeforeOrEqualTo(afterCall);

        ChatMessageDto sentDto = chatMessageDtoCaptor.getValue();
        assertThat(sentDto.reportId()).isEqualTo(reportId);
        assertThat(sentDto.sender()).isEqualTo(senderEmail);
        assertThat(sentDto.content()).isEqualTo(content);
        assertThat(sentDto.timestamp()).isEqualTo(savedEntity.getTimestamp());
    }


    //sprawdzenie zwrócenia czasu ostatniej wiadomości z repozytorium
    @Test
    void getLastMessageTimeByReportId_shouldReturnTimestampFromRepository() {
        Long reportId = 99L;
        LocalDateTime expectedTime = LocalDateTime.of(2026, 12, 12, 18, 45, 0);

        when(chatMessageRepository.findLastMessageTimeByReportId(reportId)).thenReturn(expectedTime);

        LocalDateTime actualTime = chatService.getLastMessageTimeByReportId(reportId);

        assertThat(actualTime).isEqualTo(expectedTime);
        verify(chatMessageRepository).findLastMessageTimeByReportId(reportId);
    }
}