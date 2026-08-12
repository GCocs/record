package com.skala.record.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
@AllArgsConstructor
public class RecordResponseDto {
    private String status;
    private String aiFeedback;
}