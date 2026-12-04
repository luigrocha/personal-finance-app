package dev.luigrocha.finance.common.money;

import dev.luigrocha.finance.common.config.AppProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Converts amounts into the base currency (BRL) using the configured rate {@code app.fx.usd}. */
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
}
