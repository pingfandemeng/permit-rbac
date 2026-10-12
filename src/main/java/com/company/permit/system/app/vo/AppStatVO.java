package com.company.permit.system.app.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AppStatVO {
    private String date;
    private long calls;
    private long limited;
}
