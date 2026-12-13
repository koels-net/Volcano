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
import org.cloudburstmc.netty.util.nethernet.IdentityUtils;
import org.cloudburstmc.netty.util.nethernet.TokenTrust;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.jwt.consumer.JwtContext;
import org.jose4j.jwx.HeaderParameterNames;
import org.jose4j.lang.JoseException;

import java.security.MessageDigest;
import java.security.PublicKey;

/**
 * Trusts the identity token of a NetherNet offer when Minecraft's authorization service signed it, or when the
 * client signed it with the very key it names (an ES384 token whose x5u header or cpk claim holds that key).
 * <p>
 * Taking the second kind does not let anyone past authentication: the offer's fingerprint signature already proves
 * the client holds that key, the login chain is still validated against Mojang when validate-bedrock-login is on,
 * and the transport identity binding refuses a login signed with any other key than the one admitted here.
 */
final class LoginBoundTokenTrust implements TokenTrust {
    static final LoginBoundTokenTrust INSTANCE = new LoginBoundTokenTrust(TokenTrust.MINECRAFT_AUTH);

    private static final String CLIENT_PUBLIC_KEY = "cpk";

    // Reads the claims and headers only, to find the key the token says it was signed with
    private static final JwtConsumer UNVERIFIED = new JwtConsumerBuilder()
            .setSkipAllValidators()
            .setDisableRequireSignature()
            .setSkipSignatureVerification()
            .build();

    private final TokenTrust minecraftAuth;

    LoginBoundTokenTrust(TokenTrust minecraftAuth) {
        this.minecraftAuth = minecraftAuth;
    }

    @Override
    public void prepare() {
        minecraftAuth.prepare();
    }

    @Override
    public JwtClaims claims(Identity identity) throws Exception {
        try {
            return minecraftAuth.claims(identity);
        } catch (Exception notFromAuthService) {
            try {
                return selfSigned(identity.assertion().token());
            } catch (Exception notSelfSigned) {
                notFromAuthService.addSuppressed(notSelfSigned);
                throw notFromAuthService;
            }
        }
    }

    static JwtClaims selfSigned(String token) throws Exception {
        JwtContext unverified = UNVERIFIED.process(token);
        String cpk = unverified.getJwtClaims().getClaimValueAsString(CLIENT_PUBLIC_KEY);
        String x5u = unverified.getJoseObjects().get(0).getHeader(HeaderParameterNames.X509_URL);
        if (cpk == null && x5u == null) {
            throw new JoseException("The token names no key of its own");
        }

        PublicKey key = IdentityUtils.decodePublicKey(cpk != null ? cpk : x5u);
        if (cpk != null && x5u != null
                && !MessageDigest.isEqual(key.getEncoded(), IdentityUtils.decodePublicKey(x5u).getEncoded())) {
            throw new JoseException("The token's x5u header and cpk claim name different keys");
        }

        JwtClaims claims = new JwtConsumerBuilder()
                .setVerificationKey(key)
                .setJwsAlgorithmConstraints(AlgorithmConstraints.ConstraintType.PERMIT,
                        AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384)
                .setRequireExpirationTime()
                .setAllowedClockSkewInSeconds(60)
                .setSkipDefaultAudienceValidation()
                .build()
                .processToClaims(token);

        // The fingerprint check and the transport binding both read the client's key from cpk
        if (cpk == null) {
            claims.setClaim(CLIENT_PUBLIC_KEY, x5u);
        }
        return claims;
    }
}
