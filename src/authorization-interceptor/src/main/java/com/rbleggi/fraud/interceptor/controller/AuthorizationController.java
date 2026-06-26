package com.rbleggi.fraud.interceptor.controller;

import com.rbleggi.fraud.interceptor.api.AuthorizationRequest;
import com.rbleggi.fraud.interceptor.api.AuthorizationResponse;
import com.rbleggi.fraud.interceptor.service.AuthorizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/authorize")
public class AuthorizationController {

    private final AuthorizationService authorizationService;

    public AuthorizationController(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @PostMapping
    public ResponseEntity<AuthorizationResponse> authorize(@RequestBody AuthorizationRequest request) {
        return ResponseEntity.ok(authorizationService.authorize(request));
    }
}
