package com.campusmate.user;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);

    @Modifying
    @Query(value = "DELETE FROM users WHERE email LIKE '%@demo.campusmate.local' AND created_at < :before", nativeQuery = true)
    int deleteDemoUsersCreatedBefore(@org.springframework.data.repository.query.Param("before") Instant before);
}
