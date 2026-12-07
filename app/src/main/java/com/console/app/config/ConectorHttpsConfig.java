package com.console.app.config;

import org.apache.catalina.Context;
import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.descriptor.web.SecurityCollection;
import org.apache.tomcat.util.descriptor.web.SecurityConstraint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Com SERVER_SSL_ENABLED=true o painel atende em HTTPS (server.port, 8443) e abre um segundo
 * conector HTTP (app.http.redirect-port, 8080) que só responde com redirecionamento para HTTPS.
 * Assim os endereços antigos (http://192.168.56.10:8080) continuam funcionando sem trafegar
 * senha ou cookie de sessão em texto claro.
 */
@Configuration
public class ConectorHttpsConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> redirecionarHttp(
            @Value("${server.ssl.enabled:false}") boolean ssl,
            @Value("${app.http.redirect-port:0}") int portaHttp,
            @Value("${server.port:8443}") int portaHttps) {
        return factory -> {
            if (!ssl || portaHttp <= 0) return;
            Connector http = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
            http.setScheme("http");
            http.setPort(portaHttp);
            http.setSecure(false);
            http.setRedirectPort(portaHttps);
            factory.addAdditionalTomcatConnectors(http);
            factory.addContextCustomizers((Context ctx) -> {
                SecurityConstraint restricao = new SecurityConstraint();
                restricao.setUserConstraint("CONFIDENTIAL");
                SecurityCollection tudo = new SecurityCollection();
                tudo.addPattern("/*");
                restricao.addCollection(tudo);
                ctx.addConstraint(restricao);
            });
        };
    }
}
