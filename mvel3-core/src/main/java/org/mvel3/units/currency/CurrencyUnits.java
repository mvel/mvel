package org.mvel3.units.currency;

import org.mvel3.units.Quantity;

public class CurrencyUnits {
    public static Quantity<Currency> usd(String v) { return Quantity.of(v, USD.INSTANCE); }
    public static Quantity<Currency> eur(String v) { return Quantity.of(v, EUR.INSTANCE); }
    public static Quantity<Currency> gbp(String v) { return Quantity.of(v, GBP.INSTANCE); }
    public static Quantity<Currency> jpy(String v) { return Quantity.of(v, JPY.INSTANCE); }
    public static Quantity<Currency> chf(String v) { return Quantity.of(v, CHF.INSTANCE); }
    public static Quantity<Currency> cad(String v) { return Quantity.of(v, CAD.INSTANCE); }
    public static Quantity<Currency> aud(String v) { return Quantity.of(v, AUD.INSTANCE); }
    public static Quantity<Currency> cny(String v) { return Quantity.of(v, CNY.INSTANCE); }
    public static Quantity<Currency> krw(String v) { return Quantity.of(v, KRW.INSTANCE); }
    public static Quantity<Currency> inr(String v) { return Quantity.of(v, INR.INSTANCE); }
    public static Quantity<Currency> brl(String v) { return Quantity.of(v, BRL.INSTANCE); }
    public static Quantity<Currency> mxn(String v) { return Quantity.of(v, MXN.INSTANCE); }
    public static Quantity<Currency> sgd(String v) { return Quantity.of(v, SGD.INSTANCE); }
    public static Quantity<Currency> hkd(String v) { return Quantity.of(v, HKD.INSTANCE); }
    public static Quantity<Currency> sek(String v) { return Quantity.of(v, SEK.INSTANCE); }
    public static Quantity<Currency> nok(String v) { return Quantity.of(v, NOK.INSTANCE); }
    public static Quantity<Currency> nzd(String v) { return Quantity.of(v, NZD.INSTANCE); }
}
