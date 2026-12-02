/*
 * Copyright (c) 2026 shift7 GmbH. All rights reserved.
 */

package cloud.katta.crypto.uvf;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cryptomator.cryptolib.api.UvfLockedVault;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Base64;

import cloud.katta.crypto.P384KeyPair;
import cloud.katta.workflows.exceptions.SecurityFailure;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.gen.OctetSequenceKeyGenerator;

/**
 * Member key and recovery key for decrypting UVF metadata
 *
 * @see <a href="https://github.com/encryption-alliance/unified-vault-format">Unified Vault Format</a>
 */
public final class HubVaultKeys {
    private static final Logger log = LogManager.getLogger(HubVaultKeys.class.getName());

    /**
     * Key ID of the member key recipient in vault.uvf, "org.cryptomator.hub.memberkey"
     */
    public static final String KID_MEMBER_KEY = UvfLockedVault.MEMBER_KEY_KID;
    /**
     * Key ID of the recovery key recipient in vault.uvf, "org.cryptomator.recoverykey"
     */
    public static final String KID_RECOVERY_KEY = UvfLockedVault.RECOVERY_KEY_KID;

    /**
     * Member key shared with all vault members.
     */
    private final OctetSequenceKey memberKey;

    /**
     * Recovery key shared with all vault admins.
     */
    @Nullable
    private final P384KeyPair recoveryKey;

    /**
     * Initializing memberKey and recoveryKey using standard cryptographic algorithms and parameters.
     *
     * @return New key set
     * @throws SecurityFailure if there is an error during the creation of cryptographic keys.
     */
    public static HubVaultKeys create() throws SecurityFailure {
        try {
            return new HubVaultKeys();
        }
        catch(JOSEException e) {
            throw new SecurityFailure(e.getMessage(), e);
        }
    }

    /**
     * This private constructor generates a default instance of the class, initializing memberKey and recoveryKey
     * using standard cryptographic algorithms and parameters.
     *
     * @throws JOSEException if there is an error during the creation of cryptographic keys.
     */
    private HubVaultKeys() throws JOSEException {
        this(new OctetSequenceKeyGenerator(256)
                .keyID(KID_MEMBER_KEY)
                .algorithm(JWEAlgorithm.A256KW)
                .generate(), P384KeyPair.generate());
    }

    /**
     *
     * @param memberKey Base64 encoded member key
     */
    public HubVaultKeys(final String memberKey) {
        this(new OctetSequenceKey.Builder(Base64.getDecoder().decode(memberKey))
                .keyID(KID_MEMBER_KEY)
                .algorithm(JWEAlgorithm.A256KW)
                .build(), null);
    }

    /**
     *
     * @param memberKey   The OctetSequenceKey representing the member key (or vault key) used for encryption and decryption purposes.
     * @param recoveryKey The P384KeyPair containing the public and private components of the recovery key pair
     */
    public HubVaultKeys(final OctetSequenceKey memberKey, @Nullable final P384KeyPair recoveryKey) {
        this.memberKey = memberKey;
        this.recoveryKey = recoveryKey;
    }

    /**
     * Retrieves the recovery key associated with the vault. The recovery key is
     * represented by a {@link P384KeyPair}, which includes both the public and
     * private components of the key pair.
     *
     * @return The recovery key pair
     */
    @Nullable
    public P384KeyPair recoveryKey() {
        return recoveryKey;
    }

    /**
     * Retrieves the member key
     *
     * @return The member key
     */
    public OctetSequenceKey memberKey() {
        return memberKey;
    }

    /**
     * Serializes the current key set into a {@link JWKSet}.
     * with the instance. If a recovery key is available, it is included along with the member key; otherwise,
     * only the member key is serialized.
     *
     * @return A {@link JWKSet} containing the serialized cryptographic key set. The returned JWKSet may
     * include both the member key and recovery key, if present.
     */
    public JWKSet serialize() {
        if(recoveryKey == null) {
            log.warn("Missing recovery key");
            return new JWKSet(memberKey);
        }
        return new JWKSet(Arrays.asList(memberKey, new ECKey.Builder(Curve.P_384, recoveryKey.getPublic())
                .algorithm(JWEAlgorithm.ECDH_ES_A256KW)
                .keyID(KID_RECOVERY_KEY)
                .privateKey(recoveryKey.getPrivate())
                .build()));
    }
}
