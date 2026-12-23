package com.sk.usermanager.external;

import com.sk.usermanager.common.NotFoundException;
import com.sk.usermanager.common.UpstreamServiceException;
import com.sk.usermanager.external.soap.gen.CapitalCity;
import com.sk.usermanager.external.soap.gen.CapitalCityResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.oxm.XmlMappingException;
import org.springframework.stereotype.Component;
import org.springframework.ws.WebServiceException;
import org.springframework.ws.client.core.WebServiceTemplate;

/** Calls the public CountryInfoService SOAP service (free, no API key). */
@Component
public class CountrySoapClient {

    private static final Logger log = LoggerFactory.getLogger(CountrySoapClient.class);

    private final WebServiceTemplate template;

    public CountrySoapClient(WebServiceTemplate countryWebServiceTemplate) {
        this.template = countryWebServiceTemplate;
    }

    public String capitalCity(String isoCode) {
        CapitalCity request = new CapitalCity();
        request.setSCountryISOCode(isoCode);

        long start = System.currentTimeMillis();
        Object response;
        try {
            response = template.marshalSendAndReceive(request);
        } catch (WebServiceException | XmlMappingException e) {
            log.warn("SOAP call CapitalCity({}) failed after {} ms: {}", isoCode, elapsed(start), e.getMessage());
            throw new UpstreamServiceException("SOAP call failed", e);
        }
        log.info("SOAP call CapitalCity({}) took {} ms", isoCode, elapsed(start));

        if (!(response instanceof CapitalCityResponse typed) || typed.getCapitalCityResult() == null) {
            throw new UpstreamServiceException("Unexpected response from SOAP service");
        }
        String capital = typed.getCapitalCityResult().trim();
        // The service answers with a plain text message for an unknown code.
        if (capital.isEmpty() || capital.toLowerCase().startsWith("country not found")) {
            throw new NotFoundException("Country not found: " + isoCode);
        }
        return capital;
    }

    private static long elapsed(long start) {
        return System.currentTimeMillis() - start;
    }
}
