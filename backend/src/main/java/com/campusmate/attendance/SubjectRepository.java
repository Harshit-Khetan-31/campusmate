package com.campusmate.attendance;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    List<Subject> findByUserIdOrderByCode(Long userId);
    Optional<Subject> findByUserIdAndCode(Long userId, String code);
    List<Subject> findByUserIdAndComponentOf(Long userId, String componentOf);
    void deleteByUserId(Long userId);
}
