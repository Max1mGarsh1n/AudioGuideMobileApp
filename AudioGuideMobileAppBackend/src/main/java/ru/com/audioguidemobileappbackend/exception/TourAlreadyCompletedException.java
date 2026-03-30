package ru.com.audioguidemobileappbackend.exception;

public class TourAlreadyCompletedException extends RuntimeException {
    public TourAlreadyCompletedException(String message) {
        super(message);
    }
}
