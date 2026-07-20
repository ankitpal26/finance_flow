package com.financeflow.tracker.audit.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.audit.domain.SecurityAuditEvent;
import com.financeflow.tracker.audit.domain.SecurityAuditEventRepository;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.common.web.RequestMetadata;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class SecurityAuditService {
    private final SecurityAuditEventRepository events;
    private final ObjectMapper objectMapper;

    public SecurityAuditService(SecurityAuditEventRepository events, ObjectMapper objectMapper) {
        this.events = events;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SecurityAuditEvent record(UUID userId, String eventType, AuditResult result, RequestMetadata metadata,
                                     String entityType, String entityId, Map<String, ?> details) {
        return events.save(SecurityAuditEvent.create(
                userId, eventType, result, entityType, entityId,
                metadata == null ? null : metadata.ipAddress(),
                metadata == null ? null : metadata.userAgent(),
                json(details)
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> currentUserEvents(int page, int size) {
        UUID userId = CurrentUser.requireId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(events.findAllByActorUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(page, 0), safeSize)).map(AuditEventResponse::from));
    }

    private String json(Map<String, ?> details) {
        if (details == null || details.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException exception) {
            return "{\"serializationError\":true}";
        }
    }

    public record AuditEventResponse(
            UUID id,
            String eventType,
            AuditResult result,
            String entityType,
            String entityId,
            String ipAddress,
            String userAgent,
            Instant createdAt
    ) {
        static AuditEventResponse from(SecurityAuditEvent event) {
            return new AuditEventResponse(
                    event.getId(), event.getEventType(), event.getResult(), event.getEntityType(),
                    event.getEntityId(), event.getIpAddress(), event.getUserAgent(), event.getCreatedAt());
        }
    }
}
