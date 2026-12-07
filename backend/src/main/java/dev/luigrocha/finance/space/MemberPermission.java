package dev.luigrocha.finance.space;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A per-section override of a member's role default (ADR 0011); unique per member and section. */
@Entity
@Table(name = "member_permission")
class MemberPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Section section;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_level", nullable = false)
    private AccessLevel level;

    protected MemberPermission() {
    }

    MemberPermission(Long memberId, Section section, AccessLevel level) {
        this.memberId = memberId;
        this.section = section;
        this.level = level;
    }

    Long getMemberId() {
        return memberId;
    }

    Section getSection() {
        return section;
    }

    AccessLevel getLevel() {
        return level;
    }
}
