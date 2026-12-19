package net.kdt.pojavlaunch.profiles;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.horizon.HorizonRuntime;
import net.kdt.pojavlaunch.utils.InstanceSummary;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only real profile keys occupy positions. Creation lives in the picker header. */
public class ProfileAdapter extends BaseAdapter {
    private static final Pattern FABRIC_LIKE = Pattern.compile(
            "^(?:fabric|quilt|ornithe)-loader-([^-]+)-(.+)$", Pattern.CASE_INSENSITIVE);
    private Map<String, MinecraftProfile> mProfiles;
    private List<String> mProfileList;
    private String mSelectedKey;
    private final View.OnClickListener mEditListener;
    private final OnProfileDeleteListener mDeleteListener;

    public ProfileAdapter(View.OnClickListener edit, OnProfileDeleteListener delete) {
        mEditListener = edit;
        mDeleteListener = delete;
        reloadProfiles();
    }

    @Override
    public int getCount() {
        return mProfileList.size();
    }

    @Override
    public String getItem(int position) {
        return position >= 0 && position < getCount() ? mProfileList.get(position) : null;
    }

    public int resolveProfileIndex(String name) {
        return mProfileList.indexOf(name);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    public void setSelectedKey(String key) {
        if (key.equals(mSelectedKey)) return;
        mSelectedKey = key;
        notifyDataSetChanged();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View row = convertView;
        if (row == null) {
            row = LayoutInflater.from(parent.getContext()).inflate(
                    R.layout.item_version_profile_layout, parent, false);
        }
        String key = getItem(position);
        MinecraftProfile profile = mProfiles.get(key);
        if (profile == null) profile = new MinecraftProfile();
        boolean selected = key.equals(mSelectedKey);
        // GridView can skip item clicks on rows with actionable descendants.
        // Keep edit/delete independent and dispatch the current (recycled) row.
        row.setOnClickListener(v -> {
            AdapterView<?> grid = (AdapterView<?>) parent;
            int current = grid.getPositionForView(v);
            if (current != AdapterView.INVALID_POSITION && key.equals(getItem(current))) {
                grid.performItemClick(v, current, getItemId(current));
            }
        });
        row.setBackgroundResource(selected ? R.drawable.bui_selected : R.drawable.bui_surface);
        row.findViewById(R.id.profile_item_check).setVisibility(selected ? View.VISIBLE : View.GONE);
        TextView title = row.findViewById(R.id.profile_item_label);
        TextView subtitle = row.findViewById(R.id.profile_item_details);
        title.setTextColor(selected ? LauncherUi.MINT : Color.WHITE);
        bindProfile(row, key, profile, title, subtitle);

        // ProfileEditorFragment edits the active key, never a position from the grid.
        View edit = row.findViewById(R.id.profile_item_edit);
        edit.setVisibility(selected ? View.VISIBLE : View.GONE);
        edit.setOnClickListener(selected ? mEditListener : null);
        View delete = row.findViewById(R.id.profile_item_delete);
        boolean canDelete = getCount() > 1;
        delete.setVisibility(canDelete ? View.VISIBLE : View.GONE);
        delete.setOnClickListener(canDelete ? clicked -> mDeleteListener.onDelete(key,
                title.getText() + "\n" + subtitle.getText()) : null);
        return row;
    }

    private static void bindProfile(View row, String key, MinecraftProfile profile,
                                    TextView title, TextView subtitle) {
        Context context = row.getContext();
        InstanceSummary summary = new InstanceSummary(profile);
        String id = profile.lastVersionId == null ? "" : profile.lastVersionId.trim();
        String name = profile.name == null ? "" : profile.name.trim();
        String version = summary.version == null ? id : summary.version;
        String loader = summary.loader;
        String build = profile.loaderVersion == null ? "" : profile.loaderVersion.trim();
        Matcher fabric = FABRIC_LIKE.matcher(id);
        if (fabric.matches()) {
            if (id.regionMatches(true, 0, "ornithe-", 0, 8)) loader = "Ornithe";
            build = fabric.group(1);
            version = fabric.group(2);
        } else if (HorizonRuntime.isHorizon(profile)) {
            loader = "Horizon";
        } else if (id.toLowerCase(Locale.ROOT).contains("optifine")) {
            loader = "OptiFine";
        } else if (id.regionMatches(true, 0, "neoforge-", 0, 9)) {
            // This ID contains a loader build, not a Minecraft version.
            version = "";
            build = id.substring(9);
        } else if (MinecraftProfile.LATEST_RELEASE.equalsIgnoreCase(id)) {
            version = context.getString(R.string.profiles_latest_release);
        } else if (MinecraftProfile.LATEST_SNAPSHOT.equalsIgnoreCase(id)) {
            version = context.getString(R.string.profiles_latest_snapshot);
        }

        ImageView icon = row.findViewById(R.id.profile_item_icon);
        if (profile.icon != null && profile.icon.startsWith("data:")) {
            icon.setImageDrawable(ProfileIconCache.fetchIcon(row.getResources(), key, profile.icon));
        } else {
            icon.setImageResource(ProfileIconCache.loaderIcon(profile,
                    iconFor(loader.isEmpty() ? profile.icon : loader)));
        }

        if (id.isEmpty()) {
            title.setText(name.isEmpty() ? context.getString(R.string.bui_empty) : name);
            subtitle.setText(R.string.launcher_version_unknown);
            return;
        }

        String game = version.isEmpty() ? "" : "Minecraft " + version;
        String kind = loader.isEmpty() ? context.getString(R.string.create_profile_vanilla) : loader;
        String engine = build.isEmpty() ? kind : kind + " " + build;
        if (name.isEmpty() || "New".equalsIgnoreCase(name) || "Default".equalsIgnoreCase(name)
                || "(Default)".equalsIgnoreCase(name) || name.equalsIgnoreCase(id)
                || name.equalsIgnoreCase(version)) {
            name = game.isEmpty() ? kind : game;
        }
        if (name.equalsIgnoreCase(kind + " " + version)) name = kind;
        String details;
        if (name.equalsIgnoreCase(kind) || name.equalsIgnoreCase(engine)) {
            details = game.isEmpty() ? build : game;
            if (!game.isEmpty()) name = engine;
        } else if (game.isEmpty() || name.equalsIgnoreCase(game) || name.endsWith(" " + version)) {
            details = engine;
        } else {
            details = game + " \u00b7 " + engine;
        }
        title.setText(name);
        subtitle.setText(details.isEmpty() ? context.getString(R.string.launcher_version_unknown) : details);
    }

    private static int iconFor(String loader) {
        switch (loader == null ? "" : loader.toLowerCase(Locale.ROOT)) {
            case "fabric": return R.drawable.ic_fabric;
            case "quilt": return R.drawable.ic_quilt;
            case "forge": return R.drawable.ic_loader_forge;
            case "neoforge": return R.drawable.ic_loader_neoforge;
            case "optifine": return R.drawable.ic_loader_optifine;
            default: return R.drawable.minecraft_grass_block;
        }
    }

    public interface OnProfileDeleteListener {
        void onDelete(String profileKey, CharSequence label);
    }

    public void reloadProfiles() {
        try {
            LauncherProfiles.load();
        } catch (RuntimeException loadFailure) {
            android.util.Log.e("ProfileAdapter", "Unable to load launcher profiles; using a recoverable default", loadFailure);
            LauncherProfiles.createRecoverableDefault();
        }
        mProfiles = new HashMap<>(LauncherProfiles.mainProfileJson.profiles);
        mProfileList = new ArrayList<>(mProfiles.keySet());
        notifyDataSetChanged();
    }
}
