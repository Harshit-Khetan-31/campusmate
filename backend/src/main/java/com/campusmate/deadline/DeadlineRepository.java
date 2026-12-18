package com.campusmate.deadline;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeadlineRepository extends JpaRepository<Deadline, Long> {
    List<Deadline> findByUserIdOrderByDueDate(Long userId);
    Optional<Deadline> findByIdAndUserId(Long id, Long userId);
    void deleteByUserId(Long userId);
}
