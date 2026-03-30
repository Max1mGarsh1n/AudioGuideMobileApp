package ru.com.audioguidemobileappbackend.tour.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO для параметров поиска туров
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TourSearchRequest {

    /**
     * Поисковый запрос (по названию и описанию)
     */
    private String query;

    /**
     * Фильтр по городу
     */
    private String city;

    /**
     * Тип сортировки
     * Возможные значения: recent, popular, views, distance, duration
     */
    @Builder.Default
    private String sortBy = "recent";

    /**
     * Номер страницы (с 0)
     */
    @Builder.Default
    private int page = 0;

    /**
     * Размер страницы
     */
    @Builder.Default
    private int size = 20;
}