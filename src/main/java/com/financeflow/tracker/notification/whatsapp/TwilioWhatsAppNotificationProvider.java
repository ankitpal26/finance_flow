package com.financeflow.tracker.notification.whatsapp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.infrastructure.PhoneNumberNormalizer;
import com.twilio.exception.TwilioException;
import com.twilio.http.TwilioRestClient;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.rest.api.v2010.account.MessageCreator;
import com.twilio.type.PhoneNumber;

import java.time.Instant;

public class TwilioWhatsAppNotificationProvider implements WhatsAppNotificationProvider {
    private final TwilioWhatsAppProperties properties;
    private final TwilioRestClient client;
    private final ObjectMapper objectMapper;

    public TwilioWhatsAppNotificationProvider(TwilioWhatsAppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = new TwilioRestClient.Builder(properties.accountSid(), properties.authToken())
                .accountSid(properties.accountSid())
                .build();
    }

    @Override
    public WhatsAppSendResult send(WhatsAppSendCommand command) {
        try {
            PhoneNumber to = new PhoneNumber(PhoneNumberNormalizer.toTwilioWhatsAppAddress(command.recipientE164()));
            PhoneNumber from = new PhoneNumber(properties.from());
            MessageCreator creator = switch (command.sendMode()) {
                case FREEFORM -> Message.creator(to, from, command.freeformBody());
                case CONTENT_TEMPLATE -> Message.creator(to, from, "")
                        .setContentSid(command.contentSid())
                        .setContentVariables(objectMapper.writeValueAsString(command.templateVariables()));
            };
            if (command.statusCallbackUrl() != null && !command.statusCallbackUrl().isBlank()) {
                creator.setStatusCallback(command.statusCallbackUrl());
            }
            Message message = creator.create(client);
            String status = message.getStatus() == null ? "accepted" : message.getStatus().toString();
            return new WhatsAppSendResult("TWILIO", message.getSid(), status, Instant.now());
        } catch (JsonProcessingException exception) {
            throw new WhatsAppProviderException("CONTENT_VARIABLES_INVALID",
                    "Template variables could not be serialized.", false, exception);
        } catch (com.twilio.exception.ApiException exception) {
            throw mapApiException(exception);
        } catch (TwilioException exception) {
            throw new WhatsAppProviderException("WHATSAPP_PROVIDER_UNAVAILABLE",
                    "Twilio WhatsApp provider is unavailable.", true, exception);
        }
    }

    private WhatsAppProviderException mapApiException(com.twilio.exception.ApiException exception) {
        Integer status = exception.getStatusCode() == null ? exception.getHttpStatusCode() : exception.getStatusCode();
        Integer twilioCode = exception.getCode();
        boolean retryable = status != null && (status == 429 || status >= 500);
        String code = retryable ? "WHATSAPP_PROVIDER_UNAVAILABLE" : permanentCode(status, twilioCode, exception.getMessage());
        String message = exception.getMessage() == null ? "Twilio rejected the WhatsApp message." : exception.getMessage();
        return new WhatsAppProviderException(code, sanitize(message), retryable, exception);
    }

    private String permanentCode(Integer status, Integer twilioCode, String message) {
        if (status != null && (status == 401 || status == 403)) {
            return "TWILIO_AUTHENTICATION_FAILED";
        }
        if (twilioCode != null && (twilioCode == 63015 || twilioCode == 63016)) {
            return "WHATSAPP_SANDBOX_NOT_JOINED";
        }
        String safe = message == null ? "" : message.toLowerCase();
        if (safe.contains("content") && safe.contains("sid")) {
            return "INVALID_CONTENT_SID";
        }
        if (safe.contains("recipient") || safe.contains("to")) {
            return "INVALID_RECIPIENT";
        }
        return "WHATSAPP_DELIVERY_FAILED";
    }

    private String sanitize(String message) {
        String oneLine = message.replace('\n', ' ').replace('\r', ' ').strip();
        return oneLine.length() <= 500 ? oneLine : oneLine.substring(0, 500);
    }
}
