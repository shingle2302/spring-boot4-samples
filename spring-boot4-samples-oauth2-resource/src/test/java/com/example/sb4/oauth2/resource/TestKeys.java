package com.example.sb4.oauth2.resource;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

/**
 * 测试固件:本地生成 RSA 密钥对 + 现场签发 JWT(PEM 公钥给 Boot 的 public-key-location)。
 *
 * <p>设计目的:不依赖真实授权服务器进程,行为可预期 —— 私钥在测试里,
 * 想要什么 scope/role 的 token 就签什么,401/403 语义全部可以断言。
 */
final class TestKeys {

    private TestKeys() {
    }

    static KeyPair generateRsa() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048, new SecureRandom());
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 按 PEM(X.509 SubjectPublicKeyInfo)写公钥文件,与 Boot 的 public-key-location 读取格式一致。 */
    static void writePublicPem(KeyPair keyPair, Path target) throws Exception {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(keyPair.getPublic().getEncoded());
        Files.writeString(target, "-----BEGIN PUBLIC KEY-----\n" + base64 + "\n-----END PUBLIC KEY-----\n");
    }

    /** 用私钥签一个 JWT;claim 里放 iss-sub-exp-iat 和调用方指定的附加内容(例如 scope)。 */
    static String signJwt(KeyPair keyPair, String subject, Map<String, Object> extraClaims) {
        try {
            RSAKey signingKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey(keyPair.getPrivate())
                    .keyID("test-key")
                    .build();
            var builder = new JWTClaimsSet.Builder()
                    .issuer("http://unittest")
                    .subject(subject)
                    .issueTime(new Date())
                    .expirationTime(new Date(System.currentTimeMillis() + 300_000));
            extraClaims.forEach(builder::claim);
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test-key").build(),
                    builder.build());
            jwt.sign(new RSASSASigner(keyPair.getPrivate()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("签发测试 JWT 失败", e);
        }
    }
}
