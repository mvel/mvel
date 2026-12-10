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
             "var x = CurrencyOps.convert(eur(\"50\"), USD.INSTANCE, fx);");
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
             "var x = usd(\"100\").add(CurrencyOps.convert(eur(\"50\"), USD.INSTANCE, fx));");
    }

    @Test
    void sameCurrencyHashIsNoOp() {
        test(ctx -> ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*"),
             "var x = 50usd#usd;",
             "var x = usd(usd(\"50\"));");
    }

    @Test
    void currencyTagTakesPrecedenceOverRateModifier() {
        test(ctx -> {
                 ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(TestCollisionCurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(org.mvel3.units.rates.RateModifiers.class.getCanonicalName() + ".*");
                 ctx.addDeclaration("fx", ExchangeRateProvider.class);
             },
             "var x = 100usd#ph;",
             "var x = CurrencyOps.convert(usd(\"100\"), PH.INSTANCE, fx);");
    }

    @Test
    void rateModifierUsedWhenNoCurrencyAliasCollision() {
        test(ctx -> {
                 ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*");
                 ctx.addStaticImport(org.mvel3.units.rates.RateModifiers.class.getCanonicalName() + ".*");
             },
             "var x = 100usd#ph;",
             "var x = ph(usd(\"100\"));");
    }

    @Test
    void crossCurrencyAdditionWithoutConversionFails() {
        assertThatThrownBy(() ->
                                   test(ctx -> ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*"),
                                        "var x = 100usd + 50eur;",
                                        "")
                          ).hasMessageContaining("currencies");
    }

    @Test
    void crossCurrencySubtractionWithoutConversionFails() {
        assertThatThrownBy(() ->
                                   test(ctx -> ctx.addStaticImport(CurrencyUnits.class.getCanonicalName() + ".*"),
                                        "var x = 100usd - 50eur;",
                                        "")
                          ).hasMessageContaining("subtract");
    }


}
