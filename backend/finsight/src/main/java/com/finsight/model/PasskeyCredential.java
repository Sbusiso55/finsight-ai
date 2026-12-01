package com.finsight.model;

// Entity for a single registered passkey (fingerprint/face/Windows Hello device).
// Stores only the device's public key, never any biometric data.

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "passkey_credential")
@Getter
@Setter
public class PasskeyCredential extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Base64url-encoded WebAuthn credential id, unique per device. */
    @Column(nullable = false, unique = true, length = 1000)
    private String credentialId;

    /** The device's public key, stored as a serialized COSE key (Base64). */
    @Column(nullable = false, length = 2000)
    private String publicKeyCose;

    /** Replay-protection counter reported by the device. */
    @Column(nullable = false)
    private long signatureCount;

    /** Auto-detected label shown in Settings, e.g. "Windows PC", "iPhone". */
    @Column(nullable = false)
    private String deviceName;
}
