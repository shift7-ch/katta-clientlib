/*
 * Copyright (c) 2026 shift7 GmbH. All rights reserved.
 */

package cloud.katta.crypto;

import org.bouncycastle.jcajce.provider.asymmetric.util.EC5Util;

import javax.security.auth.DestroyFailedException;
import javax.security.auth.Destroyable;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.util.Arrays;

/**
 * EC key pair with a public key validated to be a point on the curve and a private key validated to belong to it.
 * Replaces the class of the same name removed in cryptolib 3.0.0.
 *
 * @see <a href="https://neilmadden.blog/2017/05/17/so-how-do-you-validate-nist-ecdh-public-keys/">Validating NIST ECDH public keys</a>
 */
public class ECKeyPair implements Destroyable {

    private final KeyPair keyPair;
    private boolean destroyed;

    /**
     * @param keyPair     EC key pair
     * @param curveParams Parameters of the expected curve
     * @throws IllegalArgumentException If the key pair is not an EC key pair, the public key is not a valid point
     *                                  on the curve or the private key is not on the same curve or does not belong to
     *                                  the public key
     */
    protected ECKeyPair(final KeyPair keyPair, final ECParameterSpec curveParams) {
        if(!(keyPair.getPrivate() instanceof ECPrivateKey) || !(keyPair.getPublic() instanceof ECPublicKey)) {
            throw new IllegalArgumentException("Not an EC key pair");
        }
        final ECPrivateKey privateKey = (ECPrivateKey) keyPair.getPrivate();
        final ECPoint w = ((ECPublicKey) keyPair.getPublic()).getW();
        final org.bouncycastle.jce.spec.ECParameterSpec curve = EC5Util.convertSpec(curveParams);
        if(!curve.equals(EC5Util.convertSpec(privateKey.getParams()))) {
            throw new IllegalArgumentException("EC private key on other curve");
        }
        // Full public key validation rejecting points at infinity, out of range, not on the curve or of wrong order
        final org.bouncycastle.math.ec.ECPoint q = curve.getCurve().validatePoint(w.getAffineX(), w.getAffineY());
        if(!curve.getG().multiply(privateKey.getS()).normalize().equals(q)) {
            throw new IllegalArgumentException("EC private key does not belong to public key");
        }
        this.keyPair = keyPair;
    }

    public KeyPair keyPair() {
        if(destroyed) {
            throw new IllegalStateException("Key pair destroyed");
        }
        return keyPair;
    }

    public ECPrivateKey getPrivate() {
        if(destroyed) {
            throw new IllegalStateException("Key pair destroyed");
        }
        return (ECPrivateKey) keyPair.getPrivate();
    }

    public ECPublicKey getPublic() {
        if(destroyed) {
            throw new IllegalStateException("Key pair destroyed");
        }
        return (ECPublicKey) keyPair.getPublic();
    }

    @Override
    public boolean isDestroyed() {
        return destroyed;
    }

    @Override
    public void destroy() {
        try {
            keyPair.getPrivate().destroy();
        }
        catch(DestroyFailedException e) {
            // Not supported by JDK key implementations
        }
        destroyed = true;
    }

    @Override
    public boolean equals(final Object o) {
        if(this == o) {
            return true;
        }
        if(o == null || getClass() != o.getClass()) {
            return false;
        }
        return MessageDigest.isEqual(keyPair.getPublic().getEncoded(), ((ECKeyPair) o).keyPair.getPublic().getEncoded());
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(keyPair.getPublic().getEncoded());
    }
}
