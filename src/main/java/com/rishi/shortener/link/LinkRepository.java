package com.rishi.shortener.link;

import java.util.Optional;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface LinkRepository extends JpaRepository<Link, Long> {

    Optional<Link> findByCode(String code);

    boolean existsByCode(String code);

    // Incremented in the database so that simultaneous clicks are not lost.
    @Transactional
    @Modifying
    @Query("update Link l set l.clickCount = l.clickCount + 1, l.lastAccessedAt = :at where l.code = :code")
    void recordClick(@Param("code") String code, @Param("at") Instant at);
}
