/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.network.bedrock.nethernet;

import org.cloudburstmc.netty.util.nethernet.Identity;
import org.cloudburstmc.netty.util.nethernet.TokenTrust;
import org.cloudburstmc.protocol.bedrock.util.EncryptionUtils;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.NumericDate;
import org.jose4j.jwx.HeaderParameterNames;
import org.jose4j.lang.JoseException;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.PublicKey;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class LoginBoundTokenTrustTest {
    // Stands in for the authorization service, so the tests never reach the network
    private static final TokenTrust REFUSING_AUTH = identity -> {
        throw new JoseException("not signed by the authorization service");
    };
    private final LoginBoundTokenTrust trust = new LoginBoundTokenTrust(REFUSING_AUTH);

    @Test
    void acceptsAnX5uTokenSignedByItsOwnKey() throws Exception {
        KeyPair client = EncryptionUtils.createKeyPair();
        JwtClaims claims = trust.claims(identity(token(client, null, client.getPublic(), 600)));
        assertEquals(encode(client.getPublic()), claims.getClaimValueAsString("cpk"));
    }

    @Test
    void acceptsACpkTokenSignedByItsOwnKey() throws Exception {
        KeyPair client = EncryptionUtils.createKeyPair();
        assertNotNull(trust.claims(identity(token(client, client.getPublic(), client.getPublic(), 600))));
        assertNotNull(trust.claims(identity(token(client, client.getPublic(), null, 600))));
    }

    @Test
    void refusesATokenSignedByAnotherKeyThanItNames() throws Exception {
        KeyPair client = EncryptionUtils.createKeyPair();
        KeyPair other = EncryptionUtils.createKeyPair();
        assertThrows(Exception.class, () -> trust.claims(identity(token(other, null, client.getPublic(), 600))));
        assertThrows(Exception.class, () -> trust.claims(identity(token(other, client.getPublic(), null, 600))));
    }

    @Test
    void refusesDifferingX5uAndCpk() throws Exception {
        KeyPair client = EncryptionUtils.createKeyPair();
        KeyPair other = EncryptionUtils.createKeyPair();
        assertThrows(Exception.class, () -> trust.claims(identity(token(client, other.getPublic(), client.getPublic(), 600))));
    }

    @Test
    void refusesExpiredOrKeylessTokens() throws Exception {
        KeyPair client = EncryptionUtils.createKeyPair();
        assertThrows(Exception.class, () -> trust.claims(identity(token(client, null, client.getPublic(), -600))));
        assertThrows(Exception.class, () -> trust.claims(identity(token(client, null, null, 600))));
    }

    @Test
    void prefersTheAuthorizationService() throws Exception {
        JwtClaims fromService = new JwtClaims();
        LoginBoundTokenTrust accepting = new LoginBoundTokenTrust(identity -> fromService);
        assertSame(fromService, accepting.claims(identity("not even a JWT")));
    }

    private static Identity identity(String token) {
        return new Identity(new Identity.Idp("test", "default"), new Identity.Assertion(token, ""));
    }

    private static String token(KeyPair signer, PublicKey cpk, PublicKey x5u, long expiresInSeconds) throws Exception {
        JwtClaims claims = new JwtClaims();
        if (cpk != null) {
            claims.setClaim("cpk", encode(cpk));
        }
        claims.setClaim("xid", "2535400000000000");
        claims.setClaim("xname", "Steve");
        claims.setIssuedAtToNow();
        claims.setExpirationTime(NumericDate.fromSeconds(System.currentTimeMillis() / 1000 + expiresInSeconds));

        JsonWebSignature jws = new JsonWebSignature();
        jws.setPayload(claims.toJson());
        jws.setKey(signer.getPrivate());
        jws.setAlgorithmHeaderValue(AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384);
        if (x5u != null) {
            jws.setHeader(HeaderParameterNames.X509_URL, encode(x5u));
        }
        return jws.getCompactSerialization();
    }

    private static String encode(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }
}
