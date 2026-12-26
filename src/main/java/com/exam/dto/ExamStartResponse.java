package com.exam.dto;

import com.exam.entity.Question;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ExamStartResponse {
    private Long recordId;
    private String paperTitle;
    private Integer duration;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private List<Question> questions;
}
