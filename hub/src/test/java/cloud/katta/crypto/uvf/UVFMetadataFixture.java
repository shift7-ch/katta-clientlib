/*
 * Copyright (c) 2026 shift7 GmbH. All rights reserved.
 */

package cloud.katta.crypto.uvf;

import org.cryptomator.cryptolib.api.UvfUnlockedVault;

import java.nio.charset.StandardCharsets;

import cloud.katta.protocols.hub.HubVaultMetadataUVFProvider;

/**
 * Vault metadata with vendor-specific payload members and protected header parameter as written when creating a vault.
 */
public final class UVFMetadataFixture {

    public static final String CANONICAL = "https://hub.invalid/api/vaults/00000000-0000-0000-0000-000000000000/uvf/vault.uvf";

    private UVFMetadataFixture() {
    }

    /**
     * @param keys    Member key and recovery key
     * @param payload Vendor-specific members to add, fields with null value are omitted
     * @return Contents of vault.uvf
     */
    public static String create(final HubVaultKeys keys, final UVFMetadataPayload payload) throws Exception {
        try (final HubVaultMetadataUVFProvider provider = new HubVaultMetadataUVFProvider(payload, keys, CANONICAL)) {
            final UvfUnlockedVault vault = provider.create();
            try {
                return new String(vault.serializeConfig(), StandardCharsets.US_ASCII);
            }
            finally {
                vault.destroy();
            }
        }
    }
}
