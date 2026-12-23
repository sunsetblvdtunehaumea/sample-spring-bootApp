package com.sk.usermanager.external;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** SOAP client tests, through the whole stack, with WireMock as the CountryInfoService. */
class CountrySoapClientTest extends IntegrationTestBase {

    private static final String NS = "http://www.oorsprong.org/websamples.countryinfo";

    private static String envelope(String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                + body + "</soap:Body></soap:Envelope>";
    }

    private static String capitalResponse(String capital) {
        return envelope("<m:CapitalCityResponse xmlns:m=\"" + NS + "\"><m:CapitalCityResult>" + capital
                + "</m:CapitalCityResult></m:CapitalCityResponse>");
    }

    private void stubOk(String capital) {
        wireMock.stubFor(post(urlPathEqualTo("/soap")).willReturn(aResponse()
                .withHeader("Content-Type", "text/xml; charset=utf-8").withBody(capitalResponse(capital))));
    }

    @Test
    void s1_validResponseReturnsCapital() throws Exception {
        stubOk("New Delhi");

        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capital").value("New Delhi"))
                .andExpect(jsonPath("$.isoCode").value("IN"));
    }

    @Test
    void s2_requestContainsCodeAndSoapAction() throws Exception {
        stubOk("New Delhi");

        mvc.perform(get("/api/external/soap/country").param("code", "in")).andExpect(status().isOk());

        wireMock.verify(1, postRequestedFor(urlPathEqualTo("/soap"))
                .withRequestBody(containing("CapitalCity"))
                .withRequestBody(containing("sCountryISOCode>IN<"))
                .withRequestBody(containing(NS))
                .withHeader("SOAPAction", equalTo("\"\"")));
    }

    @Test
    void s3_soapFaultBecomes502() throws Exception {
        String fault = envelope("<soap:Fault><faultcode>soap:Server</faultcode>"
                + "<faultstring>Boom</faultstring></soap:Fault>");
        wireMock.stubFor(post(urlPathEqualTo("/soap")).willReturn(aResponse()
                .withStatus(500).withHeader("Content-Type", "text/xml; charset=utf-8").withBody(fault)));

        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Service unavailable, please try again"));
    }

    @Test
    void s4_http503BecomesBadGateway() throws Exception {
        wireMock.stubFor(post(urlPathEqualTo("/soap")).willReturn(aResponse().withStatus(503)));

        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void s5_slowResponseTimesOutAndBecomes502() throws Exception {
        wireMock.stubFor(post(urlPathEqualTo("/soap")).willReturn(aResponse()
                .withHeader("Content-Type", "text/xml; charset=utf-8")
                .withBody(capitalResponse("New Delhi")).withFixedDelay(3000)));

        long start = System.currentTimeMillis();
        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isBadGateway());
        org.assertj.core.api.Assertions.assertThat(System.currentTimeMillis() - start).isLessThan(2900);
    }

    @Test
    void s6_invalidCodeIs400AndNoOutboundCall() throws Exception {
        mvc.perform(get("/api/external/soap/country").param("code", "INDIA")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/external/soap/country").param("code", "1")).andExpect(status().isBadRequest());

        org.assertj.core.api.Assertions.assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void unknownCountryMessageBecomes404() throws Exception {
        stubOk("Country not found in the database");

        mvc.perform(get("/api/external/soap/country").param("code", "ZZ"))
                .andExpect(status().isNotFound());
    }
}
