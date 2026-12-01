package com.finsight.security;

// Handles passkey (WebAuthn) registration and login.
// This does the same job AuthService does for passwords, but for fingerprint/face/Windows Hello.

import com.finsight.model.PasskeyCredential;
import com.finsight.model.User;
import com.finsight.repository.PasskeyRepository;
import com.finsight.repository.UserRepository;
import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.data.*;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.Challenge;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import com.webauthn4j.util.Base64UrlUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PasskeyService {

    // How long a challenge stays valid before the user must start again.
    private static final long CHALLENGE_TTL_MINUTES = 5;

    private final UserRepository userRepository;
    private final PasskeyRepository passkeyRepository;
    private final JwtService jwtService;
    private final WebAuthnManager webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager();
    private final ObjectConverter objectConverter = new ObjectConverter();

    // Pending registration/login challenges, keyed by a one-time ticket id.
    // In-memory is fine: a challenge only needs to live a few seconds.
    private final Map<String, PasskeyChallenge> pendingChallenges = new ConcurrentHashMap<>();

    @Value("${webauthn.relying-party.id:localhost}")
    private String relyingPartyId;

    @Value("${webauthn.relying-party.name:Clearside Pay}")
    private String relyingPartyName;

    @Value("${webauthn.origin:http://localhost:3000}")
    private String originUrl;

    public PasskeyService(UserRepository userRepository, PasskeyRepository passkeyRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passkeyRepository = passkeyRepository;
        this.jwtService = jwtService;
    }

    /** Step 1 of registering a new device for an already-authenticated user. */
    public Map<String, Object> startRegistration(String email) {
        User user = findUserOrThrow(email);
        Challenge challenge = new DefaultChallenge();
        String ticket = newTicket(challenge, email);

        return Map.of(
                "ticket", ticket,
                "challenge", Base64UrlUtil.encodeToString(challenge.getValue()),
                "relyingPartyId", relyingPartyId,
                "relyingPartyName", relyingPartyName,
                "userId", String.valueOf(user.getId()),
                "userName", user.getEmail()
        );
    }

    /** Step 2: verify the browser's response and save the new device. */
    public String finishRegistration(String ticket, String deviceName, String attestationObjectBase64,
                                      String clientDataJsonBase64, String credentialIdBase64) {
        PasskeyChallenge pending = consumeChallenge(ticket);
        User user = findUserOrThrow(pending.getEmail());

        byte[] attestationObject = Base64UrlUtil.decode(attestationObjectBase64);
        byte[] clientDataJson = Base64UrlUtil.decode(clientDataJsonBase64);

        RegistrationRequest registrationRequest = new RegistrationRequest(attestationObject, clientDataJson);
        ServerProperty serverProperty = new ServerProperty(
                new Origin(originUrl), relyingPartyId, new DefaultChallenge(pending.getChallenge()), null);
        RegistrationParameters registrationParameters = new RegistrationParameters(serverProperty, null, false, true);

        RegistrationData registrationData = webAuthnManager.parse(registrationRequest);
        webAuthnManager.verify(registrationData, registrationParameters);

        AttestedCredentialData attestedCredentialData =
                registrationData.getAttestationObject().getAuthenticatorData().getAttestedCredentialData();

        PasskeyCredential credential = new PasskeyCredential();
        credential.setUser(user);
        // credentialIdBase64 is the Base64URL string the browser gave us for this device.
        // Keep using that exact string as our lookup key everywhere below, never re-deriving
        // it from the stored AttestedCredentialData, so registration and login always agree
        // on the identical bytes.
        credential.setCredentialId(credentialIdBase64);
        // Store the whole AttestedCredentialData (credential id + public key + AAGUID) as one
        // serialized block, so login can rebuild the exact object WebAuthn4J expects to verify against.
        credential.setPublicKeyCose(Base64.getEncoder().encodeToString(
                objectConverter.getCborConverter().writeValueAsBytes(attestedCredentialData)));
        credential.setSignatureCount(registrationData.getAttestationObject().getAuthenticatorData().getSignCount());
        credential.setDeviceName(deviceName == null || deviceName.isBlank() ? "Unknown device" : deviceName);
        passkeyRepository.save(credential);

        return "Passkey added for " + user.getEmail();
    }

    /** Step 1 of signing in with a passkey: issue a challenge for the given email. */
    public Map<String, Object> startLogin(String email) {
        User user = findUserOrThrow(email);
        Challenge challenge = new DefaultChallenge();
        String ticket = newTicket(challenge, email);

        // Tell the browser exactly which of this user's saved devices are acceptable,
        // using the same Base64URL string we stored at registration time. Without this,
        // the browser may offer an unrelated saved credential, which then fails
        // verification with "credentialId not listed in allowCredentials".
        List<String> allowCredentialIds = passkeyRepository.findByUserId(user.getId()).stream()
                .map(PasskeyCredential::getCredentialId)
                .toList();

        return Map.of(
                "ticket", ticket,
                "challenge", Base64UrlUtil.encodeToString(challenge.getValue()),
                "relyingPartyId", relyingPartyId,
                "allowCredentialIds", allowCredentialIds
        );
    }

    /** Step 2: verify the signed challenge and issue the same kind of JWT normal login returns. */
    public String finishLogin(String ticket, String credentialIdBase64, String authenticatorDataBase64,
                               String clientDataJsonBase64, String signatureBase64) {
        PasskeyChallenge pending = consumeChallenge(ticket);
        User user = findUserOrThrow(pending.getEmail());

        PasskeyCredential credential = passkeyRepository.findByCredentialId(credentialIdBase64)
                .filter(c -> c.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Passkey not recognised for this account"));

        byte[] authenticatorData = Base64UrlUtil.decode(authenticatorDataBase64);
        byte[] clientDataJson = Base64UrlUtil.decode(clientDataJsonBase64);
        byte[] signature = Base64UrlUtil.decode(signatureBase64);
        byte[] credentialIdBytes = Base64UrlUtil.decode(credentialIdBase64);

        AuthenticationRequest authenticationRequest = new AuthenticationRequest(
                credentialIdBytes, authenticatorData, clientDataJson, signature);

        ServerProperty serverProperty = new ServerProperty(
                new Origin(originUrl), relyingPartyId, new DefaultChallenge(pending.getChallenge()), null);

        AttestedCredentialData attestedCredentialData = objectConverter.getCborConverter().readValue(
                Base64.getDecoder().decode(credential.getPublicKeyCose()), AttestedCredentialData.class);

        // allowCredentials must contain the RAW credential id bytes (the same bytes the
        // browser sends back), not credential.getCredentialId().getBytes(), which is the
        // ASCII bytes of the Base64URL *string* -- a completely different value. That
        // mismatch is what caused "credentialId not listed in allowCredentials".
        AuthenticationParameters authenticationParameters = new AuthenticationParameters(
                serverProperty,
                new com.webauthn4j.authenticator.AuthenticatorImpl(
                        attestedCredentialData, null, credential.getSignatureCount()),
                List.of(credentialIdBytes), false, true);

        AuthenticationData authenticationData = webAuthnManager.parse(authenticationRequest);
        webAuthnManager.verify(authenticationData, authenticationParameters);

        credential.setSignatureCount(authenticationData.getAuthenticatorData().getSignCount());
        passkeyRepository.save(credential);

        return jwtService.generateToken(user.getEmail());
    }

    public List<PasskeyCredential> listForUser(String email) {
        User user = findUserOrThrow(email);
        return passkeyRepository.findByUserId(user.getId());
    }

    public void delete(String email, Long credentialRecordId) {
        User user = findUserOrThrow(email);
        passkeyRepository.deleteByIdAndUserId(credentialRecordId, user.getId());
    }

    private User findUserOrThrow(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("No account found for " + email));
    }

    private String newTicket(Challenge challenge, String email) {
        String ticket = UUID.randomUUID().toString();
        pendingChallenges.put(ticket, new PasskeyChallenge(
                Base64UrlUtil.encodeToString(challenge.getValue()), email,
                Instant.now().plus(CHALLENGE_TTL_MINUTES, ChronoUnit.MINUTES)));
        return ticket;
    }

    private PasskeyChallenge consumeChallenge(String ticket) {
        PasskeyChallenge pending = pendingChallenges.remove(ticket);
        if (pending == null) {
            throw new IllegalArgumentException("This passkey request has expired. Please try again.");
        }
        if (pending.isExpired()) {
            throw new IllegalArgumentException("This passkey request has expired. Please try again.");
        }
        return pending;
    }
}
