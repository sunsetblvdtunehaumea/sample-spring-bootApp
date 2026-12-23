package com.sk.usermanager.external;

import com.sk.usermanager.common.BadRequestException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Demo endpoints that call the public REST and SOAP services. */
@RestController
@RequestMapping("/api/external")
public class ExternalController {

    private static final Pattern ISO2 = Pattern.compile("^[A-Za-z]{2}$");

    private final CountryRestClient restClient;
    private final CountrySoapClient soapClient;

    public ExternalController(CountryRestClient restClient, CountrySoapClient soapClient) {
        this.restClient = restClient;
        this.soapClient = soapClient;
    }

    @GetMapping("/rest/country")
    public CountryInfo restCountry(@RequestParam(required = false) String code) {
        return restClient.findByIsoCode(isoCode(code));
    }

    @GetMapping("/soap/country")
    public Map<String, String> soapCountry(@RequestParam(required = false) String code) {
        String iso = isoCode(code);
        return Map.of("isoCode", iso, "capital", soapClient.capitalCity(iso));
    }

    /** Validates before any outbound call is made. */
    static String isoCode(String code) {
        if (code == null || !ISO2.matcher(code.trim()).matches()) {
            throw new BadRequestException("Country code must be exactly two letters, for example IN");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
