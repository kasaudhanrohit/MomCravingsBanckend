package com.momcravings.api.otp;

import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface OtpRepository extends JpaRepository<OtpVerification, String> {

    Optional<OtpVerification> findByPurposeAndChannelAndDestination(OtpVerification.Purpose purpose,
                                                                     OtpVerification.Channel channel, String destination);

    /** Locks the row so two simultaneous guesses can't both use the same remaining attempt. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from OtpVerification v where v.id = ?1")
    Optional<OtpVerification> lockById(String id);

    @Modifying
    @Query("delete from OtpVerification v where v.expiresAt < ?1")
    int deleteExpired(Instant now);
}
