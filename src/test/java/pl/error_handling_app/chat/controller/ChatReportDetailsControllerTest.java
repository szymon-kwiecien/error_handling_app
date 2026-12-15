package pl.error_handling_app.chat.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.Model;
import pl.error_handling_app.attachment.dto.AttachmentDto;
import pl.error_handling_app.chat.dto.ChatMessageDto;
import pl.error_handling_app.chat.helper.ReportDetailsViewHelper;
import pl.error_handling_app.chat.service.ChatService;
import pl.error_handling_app.report.ReportStatus;
import pl.error_handling_app.report.dto.ReportDetailsDto;
import pl.error_handling_app.report.service.ReportService;
import pl.error_handling_app.user.dto.UserInReportDto;
import pl.error_handling_app.user.service.UserService;
import pl.error_handling_app.utils.SecurityUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ChatReportDetailsControllerTest {

    @Mock
    private UserService userService;

    @Mock
    private ReportService reportService;

    @Mock
    private ChatService chatService;

    @Mock
    private ReportDetailsViewHelper viewHelper;

    @InjectMocks
    private ChatReportDetailsController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private ReportDetailsDto createSampleReportDetails() {
        List<AttachmentDto> attachments = List.of();
        return new ReportDetailsDto(
                "Bład logowania",
                "Opis",
                LocalDateTime.of(2026, 12, 10, 10, 0),
                LocalDateTime.of(2026, 12, 12, 10, 0),
                LocalDateTime.of(2026, 12, 10, 12, 0),
                "System",
                ReportStatus.PENDING,
                "Jan Kowalski",
                "Firma test",
                5L,
                "Szymon Kwiecien",
                attachments
        );
    }

    //Sprawdzenie wyswietlania widoku szczegółów zgloszenia dla zwykłego użytkownika (bez listy pracowników)
    @Test
    void showChatPage_whenUserIsNotAdmin_shouldPopulateModelWithoutEmployeesAndReturnView() throws Exception {
        Long reportId = 10L;
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "test@test.pl",
                "pass",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        ReportDetailsDto report = createSampleReportDetails();

        when(reportService.getReportForChat(reportId, "test@test.pl")).thenReturn(report);

        try (MockedStatic<SecurityUtils> securityUtilsMock = mockStatic(SecurityUtils.class)) {
            securityUtilsMock.when(() -> SecurityUtils.isAdmin(auth)).thenReturn(false);

            mockMvc.perform(get("/report")
                            .param("id", String.valueOf(reportId))
                            .principal(auth))
                    .andExpect(status().isOk())
                    .andExpect(view().name("chat/chat-report-details"))
                    .andExpect(model().attribute("report", report))
                    .andExpect(model().attribute("reportId", reportId))
                    .andExpect(model().attribute("attachments", report.getAttachments()))
                    .andExpect(model().attribute("username", "test@test.pl"))
                    .andExpect(model().attributeDoesNotExist("employees"));

            verify(viewHelper).prepareReportViewModel(any(Model.class), eq(report));
            verify(userService, never()).findUsersByRoleName(any());
        }
    }

    //sprawdzenie dodawania listy pracowników do modelu gdy stronę otwiera admin
    @Test
    void showChatPage_whenUserIsAdmin_shouldAddEmployeesToModelAndReturnView() throws Exception {
        Long reportId = 10L;
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "admin@test.pl",
                "pass",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        ReportDetailsDto report = createSampleReportDetails();
        List<UserInReportDto> employees = List.of(mock(UserInReportDto.class));

        when(reportService.getReportForChat(reportId, "admin@test.pl")).thenReturn(report);
        when(userService.findUsersByRoleName("EMPLOYEE")).thenReturn(employees);

        try (MockedStatic<SecurityUtils> securityUtilsMock = mockStatic(SecurityUtils.class)) {
            securityUtilsMock.when(() -> SecurityUtils.isAdmin(auth)).thenReturn(true);

            mockMvc.perform(get("/report")
                            .param("id", String.valueOf(reportId))
                            .principal(auth))
                    .andExpect(status().isOk())
                    .andExpect(view().name("chat/chat-report-details"))
                    .andExpect(model().attribute("report", report))
                    .andExpect(model().attribute("reportId", reportId))
                    .andExpect(model().attribute("attachments", report.getAttachments()))
                    .andExpect(model().attribute("username", "admin@test.pl"))
                    .andExpect(model().attribute("employees", employees));

            verify(viewHelper).prepareReportViewModel(any(Model.class), eq(report));
            verify(userService).findUsersByRoleName("EMPLOYEE");
        }
    }

    //Sprawdzenie poprawnego wysłania wiadomości przez API ze zwroceniem poprawnego statusu (200 OK)
    @Test
    void sendMessage_whenValidRequest_shouldReturnOk() throws Exception {
        Authentication auth = new UsernamePasswordAuthenticationToken("test@test.pl", "pass");
        String requestJson = """
                {
                    "reportId": 15,
                    "sender": "szymon@test.pl",
                    "content": "Wiadomość testowa"
                }
                """;

        doNothing().when(chatService).sendMessage(any(ChatMessageDto.class), eq("test@test.pl"));

        mockMvc.perform(post("/api/chat/send")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk());

        verify(chatService).sendMessage(
                eq(new ChatMessageDto(15L, "szymon@test.pl", "Wiadomość testowa", null)),
                eq("test@test.pl")
        );
    }

    //Sprawdzenie zwrócenia statusu 400 i komunikatu błędu przy IllegalArgumentException z serwisu
    @Test
    void sendMessage_whenIllegalArgumentExceptionThrown_shouldReturnBadRequestWithMessage() throws Exception {
        Authentication auth = new UsernamePasswordAuthenticationToken("test@test.pl", "pass");
        String requestJson = """
                {
                    "reportId": 15,
                    "content": ""
                }
                """;
        doThrow(new IllegalArgumentException("Tresc wiadomosci nie moze byc pusta"))
                .when(chatService)
                .sendMessage(any(ChatMessageDto.class), eq("test@test.pl"));

        mockMvc.perform(post("/api/chat/send")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$", is("Tresc wiadomosci nie moze byc pusta")));
    }

    //Sprawdzenie pobrania histori wiadomości z domyślnymi parametrami paginacji - page 0 / size 20
    @Test
    void getMessages_withDefaultPagination_shouldVerifyAccessAndReturnMessagesPage() throws Exception {
        Long reportId = 25L;
        Authentication auth = new UsernamePasswordAuthenticationToken("test@test.pl", "pass");

        ChatMessageDto message = new ChatMessageDto(
                reportId,
                "test@test.pl",
                "Odpowiedź",
                LocalDateTime.of(2026, 12, 14, 15, 30)
        );
        Page<ChatMessageDto> pageResponse = new PageImpl<>(
                List.of(message),
                PageRequest.of(0, 20),
                1
        );

        when(chatService.getMessagesForReport(reportId, 0, 20)).thenReturn(pageResponse);

        mockMvc.perform(get("/api/chat/history/{reportId}", reportId)
                        .principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].reportId", is(25)))
                .andExpect(jsonPath("$.content[0].sender", is("test@test.pl")))
                .andExpect(jsonPath("$.content[0].content", is("Odpowiedź")))
                .andExpect(jsonPath("$.totalElements", is(1)));

        verify(reportService).getReportForChat(reportId, "test@test.pl");
        verify(chatService).getMessagesForReport(reportId, 0, 20);
    }

    //Sprawdzenie pobrania histori wiadomości z niestandardowymi parametrami page i size
    @Test
    void getMessages_withCustomPagination_shouldPassPageAndSizeToService() throws Exception {
        Long reportId = 25L;
        Authentication auth = new UsernamePasswordAuthenticationToken("test@test.pl", "pass");
        Page<ChatMessageDto> emptyPage = Page.empty(PageRequest.of(2, 5));

        when(chatService.getMessagesForReport(reportId, 2, 5)).thenReturn(emptyPage);

        mockMvc.perform(get("/api/chat/history/{reportId}", reportId)
                        .param("page", "2")
                        .param("size", "5")
                        .principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        verify(reportService).getReportForChat(reportId, "test@test.pl");
        verify(chatService).getMessagesForReport(reportId, 2, 5);
    }
}