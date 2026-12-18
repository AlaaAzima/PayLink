package com.example.paylink.BillerIntegration.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "paylink.biller-integration")
public class BillerIntegrationProperties {
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration requestTimeout = Duration.ofSeconds(10);
    private String callbackBaseUrl = "http://localhost:8080";
    private List<Duration> retryDelays = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));
    private final Endpoint electroco = new Endpoint("http://localhost:8091");
    private final Endpoint aquaco = new Endpoint("http://localhost:8092");
    private final Endpoint topupnet = new Endpoint("http://localhost:8093");

    public Duration getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(Duration value) { connectTimeout = value; }
    public Duration getRequestTimeout() { return requestTimeout; }
    public void setRequestTimeout(Duration value) { requestTimeout = value; }
    public String getCallbackBaseUrl() { return callbackBaseUrl; }
    public void setCallbackBaseUrl(String value) { callbackBaseUrl = value; }
    public List<Duration> getRetryDelays() { return retryDelays; }
    public void setRetryDelays(List<Duration> value) { retryDelays = value; }
    public Endpoint getElectroco() { return electroco; }
    public Endpoint getAquaco() { return aquaco; }
    public Endpoint getTopupnet() { return topupnet; }

    public static class Endpoint {
        private String baseUrl;
        private String signingSecret = "electroco-v2-shared-secret";
        public Endpoint(String baseUrl) { this.baseUrl = baseUrl; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String value) { baseUrl = value; }
        public String getSigningSecret() { return signingSecret; }
        public void setSigningSecret(String value) { signingSecret = value; }
    }
}
