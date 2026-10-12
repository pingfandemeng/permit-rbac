package com.company.permit.monitor;

import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class LogQueryTimes {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private LogQueryTimes() {
    }

    public static LocalDateTime start(String text) {
        return parse(text, false);
    }

    public static LocalDateTime end(String text) {
        return parse(text, true);
    }

    public static String format(LocalDateTime time) {
        return time == null ? "" : FMT.format(time);
    }

    private static LocalDateTime parse(String text, boolean endOfDay) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String value = text.trim();
        if (value.length() == 10) {
            value = value + (endOfDay ? " 23:59:59" : " 00:00:00");
        }
        return LocalDateTime.parse(value, FMT);
    }
}
