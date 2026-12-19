package net.kdt.pojavlaunch;

import net.kdt.pojavlaunch.value.MinecraftAccount;
import org.junit.Test;
import static org.junit.Assert.*;

public class LinkedAccountTest {
    @Test public void separateMicrosoftIdentityFromServiceAccountWithoutCopyingCredentials() {
        MinecraftAccount microsoft = new MinecraftAccount();
        microsoft.username = "First";
        microsoft.profileId = "10D44003-ABCD-45DA-ADFC-E8491CA98413";
        microsoft.isMicrosoft = true;
        microsoft.accessToken = "fixture-for-microsoft-service-session";
        String key = PojavProfile.linkKey(microsoft);
        assertNotNull(key);
        microsoft.username = "Renamed";
        microsoft.profileId = microsoft.profileId.replace("-", "").toLowerCase(java.util.Locale.ROOT);
        assertEquals(key, PojavProfile.linkKey(microsoft));
        assertNull(PojavProfile.linkValue(microsoft));
        microsoft.profileId = "00000000000000000000000000000000";
        assertNull(PojavProfile.linkKey(microsoft));
        MinecraftAccount battly = new MinecraftAccount();
        assertNull(PojavProfile.linkValue(battly));
        battly.accessToken = "fixture-for-battly-service-session";
        battly.profileId = "bb25805f-a538-4d84-bd07-a0983c5fc767";
        assertNull(PojavProfile.linkKey(battly));
        assertEquals("Steve:" + battly.profileId, PojavProfile.linkValue(battly));
        battly.username = "Demo.Test";
        assertNull(PojavProfile.linkValue(battly));
    }
}
