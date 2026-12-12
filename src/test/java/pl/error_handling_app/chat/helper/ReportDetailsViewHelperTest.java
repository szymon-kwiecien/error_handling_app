package pl.error_handling_app.chat.helper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;
import pl.error_handling_app.report.ReportStatus;
import pl.error_handling_app.report.dto.ReportDetailsDto;
import pl.error_handling_app.report.dto.ReportDto;
import pl.error_handling_app.report.service.ReportService;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportDetailsViewHelperTest {

    @Mock
    private ReportService reportService;

    @InjectMocks
    private ReportDetailsViewHelper helper;

    @Captor
    private ArgumentCaptor<ReportDto> reportDtoCaptor;

    @Captor
    private ArgumentCaptor<List<ReportDto>> reportDtoListCaptor;

    private LocalDateTime dateAdded;
    private LocalDateTime timeToRespond;
    private LocalDateTime dueDate;

    @BeforeEach
    void setUp() {
        dateAdded = LocalDateTime.of(2026, 12, 1, 10, 0);
        timeToRespond = LocalDateTime.of(2026, 12, 1, 12, 0);
        dueDate = LocalDateTime.of(2026, 12, 2, 10, 0);
    }

    private ReportDetailsDto createReport(ReportStatus status) {
        return new ReportDetailsDto(
                "Testowe zgloszenie",
                "Opis zgłoszenia",
                dateAdded,
                dueDate,
                timeToRespond,
                "Kategoria ogólna",
                status,
                "Jan Kowalski",
                "Firma testowa",
                10L,
                "Anna Nowak",
                List.of()
        );
    }

    @ParameterizedTest
    @EnumSource(ReportStatus.class)
    void getStatusColor_shouldReturnExpectedColorForEachStatus(ReportStatus status) {
        String expectedColor = switch (status) {
            case PENDING -> "orange";
            case UNDER_REVIEW -> "yellow";
            case COMPLETED -> "green";
            case OVERDUE -> "red";
        };

        assertThat(helper.getStatusColor(status)).isEqualTo(expectedColor);
    }

    @ParameterizedTest
    @CsvSource({
            "100, green",
            "70, green",
            "69, yellow",
            "25, yellow",
            "24, red",
            "0, red",
            "-5, red"
    })
    void getProgressColor_shouldRespectThresholds(int progress, String expectedColor) {
        assertThat(helper.getProgressColor(progress)).isEqualTo(expectedColor);
    }

    @Test
    void prepareReportViewModel_whenPending_shouldPopulateFirstRespondAndCompleteRemainingTimesAndMappedDtos() {
        Model model = new ConcurrentModel();
        ReportDetailsDto report = createReport(ReportStatus.PENDING);

        when(reportService.calculateRemainingTime(anyList()))
                .thenReturn(new String[]{"1h 30m"})
                .thenReturn(new String[]{"22h 00m"});
        when(reportService.calculateTimeLeftPercentage(any(ReportDto.class)))
                .thenReturn(75)
                .thenReturn(40);

        helper.prepareReportViewModel(model, report);

        assertThat(model.getAttribute("statusColor")).isEqualTo("orange");
        assertThat(model.getAttribute("remainingTimeToFirstRespond")).isEqualTo("1h 30m");
        assertThat(model.getAttribute("remainingTimeToComplete")).isEqualTo("22h 00m");
        assertThat(model.getAttribute("timeToRespondProgress")).isEqualTo(75);
        assertThat(model.getAttribute("timeToResolveProgress")).isEqualTo(40);
        assertThat(model.getAttribute("timeToRespondColor")).isEqualTo("green");
        assertThat(model.getAttribute("timeToResolveColor")).isEqualTo("yellow");

        verify(reportService, times(2)).calculateRemainingTime(reportDtoListCaptor.capture());
        List<List<ReportDto>> remainingTimeLists = reportDtoListCaptor.getAllValues();
        assertThat(remainingTimeLists).hasSize(2);

        ReportDto firstRespondArg = remainingTimeLists.get(0).get(0);
        assertThat(firstRespondArg.getDateAdded()).isEqualTo(dateAdded);
        assertThat(firstRespondArg.getToRespondDate()).isEqualTo(timeToRespond);
        assertThat(firstRespondArg.getDueDate()).isEqualTo(dueDate);
        assertThat(firstRespondArg.getStatusName()).isEqualTo(ReportStatus.PENDING.polishName);

        ReportDto completeArg = remainingTimeLists.get(1).get(0);
        assertThat(completeArg.getDateAdded()).isEqualTo(dateAdded);
        assertThat(completeArg.getToRespondDate()).isEqualTo(timeToRespond);
        assertThat(completeArg.getDueDate()).isEqualTo(dueDate);
        assertThat(completeArg.getStatusName()).isEqualTo("W trakcie");

        verify(reportService, times(2)).calculateTimeLeftPercentage(reportDtoCaptor.capture());
        List<ReportDto> percentageArgs = reportDtoCaptor.getAllValues();
        assertThat(percentageArgs.get(0).getStatusName()).isEqualTo(ReportStatus.PENDING.polishName);
        assertThat(percentageArgs.get(1).getStatusName()).isEqualTo("W trakcie");
    }

    @Test
    void prepareReportViewModel_whenUnderReview_shouldPopulateOnlyCompleteRemainingTime() {
        Model model = new ConcurrentModel();
        ReportDetailsDto report = createReport(ReportStatus.UNDER_REVIEW);

        when(reportService.calculateRemainingTime(anyList()))
                .thenReturn(new String[]{"12h 15m"});
        when(reportService.calculateTimeLeftPercentage(any(ReportDto.class)))
                .thenReturn(50)
                .thenReturn(15);

        helper.prepareReportViewModel(model, report);

        assertThat(model.getAttribute("statusColor")).isEqualTo("yellow");
        assertThat(model.containsAttribute("remainingTimeToFirstRespond")).isFalse();
        assertThat(model.getAttribute("remainingTimeToComplete")).isEqualTo("12h 15m");
        assertThat(model.getAttribute("timeToRespondProgress")).isEqualTo(50);
        assertThat(model.getAttribute("timeToResolveProgress")).isEqualTo(15);
        assertThat(model.getAttribute("timeToRespondColor")).isEqualTo("yellow");
        assertThat(model.getAttribute("timeToResolveColor")).isEqualTo("red");

        verify(reportService, times(1)).calculateRemainingTime(reportDtoListCaptor.capture());
        assertThat(reportDtoListCaptor.getValue().get(0).getStatusName()).isEqualTo("W trakcie");
    }

    @Test
    void prepareReportViewModel_whenCompleted_shouldNotPopulateRemainingTimeAttributes() {
        Model model = new ConcurrentModel();
        ReportDetailsDto report = createReport(ReportStatus.COMPLETED);

        when(reportService.calculateTimeLeftPercentage(any(ReportDto.class)))
                .thenReturn(80)
                .thenReturn(60);

        helper.prepareReportViewModel(model, report);

        assertThat(model.getAttribute("statusColor")).isEqualTo("green");
        assertThat(model.containsAttribute("remainingTimeToFirstRespond")).isFalse();
        assertThat(model.containsAttribute("remainingTimeToComplete")).isFalse();
        assertThat(model.getAttribute("timeToRespondProgress")).isEqualTo(80);
        assertThat(model.getAttribute("timeToResolveProgress")).isEqualTo(60);
        assertThat(model.getAttribute("timeToRespondColor")).isEqualTo("green");
        assertThat(model.getAttribute("timeToResolveColor")).isEqualTo("yellow");

        verify(reportService, never()).calculateRemainingTime(anyList());
    }

    @Test
    void prepareReportViewModel_whenOverdue_shouldNotPopulateRemainingTimeAttributes() {
        Model model = new ConcurrentModel();
        ReportDetailsDto report = createReport(ReportStatus.OVERDUE);

        when(reportService.calculateTimeLeftPercentage(any(ReportDto.class)))
                .thenReturn(0)
                .thenReturn(0);

        helper.prepareReportViewModel(model, report);

        assertThat(model.getAttribute("statusColor")).isEqualTo("red");
        assertThat(model.containsAttribute("remainingTimeToFirstRespond")).isFalse();
        assertThat(model.containsAttribute("remainingTimeToComplete")).isFalse();
        assertThat(model.getAttribute("timeToRespondProgress")).isEqualTo(0);
        assertThat(model.getAttribute("timeToResolveProgress")).isEqualTo(0);
        assertThat(model.getAttribute("timeToRespondColor")).isEqualTo("red");
        assertThat(model.getAttribute("timeToResolveColor")).isEqualTo("red");

        verify(reportService, never()).calculateRemainingTime(anyList());
    }
}