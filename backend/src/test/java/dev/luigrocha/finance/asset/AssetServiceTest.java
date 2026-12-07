package dev.luigrocha.finance.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssetServiceTest {

    private static final Clock DEC_4_2026 = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);

    private final AssetRepository repository = mock(AssetRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);
    private AssetService service;

    @BeforeEach
    void setUp() {
        service = new AssetService(repository, currentSpace, currentUser, DEC_4_2026);
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createStampsUpdatedAtFromTheClockAndScopesToTheUser() {
        AssetDto dto = service.create(new AssetRequest("  Fund  ", AssetType.CASH, CurrencyCode.BRL,
                new BigDecimal("100.00"), Liquidity.HIGH));

        assertThat(dto.name()).isEqualTo("Fund");
        assertThat(dto.updatedAt()).isEqualTo(LocalDate.of(2026, 12, 4));
    }

    @Test
    void updateRefreshesUpdatedAt() {
        Asset existing = new Asset(1L, 1L, "Old", AssetType.SAVINGS, CurrencyCode.BRL, BigDecimal.TEN, Liquidity.MEDIUM,
                LocalDate.of(2026, 1, 1));
        when(repository.findByIdAndSpaceId(7L, 1L)).thenReturn(Optional.of(existing));

        AssetDto dto = service.update(7L, new AssetRequest("New", AssetType.INVESTMENT, CurrencyCode.USD,
                new BigDecimal("50.00"), Liquidity.LOW));

        assertThat(dto.type()).isEqualTo(AssetType.INVESTMENT);
        assertThat(dto.value()).isEqualByComparingTo("50.00");
        assertThat(dto.updatedAt()).isEqualTo(LocalDate.of(2026, 12, 4));
    }

    @Test
    void assetsOfOtherUsersAreNotFound() {
        when(repository.findByIdAndSpaceId(7L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(NotFoundException.class)
                .hasMessage("Asset 7 not found");
    }
}
