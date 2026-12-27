package com.dhandhawala.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface OtpCodeRepository extends JpaRepository<OtpCodeEntity, UUID> {

    Optional<OtpCodeEntity> findFirstByEmailOrderByCreatedAtDesc(String email);

    @Transactional
    void deleteByEmail(String email);
}
