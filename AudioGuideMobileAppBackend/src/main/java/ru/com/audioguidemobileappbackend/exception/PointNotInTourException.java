package ru.com.audioguidemobileappbackend.exception;

public class PointNotInTourException extends RuntimeException {
    public PointNotInTourException(String message) {
        super(message);
    }
}
