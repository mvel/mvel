package org.mvel3.units.currency;

import org.junit.jupiter.api.Test;
import org.mvel3.TranspilerTest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrencyTranspilerTest implements TranspilerTest {

    @Test
    void sameCurrencyAddition() {
        test(ctx -> ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*"),
             "var x = 100usd + 50usd;",
             "var x = usd(\"100\").add(usd(\"50\"));");
    }

    @Test
    void crossCurrencyHashConversion() {
        test(ctx -> {
                 ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addDeclaration("fx", ExchangeRateProvider.class);
             },
             "var x = 50eur#usd;",
             "var x = org.mvel3.units.currency.CurrencyOps.convert(eur(\"50\"), org.mvel3.units.currency.USD.INSTANCE, fx);");
    }

    @Test
    void crossCurrencyHashWithoutProviderFails() {
        assertThatThrownBy(() ->
            test(ctx -> ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*"),
                 "var x = 50eur#usd;",
                 "")
        ).hasMessageContaining("ExchangeRateProvider");
    }

    @Test
    void crossCurrencyWithExplicitConversion() {
        test(ctx -> {
                 ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addDeclaration("fx", ExchangeRateProvider.class);
             },
             "var x = 100usd + 50eur#usd;",
             "var x = usd(\"100\") + org.mvel3.units.currency.CurrencyOps.convert(eur(\"50\"), org.mvel3.units.currency.USD.INSTANCE, fx);");
    }

    @Test
    void sameCurrencyHashGeneratesConvert() {
        test(ctx -> {
                 ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addDeclaration("fx", ExchangeRateProvider.class);
             },
             "var x = 50usd#usd;",
             "var x = org.mvel3.units.currency.CurrencyOps.convert(usd(\"50\"), org.mvel3.units.currency.USD.INSTANCE, fx);");
    }
}
