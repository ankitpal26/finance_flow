package com.financeflow.tracker.notification.api;

import com.financeflow.tracker.notification.application.TwilioWhatsAppWebhookService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TwilioWhatsAppWebhookController {
    private final TwilioWhatsAppWebhookService service;

    public TwilioWhatsAppWebhookController(TwilioWhatsAppWebhookService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/v1/webhooks/twilio/whatsapp/status",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public void status(@RequestParam MultiValueMap<String, String> form, HttpServletRequest request) {
        service.validateSignature(request);
        service.handleStatus(form);
    }

    @PostMapping(value = "/api/v1/webhooks/twilio/whatsapp/inbound",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public void inbound(@RequestParam MultiValueMap<String, String> form, HttpServletRequest request) {
        service.validateSignature(request);
        service.handleInbound(form);
    }
}
