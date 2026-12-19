package net.kdt.pojavlaunch.utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class LauncherFeed {
    private LauncherFeed() {}

    static String download(String endpoint, String language) throws IOException {
        HttpURLConnection request = (HttpURLConnection) new URL(endpoint + "?lang=" + language).openConnection();
        request.setConnectTimeout(3500);
        request.setReadTimeout(4000);
        request.setInstanceFollowRedirects(false);
        request.setUseCaches(false);
        try {
            if (request.getResponseCode() != 200) throw new IOException("Feed unavailable");
            try (InputStream stream = request.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = stream.read(buffer)) != -1) {
                    if (output.size() + n > 128 * 1024) throw new IOException("Feed too large");
                    output.write(buffer, 0, n);
                }
                return output.toString("UTF-8");
            }
        } finally {
            request.disconnect();
        }
    }
}
