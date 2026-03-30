package ru.com.audioguidemobileappbackend.user.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserStatsDto {
    private Long createdToursCount;
    private Long completedToursCount;
    private Long favoriteToursCount;
}
