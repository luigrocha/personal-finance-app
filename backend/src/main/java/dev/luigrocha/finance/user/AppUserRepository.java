package dev.luigrocha.finance.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByGoogleSub(String googleSub);

    Optional<AppUser> findFirstByEmailIgnoreCaseOrderByIdAsc(String email);

    List<AppUser> findByEmailIgnoreCase(String email);
}
