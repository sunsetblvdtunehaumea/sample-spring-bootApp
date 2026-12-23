package com.sk.usermanager.external;

import com.sk.usermanager.common.NotFoundException;
import com.sk.usermanager.common.UpstreamServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Calls the public World Bank country API: GET /country/{iso2}?format=json (free, no API key). */
@Component
public class CountryRestClient {

    private static final Logger log = LoggerFactory.getLogger(CountryRestClient.class);

    private final RestClient restClient;

    public CountryRestClient(RestClient worldBankRestClient) {
        this.restClient = worldBankRestClient;
    }

    public CountryInfo findByIsoCode(String isoCode) {
        long start = System.currentTimeMillis();
        JsonNode body;
        try {
            body = restClient.get()
                    .uri("/country/{code}?format=json", isoCode)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            log.warn("REST call for country {} failed after {} ms: {}", isoCode, elapsed(start), e.getMessage());
            throw new UpstreamServiceException("World Bank API call failed", e);
        }
        log.info("REST call for country {} took {} ms", isoCode, elapsed(start));
        return parse(isoCode, body);
    }

    /**
     * The API answers [ {paging info}, [ {country} ] ] for a known code, and
     * [ {"message": [...]} ] (still HTTP 200) for an unknown one.
     */
    static CountryInfo parse(String isoCode, JsonNode body) {
        if (body == null || !body.isArray()) {
            throw new UpstreamServiceException("Unexpected response from World Bank API");
        }
        if (body.size() < 2 || !body.get(1).isArray() || body.get(1).isEmpty()) {
            throw new NotFoundException("Country not found: " + isoCode);
        }
        JsonNode country = body.get(1).get(0);
        return new CountryInfo(
                text(country, "iso2Code"),
                text(country, "name"),
                text(country, "capitalCity"),
                country.path("region").path("value").asString(""),
                country.path("incomeLevel").path("value").asString(""));
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asString("");
    }

    private static long elapsed(long start) {
        return System.currentTimeMillis() - start;
    }
}
