package com.sk.usermanager.external;

import com.github.tomakehurst.wiremock.http.Fault;
import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Failure modes of the REST and SOAP clients beyond the basic cases. */
class ExternalNegativeTest extends IntegrationTestBase {

    private static final String SOAP_NS = "http://www.oorsprong.org/websamples.countryinfo";

    private void restStub(com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder response) {
        wireMock.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo("/v2/country/IN"))
                .willReturn(response));
    }

    private void soapStub(com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder response) {
        wireMock.stubFor(post(urlPathEqualTo("/soap")).willReturn(response));
    }

    private void expectRestBadGateway() throws Exception {
        mvc.perform(get("/api/external/rest/country").param("code", "IN"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Service unavailable, please try again"));
    }

    private void expectSoapBadGateway() throws Exception {
        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Service unavailable, please try again"));
    }

    // ---- REST ----

    @Test
    void restUpstreamReturnsHtmlInsteadOfJson() throws Exception {
        restStub(aResponse().withHeader("Content-Type", "text/html").withBody("<html>Maintenance</html>"));
        expectRestBadGateway();
    }

    @Test
    void restUpstreamReturnsBrokenJson() throws Exception {
        restStub(aResponse().withHeader("Content-Type", "application/json").withBody("[{\"oops\":"));
        expectRestBadGateway();
    }

    @Test
    void restUpstreamReturnsEmptyBody() throws Exception {
        restStub(aResponse().withHeader("Content-Type", "application/json").withBody(""));
        expectRestBadGateway();
    }

    @Test
    void restUpstreamReturnsJsonOfTheWrongShape() throws Exception {
        restStub(aResponse().withHeader("Content-Type", "application/json").withBody("{\"unexpected\":true}"));
        expectRestBadGateway();
    }

    @Test
    void restUpstreamReturns404Or429() throws Exception {
        restStub(aResponse().withStatus(404));
        expectRestBadGateway();
        restStub(aResponse().withStatus(429));
        expectRestBadGateway();
    }

    @Test
    void restConnectionDropsOrResponseIsGarbage() throws Exception {
        restStub(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        expectRestBadGateway();
        restStub(aResponse().withFault(Fault.EMPTY_RESPONSE));
        expectRestBadGateway();
        restStub(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK));
        expectRestBadGateway();
    }

    @Test
    void restCountryWithMissingFieldsStillParses() throws Exception {
        restStub(aResponse().withHeader("Content-Type", "application/json")
                .withBody("[{\"page\":1},[{\"iso2Code\":\"IN\",\"name\":\"India\"}]]"));
        mvc.perform(get("/api/external/rest/country").param("code", "IN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("India"))
                .andExpect(jsonPath("$.capital").value(""));
    }

    // ---- SOAP ----

    @Test
    void soapUpstreamReturnsNonXml() throws Exception {
        soapStub(aResponse().withHeader("Content-Type", "text/xml").withBody("this is not xml"));
        expectSoapBadGateway();
    }

    @Test
    void soapUpstreamReturnsHtmlErrorPage() throws Exception {
        soapStub(aResponse().withHeader("Content-Type", "text/html").withBody("<html>Bad gateway</html>"));
        expectSoapBadGateway();
    }

    @Test
    void soapEnvelopeWithEmptyBody() throws Exception {
        soapStub(aResponse().withHeader("Content-Type", "text/xml; charset=utf-8").withBody(
                "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body/></soap:Envelope>"));
        expectSoapBadGateway();
    }

    @Test
    void soapEnvelopeWithAnUnexpectedElement() throws Exception {
        soapStub(aResponse().withHeader("Content-Type", "text/xml; charset=utf-8").withBody(
                "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                        + "<m:Surprise xmlns:m=\"" + SOAP_NS + "\"/></soap:Body></soap:Envelope>"));
        expectSoapBadGateway();
    }

    @Test
    void soapEmptyCapitalIsTreatedAsNotFound() throws Exception {
        soapStub(aResponse().withHeader("Content-Type", "text/xml; charset=utf-8").withBody(
                "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                        + "<m:CapitalCityResponse xmlns:m=\"" + SOAP_NS + "\"><m:CapitalCityResult/>"
                        + "</m:CapitalCityResponse></soap:Body></soap:Envelope>"));
        mvc.perform(get("/api/external/soap/country").param("code", "IN"))
                .andExpect(status().isNotFound());
    }

    @Test
    void soapConnectionDropsOrResponseIsGarbage() throws Exception {
        soapStub(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        expectSoapBadGateway();
        soapStub(aResponse().withFault(Fault.EMPTY_RESPONSE));
        expectSoapBadGateway();
        soapStub(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK));
        expectSoapBadGateway();
    }

    @Test
    void soapUpstreamReturns404() throws Exception {
        soapStub(aResponse().withStatus(404));
        expectSoapBadGateway();
    }
}
