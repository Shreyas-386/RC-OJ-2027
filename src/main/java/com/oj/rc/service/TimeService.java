
package com.oj.rc.service;

import com.oj.rc.dto.TimeResponse;
import com.oj.rc.entity.Event;
import com.oj.rc.exception.ApiException;
import com.oj.rc.repository.EventRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TimeService {

    private final EventRepository eventRepository;

    public TimeService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public TimeResponse getEventWithRemainingTime(Integer eventId) {

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        Map.of("message", "Event not found")
                ));

        Instant now = Instant.now();
        Instant endTime = event.getEndTime();

        Long remainingMs = null;
        String remainingTime;

        if (endTime == null) {
            remainingTime = "Not scheduled";
        } else {
            remainingMs = Duration.between(now, endTime).toMillis();
            remainingTime = formatRemainingTime(remainingMs);
        }

        return new TimeResponse(
                event.getId(),
                event.getName(),
                event.getStartTime(),
                event.getEndTime(),
                remainingMs,
                event.isActive(),
                remainingTime
        );
    }

    private String formatRemainingTime(long milliseconds) {

        if (milliseconds <= 0) {
            return "Event Ended";
        }

        long totalSeconds = milliseconds / 1000;

        long days = totalSeconds / 86400;
        long hours = (totalSeconds % 86400) / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        return days + "d " + hours + "h "
                + minutes + "m " + seconds + "s";
    }
}
