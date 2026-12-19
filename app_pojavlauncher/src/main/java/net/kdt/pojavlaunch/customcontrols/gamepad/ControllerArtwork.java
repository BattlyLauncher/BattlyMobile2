package net.kdt.pojavlaunch.customcontrols.gamepad;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

import androidx.core.graphics.PathParser;

import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

/** Clip just the built-in photos. Keep their original bounds for the button overlays. */
public final class ControllerArtwork extends BitmapTransformation {
    private final String asset;

    public ControllerArtwork(String asset) {
        this.asset = asset;
    }

    // Outlines in source pixels: exclude the studio floor and edge matte, not white buttons.
    static Bitmap cutout(Bitmap source, String asset) {
        int width, height;
        String outline;
        switch (asset) {
            case "xbox-series.png":
                width = 960; height = 757;
                outline = "M181 0 L755 0 Q783 28 802 73 C847 172 910 356 912 449 Q916 562 832 582 C798 "
                        + "580 764 528 698 447 Q667 404 615 404 L321 404 Q269 404 238 447 C172 528 138 "
                        + "580 104 582 Q20 562 24 449 C26 356 89 172 134 73 Q153 28 181 0 Z";
                break;
            case "dualshock4.png":
                width = 470; height = 310;
                outline = "M68 28 Q78 15 104 16 Q120 16 123 20 L127 31 L350 31 Q353 16 368 16 Q398 14 410 "
                        + "29 Q431 56 442 103 C460 182 488 296 422 297 C380 300 373 260 354 201 Q351 191 "
                        + "342 197 Q317 216 280 193 L197 193 Q161 216 135 197 Q126 191 123 201 C104 260 "
                        + "97 300 55 297 C-11 296 17 182 35 103 Q46 56 68 28 Z";
                break;
            case "switch-pro.png":
                width = 960; height = 713;
                outline = "M102 113 C132 48 195 37 276 31 Q289 30 302 37 L329 45 Q482 40 635 45 L662 35 "
                        + "Q676 30 688 31 C769 37 832 48 862 113 C894 128 914 283 932 394 Q957 535 956 "
                        + "586 C956 667 907 696 871 692 C791 692 796 495 692 495 L272 495 C168 495 173 "
                        + "692 93 692 C57 696 8 667 8 586 Q7 535 32 394 C50 283 70 128 102 113 Z";
                break;
            case "dualsense.png":
                width = 960; height = 678;
                outline = "M104 101 L119 98 L121 84 Q161 61 218 69 L221 88 Q423 64 625 88 L628 69 Q685 61 "
                        + "725 84 L727 98 L742 101 C814 248 856 465 811 559 Q797 596 759 596 L721 603 "
                        + "Q716 604 712 587 Q660 445 631 427 Q617 412 580 413 L266 413 Q229 412 215 427 "
                        + "Q186 445 134 587 Q130 604 125 603 L87 596 Q49 596 35 559 C-10 465 32 248 104 "
                        + "101 Z";
                break;
            default: return source;
        }
        Path path = PathParser.createPathFromPathData(outline);
        Matrix matrix = new Matrix();
        matrix.setScale((float) source.getWidth() / width, (float) source.getHeight() / height);
        path.transform(matrix);
        Bitmap result = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        result.setDensity(source.getDensity());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(result).drawPath(path, paint);
        return result;
    }

    // WebView uses these photos only as fallbacks. Request interception runs off the UI thread.
    static InputStream open(AssetManager assets, String path) throws IOException {
        if (!path.endsWith(".png")) return assets.open(path);
        try (InputStream stream = assets.open(path)) {
            Bitmap source = BitmapFactory.decodeStream(stream);
            if (source == null) throw new IOException(path);
            Bitmap result = cutout(source, path.substring(path.lastIndexOf('/') + 1));
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!result.compress(Bitmap.CompressFormat.PNG, 100, png)) throw new IOException(path);
            return new ByteArrayInputStream(png.toByteArray());
        }
    }

    @Override protected Bitmap transform(BitmapPool pool, Bitmap source, int width, int height) {
        return cutout(source, asset);
    }

    @Override public boolean equals(Object obj) {
        return obj instanceof ControllerArtwork && asset.equals(((ControllerArtwork) obj).asset);
    }

    @Override public int hashCode() {
        return asset.hashCode();
    }

    @Override public void updateDiskCacheKey(MessageDigest digest) {
        digest.update(("ControllerArtwork.v1." + asset).getBytes(CHARSET));
    }
}
