package dev.luigrocha.finance.invitation;

import java.time.Instant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface InvitationRepository extends JpaRepository<Invitation, Long> {

    List<Invitation> findBySpaceIdOrderByIdDesc(Long spaceId);

    Optional<Invitation> findByIdAndSpaceId(Long id, Long spaceId);

    List<Invitation> findBySpaceIdAndEmailAndStatus(Long spaceId, String email, InvitationStatus status);

    /**
     * The one query not scoped to a space, by design (ArchUnit exception, ADR 0013): the token is the capability.
     * It is a 256-bit secret that names exactly one invitation of one space; everything after works on that space.
     */
    Optional<Invitation> findByTokenHash(String tokenHash);

    /**
     * Also unscoped by design (ADR 0013): at sign-up the person is in no space yet. Only answers yes/no for one
     * verified email, so the allow-list lets invited people in without revealing anything about any space.
     */
    boolean existsByEmailAndStatusAndExpiresAtAfter(String email, InvitationStatus status, Instant now);

    /**
     * Single use, race-safe: only one concurrent caller turns PENDING into ACCEPTED (the row lock serialises them
     * and the second one no longer matches {@code status = 'PENDING'}). Returns the number of rows changed (0 or 1).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Invitation i set i.status = dev.luigrocha.finance.invitation.InvitationStatus.ACCEPTED,
                   i.acceptedBy = :userId, i.acceptedAt = :at, i.version = i.version + 1
            where i.id = :id and i.spaceId = :spaceId
              and i.status = dev.luigrocha.finance.invitation.InvitationStatus.PENDING and i.expiresAt > :at""")
    int acceptByIdAndSpaceId(@Param("id") Long id, @Param("spaceId") Long spaceId, @Param("userId") Long userId,
                             @Param("at") Instant at);
}
