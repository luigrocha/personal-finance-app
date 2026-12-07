package dev.luigrocha.finance.space;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An account a member with {@link AccountScope#SELECTED} may see. */
@Entity
@Table(name = "member_account")
class MemberAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    protected MemberAccount() {
    }

    MemberAccount(Long memberId, Long accountId) {
        this.memberId = memberId;
        this.accountId = accountId;
    }

    Long getMemberId() {
        return memberId;
    }

    Long getAccountId() {
        return accountId;
    }
}
