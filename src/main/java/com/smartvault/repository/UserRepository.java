package com.smartvault.repository;

import com.smartvault.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByUserUuid(String userUuid);
    boolean existsByEmailIgnoreCase(String email);
    long countByActiveTrue();
    long countByActiveFalse();

    @Query("""
        SELECT u FROM User u
        WHERE (:query IS NULL OR :query = ''
               OR LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%')))
          AND (:active IS NULL OR u.active = :active)
        """)
    Page<User> searchUsers(@Param("query") String query,
                           @Param("active") Boolean active,
                           Pageable pageable);
}
