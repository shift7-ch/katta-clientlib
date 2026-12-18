/*
 * Copyright (c) 2026 shift7 GmbH. All rights reserved.
 */

package cloud.katta.protocols.hub;

import ch.cyberduck.core.cryptomator.impl.uvf.JWKSetUVFVaultMetadataProvider;
import ch.cyberduck.core.exception.BackgroundException;
import ch.cyberduck.core.vault.VaultException;

import org.cryptomator.cryptolib.api.CryptoException;
import org.cryptomator.cryptolib.api.Json;
import org.cryptomator.cryptolib.api.LockedVault;
import org.cryptomator.cryptolib.api.UvfLockedVault;
import org.cryptomator.cryptolib.api.UvfUnlockedVault;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import cloud.katta.crypto.JWEPayload;
import cloud.katta.crypto.uvf.HubVaultKeys;
import cloud.katta.crypto.uvf.UVFMetadataPayload;
import cloud.katta.workflows.exceptions.SecurityFailure;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.nimbusds.jose.jwk.JWKSet;

/**
 * Vault metadata of vaults managed by Hub. The storage configuration and the automatic access grant are vendor-specific
 * members in the encrypted payload of vault.uvf.
 */
public class HubVaultMetadataUVFProvider extends JWKSetUVFVaultMetadataProvider {

    /**
     * Vendor-specific protected header parameter with the URL of the canonical copy of vault.uvf in Hub
     */
    public static final String CANONICAL_HEADER = "org.cryptomator.hub.canonical";

    /**
     * Contents of vault.uvf from Hub. Null when creating a vault
     */
    @Nullable
    private final String metadata;

    /**
     * Payload with vendor-specific members for a new vault. Null when loading a vault
     */
    @Nullable
    private final UVFMetadataPayload payload;

    /**
     * URL of vault.uvf in Hub for a new vault. Null when loading a vault
     */
    @Nullable
    private final String canonical;

    /**
     * New vault returned on repeated calls to {@link #create()}
     */
    @Nullable
    private UvfUnlockedVault created;

    /**
     * Provider to create a new vault.
     *
     * @param payload   Storage configuration and automatic access grant
     * @param keys      Member key and recovery key with private key
     * @param canonical URL of vault.uvf in Hub
     */
    public HubVaultMetadataUVFProvider(final UVFMetadataPayload payload, final HubVaultKeys keys, final String canonical) {
        super(keys.serialize());
        this.metadata = null;
        this.payload = payload;
        this.canonical = canonical;
    }

    /**
     * Provider to load a vault.
     *
     * @param metadata Contents of vault.uvf from Hub
     * @param keys     Member key
     */
    public HubVaultMetadataUVFProvider(final String metadata, final HubVaultKeys keys) {
        this(metadata, new JWKSet(keys.memberKey()));
    }

    /**
     * Provider to load a vault.
     *
     * @param metadata Contents of vault.uvf from Hub
     * @param keys     Member key
     */
    public HubVaultMetadataUVFProvider(final String metadata, final JWKSet keys) {
        super(keys);
        this.metadata = metadata;
        this.payload = null;
        this.canonical = null;
    }

    /**
     * Create a new vault with the storage configuration and automatic access grant in the payload and the URL of the
     * canonical copy in Hub in the protected header of vault.uvf.
     *
     * @return Same vault on repeated calls, as the metadata is uploaded to Hub before the vault is created in storage
     */
    @Override
    public UvfUnlockedVault create() throws BackgroundException {
        if(null == payload || null == canonical) {
            throw new VaultException("Missing vault metadata payload");
        }
        if(null == created || created.isDestroyed()) {
            final UvfUnlockedVault vault = super.create();
            try {
                for(Map.Entry<String, Object> member : payload.toMap().entrySet()) {
                    if(member.getValue() != null) {
                        vault.vendorPayloadMembers().put(member.getKey(), Json.of(member.getValue()));
                    }
                }
                vault.vendorHeaderParams().putString(CANONICAL_HEADER, canonical);
            }
            catch(JsonProcessingException | IllegalArgumentException e) {
                vault.destroy();
                throw new VaultException(String.format("Invalid vault metadata payload. %s", e.getMessage()), e);
            }
            created = vault;
        }
        return created;
    }

    /**
     * @return Contents of vault.uvf from Hub
     */
    @Nullable
    public String getMetadata() {
        return metadata;
    }

    /**
     * Decrypt the vault metadata and read the vendor-specific members.
     *
     * @return Storage configuration and automatic access grant
     * @throws SecurityFailure Failure parsing or decrypting the vault metadata or reading vendor-specific members
     */
    public UVFMetadataPayload getPayload() throws SecurityFailure {
        if(null == metadata) {
            throw new SecurityFailure("Missing vault metadata");
        }
        try {
            final LockedVault locked = LockedVault.parse(metadata.getBytes(StandardCharsets.US_ASCII));
            if(!(locked instanceof UvfLockedVault)) {
                throw new SecurityFailure("Unsupported vault metadata");
            }
            final UvfUnlockedVault unlocked = this.unlock((UvfLockedVault) locked);
            try {
                final Map<String, Object> members = new LinkedHashMap<>();
                unlocked.vendorPayloadMembers().forEach((name, value) -> members.put(name, value.toJava()));
                return JWEPayload.fromMap(members, UVFMetadataPayload.class);
            }
            finally {
                unlocked.destroy();
            }
        }
        catch(CryptoException e) {
            throw new SecurityFailure(e.getMessage(), e);
        }
        catch(BackgroundException e) {
            throw new SecurityFailure(e.getDetail(false), e);
        }
        catch(IllegalArgumentException e) {
            // Vendor-specific members not matching payload
            throw new SecurityFailure(e.getMessage(), e);
        }
    }
}
