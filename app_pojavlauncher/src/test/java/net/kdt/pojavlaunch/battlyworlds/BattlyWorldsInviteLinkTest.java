package net.kdt.pojavlaunch.battlyworlds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import org.junit.Test;

public class BattlyWorldsInviteLinkTest {
    private static final String BASE = "https://battlylauncher.com/mobile/worlds/join";

    @Test public void onlyShortCodesRoundTrip() {
        assertEquals(BASE + "#AI12Z0", BattlyWorldsInviteLink.create("ai12z0"));
        assertEquals("AI12Z0", BattlyWorldsInviteLink.parse(BASE + "#ai12Z0"));
        assertEquals("000001", BattlyWorldsInviteLink.parse(BattlyWorldsInviteLink.create("000001")));
        assertNull(BattlyWorldsInviteLink.parse(null));
        assertNull(BattlyWorldsInviteLink.parse("ABC123"));
        for (String code : new String[]{null, "", "ABCDE", "ABC1234", "A B123", "ABC123\n",
                "A\u01311234", "A\u00df123", "ABC/12", "ABC%12", "host:25565", " ABC123"}) {
            assertThrows(IllegalArgumentException.class, () -> BattlyWorldsInviteLink.create(code));
            assertNull(BattlyWorldsInviteLink.parse(BASE + "#" + code));
        }
    }

    @Test public void rejectsOtherRoutesAndExtraData() {
        String link = BASE + "#ABC123";
        for (String value : new String[]{BASE, BASE + "/ABC123", BASE + "/#ABC123",
                BASE + "?version=1.2#ABC123", link + "?from=user", link + "#ABC123",
                BASE + "#%41BC123", link.replace("https:", "http:"),
                link.replace("https:", "battly:"), link.replace(".com", ".com.test"),
                link.replace(".com", ".com@other.test"), link.replace(".com", ".com:443"),
                link.replace("/join", "/../join"), "https://other.test/?url=" + link}) {
            assertNull(value, BattlyWorldsInviteLink.parse(value));
        }
    }

    @Test public void qrDecodesToTheSameLink() throws Exception {
        int size = BattlyWorldsInviteQr.SIZE;
        int[] pixels = BattlyWorldsInviteQr.pixels("abc123");
        RGBLuminanceSource image = new RGBLuminanceSource(size, size, pixels);
        String link = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(image))).getText();
        assertEquals(BattlyWorldsInviteLink.create("abc123"), link);
        assertEquals("ABC123", BattlyWorldsInviteLink.parse(link));
        assertThrows(IllegalArgumentException.class, () -> BattlyWorldsInviteQr.pixels("host:1234"));
    }
}
