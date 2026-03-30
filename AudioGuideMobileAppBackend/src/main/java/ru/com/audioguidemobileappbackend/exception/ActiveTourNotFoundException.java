package ru.com.audioguidemobileappbackend.exception;

public class ActiveTourNotFoundException extends RuntimeException {
    public ActiveTourNotFoundException(Long id) {
        super("Active tour not found with id: " + id);
    }
}
