package net.kdt.pojavlaunch.fragments;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceImport;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceWorldTarget;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.utils.InstanceManager;
import net.kdt.pojavlaunch.utils.WorldManager;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipException;

/** Keep the batch across view recreation without retaining the picker, activity or dialogs. */
public final class WorkspaceImportModel extends ViewModel {
    private static final String TAG = "WorkspaceImport";
    enum Phase { IDLE, WORKING, CHOOSE_WORLD, CONFIRM, FINISHED }

    final MutableLiveData<Phase> phase = new MutableLiveData<>(Phase.IDLE);
    final List<String> replacements = new ArrayList<>();
    private final List<WorkspaceWorldTarget> worlds = new ArrayList<>();
    final List<String> worldLabels = new ArrayList<>();
    private Bundle pendingTarget;
    private WorkspaceWorldTarget world;
    private final Map<Uri, WorkspaceImport.Item> documents = new LinkedHashMap<>();
    private File directory;
    private String key;
    int type;
    String label;
    int imported;
    int skipped;
    boolean missingInstance;
    boolean missingWorld;
    boolean ioError;

    static Bundle target(String key, MinecraftProfile profile, String label, int type) {
        Bundle target = new Bundle();
        target.putString("profile", key);
        target.putString("directory", Tools.getGameDirPath(profile).getAbsolutePath());
        target.putString("label", label);
        target.putInt("type", type);
        return target;
    }

    private void begin(Bundle target) {
        key = target.getString("profile");
        directory = new File(target.getString("directory"));
        label = target.getString("label");
        type = target.getInt("type");
        imported = skipped = 0;
        missingInstance = missingWorld = ioError = false;
        phase.setValue(Phase.WORKING);
    }

    void findWorlds(Bundle target) {
        if (phase.getValue() != Phase.IDLE) return;
        begin(target);
        pendingTarget = target;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                if (resolveTarget() == null) {
                    missingInstance = true;
                } else {
                    for (WorkspaceWorldTarget candidate : WorkspaceWorldTarget.list(directory)) {
                        String name = WorldManager.displayName(candidate.world);
                        worlds.add(candidate);
                        worldLabels.add(candidate.label(name));
                    }
                    phase.postValue(Phase.CHOOSE_WORLD);
                    return;
                }
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Cannot list saves", e);
                ioError = true;
            }
            phase.postValue(Phase.FINISHED);
        });
    }

    Bundle chooseWorld(int choice) {
        Bundle target = pendingTarget;
        if (choice > 0) {
            target.putSerializable("world", worlds.get(choice - 1));
            target.putString("label", label + " · " + worldLabels.get(choice - 1));
        }
        reset();
        return target;
    }

    void start(ContentResolver resolver, Bundle target, List<Uri> uris) {
        if (phase.getValue() != Phase.IDLE) return;
        try {
            begin(target);
            world = (WorkspaceWorldTarget) target.getSerializable("world");
            if (target.containsKey("world") && world == null) {
                missingWorld = true;
                phase.setValue(Phase.FINISHED);
                return;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot restore selected destination", e);
            missingInstance = true;
            phase.setValue(Phase.FINISHED);
            return;
        }
        PojavApplication.sExecutorService.execute(() -> {
            try {
                if (resolveTarget() == null) {
                    missingInstance = true;
                    phase.postValue(Phase.FINISHED);
                    return;
                }
                WorkspaceImport batch = new WorkspaceImport(directory, type, world);
                for (Uri uri : uris) {
                    try {
                        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
                                || documents.containsKey(uri)) {
                            skipped++;
                            continue;
                        }
                        WorkspaceImport.Item item = batch.plan(displayName(resolver, uri));
                        documents.put(uri, item);
                        if (item.replacement) replacements.add(item.name());
                    } catch (IOException | RuntimeException e) {
                        Log.w(TAG, "Skipping unsupported document", e);
                        skipped++;
                    }
                }
            } catch (WorkspaceWorldTarget.Unavailable e) {
                missingWorld = true;
                phase.postValue(Phase.FINISHED);
                return;
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Cannot prepare import", e);
                ioError = true;
                skipped = uris.size();
                phase.postValue(Phase.FINISHED);
                return;
            }
            if (replacements.isEmpty()) install(resolver, false);
            else phase.postValue(Phase.CONFIRM);
        });
    }

    private MinecraftProfile resolveTarget() {
        synchronized (LauncherProfiles.class) {
            LauncherProfiles.load();
            MinecraftProfile profile = LauncherProfiles.mainProfileJson.profiles.get(key);
            return profile != null && directory.equals(Tools.getGameDirPath(profile).getAbsoluteFile())
                    ? profile : null;
        }
    }

    private static String displayName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0 && !cursor.isNull(column)) return cursor.getString(column);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot query document name", e);
        }
        return uri.getLastPathSegment();
    }

    void confirm(ContentResolver resolver, boolean replace) {
        if (phase.getValue() != Phase.CONFIRM) return;
        phase.setValue(Phase.WORKING);
        PojavApplication.sExecutorService.execute(() -> install(resolver, replace));
    }

    boolean hasNewFiles() {
        return documents.size() > replacements.size();
    }

    private void install(ContentResolver resolver, boolean replace) {
        try {
            MinecraftProfile profile = resolveTarget();
            if (profile == null) {
                missingInstance = true;
                return;
            }
            int skippedBeforeInstall = skipped;
            for (Map.Entry<Uri, WorkspaceImport.Item> document : documents.entrySet()) {
                WorkspaceImport.Item item = document.getValue();
                if (item.replacement && !replace) {
                    skipped++;
                    continue;
                }
                boolean installed = false;
                try (InputStream input = resolver.openInputStream(document.getKey())) {
                    item.install(input, replace);
                    installed = true;
                    imported++;
                } catch (WorkspaceWorldTarget.Unavailable e) {
                    missingWorld = true;
                    skipped = documents.size() + skippedBeforeInstall - imported;
                    break;
                } catch (IOException | RuntimeException e) {
                    Log.w(TAG, "Cannot import selected document", e);
                    if (!installed) {
                        if (!(e instanceof ZipException)) ioError = true;
                        skipped++;
                    }
                }
            }
            if (imported > 0) {
                if (type == SearchFilters.TYPE_WORLD || world != null) WorldManager.invalidate(profile);
                else InstanceManager.invalidateDirectorySize(directory);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot complete import", e);
            ioError = true;
        } finally {
            phase.postValue(Phase.FINISHED);
        }
    }

    void reset() {
        pendingTarget = null;
        world = null;
        worlds.clear();
        worldLabels.clear();
        documents.clear();
        replacements.clear();
        phase.setValue(Phase.IDLE);
    }
}
