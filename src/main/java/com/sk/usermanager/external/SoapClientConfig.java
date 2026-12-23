package com.sk.usermanager.external;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.JdkHttpClientMessageSender;

import java.net.http.HttpClient;

@Configuration
public class SoapClientConfig {

    private static final String GENERATED_PACKAGE = "com.sk.usermanager.external.soap.gen";

    @Bean
    Jaxb2Marshaller countryMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(GENERATED_PACKAGE);
        return marshaller;
    }

    /** WebServiceTemplate for the public SOAP service, with explicit connect and request timeouts. */
    @Bean
    WebServiceTemplate countryWebServiceTemplate(Jaxb2Marshaller countryMarshaller, ExternalProperties props) {
        JdkHttpClientMessageSender sender = new JdkHttpClientMessageSender(HttpClient.newHttpClient());
        sender.setConnectionTimeout(props.soap().connectTimeout());
        sender.setRequestTimeout(props.soap().readTimeout());

        WebServiceTemplate template = new WebServiceTemplate();
        template.setMarshaller(countryMarshaller);
        template.setUnmarshaller(countryMarshaller);
        template.setDefaultUri(props.soap().uri());
        template.setMessageSender(sender);
        return template;
    }
}
