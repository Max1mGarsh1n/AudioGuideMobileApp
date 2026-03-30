package ru.com.audioguidemobileappbackend.storage.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class DeleteTempFilesRequest {
    @NotEmpty
    private List<String> urls;
}
