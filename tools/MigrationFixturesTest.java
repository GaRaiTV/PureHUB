package local.purehub.app;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Instant;
import static org.junit.Assert.*;

/** Optional test with files written by the actual b13/b14 serializers. */
public final class MigrationFixturesTest {
    private static byte[] fixture(String name) throws Exception {
        try (InputStream input = MigrationFixturesTest.class.getResourceAsStream("/migration/" + name + ".json")) {
            assertNotNull(name, input);
            return input.readAllBytes();
        }
    }

    private static void verify(String prefix) throws Exception {
        Instant now = Instant.parse("2026-12-29T12:30:00Z");
        Prefs installed = (Prefs) PrefsSerializer.INSTANCE.readFrom(
            new ByteArrayInputStream(fixture(prefix + ".stored")), null);
        Prefs restored = Backup.INSTANCE.restore(installed, Backup.INSTANCE.decode(
            new ByteArrayInputStream(fixture(prefix + ".export")), now));
        assertEquals(prefix, installed, restored);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrefsSerializer.INSTANCE.writeTo(installed, bytes, null);
        assertArrayEquals(prefix, fixture(prefix.substring(0, 3) + ".expected"), bytes.toByteArray());
        assertThrows(IllegalArgumentException.class, () ->
            Backup.INSTANCE.decode(new ByteArrayInputStream(new byte[]{123,34,102,111}), now));
    }

    @Test public void b13Standard() throws Exception { verify("109-0"); }
    @Test public void b13Reduced() throws Exception { verify("109-1"); }
    @Test public void b14Standard() throws Exception { verify("110-0"); }
    @Test public void b14Reduced() throws Exception { verify("110-1"); }
}

