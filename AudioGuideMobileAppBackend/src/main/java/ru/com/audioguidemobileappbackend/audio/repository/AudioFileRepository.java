package ru.com.audioguidemobileappbackend.audio.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.audio.entity.AudioFile;

import java.util.List;
import java.util.Optional;

@Repository
public interface AudioFileRepository extends JpaRepository<AudioFile, Long> {

    Optional<AudioFile> findByTourPointIdAndLanguage(Long tourPointId, String language);

    List<AudioFile> findByTourPointId(Long tourPointId);

    @Query("SELECT a FROM AudioFile a WHERE a.status = 'pending' ORDER BY a.createdAt ASC")
    List<AudioFile> findPendingAudioFiles();

    boolean existsByTourPointIdAndLanguage(Long tourPointId, String language);
}
