package com.sk.usermanager.external;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** REST client tests, through the whole stack, with WireMock as the World Bank API. */
class CountryRestClientTest extends IntegrationTestBase {

    private static final String INDIA = """
            [{"page":1,"pages":1,"per_page":"50","total":1},
             [{"id":"IND","iso2Code":"IN","name":"India","region":{"id":"SAS","value":"South Asia"},
               "incomeLevel":{"id":"LMC","value":"Lower middle income"},"capitalCity":"New Delhi"}]]""";

    private static final String UNKNOWN = """
            [{"message":[{"id":"120","key":"Invalid value","value":"The provided parameter value is not valid"}]}]""";

    @Test
    void e1_successfulLookupIsParsed() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v2/country/IN"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(INDIA)));

        mvc.perform(get("/api/external/rest/country").param("code", "in"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isoCode").value("IN"))
                .andExpect(jsonPath("$.name").value("India"))
                .andExpect(jsonPath("$.capital").value("New Delhi"))
                .andExpect(jsonPath("$.region").value("South Asia"))
                .andExpect(jsonPath("$.incomeLevel").value("Lower middle income"));
    }

    @Test
    void e2_unknownCountryIsA404NotA500() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v2/country/ZZ"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(UNKNOWN)));

        mvc.perform(get("/api/external/rest/country").param("code", "ZZ"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Country not found: ZZ"));
    }

    @Test
    void e3_upstream500Becomes502() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v2/country/IN")).willReturn(aResponse().withStatus(500)));

        mvc.perform(get("/api/external/rest/country").param("code", "IN"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Service unavailable, please try again"));
    }

    @Test
    void e4_slowUpstreamTimesOutAndBecomes502() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v2/country/IN"))
                .willReturn(aResponse().withBody(INDIA).withFixedDelay(3000)));

        long start = System.currentTimeMillis();
        mvc.perform(get("/api/external/rest/country").param("code", "IN"))
                .andExpect(status().isBadGateway());
        org.assertj.core.api.Assertions.assertThat(System.currentTimeMillis() - start).isLessThan(2900);
    }

    @Test
    void e5_invalidCodeIs400AndNoOutboundCall() throws Exception {
        mvc.perform(get("/api/external/rest/country").param("code", "INDIA"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("exactly two letters")));
        mvc.perform(get("/api/external/rest/country")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/external/rest/country").param("code", "1!")).andExpect(status().isBadRequest());

        wireMock.verify(0, getRequestedFor(urlPathEqualTo("/v2/country/INDIA")));
        org.assertj.core.api.Assertions.assertThat(wireMock.getAllServeEvents()).isEmpty();
    }
}
