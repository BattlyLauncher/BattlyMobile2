import net.kdt.patch.audio.AndroidCaptureMixerProvider;
import javax.sound.sampled.*;

public final class AudioCaptureProviderProbe {
    public static void main(String[] args) throws Exception {
        AndroidCaptureMixerProvider provider = new AndroidCaptureMixerProvider();
        Mixer mixer = provider.getMixer(provider.getMixerInfo()[0]);
        AudioFormat format = new AudioFormat(48000f, 16, 1, true, false);
        TargetDataLine line = (TargetDataLine) mixer.getLine(new DataLine.Info(TargetDataLine.class, format));
        line.open(format, 3840);
        line.start();
        try {
            long until = System.currentTimeMillis() + 2000;
            while (line.available() < 1920 && System.currentTimeMillis() < until) Thread.sleep(10);
            if (line.available() < 1920) throw new AssertionError("Microphone never reports readable PCM; Simple Voice Chat cannot read");
            if (line.available() > line.getBufferSize()) throw new AssertionError("Unbounded capture queue");
            byte[] pcm = new byte[1920];
            if (line.read(pcm, 0, pcm.length) != pcm.length) throw new AssertionError("PCM frame was truncated");
            boolean signal = false;
            for (byte value : pcm) signal |= value != 0;
            if (!signal) throw new AssertionError("Source signal was lost");
            line.stop();
            if (line.available() != 0 || line.read(pcm, 0, pcm.length) != 0) throw new AssertionError("Stopped line must not block or retain stale audio");
            line.start();
            until = System.currentTimeMillis() + 2000;
            while (line.available() < 1920 && System.currentTimeMillis() < until) Thread.sleep(10);
            if (line.available() < 1920) throw new AssertionError("Capture did not restart");
        } finally { line.close(); }
        System.out.println("PASS: available PCM, bounded buffer, stop, restart and close");
        if (args.length > 0) {
            Class<?> type = Class.forName("de.maxhenkel.voicechat.voice.client.microphone.JavaxMicrophone");
            Object microphone = type.getConstructor(int.class, int.class, String.class)
                    .newInstance(48000, 960, mixer.getMixerInfo().getName());
            type.getMethod("open").invoke(microphone);
            try {
                type.getMethod("start").invoke(microphone);
                long until = System.currentTimeMillis() + 2000;
                while ((Integer) type.getMethod("available").invoke(microphone) < 960
                        && System.currentTimeMillis() < until) Thread.sleep(10);
                short[] frame = (short[]) type.getMethod("read").invoke(microphone);
                if (frame.length != 960) throw new AssertionError("Simple Voice Chat frame size mismatch");
                System.out.println("PASS: official Simple Voice Chat JavaxMicrophone reads a 20ms frame");
            } finally { type.getMethod("close").invoke(microphone); }
        }
    }
}
