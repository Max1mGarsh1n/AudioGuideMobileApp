package ru.com.audioguidemobileappbackend.exception;

import lombok.Getter;

@Getter
public class ActiveTourAlreadyExistsException extends RuntimeException {
    private final Long existingActiveTourId;
    private final Long existingTourId;

    public ActiveTourAlreadyExistsException(Long activeTourId, Long tourId) {
        super("You already have an active tour. Please complete it first.");
        this.existingActiveTourId = activeTourId;
        this.existingTourId = tourId;
    }
}
