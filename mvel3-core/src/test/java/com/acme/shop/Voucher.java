package com.acme.shop;

/** Inherits from types that are not public. */
public class Voucher extends HiddenBase implements HiddenDefaults {}

class HiddenBase {
    public String code = "X";

    public int getAmount() {
        return 5;
    }
}

interface HiddenDefaults {
    default int getDays() {
        return 30;
    }
}
