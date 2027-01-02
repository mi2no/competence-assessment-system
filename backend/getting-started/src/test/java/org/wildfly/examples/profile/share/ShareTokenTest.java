package org.wildfly.examples.profile.share;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ShareTokenTest {

    @Test
    void tokenHas256BitsAndIsSafeInUrl() {
        final String token = ShareToken.generate();
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"), token);
        assertEquals(32, Base64.getUrlDecoder().decode(token).length);
        assertNotEquals(token, ShareToken.generate());
    }

    @Test
    void hashIsSha256InHex() {
        // test vector from FIPS 180
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ShareToken.hash("abc"));
    }
}
