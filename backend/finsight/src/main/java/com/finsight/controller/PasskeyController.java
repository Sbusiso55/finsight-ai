package com.finsight.controller;

import com.finsight.dto.AuthResponse;
import com.finsight.model.PasskeyCredential;
import com.finsight.security.PasskeyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth/passkey")
public class PasskeyController {

    private final PasskeyService passkeyService;

    public PasskeyController(PasskeyService passkeyService) {
        this.passkeyService = passkeyService;
    }

    @PostMapping("/register/start")
    public ResponseEntity<Map<String, Object>> startRegistration(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(passkeyService.startRegistration(user.getUsername()));
    }

    @PostMapping("/register/finish")
    public ResponseEntity<String> finishRegistration(@RequestBody RegisterFinishRequest request) {
        String message = passkeyService.finishRegistration(
                request.ticket(), request.deviceName(), request.attestationObject(),
                request.clientDataJSON(), request.credentialId());
        return ResponseEntity.ok(message);
    }

    @PostMapping("/login/start")
    public ResponseEntity<Map<String, Object>> startLogin(@RequestBody EmailRequest request) {
        return ResponseEntity.ok(passkeyService.startLogin(request.email()));
    }

    @PostMapping("/login/finish")
    public ResponseEntity<AuthResponse> finishLogin(@RequestBody LoginFinishRequest request) {
        String token = passkeyService.finishLogin(
                request.ticket(), request.credentialId(), request.authenticatorData(),
                request.clientDataJSON(), request.signature());
        return ResponseEntity.ok(new AuthResponse(token));
    }

    @GetMapping
    public ResponseEntity<List<PasskeyCredential>> list(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(passkeyService.listForUser(user.getUsername()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
        passkeyService.delete(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }

    public record EmailRequest(String email) {}

    public record RegisterFinishRequest(String ticket, String deviceName, String credentialId,
                                         String attestationObject, String clientDataJSON) {}

    public record LoginFinishRequest(String ticket, String credentialId, String authenticatorData,
                                      String clientDataJSON, String signature) {}
}
