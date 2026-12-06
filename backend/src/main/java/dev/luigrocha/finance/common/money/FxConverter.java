package dev.luigrocha.finance.common.money;

import dev.luigrocha.finance.common.config.AppProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Converts amounts between currencies (base: BRL) using the configured rate {@code app.fx.usd}. */
@Component
public class FxConverter {

    private final BigDecimal usdRate;

    @Autowired
    public FxConverter(AppProperties props) {
        this(props.fx().usd());
    }

    public FxConverter(BigDecimal usdRate) {
        this.usdRate = usdRate;
    }

    public BigDecimal usdRate() {
        return usdRate;
    }

    public BigDecimal toBase(BigDecimal amount, CurrencyCode currency) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal converted = currency == CurrencyCode.USD ? amount.multiply(usdRate) : amount;
        return converted.setScale(2, RoundingMode.HALF_UP);
    }

    /** Converts {@code amount} between any two supported currencies through the base currency (2 decimals). */
    public BigDecimal convert(BigDecimal amount, CurrencyCode from, CurrencyCode to) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        if (from == to) {
            return amount.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal base = from == CurrencyCode.USD ? amount.multiply(usdRate) : amount;
        BigDecimal converted = to == CurrencyCode.USD ? base.divide(usdRate, 2, RoundingMode.HALF_UP) : base;
        return converted.setScale(2, RoundingMode.HALF_UP);
    }
}
