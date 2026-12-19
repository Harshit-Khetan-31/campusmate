package com.campusmate.gpa;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradingSchemeRepository extends JpaRepository<GradingScheme, Long> {
    Optional<GradingScheme> findByUserId(Long userId);
    void deleteByUserId(Long userId);
}
