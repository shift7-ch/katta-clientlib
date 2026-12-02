/*
 * Copyright (c) 2026 shift7 GmbH. All rights reserved.
 */

package cloud.katta.protocols.hub;

import ch.cyberduck.core.vault.VaultException;

import org.cryptomator.cryptolib.api.LockedVault;
import org.cryptomator.cryptolib.api.UvfLockedVault;
import org.cryptomator.cryptolib.api.UvfUnlockedVault;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import cloud.katta.crypto.uvf.HubVaultKeys;
import cloud.katta.crypto.uvf.UVFMetadataFixture;
import cloud.katta.crypto.uvf.UVFMetadataPayload;
import cloud.katta.crypto.uvf.VaultMetadataAutomaticAccessGrantDto;
import cloud.katta.crypto.uvf.VaultMetadataStorageDto;
import cloud.katta.workflows.exceptions.SecurityFailure;

import static org.junit.jupiter.api.Assertions.*;

class HubVaultMetadataUVFProviderTest {

    private static UVFMetadataPayload payload() {
        return new UVFMetadataPayload()
                .withStorage(new VaultMetadataStorageDto()
                        .provider("provider")
                        .nickname("nickname")
                        .bucket("bucket"))
                .withAutomaticAccessGrant(new VaultMetadataAutomaticAccessGrantDto()
                        .enabled(true)
                        .trustThreshold(42));
    }

    @Test
    void testGetPayload() throws Exception {
        final HubVaultKeys keys = HubVaultKeys.create();
        final UVFMetadataPayload payload = payload();
        final String metadata = UVFMetadataFixture.create(keys, payload);
        // Loaded with member key only
        final HubVaultMetadataUVFProvider provider = new HubVaultMetadataUVFProvider(metadata, new HubVaultKeys(keys.memberKey(), null));
        assertSame(metadata, provider.getMetadata());
        final UVFMetadataPayload decrypted = provider.getPayload();
        assertEquals(payload.storage(), decrypted.storage());
        assertEquals(payload.automaticAccessGrant(), decrypted.automaticAccessGrant());
    }

    @Test
    void testGetPayloadWithoutCustomFields() throws Exception {
        final HubVaultKeys keys = HubVaultKeys.create();
        final UVFMetadataPayload decrypted = new HubVaultMetadataUVFProvider(UVFMetadataFixture.create(keys, new UVFMetadataPayload()), keys).getPayload();
        assertNull(decrypted.storage());
        assertNull(decrypted.automaticAccessGrant());
    }

    @Test
    void testGetPayloadWrongMemberKey() throws Exception {
        final String metadata = UVFMetadataFixture.create(HubVaultKeys.create(), payload());
        assertThrows(SecurityFailure.class, () -> new HubVaultMetadataUVFProvider(metadata, HubVaultKeys.create()).getPayload());
    }

    @Test
    void testGetPayloadMalformed() {
        assertThrows(SecurityFailure.class, () -> new HubVaultMetadataUVFProvider("{}", HubVaultKeys.create()).getPayload());
    }

    @Test
    void testCreate() throws Exception {
        final HubVaultKeys keys = HubVaultKeys.create();
        final UVFMetadataPayload payload = payload();
        try (final HubVaultMetadataUVFProvider provider = new HubVaultMetadataUVFProvider(payload, keys, UVFMetadataFixture.CANONICAL)) {
            final UvfUnlockedVault vault = provider.create();
            try {
                // Same vault for upload to Hub and to storage
                assertSame(vault, provider.create());
                assertEquals(HubVaultKeys.KID_MEMBER_KEY, vault.keyEncryptionKid());
                assertTrue(vault.vendorPayloadMembers().containsKey("cloud.katta.storage"));
                assertTrue(vault.vendorPayloadMembers().containsKey("org.cryptomator.automaticAccessGrant"));
                final String metadata = new String(vault.serializeConfig(), StandardCharsets.US_ASCII);
                final UvfLockedVault locked = (UvfLockedVault) LockedVault.parse(metadata.getBytes(StandardCharsets.US_ASCII));
                assertEquals(UVFMetadataFixture.CANONICAL, locked.allegedVendorHeaderParams().get(HubVaultMetadataUVFProvider.CANONICAL_HEADER).asString());
                final UVFMetadataPayload decrypted = new HubVaultMetadataUVFProvider(metadata, new HubVaultKeys(keys.memberKey(), null)).getPayload();
                assertEquals(payload.storage(), decrypted.storage());
                assertEquals(payload.automaticAccessGrant(), decrypted.automaticAccessGrant());
            }
            finally {
                vault.destroy();
            }
        }
    }

    @Test
    void testCreateAfterDestroy() throws Exception {
        try (final HubVaultMetadataUVFProvider provider = new HubVaultMetadataUVFProvider(payload(), HubVaultKeys.create(), UVFMetadataFixture.CANONICAL)) {
            final UvfUnlockedVault vault = provider.create();
            vault.destroy();
            final UvfUnlockedVault created = provider.create();
            assertNotSame(vault, created);
            assertFalse(created.isDestroyed());
            created.destroy();
        }
    }

    @Test
    void testCreateWithoutPayload() throws Exception {
        assertThrows(VaultException.class, () -> new HubVaultMetadataUVFProvider(
                UVFMetadataFixture.create(HubVaultKeys.create(), payload()), HubVaultKeys.create()).create());
    }
}
