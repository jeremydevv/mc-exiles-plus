package dev.jeremydevv.exilesplus.opening;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.DoubleSummaryStatistics;
import java.util.jar.JarFile;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningMusicTest {
    @Test void packagedEventResolvesToAnAudibleVorbisStream() throws IOException {
        try (var jar = new JarFile(System.getProperty("exiles.playerJar"))) {
            var definition = jar.getJarEntry("assets/exiles_plus/sounds.json");
            assertNotNull(definition);
            Identifier sound;
            try (var reader = new InputStreamReader(jar.getInputStream(definition), StandardCharsets.UTF_8)) {
                var event = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("opening.reel");
                var entry = event.getAsJsonArray("sounds").get(0).getAsJsonObject();
                sound = Identifier.parse(entry.get("name").getAsString());
                assertTrue(entry.get("stream").getAsBoolean());
            }
            String path = "assets/" + sound.getNamespace() + "/sounds/" + sound.getPath() + ".ogg";
            var track = jar.getJarEntry(path);
            assertNotNull(track, path);
            try (var audio = new JOrbisAudioStream(jar.getInputStream(track))) {
                var samples = new DoubleSummaryStatistics();
                while (audio.readChunk(samples::accept)) {
                    // Decode the packaged track to completion without opening an audio device.
                }
                assertTrue(samples.getCount() >= audio.getFormat().getSampleRate() * audio.getFormat().getChannels());
                assertTrue(samples.getMax() - samples.getMin() > 0.05);
            }
        }
    }
}
