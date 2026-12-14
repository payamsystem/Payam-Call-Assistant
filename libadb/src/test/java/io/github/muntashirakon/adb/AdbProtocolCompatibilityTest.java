// SPDX-License-Identifier: GPL-3.0-or-later OR Apache-2.0

package io.github.muntashirakon.adb;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

/**
 * Source-level protocol compatibility checks for the legacy transport targets.
 *
 * These tests verify protocol negotiation only. They do not prove that a
 * device exposes an ADB TCP listener, accepts this key, or permits shell access.
 */
public class AdbProtocolCompatibilityTest {

    @Test
    public void android8UsesClassicAdbProtocolAndNougatPayloadLimit() {
        assertEquals(AdbProtocol.A_VERSION_MIN, AdbProtocol.getProtocolVersion(26));
        assertEquals(AdbProtocol.MAX_PAYLOAD_V2, AdbProtocol.getMaxData(26));
    }

    @Test
    public void android9UsesPieProtocolAndPayloadLimit() {
        assertEquals(AdbProtocol.A_VERSION_SKIP_CHECKSUM, AdbProtocol.getProtocolVersion(28));
        assertEquals(AdbProtocol.MAX_PAYLOAD_V3, AdbProtocol.getMaxData(28));
    }

    @Test
    public void connectPacketUsesTheSelectedLegacyProtocol() {
        byte[] api26 = AdbProtocol.generateConnect(26);
        byte[] api28 = AdbProtocol.generateConnect(28);

        ByteBuffer oldPacket = ByteBuffer.wrap(api26).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer piePacket = ByteBuffer.wrap(api28).order(ByteOrder.LITTLE_ENDIAN);

        assertEquals(AdbProtocol.A_CNXN, oldPacket.getInt());
        assertEquals(AdbProtocol.A_VERSION_MIN, oldPacket.getInt());
        assertEquals(AdbProtocol.MAX_PAYLOAD_V2, oldPacket.getInt());

        assertEquals(AdbProtocol.A_CNXN, piePacket.getInt());
        assertEquals(AdbProtocol.A_VERSION_SKIP_CHECKSUM, piePacket.getInt());
        assertEquals(AdbProtocol.MAX_PAYLOAD_V3, piePacket.getInt());

        byte[] identity = new byte[AdbProtocol.SYSTEM_IDENTITY_STRING_HOST.length];
        oldPacket.position(AdbProtocol.ADB_HEADER_LENGTH);
        oldPacket.get(identity);
        assertArrayEquals(AdbProtocol.SYSTEM_IDENTITY_STRING_HOST, identity);
    }

    @Test
    public void classicRsaAuthenticationMessageTypesRemainAvailable() {
        assertEquals(0x48545541, AdbProtocol.A_AUTH);
        assertEquals(1, AdbProtocol.ADB_AUTH_TOKEN);
        assertEquals(2, AdbProtocol.ADB_AUTH_SIGNATURE);
        assertEquals(3, AdbProtocol.ADB_AUTH_RSAPUBLICKEY);
    }
}
