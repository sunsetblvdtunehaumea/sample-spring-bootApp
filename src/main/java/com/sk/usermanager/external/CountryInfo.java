package com.sk.usermanager.external;

/** What we show from the REST (World Bank) country lookup. */
public record CountryInfo(String isoCode, String name, String capital, String region, String incomeLevel) {
}
