package dev.luigrocha.finance.invitation;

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

    /** Pending invitations a member sent in a space: re-checked when that member is demoted or removed (N2). */
    List<Invitation> findBySpaceIdAndCreatedByAndStatus(Long spaceId, Long createdBy, InvitationStatus status);

    /** Invitations created in a space since a moment: the daily cap per space (security review 2, N4). */
    long countBySpaceIdAndCreatedAtAfter(Long spaceId, Instant since);

    /**
     * Unscoped by design (ArchUnit exception, ADR 0013): the daily cap per inviting user counts the caller's own
     * invitations in every space (security review 2, N4). Returns only a number about the caller.
     */
    long countByCreatedByAndCreatedAtAfter(Long createdBy, Instant since);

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
