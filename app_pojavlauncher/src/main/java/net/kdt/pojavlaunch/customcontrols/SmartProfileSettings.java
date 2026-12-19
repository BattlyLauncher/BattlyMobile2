package net.kdt.pojavlaunch.customcontrols;

import android.content.Context;
import android.content.Intent;
import android.util.AtomicFile;
import android.util.Log;

import net.kdt.pojavlaunch.customcontrols.SmartInputPolicy.Type;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;

// The launcher writes; :game reads independently of the SharedPreferences cache.
final class SmartProfileSettings {
    static final String CHANGED = "net.kdt.pojavlaunch.SMART_INPUT_PROFILES_CHANGED";
    boolean enabled;
    final EnumMap<Type, String> layouts = new EnumMap<>(Type.class);
    final EnumMap<Type, Integer> sensitivity = new EnumMap<>(Type.class);

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "smart-input-profiles.json"));
    }

    static SmartProfileSettings read(Context context) {
        SmartProfileSettings settings = new SmartProfileSettings();
        try {
            JSONObject data = new JSONObject(new String(file(context).readFully(), StandardCharsets.UTF_8));
            for (Type type : Type.values()) {
                String name = data.optString(type.name(), "");
                if (name.endsWith(".json") && name.equals(new File(name).getName())) {
                    settings.layouts.put(type, name);
                }
                settings.sensitivity.put(type, SmartInputPolicy.sensitivity(data.optInt(type + "_gain")));
            }
            settings.enabled = data.optBoolean("enabled");
        } catch (FileNotFoundException ignored) {
            // Opt-in: there is no file until the first save.
        } catch (IOException | JSONException e) {
            Log.w("SmartInput", "Cannot read input profiles", e);
        }
        return settings;
    }

    int percent(Type type) {
        Integer percent = sensitivity.get(type);
        return percent == null ? 0 : percent;
    }

    void save(Context context) throws IOException, JSONException {
        JSONObject data = new JSONObject().put("enabled", enabled);
        for (Type type : Type.values()) {
            data.put(type.name(), layouts.get(type));
            data.put(type + "_gain", percent(type));
        }
        AtomicFile target = file(context);
        FileOutputStream stream = target.startWrite();
        try {
            stream.write(data.toString().getBytes(StandardCharsets.UTF_8));
            target.finishWrite(stream);
        } catch (IOException e) {
            target.failWrite(stream);
            throw e;
        }
        context.sendBroadcast(new Intent(CHANGED).setPackage(context.getPackageName()));
    }
}
