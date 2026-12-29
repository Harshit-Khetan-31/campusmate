package com.campusmate.user;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);

    @Query("select u.tokenVersion from User u where u.id = :id")
    Optional<Integer> findTokenVersion(@Param("id") long id);

    /** One UPDATE in the database, so two requests at the same moment cannot undo each other. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.tokenVersion = u.tokenVersion + 1 where u.id = :id")
    int raiseTokenVersion(@Param("id") long id);

    /** Every table with student data points at users with ON DELETE CASCADE, so the database removes all of it. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from User u where u.id = :id")
    int deleteAccount(@Param("id") long id);

    @Modifying
    @Query(value = "DELETE FROM users WHERE email LIKE '%@demo.campusmate.local' AND created_at < :before", nativeQuery = true)
    int deleteDemoUsersCreatedBefore(@Param("before") Instant before);
}
