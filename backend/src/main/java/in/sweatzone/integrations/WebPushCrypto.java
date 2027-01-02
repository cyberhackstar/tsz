package in.sweatzone.integrations;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Web Push message encryption (RFC 8291, aes128gcm) and VAPID signing (RFC 8292) with the JDK only. */
public final class WebPushCrypto {
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebPushCrypto() {}

    public static byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    public static byte[] encrypt(byte[] payload, byte[] userPublic, byte[] authSecret) {
        try {
            var generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
            var ephemeral = generator.generateKeyPair();
            var receiver = publicKey(userPublic);
            var agreement = KeyAgreement.getInstance("ECDH");
            agreement.init(ephemeral.getPrivate());
            agreement.doPhase(receiver, true);
            var shared = agreement.generateSecret();
            var sender = encode((ECPublicKey) ephemeral.getPublic());

            var keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), userPublic, sender);
            var ikm = expand(hmac(authSecret, shared), keyInfo, 32);
            var salt = new byte[16];
            RANDOM.nextBytes(salt);
            var prk = hmac(salt, ikm);
            var key = expand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
            var nonce = expand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            // The 0x02 byte marks the last (and only) record.
            var sealed = cipher.doFinal(concat(payload, new byte[] {2}));
            return ByteBuffer.allocate(16 + 4 + 1 + sender.length + sealed.length)
                .put(salt).putInt(4096).put((byte) sender.length).put(sender).put(sealed).array();
        } catch (GeneralSecurityException error) {
            throw new IllegalArgumentException("Could not encrypt for this subscription", error);
        }
    }

    /** The Authorization header for one push service origin. */
    public static String vapid(String audience, String subject, String publicKey, String privateKey, Instant expires) {
        try {
            var params = p256();
            var signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, decode(privateKey)), params)));
            var header = B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
            var claims = B64.encodeToString(("{\"aud\":\"" + audience + "\",\"exp\":" + expires.getEpochSecond()
                + ",\"sub\":\"" + subject + "\"}").getBytes(StandardCharsets.UTF_8));
            signer.update((header + "." + claims).getBytes(StandardCharsets.US_ASCII));
            return "vapid t=" + header + "." + claims + "." + B64.encodeToString(signer.sign()) + ", k=" + publicKey;
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Check the VAPID keys", error);
        }
    }

    /** Throws unless the bytes are an uncompressed point on P-256. */
    public static ECPublicKey publicKey(byte[] raw) {
        if (raw.length != 65 || raw[0] != 4) throw new IllegalArgumentException("Not a P-256 public key");
        var x = new BigInteger(1, Arrays.copyOfRange(raw, 1, 33));
        var y = new BigInteger(1, Arrays.copyOfRange(raw, 33, 65));
        try {
            var params = p256();
            var curve = params.getCurve();
            var p = ((ECFieldFp) curve.getField()).getP();
            var right = x.pow(3).add(curve.getA().multiply(x)).add(curve.getB()).mod(p);
            if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0 || !y.pow(2).mod(p).equals(right)) {
                throw new IllegalArgumentException("Not a point on P-256");
            }
            return (ECPublicKey) KeyFactory.getInstance("EC")
                .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), params));
        } catch (GeneralSecurityException error) {
            throw new IllegalArgumentException("Not a P-256 public key", error);
        }
    }

    private static ECParameterSpec p256() throws GeneralSecurityException {
        var parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        return parameters.getParameterSpec(ECParameterSpec.class);
    }

    private static byte[] encode(ECPublicKey key) {
        var out = new byte[65];
        out[0] = 4;
        copy(key.getW().getAffineX(), out, 1);
        copy(key.getW().getAffineY(), out, 33);
        return out;
    }

    private static void copy(BigInteger value, byte[] target, int offset) {
        var bytes = value.toByteArray();
        int skip = Math.max(0, bytes.length - 32);
        System.arraycopy(bytes, skip, target, offset + 32 - (bytes.length - skip), bytes.length - skip);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    // HKDF-Expand for outputs of at most one hash block.
    private static byte[] expand(byte[] prk, byte[] info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(prk, concat(info, new byte[] {1})), length);
    }

    private static byte[] concat(byte[]... parts) {
        var buffer = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(p -> p.length).sum());
        for (var part : parts) buffer.put(part);
        return buffer.array();
    }
}
