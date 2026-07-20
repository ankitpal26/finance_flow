package com.financeflow.tracker.notification.whatsapp;

import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.twilio.security.RequestValidator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class TwilioWebhookSignatureValidator {
    private final TwilioWhatsAppProperties properties;

    public TwilioWebhookSignatureValidator(TwilioWhatsAppProperties properties) {
        this.properties = properties;
    }

    public boolean isValid(HttpServletRequest request) {
        String signature = request.getHeader("X-Twilio-Signature");
        if (signature == null || signature.isBlank() || properties.authToken().isBlank()) {
            return false;
        }
        RequestValidator validator = new RequestValidator(properties.authToken());
        return validator.validate(externalUrl(request), parameters(request), signature);
    }

    private String externalUrl(HttpServletRequest request) {
        String url = properties.publicBaseUrl() + request.getRequestURI();
        String query = request.getQueryString();
        return query == null || query.isBlank() ? url : url + "?" + query;
    }

    private Map<String, String> parameters(HttpServletRequest request) {
        Map<String, String> params = new LinkedHashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values != null && values.length > 0) {
                params.put(key, values[0]);
            }
        });
        return params;
    }
}
