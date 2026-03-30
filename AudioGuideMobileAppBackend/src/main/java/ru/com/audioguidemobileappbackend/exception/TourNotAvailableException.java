package ru.com.audioguidemobileappbackend.exception;

public class TourNotAvailableException extends RuntimeException {
    public TourNotAvailableException(String message) {
        super(message);
    }
}
