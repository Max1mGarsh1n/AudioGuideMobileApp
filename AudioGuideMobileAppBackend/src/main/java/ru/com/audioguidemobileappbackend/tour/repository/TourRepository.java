package ru.com.audioguidemobileappbackend.tour.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.tour.entity.Tour;

import java.util.List;

/**
 * Repository для Tours
 *
 * Важно: метод incrementViewsCount использует native SQL для атомарного обновления
 * это предотвращает race conditions при одновременных просмотрах тура
 */
@Repository
public interface TourRepository extends JpaRepository<Tour, Long> {

    /**
     * Поиск активных и публичных туров по городу
     */
    Page<Tour> findByIsActiveTrueAndIsPublicTrueAndCityContainingIgnoreCase(
            String city,
            Pageable pageable
    );

    /**
     * Поиск активных и публичных туров (без фильтра по городу)
     */
    Page<Tour> findByIsActiveTrueAndIsPublicTrue(Pageable pageable);

    /**
     * Поиск туров по названию или описанию
     */
    @Query("SELECT t FROM Tour t WHERE " +
            "(LOWER(t.titleRu) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(t.descriptionRu) LIKE LOWER(CONCAT('%', :query, '%'))) " +
            "AND t.isActive = true AND t.isPublic = true")
    Page<Tour> searchByTitleOrDescription(@Param("query") String query, Pageable pageable);

    /**
     * Комбинированный поиск с фильтром по названию и городу
     */
    @Query("SELECT t FROM Tour t WHERE " +
            "(LOWER(t.titleRu) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(t.descriptionRu) LIKE LOWER(CONCAT('%', :query, '%'))) " +
            "AND LOWER(t.city) LIKE LOWER(CONCAT('%', :city, '%')) " +
            "AND t.isActive = true AND t.isPublic = true")
    Page<Tour> searchWithFilters(
            @Param("query") String query,
            @Param("city") String city,
            Pageable pageable
    );

    /**
     * Атомарный инкремент счётчика просмотров
     *
     * ВАЖНО: это предотвращает race conditions!
     * Вместо:
     *   tour.setViewsCount(tour.getViewsCount() + 1);
     *   save(tour);
     *
     * Используем native SQL UPDATE с инкрементом
     *
     * @param tourId ID тура
     * @return количество обновлённых записей (всегда 1)
     */
    @Modifying
    @Query(value = "UPDATE tours SET views_count = views_count + 1, updated_at = CURRENT_TIMESTAMP WHERE id = :tourId",
            nativeQuery = true)
    int incrementViewsCount(@Param("tourId") Long tourId);

    long countByCreatorId(Long creatorId);

    /**
     * ✓ ДОБАВЛЕНО: Поиск всех туров пользователя (созданных им)
     * Используется в методе getMyTours()
     *
     * @param creatorId ID пользователя (создателя тура)
     * @return список всех туров этого пользователя
     */
    List<Tour> findByCreatorId(Long creatorId);

    /**
     * ✓ ДОБАВЛЕНО: Поиск активных туров пользователя с пагинацией
     *
     * @param creatorId ID пользователя
     * @param pageable пагинация и сортировка
     * @return страница туров
     */
    Page<Tour> findByCreatorIdAndIsActiveTrue(Long creatorId, Pageable pageable);
}