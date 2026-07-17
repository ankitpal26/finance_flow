package com.financeflow.tracker.user.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.user.api.UserDtos.AccountExport;
import com.financeflow.tracker.user.api.UserDtos.DeleteAccountRequest;
import com.financeflow.tracker.user.api.UserDtos.ProfileResponse;
import com.financeflow.tracker.user.api.UserDtos.UpdateProfileRequest;
import com.financeflow.tracker.user.application.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final UserService service;
    private final ObjectMapper objectMapper;

    public UserController(UserService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public ProfileResponse profile() { return service.profile(); }

    @PatchMapping
    public ProfileResponse update(@Valid @RequestBody UpdateProfileRequest request,
                                  HttpServletRequest httpRequest) {
        return service.updateProfile(request.displayName(), RequestMetadata.from(httpRequest));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export() throws JsonProcessingException {
        AccountExport export = service.export();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setContentDisposition(ContentDisposition.attachment().filename("finance-flow-account-export.json").build());
        return new ResponseEntity<>(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(export), headers, HttpStatus.OK);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Valid @RequestBody DeleteAccountRequest request, HttpServletRequest httpRequest) {
        service.requestDeletion(request.password(), RequestMetadata.from(httpRequest));
    }
}
