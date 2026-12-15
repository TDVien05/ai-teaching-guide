package com.aistudyguide.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** One weekly session. {@code weekday} is 1 (Monday) to 7 (Sunday). */
public record ScheduleRequest(
        @NotNull(message = "Thầy/cô hãy chọn thứ trong tuần.")
        @Min(value = 1, message = "Thứ trong tuần không hợp lệ.")
        @Max(value = 7, message = "Thứ trong tuần không hợp lệ.") Integer weekday,
        @NotNull(message = "Thầy/cô hãy nhập giờ bắt đầu.") LocalTime startTime,
        @NotNull(message = "Thầy/cô hãy nhập giờ kết thúc.") LocalTime endTime,
        @NotNull(message = "Thầy/cô hãy nhập ngày bắt đầu.") LocalDate startsOn,
        @NotNull(message = "Thầy/cô hãy nhập ngày kết thúc.") LocalDate endsOn,
        @Size(max = 100, message = "Phòng học hoặc đường dẫn tối đa 100 ký tự.") String room,
        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự.") String note) {
}
