package com.example.inicis.mock.service;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.SEEDEngine;
import org.bouncycastle.crypto.modes.CBCBlockCipher;
import org.bouncycastle.crypto.paddings.PKCS7Padding;
import org.bouncycastle.crypto.paddings.PaddedBufferedBlockCipher;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.crypto.params.ParametersWithIV;

/**
 * 결과 필드 SEED 암호화. CBC, PKCS7, Base64, EUC-KR 은 Keycloak 쪽 InicisSeedCipher 와 같은 가정값이다.
 */
public class MockSeedCipher {

    private static final int BLOCK = 16;
    private static final Charset PLAIN_CHARSET = Charset.forName("EUC-KR");

    private final byte[] key;
    private final byte[] iv;

    public MockSeedCipher(String key, String iv) {
        this.key = key == null ? new byte[0] : key.getBytes(StandardCharsets.UTF_8);
        this.iv = iv == null ? new byte[0] : iv.getBytes(StandardCharsets.UTF_8);
        if (this.key.length != BLOCK || this.iv.length != BLOCK) {
            throw new IllegalArgumentException("inicis.mock.seed-key and seed-iv must be 16 bytes");
        }
    }

    public String encrypt(String plain) {
        if (plain == null) {
            return null;
        }
        return Base64.getEncoder().encodeToString(process(true, plain.getBytes(PLAIN_CHARSET)));
    }

    public String decrypt(String encrypted) {
        return new String(process(false, Base64.getDecoder().decode(encrypted)), PLAIN_CHARSET);
    }

    private byte[] process(boolean encrypt, byte[] input) {
        PaddedBufferedBlockCipher cipher =
                new PaddedBufferedBlockCipher(CBCBlockCipher.newInstance(new SEEDEngine()), new PKCS7Padding());
        cipher.init(encrypt, new ParametersWithIV(new KeyParameter(key), iv));
        byte[] output = new byte[cipher.getOutputSize(input.length)];
        try {
            int length = cipher.processBytes(input, 0, input.length, output, 0);
            length += cipher.doFinal(output, length);
            return Arrays.copyOf(output, length);
        } catch (InvalidCipherTextException e) {
            throw new IllegalStateException("SEED processing failed", e);
        }
    }
}
